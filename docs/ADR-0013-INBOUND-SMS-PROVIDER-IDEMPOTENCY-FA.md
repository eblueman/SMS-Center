# ADR-0013 — Inbound SMS persistence and duplicate reconciliation

- Status: Proposed for review
- Date: 2026-11-28
- Related: Issue #40, PRs #44–#46, ADR-0012
- Scope: SMS inbox persistence only. This ADR does not complete Default SMS eligibility or inbound MMS.

## Context

The system Telephony SMS Provider is the authoritative SMS inbox. Room currently stores outbound multipart-send state only. Inbound message body/address must not be copied into that database, logs, analytics, or crash metadata merely to implement deduplication.

Android permits applications to write SMS rows to the Telephony Provider only while they are the selected Default SMS application. The app must not attempt provider writes before that role is held.

## Decision

1. Decode the `SMS_DELIVER` Intent through the public `Telephony.Sms.Intents.getMessagesFromIntent` API and convert it to the transient `InboundSmsCommand`.
2. Verify `PackageManager.FEATURE_TELEPHONY` and verify `Telephony.Sms.getDefaultSmsPackage(context)` equals this package before reading or writing the system inbox. The app's minSdk is 26; `FEATURE_TELEPHONY_MESSAGING` was introduced in API 33 and must not be used as the only capability gate because it would reject supported API 26–32 devices.
3. Validate the PDU array count and each entry's byte length before passing extras to the platform decoder. The current defensive per-PDU limit is 512 bytes; it is intentionally above the SMS user-data payload and normal protocol envelope overhead, while bounding malformed broadcast inputs.
4. Query `Telephony.Sms.Inbox.CONTENT_URI` for an exact match on originating address, reassembled body, receive timestamp, and subscription ID. For an unknown subscription, match only provider rows whose subscription is unknown (negative or null).
5. If a match exists, return a duplicate outcome and do not insert a second row.
6. Otherwise insert the message into the official inbox URI with address, body, timestamp, unread/unseen state, inbox type, and the explicit subscription ID. Persist an unknown subscription as `INVALID_SUBSCRIPTION_ID`; never infer a default.
7. Serialize in-process ingestion through one single-thread executor backed by a SynchronousQueue (no waiting backlog). If the worker is busy, reject the new delivery immediately so its goAsync PendingResult does not sit in a queue consuming the broadcast execution budget. The active provider operation must remain short; BroadcastReceiver.goAsync still has a system execution deadline.
8. Keep receiver work bounded and call `PendingResult.finish()` exactly once for success, duplicate, decode failure, provider failure, and executor rejection.
9. Do not add a Room ingestion ledger in this phase. The Telephony Provider already contains the canonical message row and supports reconciliation after process death. A second local store would add another non-atomic write boundary and duplicate sensitive metadata without providing an atomic transaction.

## Crash and duplicate semantics

The provider query and insert are separate operations; Android exposes no transaction spanning arbitrary provider reads and writes. This design therefore does **not** claim exactly-once delivery.

- Crash before insert: a later broadcast can retry; no row exists.
- Crash after insert but before receiver completion: a later delivery can find the exact provider row and return duplicate.
- Provider query failure: fail closed; do not insert because duplicate state is unknown.
- Provider insert failure: surface a persistence failure; do not report handled.
- Concurrent same-process deliveries: the application-scoped single-worker executor and synchronized writer prevent two local workers from racing through query/insert simultaneously. A concurrent delivery while the worker is busy is rejected immediately and must be handled by the platform's subsequent delivery/retry behavior; the app does not launch an automatic SMS send or re-dispatch.
- External provider mutation or unusual carrier/OEM timestamp rewriting may defeat exact matching. This is a reconciliation limitation and must be tested on supported devices; no exactly-once guarantee is made.

## Privacy and operational constraints

