# Durable Inbound MMS Operation Journal

**Status:** Draft implementation in PR #52; not yet accepted or production-wired  
**Database:** `sms-center.db`, schema version 2  
**Parent work:** Issue #41; Provider writer adapter PR #51

## 1. Purpose and boundary

The journal records progress across process death between WAP Push receipt, notification validation, carrier download, Provider persistence and cleanup. It is a durable coordination record, not a message-content store.

The journal must never contain raw PDU bytes, phone numbers, subject text, message body, or sender-controlled Content-Location. It stores only:
- an opaque operation ID;
- explicit subscription ID;
- subscription-scoped HMAC-SHA256 token of the transaction ID, keyed by a non-exportable Android Keystore key;
- state and attempt count;
- app-private download content URI;
- Telephony Provider message URI after persistence;
- failure code and timestamps.

The raw transaction ID and HMAC key are not persisted in Room. The digest is a device-local pseudonymous token, not an anonymized identifier; database access and retention still require privacy controls. If the Keystore key is lost (for example, after an unsupported restore), existing operations remain addressable by operation ID, but new notifications may not deduplicate against old rows. Deduplication is scoped by the composite unique key `(subscription_id, transaction_id_digest)`. An absent transaction ID cannot be safely deduplicated and must be rejected before journal insertion.

## 2. State model

| State | Meaning |
|---|---|
| `received` | WAP Push metadata accepted for processing |
| `validated` | Notification-Ind metadata and retrieval target passed validation |
| `downloading` | Official subscription-aware SmsManager download is active |
| `download_ready` | Private provider contains a complete downloaded PDU |
| `persisting` | Telephony Provider writes are in progress |
| `provider_staged` | Parent exists in Drafts; children may need verification |
| `persisted` | Provider message URI was recorded after successful promotion |
| `failed_retryable` | Transient failure; explicit/manual retry may be offered |
| `failed_terminal` | Invalid or unsupported input; no automatic retry |
| `cleanup_required` | Partial download or Provider rows require reconciliation |

Allowed state edges are encoded in `InboundMmsOperationStatus`. DAO updates use compare-and-set against the expected prior state so stale workers cannot silently overwrite newer progress. A repository/orchestrator must validate `canTransitionTo` before issuing the DAO update.

## 3. Recovery contract

The DAO exposes stale operations by an explicit status set and cutoff timestamp. A recovery worker must:
1. acquire the operation through a state transition/CAS;
2. validate that any stored download URI belongs to the app-private provider authority;
3. inspect whether the download is complete and still available;
4. reconcile Provider state using the recorded message URI and durable operation metadata;
5. avoid creating a second Inbox row when the first attempt may already have succeeded;
6. transition to `persisted`, `failed_retryable`, `failed_terminal` or `cleanup_required` with a durable timestamp.

The journal alone does not implement the recovery worker, private content provider, or Telephony Provider reconciliation. These remain separate work items. Do not infer exactly-once behavior from a unique transaction digest: the Provider write and local Room transaction cannot share one atomic transaction.

## 4. Database migration

Schema version 1 contains the existing multipart-SMS send journal. Version 2 adds `inbound_mms_operations` and two indexes:
- unique `(subscription_id, transaction_id_digest)` for deduplication;
- `(status, updated_at_epoch_millis)` for bounded recovery scans.

The migration is additive and preserves all version-1 tables. Destructive migration fallback is not configured.

## 5. Acceptance gates

- [ ] Room schema v2 is generated and checked in.
- [ ] Migration 1→2 passes against a real v1 schema fixture; existing multipart-send rows remain intact.
- [ ] DAO JVM/instrumentation tests pass, including unique-key collision and stale-worker CAS.
- [ ] State transition matrix has exhaustive tests.
- [ ] Recovery worker is implemented and process-death tests prove it does not duplicate Inbox rows.
- [ ] Download URI authority/path validation is implemented before opening stored URIs.
- [ ] Provider reconciliation handles partial parent/child writes and cleanup failure.
- [ ] Privacy review confirms no message content, phone number, or raw Content-Location is persisted or logged.
- [ ] No receiver/Manifest/permission/ROLE_SMS integration until #40, #41 and #42 are accepted.

## 6. Explicit non-goals in this slice

This PR does not implement WAP Push receiver registration, Notification-Ind parsing, URL policy, SmsManager download, private download ContentProvider, WorkManager scheduling, Provider reconciliation, user notifications, or production wiring.
