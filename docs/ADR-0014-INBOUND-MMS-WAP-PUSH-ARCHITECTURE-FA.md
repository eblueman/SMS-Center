# ADR-0014 — Inbound MMS, PDU parsing and provider persistence boundary

- Status: Proposed for review
- Date: 2026-12-02
- Related: Issue #48, PRs #49 and #52, ADR-0012, ADR-0013
- Scope: inbound MMS Notification-Ind handling, retrieval, parsing, durable processing and Telephony MMS Provider persistence. This ADR does not change outbound SMS segmentation or multipart SMS behavior.

## Context

Inbound MMS is a multi-stage workflow, not a single PDU parse:

1. Receive and validate the platform WAP Push delivery.
2. Parse the Notification-Ind and extract only the metadata needed to retrieve the message.
3. Persist a durable processing record before starting network work.
4. Download the Retrieve-Conf using the explicit subscription.
5. Parse and validate the complete PDU and each part.
6. Persist the message, addresses and parts to the system Telephony MMS Provider.
7. Reconcile interrupted work, notify the user and clean temporary resources.

The parser candidate in `:core:mms-pdu` implements only stage 2 and stage 5 parsing. It is not a receiver, downloader, provider writer or end-to-end MMS implementation. It is not yet an app dependency.

The system Telephony Provider remains the canonical store for SMS/MMS when the app is the selected Default SMS application. Room may store processing state and opaque deduplication material, but must not become a second long-term copy of message bodies, senders, subjects, attachment contents or media.

## Evidence and source baseline

The parser source manifest pins the AOSP Messaging PDU classes to commit `40d4bfe70f40a78086f8b40b58dbd2cbf6c0d48e`. The upstream `PduPersister.java` is deliberately not imported; its pinned blob is `436867ad9482c2ffcfcba5721037967b3af43690`. See [UPSTREAM-SOURCES.md](../core/mms-pdu/UPSTREAM-SOURCES.md).

The upstream persister demonstrates a narrow structural contract with the PDU model:

- It consumes `GenericPdu`, `PduHeaders`, `MultimediaMessagePdu`, `PduBody` and `PduPart`.
- For multipart bodies it calls `getPartsNum()` and `getPart(index)`.
- For parts it reads content type, charset, content ID, name, filename, content location, disposition, bytes and data URI; it also sets a part's data URI after persistence.
- Its `persist(..., int subId, String subPhoneNumber, ...)` writes `Mms.SUBSCRIPTION_ID` on supported platform releases.

This is evidence of model-level API similarity, **not** proof that the local parser model is a drop-in replacement. The local package namespace is different, the upstream persister imports many Messaging-private utilities and cache classes, and the persister has not been compiled or run against this module.

## Decision

### 1. Keep the parser isolated

- Keep `:core:mms-pdu` free of Telephony Provider writes, receiver declarations, permissions, role requests, network access and app integration until the separate gates in this ADR pass.
- Treat a null parser result as a parse failure. Never convert malformed or unsupported PDU data into an empty message.
- Retain the current product bounds and enforce additional limits at download, provider-stream and temporary-file boundaries. Parser byte limits alone do not bound later I/O or disk use.

### 2. Do not import AOSP Messaging PduPersister unchanged

The pinned upstream persister is a reference implementation, not an approved production persistence layer. Its implementation has dependencies on Messaging-specific `PduCache`, `PduCacheEntry`, `SqliteWrapper`, `MmsSmsUtils`, `OsUtil`, DRM helpers and other app-private classes.

The inspected implementation also:
- writes part rows using a temporary message ID before inserting/updating the parent MMS row, then rewrites part message IDs;
- performs provider operations across multiple calls without one transaction covering the message, address and part rows;
- streams part data through ContentResolver and external content URIs;
- contains legacy MediaStore path resolution using `MediaStore.MediaColumns.DATA`;
- owns a static persister singleton and static PDU cache;
- stores subscription ID in the MMS row, with a legacy pre-Lollipop-MR1 branch that asserts the default subscription.

These behaviors require an explicit crash-consistency, privacy, URI-permission, resource-bound and multi-SIM review. Do not assume a sequence of ContentResolver operations is atomic or exactly-once.

### 3. Implement a project-owned persistence boundary

