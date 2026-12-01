package dev.wristrelay.app.relay

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import dev.wristrelay.app.model.RelayMessage

/**
 * Publication behavior verified against Robolectric's NotificationManager
 * shadow: uniqueness, presentation and permission failure. Watch mirroring
 * and vibration remain device evidence (VALIDATION.md), never unit test facts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RelayNotificationPublisherTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var publisher: RelayNotificationPublisher

    private val notificationManager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    private fun posted() = notificationManager.activeNotifications.asIterable().map { status -> status }

    @Before
    fun setUp() {
        shadowOf(notificationManager).setNotificationsEnabled(true)
        publisher = RelayNotificationPublisher(context)
    }

    private fun message(
        text: String = "one",
        title: String? = "fixture-chat",
        sender: String? = "sender-a",
        isGroup: Boolean = false,
    ) = RelayMessage(
        conversationTitle = title,
        isGroup = isGroup,
        sender = sender,
        text = text,
    )

    @Test
    fun `second notify failure reports only the first submitted identity`() {
        var attempts = 0
        val failingPublisher = RelayNotificationPublisher(context) { manager, tag, id, notification ->
            if (++attempts == 2) throw SecurityException("fixture refusal")
            manager.notify(tag, id, notification)
        }

        val result = failingPublisher.publish(listOf(message("first"), message("second"), message("third")))

        assertEquals(2, attempts)
        assertEquals(1, result.submittedCount)
        assertTrue(!result.fullySubmitted)
        val entry = posted().single()
        assertEquals(listOf(RelayNotificationIdentity(entry.tag!!, entry.id)), result.submittedIdentities)
    }

    @Test
    fun `each message becomes one independent notification`() {
        publisher.publish(listOf(message(text = "one"), message(text = "two", sender = null)))
        val posted = posted()
        assertEquals(2, posted.size)
    }

    @Test
    fun `expanded notification retains the full multiline message`() {
        val text = "First line 🌿\nSecond line with more detail\nThird line 🙂"
        publisher.publish(listOf(message(text), message("separate copy")))

        val posted = posted().associateBy { it.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString() }
        val longMessage = posted.getValue(text).notification.extras
        assertEquals(text, longMessage.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString())
        assertEquals(text, longMessage.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        assertEquals(2, posted.size)
    }

    @Test
    fun `identities are unique across repeated identical publications`() {
        val batch = listOf(message(text = "one"))
        publisher.publish(batch)
        publisher.publish(batch)
        val posted = posted()
        val tags: Set<String?> = posted.map { status -> status.tag }.toSet()
        val ids: Set<Int> = posted.map { status -> status.id }.toSet()
        assertEquals(2, posted.size)
        assertEquals(2, tags.size)
        assertEquals(2, ids.size)
    }

    @Test
    fun `a new publisher instance never replaces still-active copies`() {
        publisher.publish(listOf(message(text = "first")))
        val first = posted().single()
        RelayNotificationPublisher(context).publish(listOf(message(text = "second")))
        val posted = posted()
        val second = posted.single { it.id != first.id }
        assertEquals(2, posted.size)
        assertNotEquals(first.tag, second.tag)
        assertNotEquals(first.id, second.id)
        assertTrue(second.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString() == "second")
    }

    @Test
    fun `second publisher never reuses an id while the first publication is not yet visible`() {
        publisher.publish(listOf(message(text = "first")))
        val first = posted().single()
        // notify() is asynchronous on a device; a canceled-in-shadow copy stands
        // in for a second instance whose active-copy scan runs before the first
        // notify() becomes visible.
        notificationManager.cancel(first.tag, first.id)
        assertEquals(0, posted().size)
        RelayNotificationPublisher(context).publish(listOf(message(text = "second")))
        val second = posted().single()
        assertNotEquals(first.id, second.id)
        assertNotEquals(first.tag, second.tag)
    }

    @Test
    fun `identities avoid still-active copies after a simulated process restart`() {
        publisher.publish(listOf(message(text = "first")))
        val first = posted().single()
        // A process death resets the process-wide counter; reconciliation with
        // active copies must still lift new identities above the survivors.
        RelayNotificationPublisher.resetIdentitiesForTest()
        RelayNotificationPublisher(context).publish(listOf(message(text = "second")))
        val posted = posted()
        assertEquals(2, posted.size)
        assertNotEquals(first.id, posted.single { it.id != first.id }.id)
        assertNotEquals(first.tag, posted.single { it.tag != first.tag }.tag)
    }

    @Test
    fun `posted notifications are never ongoing or grouped`() {
        publisher.publish(listOf(message(text = "one")))
        val posted = posted()
        assertEquals(1, posted.size)
        assertTrue(!posted[0].isOngoing)
        assertEquals(0, posted[0].notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY)
        assertEquals(0, posted[0].notification.flags and android.app.Notification.FLAG_AUTO_CANCEL)
    }

    @Test
    fun `group message title shows conversation and sender`() {
        publisher.publish(
            listOf(
                message(text = "group-msg", title = "fixture-group", sender = "sender-a", isGroup = true),
            ),
        )
        val posted = posted()
        val title = posted[0].notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString()
        val body = posted[0].notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
        assertEquals("fixture-group · sender-a", title)
        assertEquals("group-msg", body)
    }

    @Test
    fun `private chat title uses the sender`() {
        publisher.publish(
            listOf(message(text = "one", title = "fixture-chat", sender = "sender-a")),
        )
        val posted = posted()
        assertEquals("sender-a", posted[0].notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
    }

    @Test
    fun `title falls back gracefully when metadata is missing`() {
        publisher.publish(
            listOf(message(text = "anon", title = null, sender = null)),
        )
        val posted = posted()
        assertEquals("Message", posted[0].notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
    }

    @Test
    fun `new relay copies use a visible channel with no sound or vibration by default`() {
        publisher.publish(listOf(message(text = "one")))
        val channel = notificationManager.getNotificationChannel(
            "wristrelay.relayed_messages_visible"
        )!!
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertTrue(channel.sound == null)
        assertTrue(!channel.shouldVibrate())
        val notification = posted().single().notification
        assertEquals(channel.id, notification.channelId)
        assertEquals(dev.wristrelay.app.R.drawable.ic_notification, notification.smallIcon.resId)
    }

    @Test
    fun `legacy loud channel is left untouched`() {
        notificationManager.createNotificationChannel(
            android.app.NotificationChannel(
                "wristrelay.relayed_messages",
                "old prototype channel",
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        publisher.publish(listOf(message(text = "one")))
        val legacy = notificationManager.getNotificationChannel("wristrelay.relayed_messages")!!
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, legacy.importance)
        // New entries use the current channel only.
        assertEquals(
            setOf("wristrelay.relayed_messages_visible"),
            notificationManager.activeNotifications.mapTo(mutableSetOf()) { it.notification.channelId },
        )
    }

    @Test
    fun `upgrade keeps the old silent channel and its active copy untouched`() {
        val oldChannel = android.app.NotificationChannel(
            "wristrelay.relayed_messages_silent", "Previous relay channel", NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(oldChannel)
        val oldCopy = android.app.Notification.Builder(context, oldChannel.id)
            .setSmallIcon(dev.wristrelay.app.R.drawable.ic_notification)
            .setContentText("older message")
            .build()
        notificationManager.notify("wristrelay-msg-42", 42, oldCopy)

        assertTrue(publisher.publish(listOf(message("new message"))).fullySubmitted)

        val entries = posted()
        assertEquals(2, entries.size)
        val retained = entries.single { it.tag == "wristrelay-msg-42" && it.id == 42 }
        assertEquals(oldChannel.id, retained.notification.channelId)
        assertEquals("older message", retained.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        val legacy = notificationManager.getNotificationChannel(oldChannel.id)!!
        assertEquals("Previous relay channel", legacy.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_LOW, legacy.importance)
        assertTrue(legacy.sound == null)
        assertTrue(!legacy.shouldVibrate())
        val fresh = entries.single { it.id != 42 }
        assertEquals("wristrelay.relayed_messages_visible", fresh.notification.channelId)
        assertEquals("new message", fresh.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
    }

    @Test
    fun `publishing preserves existing current channel user settings`() {
        val chosenSound = android.net.Uri.parse("content://fixture/chosen-sound")
        notificationManager.createNotificationChannel(android.app.NotificationChannel(
            "wristrelay.relayed_messages_visible", "User configured channel", NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(chosenSound, null)
            enableVibration(true)
        })

        assertTrue(publisher.publish(listOf(message())).fullySubmitted)

        val channel = notificationManager.getNotificationChannel("wristrelay.relayed_messages_visible")!!
        assertEquals("User configured channel", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(chosenSound, channel.sound)
        assertTrue(channel.shouldVibrate())
    }

    @Test
    fun `empty publication does nothing`() {
        publisher.publish(emptyList())
        assertEquals(0, posted().size)
    }

    @Test
    fun `posting permission failure publishes nothing and does not crash`() {
        shadowOf(notificationManager).setNotificationsEnabled(false)
        publisher.publish(listOf(message(text = "one")))
        assertEquals(0, posted().size)
    }

    @Test
    fun `burst of many messages produces the same number of entries`() {
        val burst = (1..10).map { message(text = "burst-$it") }
        publisher.publish(burst)
        val posted = posted()
        assertEquals(10, posted.size)
        val ids: Set<Int> = posted.map { status -> status.id }.toSet()
        assertEquals(10, ids.size)
    }
    @Test
    fun `copies wrap supplied action token and retain remote input without delete intent`() {
        val intent = android.app.PendingIntent.getBroadcast(
            context, 42, android.content.Intent("fixture.reply").setPackage(context.packageName),
            android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val remote = android.app.RemoteInput.Builder("reply").setLabel("Reply").build()
        val action = android.app.Notification.Action.Builder(null, "Reply", intent)
            .addRemoteInput(remote).build()
        val source = android.app.Notification.Builder(context, "source")
            .setSmallIcon(dev.wristrelay.app.R.drawable.ic_notification)
            .setContentIntent(intent).setDeleteIntent(intent).addAction(action).build()
        assertTrue(publisher.publish(
            listOf(message("one"), message("two")), source, context.packageName,
            dev.wristrelay.app.settings.RelaySettings(autoClearEnabled = true),
        ).fullySubmitted)
        assertEquals(0L, source.timeoutAfter)
        posted().forEach {
            assertNotEquals(intent, it.notification.actions.single().actionIntent)
            assertEquals("reply", it.notification.actions.single().remoteInputs.single().resultKey)
            assertEquals(3_600_000L, it.notification.timeoutAfter)
            assertEquals(intent, it.notification.contentIntent)
            assertEquals(null, it.notification.deleteIntent)
        }
        assertEquals(2, posted().map { it.id }.toSet().size)
    }

    @Test
    fun `blocked channel is not confirmed published`() {
        notificationManager.createNotificationChannel(android.app.NotificationChannel(
            "wristrelay.relayed_messages_visible", "blocked", NotificationManager.IMPORTANCE_NONE,
        ))
        assertTrue(!publisher.publish(listOf(message())).fullySubmitted)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun `expiry config affects only future independent copies`() {
        publisher.publish(listOf(message("default")))
        val minutes = dev.wristrelay.app.settings.RelaySettings(autoClearEnabled = true, autoClearMinutes = 5)
        publisher.publish(listOf(message("minutes")), null, null, minutes)
        publisher.publish(listOf(message("hours")), null, null, minutes.copy(autoClearMinutes = 120))
        publisher.publish(listOf(message("disabled")), null, null, minutes.copy(autoClearEnabled = false))
        val timeouts = posted().associate {
            it.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString() to
                it.notification.timeoutAfter
        }
        assertEquals(mapOf("default" to 0L, "minutes" to 300_000L, "hours" to 7_200_000L, "disabled" to 0L), timeouts)
        assertEquals(4, posted().map { it.id }.toSet().size)
        assertEquals(4, posted().map { it.tag }.toSet().size)
    }

}
