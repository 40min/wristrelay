# Device validation

Phase 0 passed on October 13, 2026. The dated notes below record what was tested on the phone and watch. Use synthetic messages in new runs and record OS, Telegram, Garmin Connect and firmware versions. Keep device identifiers and private notification data out of shared evidence.

## Checks still open

- Verify the current Garmin Connect menu path and record the tested versions. Rapid arrivals, Bluetooth reconnect and watch privacy/activity settings are outside the recorded watch acceptance.
- Check settings after a process kill and relaunch on a device. On Android 10 and 11, physically retest relay delivery and direct Telegram actions.
- Complete the [quiet default-importance channel checks](#quiet-default-importance-channel-2026-12-01-partial-owner-acceptance) beyond the December 1 Pixel 8 acceptance.
- Check [original hiding and actions](#optional-original-hiding-and-action-acceptance--partial-matrix-pending-2026-10-22) and [auto-clear](#optional-auto-clear-acceptance-2026-10-29-owner-device-checks-pending) on the phone and Garmin.
- Verify Spotify volume restoration when the audio output changes.
- Repeat the release audit and measure a full 24-hour idle/daily-use window.

## Retest the original Garmin setup

Enable WristRelay forwarding and disable Telegram forwarding in Garmin Connect. With Telegram closed, send ONE, TWO and THREE into the same chat. Check the text and alerts on the watch, then browse all three entries independently. Telegram originals should still be visible on the phone with hiding off.

For metadata, start capture under **Advanced → Debug** before sending. Check posted and removed events after sending each message and after dismissing the Telegram notification.

### Task 2.4 owner run script (feeds ADR-008 decision — completed 2026-10-13)

Run once during live daily use, relay toggles on, tokens ONE/TWO/THREE/OK only. Each answer is two facts: what survived, and yes/no REMOVED line in the debug screen. No message content.

- R1 — Source removal vs unread watch entries (ADR-008 core evidence): receive TWO and leave it unread; swipe away only Telegram's phone notification; record whether the WristRelay relay entry for TWO survives on the phone and on the watch, and whether a REMOVED line for the Telegram key appears in the debug screen.
- R2 — System clear-all: with THREE unread (Telegram entry + relay entry visible), press the system clear-all; record which entries vanished and whether the watch copies remain.
- R3 — Dismissal as explicit cleanup: with TWO unread on the watch, swipe away WristRelay's relay entry on the phone; record whether the watch copy disappears too.
- R4 — Restart/rebind: force-stop WristRelay (or reboot), then send OK; record (a) whether OK relays exactly once, (b) no replay of older entries, (c) the first RELAY line after reconnect (`extracted=N emitted=0`). Note: OK arriving while the listener is down is expected to be swallowed by the connect baseline (documented limitation, no replay storm by design).
- R5 — Access revoke/regrant: revoke Notification Access, record the status line and that nothing crashes; re-grant, send OK, expect exactly one relay entry and no replay.
- R6 — Posting revoke/regrant: revoke POST_NOTIFICATIONS (Android 13+), send OK (needs the synthetic-message helper from step 0.x), record that Telegram works but no relay entry appears and the app does not crash; re-grant, send OK again, relay resumes exactly once.

Results recorded in the Run log below; the outcome became ADR-012 (no automatic cleanup).

### Silent relay channel

On October 13, 2026, a WristRelay test notification posted through the silent channel reached the Garmin watch with vibration. The older, audible prototype channel is kept so Android can retain any notifications still using it.

### Quiet default-importance channel (2026-12-01; partial owner acceptance)

New copies use `wristrelay.relayed_messages_visible`, initially `IMPORTANCE_DEFAULT` with null sound and vibration disabled. The October result above applies to the earlier low-importance channel.

On December 1, 2026, the owner confirmed the requested behavior after installing the debug build on a Pixel 8: the status icon was visible, there was no extra phone sound or vibration, and delivery to Garmin worked. This is owner-reported acceptance of those checks. Detailed Android, Telegram, Garmin Connect and watch firmware versions were not recorded, nor was a comprehensive upgrade, channel-blocking or lifecycle run.

Remaining checks:

- Record the tested versions and Android/manufacturer notification settings, including the silent-icon setting. Repeat ONE/TWO/THREE to document independent phone/watch entries and watch vibration on this channel.
- Upgrade with notifications still active on the earlier channels. Verify that the old channels, their settings and their existing copies remain, while only new copies use the new channel.
- Change or block the new channel in Android settings, then publish again and reconnect/relaunch. Verify settings are preserved, blocking prevents publication, and Telegram originals remain when copies cannot be confirmed. Restore the desired channel settings manually for subsequent checks.

## Parser variant coverage (task 2.1)

Fixture statements (unit-tested, synthetic vocabulary only) vs. device-unverified statements:

- Verified on device in 0.1/0.2 and now fixture-covered: cumulative in-place updates, identical consecutive texts, individual chat shapes, per-message senders in groups, array-order authority.
- Fixture-covered but never observed in a real Telegram snapshot (behavior defined by fixtures until device evidence exists): legacy plain-string `sender` payloads, `Int`-shaped per-message `time`, missing title/group flag, media-only or text-less entries interspersed with real messages, non-Bundle array elements, summary-style snapshots without `EXTRA_MESSAGES`, out-of-order per-message timestamps, array reset-shrinks (proven 0.2 for shrink handling in MessageTracker).
- Media-only messages are skipped: an image/sticker arrival produces no watch entry unless Telegram also includes a caption text. Improving this would require a device fixture; per owner decision (2026-10-13) the group/media shapes are not reproduced on demand — they are left to live daily use, and any discovered issue is reported as a separate bug.
- Whole-conversation summaries and unsupported shapes emit nothing and are not read evidence; the MessageTracker cursor is untouched (ADR-008).
- Telegram X (`org.telegram.messenger.x` or similar) remains unverified; only `org.telegram.messenger` is supported by the package gate.

## Reliability matrix

| Scenario | Required result |
|---|---|
| Cumulative snapshots ONE; ONE/TWO; ONE/TWO/THREE | Exactly three relay entries |
| Two distinct identical texts | Both delivered |
| Duplicate callback / existing snapshot | No new duplicate |
| Two chats / group chat | Correct conversation and sender |
| Long/media/redacted message | Safe meaningful presentation or documented limitation |
| Edit / source replacement / removal | No misleading new message or premature unread cleanup |
| Dismiss / explicit cleanup | Only appropriate relay entries removed |
| Process restart / listener reconnect | No stale notification storm |
| Access/posting revoked | Graceful stop and accurate status |
| Locked phone / burst / Bluetooth reconnect | Documented supported behavior without uncontrolled replay |
| Watch privacy / activities | Behavior matches configured settings |

## Run log

### 2026-10-13 — Task 0.1 Telegram metadata inspection

Date and versions: Android phone, Telegram `org.telegram.messenger` (exact OS/Telegram/Connect versions not yet recorded — see outstanding items).

Scenario and configuration: WristRelay debug capture installed, Notification Access granted; synthetic messages sent into one Telegram chat without opening Telegram; debug screen refreshed between sends.

Expected / observed:

- One phone notification per chat expected; three POSTED events captured for ONE/TWO/THREE, all with the identical key `0|org.telegram.messenger|<notification-id>|null|<uid>` (exact numeric id/uid withheld as identifying) and no intervening REMOVED — Telegram updates one notification in place and reuses the id.
- `android.messages: Parcelable[]` grows 1→2→3 (cumulative MessagingStyle); `android.text` len 3/3/5; `conversationUnreadMessageCount` len=1 while its value changes (1→2→3).
- Conversation metadata present and constant: `android.title` (len 12), `android.isGroupConversation`, `android.people.list`, `android.selfDisplayName`.
- REMOVED event for the same key carries a stripped extras bundle (conversationUnreadMessageCount/isGroupConversation/progress only) — removal metadata is not a reduced copy of the content.
- Identical-text test: two OKs in one chat produced two POSTED updates (`android.messages` len 3→4), each arrival one new array entry; the texts were merged into the single phone notification.
- Capture mechanism proven for an external app (`com.microsoft.skydrive` POSTED, full shape). Capture delay consistently ~280–310ms after postTime.

Sanitized evidence: full POSTED/REMOVED metadata records (package/user/key/timing/extra key-type-length summaries, no message text) recorded in the owner's report of 2026-10-13 and summarized in the Dart task comment.

Result: Pass

Go/No-Go and outstanding issues: not yet a Go/No-Go (that is task 0.3). Outstanding: (1) other Telegram package variants (e.g. Telegram X) unverified — only `org.telegram.messenger` installed; (2) device OS/Telegram/Garmin Connect versions not recorded; (3) per-message bundle internals (stable message identity keys) not yet inspected — the extractor must treat messages as unnamed, positionally identified entries and confirm which identity keys exist during 0.2 verification.

### 2026-10-13 — Task 0.2 relay prototype (phone-side)

Date and versions: Android phone, Telegram `org.telegram.messenger`, WristRelay task 0.2 prototype build (commits `407b88b`…`8847a06`); exact app versions not yet recorded.

Scenario and configuration: relay toggle on, notification access granted, synthetic ONE/TWO/THREE/OK messages into one Telegram chat without opening Telegram; metadata-only relay trace enabled.

Expected / observed:

- ONE/TWO/THREE each produced a separate, unchanged WristRelay notification; Telegram's own notification remained untouched. Owner confirmed texts correct.
- Trace evidence: `extracted=2 emitted=1 published=1` (baseline prevented replay of the leftover chat entry), then a snapshot with a **fresh one-entry messaging array** mid-session (`extracted=1 emitted=0`) treated correctly as shrink/read; growth after reset (`extracted=2 emitted=1 published=1`) delivered TWO.
- Identical texts (`OK`, `OK`) → two separate WristRelay entries, both delivered (owner-confirmed).
- One earlier anomaly (first prototype build): TWO was not relayed once; not reproduced on the trace build; recorded as unexplained, possibly listener rebinding at toggle time. Watch for repeats in 0.3/1.x validation.
- Phone channel is deliberately non-silent; owner's phone was in permanent silent mode, so channel sound behavior is inconclusive (recorded as an open item for 3.1).

Sanitized evidence: trace (`RELAY` lines with counts only) and POSTED metadata records in the owner's report of 2026-10-13; no message content in logs.

Result: Pass

Go/No-Go and outstanding issues: phone-side acceptance met (proves extraction + independent publication). No Go/No-Go yet — Garmin Connect mirroring and watch readability are task 0.3. Open items: unexplained one-off missed message; silent-channel mirroring unverified; package variants beyond `org.telegram.messenger` unverified.

### 2026-10-13 — Task 0.3 Garmin Connect filtering and Phase 0 Go/No-Go

Date and versions: Android phone + Garmin watch + Garmin Connect; exact OS/Connect/firmware versions not yet recorded (open follow-up).

Scenario and configuration: task 0.3 owner setup — in Garmin Connect the owner disabled Telegram app forwarding, enabled WristRelay, left other apps unchanged; Telegram phone notification settings untouched.

Expected / observed:

- Owner test: ONE, TWO, THREE each arrived on the Garmin watch as a separate, independent entry, each with vibration, correct synthetic text.
- After the six phone-side entries (Telegram's own + WristRelay's), the watch received exactly the WristRelay entries — no Telegram duplicates on the watch, consistent with the intended app-filtering split (owner: "doubled delivery on mobile from Telegram and WristRelay, as expected"; watch confirmation of no Telegram entries pending owner's explicit recheck).
- Telegram phone notifications preserved.

Sanitized evidence: owner's report of 2026-10-13 (quoted above, verified in session log); no private content.

Result: Pass

Go/No-Go and outstanding issues: **Go** — owner declared Phase 0 success: correct text, vibration, all three entries independently browsable. Production relay work (Epic 2, blocked via task 2.1) may start. Open items: record the exact Connect settings menu path and Connect version; explicit confirmation that Telegram itself produced no watch entries; suitable silence later against watch forwarding is a 2.2/3.1 concern.

### 2026-10-13 — Task 2.4 finding: first-of-series message swallowed (diagnosis + fix)

Date and versions: Android phone, `org.telegram.messenger`, WristRelay build with tasks 2.1–2.3 (`4345edb`).

Scenario: live sanity check (one/two/three sent into one chat; relay toggles on) plus controlled repro with the new debug traces (`d1e024d`): ONE alone — nothing relayed; series — first message missing, remainder relayed; repeated 3×, also with 4 messages.

Expected / observed:

- Telegram phone-side showed all entries cumulatively (`android.messages` len 1→2→3); WristRelay relayed only the 2nd+ messages. Trace pattern with zero `CONNECT`/`BASELINE` lines: `RELAY extracted=1 emitted=0` for the first, then emitted=1 — so no listener rebind; the tracker's positional cursor treated Telegram's rebuilt fresh array (smaller than the previous series) as "shrink = read", swallowing the genuinely new message inside it.
- Root cause: Telegram rebuilds the cumulative array from scratch at times (device-verified behavior); positional-only detection cannot distinguish rebuilt-new-content from unread-old-leftovers.

Fix (commit after `d1e024d`): `MessageTracker` cursors now also carry the newest relayed message timestamp. Shrink snapshots classify entries by per-message timestamp: strictly newer than the relaid watermark → emitted (rebuilt fresh arrays relay their content); older-or-equal → already-relayed leftovers, silent. Entries without timestamps keep conservative behavior. Battery for WristRelay: "Optimized" (stock).

Sanitized evidence: debug trace quoted by the owner 2026-10-13 (metadata/format only: POSTED len/counts, RELAY emitted counts, key `0|org.telegram.messenger|<notification-id>|null|<uid>`; exact numeric id/uid withheld as identifying); no message content.

Result: Pass — fix verified on device (owner re-test on build `2c20760`): a lone ONE relays again, and ONE/TWO/THREE all arrive as independent entries after the array rebuild.

Go/No-Go and outstanding issues: swallow resolved. Open limitation recorded: late-arriving offline messages whose per-message timestamp is older than the watermark are treated as already-relayed and stay silent. R1–R6 evidence script pending owner.

### 2026-10-13 — Task 3.1 watch presentation (partial, owner-decided scope)

Date and versions: Android phone + Garmin watch + Garmin Connect; relay build with all Epic 2 fixes installed and in daily use since 2026-10-13.

Scenario and configuration: relay toggles on; silent relay channel; Telegram forwarding off / WristRelay on in Garmin Connect (owner 0.3 setup unchanged).

Expected / observed:

- Long messages relayed as independent entries (owner live check, 2026-10-13).
- Phone locked: relay notifications still mirror to the watch (owner live check, 2026-10-13).
- Silent-channel mirroring with vibration confirmed earlier the same day (see 2.2 section).
- Notifications arrive once, and R-series evidence shows no duplicates through restart/rebind/regrant.

Sanitized evidence: owner's staged replies of 2026-10-13 (Stages 2–3, S1, R1–R6); no message content.

Result: Pass (owner-verified subset)

Go/No-Go and outstanding issues: owner decision 2026-10-13 — the remaining watch-side cases (rapid arrivals, Bluetooth reconnect, watch privacy/activity settings, exact Garmin Connect menu path and versions) are NOT reproduced on demand; anything discovered in daily use will be processed as a regular issue. Record OS, Telegram and Connect versions for release docs.

### 2026-10-13 — Task 2.4 owner evidence run R1–R6

Date and versions: Android phone + Garmin watch + Garmin Connect; WristRelay with the timestamp-classification fix (`2c20760`+); battery stock "Optimized".

Scenario and configuration: relay toggles on; R1–R6 per the script above; synthetic vocabulary only.

Expected / observed:

- R1: owner removed only Telegram's phone notification → the relay entry survived on the phone and the watch. Telegram removal is therefore **not** read evidence and must never trigger cleanup.
- R2: system clear-all removed Telegram and relay entries on the phone; watch copies disappeared as well (mirroring follows user-initiated phone cancellations).
- R3: dismissing WristRelay's relay entry on the phone removed the watch copy (explicit user cleanup; expected mirror behavior).
- R4: force-stop then OK → relayed exactly once, no stale replay (the reconnect baseline behaved as designed).
- R5: Notification Access revoke showed the status line without crashing; re-grant → OK relayed once, no duplicates.
- R6: posting revocation was exercised by the owner previously (graceful suppression, no crash) and is unit-covered by the posting-disabled publisher test.

Sanitized evidence: owner's one-line answers per the script (single facts, no message content), 2026-10-13.

Result: Pass

This run informed [ADR-012](DECISIONS.md), which keeps relay copies when Telegram removes its original.

### Template for future runs

Date and versions:

Scenario and configuration:

Expected / observed:

Sanitized evidence:

Result: Pass / Fail / Unverified

Go/No-Go and outstanding issues:

## Optional original hiding and action acceptance — partial; matrix pending (2026-10-22)

- Verify default preservation and saved opt-in across restart; relay off disables hiding control without erasing choice.
- With hiding on, check copies arrive before the individual Telegram original disappears; existing originals and group summaries stay. Turning hiding off restores no originals.
- Revoke posting/access and block the relay channel: originals must remain. Partial/failed publication must never dismiss a source.
- On phone and Garmin, exercise supplied Reply and Mark as read and open-chat actions, before/after original dismissal; record missing/expired tokens and conversation/latest-state behavior.
- Send rapid identical messages within one second, both after confirmed removal and before delayed removal; check every genuinely new message has an independent copy and old callbacks never replay. Test same key/post time ambiguity explicitly.
- Reconnect baseline, duplicates, redacted/unsupported snapshots, summaries and source removal must not sweep originals or relay entries. Missed own-post confirmations may conservatively retain an original.

Synthetic tests cannot establish Telegram token survival, notification ordering, or Garmin action support.

## Action-copy cleanup follow-up — partial device acceptance (2026-10-22)

Owner reports the latest debug APK's phone action cleanup and expanded multiline display were accepted on the owner's Android phone. Full lifecycle/stress/privacy/performance coverage and Garmin action support remain unverified; the broader matrix above stays open.

Phone and Garmin retest: publish two independent copies; Mark as read on one must dismiss only that copy. Open Reply and cancel: both copies stay. Submit Reply: only its copy disappears after Android handoff. Repeat with Hide Telegram originals on and off; check reply delivery separately from UI dismissal. Expired Telegram tokens must retain copies. Activity-based actions intentionally stay direct and retain copies. Confirm whether removing a phone copy removes its mirrored watch entry. Synthetic receiver tests cover exact-copy cleanup, reply-result transport, canceled tokens, malformed routing and stale-wrapper ID reuse; they cannot prove Telegram delivery or Garmin behavior.

See [ADR-015](DECISIONS.md#adr-015--dismiss-the-explicitly-acted-on-copy-after-handoff-2026-10-22) for the action matching rules. API 29/30 Robolectric coverage verifies that the original Mark as read and inline Reply tokens remain attached to the copies.

## Expanded long-text presentation — owner-reported device acceptance (2026-10-22)

Owner reports the latest debug APK's expanded phone notification displayed the multiline text acceptably on the owner's Android phone. Synthetic publisher coverage verifies the full multiline body, including line breaks and emoji, in normal and expanded notification text; the owner-reported device check supplies the physical acceptance. Collapsed notifications remain Android-limited, and system UI may cap very long expanded text. 96 unit tests plus build/lint/Detekt passed; these automated checks do not establish physical-device behavior.

## Optional auto-clear acceptance (2026-10-29; owner device checks pending)

Robolectric checks cover default-off timeout, minute/hour conversion and bounds, settings persistence, independent notification identities, and future-publication-only changes. These checks inspect the timeout passed to Android; they do not prove wall-clock expiry or Garmin propagation.

- With auto-clear off, post ONE/TWO/THREE; verify independent phone/watch entries remain as before.
- With relay on, enable auto-clear, open the duration dialog, apply 1 minute and post copies at staggered times; verify each expires separately on the phone and record whether/how soon its watch mirror disappears. Check an unread entry explicitly.
- Set 2 hours and verify saved duration after reopening; use the debug test copy to check the same timeout path.
- Change duration and disable auto-clear after posting: old copies keep their assigned timers; future disabled copies do not expire. Telegram originals stay unchanged by expiry.
- Confirm Reply/Mark as read still removes only the acted-on copy after successful handoff; source removal still leaves relay copies alone.
- Check the settings and duration dialog in light and dark themes, with large text and on a narrow screen. Cancel or dismiss the dialog after editing and verify the saved duration stays the same. Switch units and verify an exact conversion or an empty field. Turn relay off and verify the duration button is disabled. Verify the permission statuses, Garmin guide and debug controls under Advanced. Empty, zero, negative, fractional, overflowing and out-of-range input must show validation and must not save.

## 2026-11-17 — Telegram delivery across listener state changes

Robolectric passed on API 29, 30, and 34. Reconnecting with 17 active Telegram
conversations and receiving a restored snapshot produced no historical copies.
The next append produced exactly one copy with the new message text. After
publication was refused, retrying the same snapshot produced one copy and kept
the original. After reconnect, a fresh source was hidden only after its relay
copy was confirmed active.

Physical Android 29/30 and Garmin delivery for these scenarios remain unverified.


## October 2026 audit and measurements

The October 13 static audit through `1aedc60` checked the manifest, backup exclusions, settings-only persistence, metadata-only diagnostics, self-notification filtering and dependencies. It found no app internet access, message persistence or external telemetry. The build at that point had only the posting permission. The current app also declares audio settings access for Spotify muting.

### Measurements from the same day

The owner used stock battery optimization and sent 14 synthetic messages in a burst. USB `dumpsys` reported statistics since the last full charge, a 4.5-hour window of heavy interactive use.

| Measurement | Result on that build |
|---|---|
| Relay processing | All 14 messages relayed. App processing took 5–7 ms each, below the 20 ms target. System callback latency was measured separately at about 300 ms. |
| CPU | 830 ms user time and 1.65 s kernel time over 4.5 hours. |
| Battery | Estimated 1.80 mAh over the window, about 0.04% of a charge. A linear extrapolation gives about 0.1% per day. A full-day run remains open. |
| Network | No traffic attributed to WristRelay in the device stats. |
| Memory | Listener only, UI closed: 31.4 MB private PSS and 50.3 MB total PSS. With the UI paused: 36.2 MB private and 62.9 MB total. [ADR-013](DECISIONS.md) records why the project retired the original 30 MB target. |