- Introduce an app-owned `InboundMmsProviderWriter` behind a narrow interface; it must not be part of the parser module.
- Require the app to be the selected Default SMS handler and verify telephony capability before system MMS Provider access.
- Carry the explicit subscription ID from the WAP Push delivery through the journal, download call and provider row. Unknown subscription remains unknown; never silently substitute the default SIM.
- Keep network retrieval and provider I/O off the BroadcastReceiver main thread. The receiver must finish its PendingResult exactly once on every terminal path.
- Use the durable inbound-MMS journal (PR #52) as a recovery ledger, not as a content store. Persist opaque, keyed transaction identity and bounded state only; no raw PDU, sender, subject, body, content-location URL or attachment data in logs or analytics.
- Model processing as retryable states. A process restart must resume or safely abandon incomplete downloads and provider writes. Reconcile provider rows before retrying a write.
- Treat provider persistence as a multi-step workflow with possible orphan rows/parts. Define compensating cleanup and reconciliation; do not claim atomicity or exactly-once semantics unless demonstrated by platform guarantees and tests.
- Validate and constrain every downloaded byte stream and temporary file independently of parser limits. Reject unsupported schemes, redirects outside policy, excessive declared/actual size, excessive part count and excessive aggregate bytes.
- Keep attachment URIs private to the app until provider persistence succeeds; close streams and clean temporary files on success, failure, cancellation and process recovery.

### 4. Preserve separation of concerns

- Parser module: byte parsing, immutable/validated PDU model and resource limits.
- Download adapter: subscription-scoped platform download and callback/result normalization.
- Journal/recovery: durable state, retry scheduling and idempotent reconciliation.
- Provider writer: default-role gate, message/address/part persistence and compensating cleanup.
- Receiver: intent validation, bounded dispatch and PendingResult lifecycle.
- UI/notification: render only after canonical provider state is confirmed.

No module may log message content, phone numbers, transaction IDs, raw PDU bytes, content-location URLs, attachment names or provider exception text.

## Compatibility assessment

| Contract | Current parser candidate | Upstream persister expectation | Assessment |
|---|---|---|---|
| Generic PDU and headers | Present in renamed local model | Reads message type and PDU headers | Model-level similarity; not compiled against persister |
| Multipart body | `getPartsNum()`, `getPart(index)` | Iterates every part | Structural match |
| Part metadata | Content type, charset, content ID, name, filename, location, disposition accessors | Reads and writes these fields | Structural match; semantics need contract tests |
| Part payload | `getData()`, `getDataUri()`, setters | Persists bytes or reads from URI | Structural match; URI ownership/security not proven |
| Subscription | Not a parser concern | Persister accepts `subId` and writes subscription column | Must be supplied and validated by orchestration |
| Provider/cache/DRM | Not included | Requires app-private services and cache | Not compatible as a drop-in |
| Crash recovery | Not included | Multi-step writes and temporary part IDs | Requires project-owned journal and compensation |
| Platform behavior | API 36 parser instrumentation only | Provider and OEM-specific behavior | Not validated |

## Failure and recovery semantics

- Invalid WAP Push action, malformed extras or unsupported content type: reject before network access; record only a coarse failure code.
- Journal commit failure: do not begin download.
- Download timeout, cancellation, process death or size-limit violation: retain a retryable/terminal journal state as appropriate and clean temporary data.
- Parse failure: do not write to the Telephony Provider.
- Provider write failure after some parts were created: mark the operation incomplete, reconcile known provider rows and run bounded compensating cleanup before retry.
- Crash after successful provider write but before journal completion: query the provider using a documented stable matching strategy and mark reconciled; do not insert blindly.
- Duplicate WAP Push transaction: deduplicate within subscription scope using the journal's keyed identity; never log the raw transaction ID.
- Unknown subscription: preserve unknown and do not select a default SIM.

These semantics are at-least-once processing with reconciliation, not an exactly-once guarantee.

## Acceptance criteria

- WAP Push receiver validates action, MIME type, subscription and bounded extras before dispatch.
- Receiver is not exported beyond the platform contract and is declared only as part of the coordinated Default SMS role bundle.
- Notification-Ind parser rejects malformed, unsupported and oversized inputs without uncaught exceptions or sensitive logs.
- Download uses the explicit subscription and has bounded time, bytes, redirects and temporary storage.
- Retrieve-Conf parser validates all parts and aggregate limits.
- Journal transitions are tested across process death at every boundary: before download, during download, after download, during parse, after part insertion, after parent insertion and before journal completion.
- Provider writer rejects non-default apps before provider access.
- Provider instrumentation verifies message columns, addresses, part metadata, attachment bytes, subscription ID, read/seen state and conversation/thread association.
- Duplicate and interrupted operations reconcile without blind duplicate inserts; orphan part cleanup is verified.
- API 26–36, single-SIM, dual-SIM, no-SIM, permission/role loss, OEM/provider variations and physical-device tests pass.
- Logs, crash reports and analytics contain no message content, sender, raw PDU, transaction ID, download URL or attachment metadata.
- Every test must execute and produce inspectable evidence; compile-only or skipped instrumentation is not acceptance.

## Current implementation and verification state

- Parser candidate: API 36 instrumentation passed on PR #49 head `e1c4f5f8ad535f33bbdb6d2c1ffeb3c94b0598c3`; artifact #15616223680 was inspected. App suite 15/15 and parser suite 21/21 passed with zero failures, errors or skipped tests. The seeded mutation test passed.
- Parser coverage: deterministic seeded mutation fuzzing is present; coverage-guided fuzzing remains open.
- Inbound MMS durable journal: PR #52 is a separate draft implementation; it does not by itself implement download, Provider persistence, receiver or end-to-end recovery.
- Not accepted: PduPersister compatibility, provider integration, download, receiver/manifest/role integration, API 26–35, OEM/carrier and physical-device validation.

## Official references

- [Pinned AOSP Messaging PduPersister.java](https://android.googlesource.com/platform/packages/apps/Messaging/+/40d4bfe70f40a78086f8b40b58dbd2cbf6c0d48e/src/com/android/messaging/mmslib/pdu/PduPersister.java)
- [AOSP Messaging PDU source manifest](../core/mms-pdu/UPSTREAM-SOURCES.md)
- [Android Telephony.Mms API](https://developer.android.com/reference/android/provider/Telephony.Mms)
- [Android SmsManager API](https://developer.android.com/reference/android/telephony/SmsManager)
- [Issue #48 — MMS parser and integration security](https://github.com/eblueman/SMS-Center/issues/48)
- [PR #49 — isolated MMS PDU parser](https://github.com/eblueman/SMS-Center/pull/49)
- [PR #52 — inbound MMS durable journal](https://github.com/eblueman/SMS-Center/pull/52)
- [Issue #55 — crash-recoverable Telephony MMS Provider writer](https://github.com/eblueman/SMS-Center/issues/55)
- [Issue #56 — coverage-guided fuzzing and regression corpus](https://github.com/eblueman/SMS-Center/issues/56)
- [Issue #57 — subscription-scoped MMS download adapter](https://github.com/eblueman/SMS-Center/issues/57)
