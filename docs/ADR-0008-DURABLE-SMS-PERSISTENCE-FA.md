# ADR-0008 — Durable multipart SMS operation persistence and recovery

- Status: Proposed
- Date: 2026-11-28
- Related: ADR-0005, ADR-0006, ADR-0007, Issues #25, #27, #28, PR #29

## Context

The current domain model represents DRAFT, QUEUED, DISPATCHING, SENT_TO_NETWORK, PARTIALLY_SENT, FAILED and CANCELLED operations, with PENDING, SENT_TO_NETWORK and FAILED part states. The Android sent-result receiver validates callback metadata, but its application consumer is not yet backed by durable storage. A process death can therefore lose callback outcomes.

The Android SMS framework and the local database cannot participate in one atomic transaction. Consequently, exactly-once network dispatch cannot be guaranteed. Retrying an operation whose dispatch outcome is ambiguous can send duplicate messages. Callback broadcasts can also be duplicated, delayed, or arrive out of order.

## Decision (proposed)

1. Keep the persistence contract and operation transition policy independent of Android and Room. Define a repository boundary in the domain/data-contract layer; Android-specific storage belongs in the app data layer.
2. Use Room/SQLite as the Android durable store, subject to a separate implementation-time dependency/version and migration review. Persist one operation row and one part row per segment. Enforce a unique operationId and a composite unique key (operationId, partIndex).
3. Persist the immutable dispatch snapshot and all PENDING part rows before invoking SmsManager. The transition to a dispatch-authorized state must commit before the external framework call. No SMS API call may occur if that commit fails.
4. Treat the external dispatch call as an irreversible boundary. If the process dies after the durable dispatch-intent commit and before a conclusive callback is stored, recover the operation as UNKNOWN / RECONCILIATION_REQUIRED. Do not automatically dispatch it again.
5. Apply callbacks in a database transaction. Validate operationId, partIndex and subscriptionId against the persisted operation. A callback may resolve only a PENDING part. Duplicate, stale, unknown, or already-resolved callbacks are idempotent no-ops. Out-of-order callbacks are accepted independently by part index.
6. Extend the current domain state model with an explicit ambiguous/reconciliation state before implementing recovery. Do not overload FAILED or DISPATCHING to represent uncertainty. A callback received for an operation in reconciliation may resolve its matching pending part, but must not trigger another dispatch.
7. Use an application-owned bounded executor for receiver persistence. The BroadcastReceiver must use goAsync() for off-main-thread work and always finish the PendingResult in a finally path. The consumer must be initialized safely on process recreation. If durable callback processing fails, record a non-sensitive operational failure where possible; never crash the messaging process or falsely report persistence.
8. Do not persist message bodies or destination numbers in diagnostic records. Whether a retry-capable payload must be stored is out of scope and requires a separate threat model, encryption/key-management decision, retention policy and user-consent review.
9. On startup, reconcile every operation left in a dispatch-ambiguous state. Never blindly replay a DISPATCHING operation. Preserve callback evidence and distinguish SENT_TO_NETWORK from delivery confirmation.

## Transaction and crash-window policy

| Window | Durable evidence | Recovery policy |
| --- | --- | --- |
| Before operation snapshot commit | No dispatch permitted | Safe to abandon; no SMS API call was allowed |
| After snapshot commit, before dispatch-intent commit | No dispatch permitted | Keep queued or safely cancel |
| After dispatch-intent commit, before SmsManager call | Dispatch may or may not have occurred | UNKNOWN / RECONCILIATION_REQUIRED; never auto-resend |
| After SmsManager call, before callback | Network outcome unknown | UNKNOWN / RECONCILIATION_REQUIRED; wait for callback or explicit user action |
| Callback received, before DB commit | Callback may be redelivered | Receiver retries persistence within bounded execution; duplicate application must be idempotent |
| Callback committed | Part outcome durable | Duplicate callback is a no-op |

The conservative treatment of the dispatch-intent-to-framework-call gap can result in a message not being sent even though the UI reports uncertainty. This is preferable to silently sending a duplicate.

## Required schema (logical)

- Operation: operationId (primary key), resolved subscriptionId, aggregate status, partCount, createdAt, dispatchIntentAt, updatedAt, schemaVersion.
- Part: operationId, partIndex, status, nullable non-sensitive framework resultCode, callbackRecordedAt; composite primary key (operationId, partIndex).
- Do not store body, destination, contact identity, or raw Intent in callback/diagnostic tables.
- Store only fields required for state reconstruction and audit. Define retention and deletion behavior before implementation.

Timestamps are operational metadata; they must not be used to infer successful delivery.

## Required acceptance tests for Issue #28

- Save-before-dispatch: repository commit failure proves the SMS gateway is never invoked.
- Atomic callback application and duplicate callback idempotency.
- Out-of-order callbacks for distinct parts.
- Invalid operation, subscription mismatch, and out-of-range part index are inert.
- Process recreation with persisted operation and callback consumer reinitialization.
- Crash-window tests for pre-dispatch, after dispatch-intent commit, after framework call, and before callback acknowledgement.
- Recovery never automatically re-dispatches ambiguous operations.
- Migration tests from every supported schema version and transactional rollback tests.
- Receiver asynchronous completion tests prove PendingResult.finish() on success and failure.
- No message body, destination, OTP, or contact data appears in logs or callback persistence.

## Consequences and limitations

- This design deliberately favors duplicate-send prevention over automatic recovery of ambiguous sends.
- The domain model must gain an explicit UNKNOWN / RECONCILIATION_REQUIRED state; current ADR-0005 state definitions are insufficient for process-death recovery.
- A local database transaction cannot guarantee exactly-once delivery across the Android framework and carrier network.
- This ADR does not authorize production SMS dispatch. Implementation, CI evidence, instrumentation on a KVM-enabled runner, and real-device verification remain separate gates.
- The final Room dependency/version, database encryption posture, retention period, and payload-storage policy remain open implementation decisions.

## References

- https://developer.android.com/training/data-storage/room
- https://developer.android.com/reference/android/content/BroadcastReceiver#goAsync()
- https://developer.android.com/reference/android/telephony/SmsManager
