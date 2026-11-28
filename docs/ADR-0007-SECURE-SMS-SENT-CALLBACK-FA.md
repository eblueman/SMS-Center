# ADR-0007 — Secure Android SMS sent callback receiver

- Status: Proposed
- Date: 2026-11-28
- Related: ADR-0006, Issue #27, Issue #28, PR #26

## Context
The multipart sender requires a distinct sent-result callback for every SMS part. Extras alone do not participate in PendingIntent identity, and callback metadata is untrusted input at the receiver boundary.

## Decision
1. Use an explicit PendingIntent targeting `SmsSentCallbackReceiver`.
2. Identify each callback by a URI containing operationId and partIndex, in addition to the request code. A new operationId is required for each logical send operation.
3. Use `FLAG_IMMUTABLE | FLAG_ONE_SHOT`; no fill-in data is required.
4. Version metadata and validate action, schema version, operationId syntax, partIndex, subscriptionId and the identity URI before constructing a callback event.
5. Register the receiver with `android:exported="false"`.
6. A successful sent callback means SENT_TO_NETWORK only; it is not a delivery receipt.
7. Forward only non-sensitive callback metadata to an application-level consumer. Durable idempotent persistence and process-death recovery are explicitly deferred to Issue #28.

## Consequences and limitations
- The receiver currently provides a validated event boundary but is not yet connected to a durable consumer. Until Issue #28 installs the consumer, callbacks are not persisted and this implementation must not be used for production SMS dispatch.
- The result event intentionally contains no destination or message body.
- Instrumentation tests validate PendingIntent identity, flags and receiver export configuration; they do not send real SMS.
- The Android instrumentation suite still requires a KVM-enabled runner to execute in CI.

## References
- https://developer.android.com/reference/android/app/PendingIntent
- https://developer.android.com/guide/components/intents-filters
- https://developer.android.com/privacy-and-security/risks/pending-intent