- Address and body are passed transiently to the provider and query arguments only.
- No body, sender, OTP, PDU, contact name, or content-derived digest is written to logs or analytics.
- No local body/address mirror or content-derived identifier is created.
- Provider exceptions are mapped to coarse result codes; exception text and message content are not logged.
- Provider write remains blocked unless the app is the current Default SMS handler.
- Runtime feature detection uses `FEATURE_TELEPHONY` (API 7+) to preserve the project's minSdk 26 compatibility; `FEATURE_TELEPHONY_MESSAGING` (API 33+) is not used as a mandatory gate.

## Current implementation boundary

The current pipeline and writer are application-composed but the receiver is deliberately not declared in the production Manifest. This avoids exposing an incomplete SMS/MMS Default SMS handler before the coordinated #38/#42 eligibility bundle is complete.

Not yet implemented or accepted:
- User-visible conversation/notification state after provider persistence.
- Provider instrumentation with the app actually selected as Default SMS on a telephony-capable emulator/device.
- A valid 3GPP2 PDU fixture and valid 3GPP2 multipart fixture coverage.
- End-to-end SMS_DELIVER broadcast delivery and provider persistence.
- Physical SIM and dual-SIM validation.
- Inbound MMS/WAP Push.

## Verification evidence and gaps

- PR #45 contains a valid single-segment 3GPP SMS-DELIVER PDU instrumentation test based on Android CTS `SmsMessageTest.java`; it asserts decoded sender, body, explicit subscription ID and segment count.
- PR #45 also contains a two-segment 3GPP concatenated SMS fixture from AOSP `GsmSmsTest.testMultipart()`; the test asserts that the Android Telephony API decoded both segments and that the domain command reassembles their bodies in platform-supplied order.
- A malformed oversized-PDU test verifies rejection before platform decoding. The decoder caps each PDU at 512 bytes and the segment array at `InboundSmsCommand.MAX_SEGMENTS`.
- These instrumentation tests are authored but have **not** yet executed successfully in CI or on a device. A passing compile/lint job is not evidence of runtime PDU decoding.
- Existing malformed-input tests cover missing/empty PDUs, unsupported format and malformed 3GPP/3GPP2 input. There is not yet a valid 3GPP2 PDU fixture.
- Provider, process-death, physical-SIM and dual-SIM tests remain unexecuted.

## Acceptance tests

- A current Default SMS app can insert a row into `Telephony.Sms.Inbox.CONTENT_URI`.
- A non-default app is rejected before provider access.
- A duplicate exact match is not inserted again.
- A message with a different explicit subscription ID is not treated as a duplicate.
- Unknown subscription remains unknown and never falls back to the default subscription.
- Query failure does not proceed to insert.
- Insert returning null or throwing is surfaced as failure.
- Process death after provider insert followed by redelivery is reconciled by provider query.
- PendingResult completion callback is attempted exactly once across all terminal paths.
- No SMS content or identifying metadata is emitted to logs or crash metadata.
- Instrumentation must actually execute; skipped/compile-only does not count as PASS.

## Official Android references

- Telephony provider and Default SMS requirements: https://developer.android.com/reference/android/provider/Telephony
- SMS inbox table: https://developer.android.com/reference/android/provider/Telephony.Sms.Inbox
- SMS message columns: https://developer.android.com/reference/android/provider/Telephony.Sms
- PDU decoding API: https://developer.android.com/reference/android/provider/Telephony.Sms.Intents#getMessagesFromIntent(android.content.Intent)
- Android CTS valid 3GPP PDU fixture: https://android.googlesource.com/platform/cts/+/3c3d33a/tests/tests/telephony/src/android/telephony/cts/SmsMessageTest.java
- Android framework valid multipart 3GPP PDU fixtures: https://android.googlesource.com/platform/frameworks/base/+/b49a73dfc4c9817bba1f227e9330555acdf9b56f/telephony/tests/telephonytests/src/com/android/internal/telephony/GsmSmsTest.java
