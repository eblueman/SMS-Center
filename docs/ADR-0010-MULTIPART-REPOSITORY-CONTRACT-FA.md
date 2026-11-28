# ADR-0010 — Platform-independent multipart send repository contract

- Status: Proposed
- Date: 2026-11-28
- Related: Issue #28, ADR-0005, ADR-0007, ADR-0008, ADR-0009

## Context

The multipart sender, callback receiver and recovery flow need one durable boundary. The domain module is a pure Kotlin/JVM module and must not depend on Android, Room, SQLite, or Android lifecycle APIs. The contract must express the ordering constraints without claiming an atomic transaction across local storage and the SMS framework/network.

## Decision (proposed)

1. Define `MultipartSendOperationRepository` in `:core:domain`; platform storage implementations live outside the domain module.
2. `insertQueued` commits the complete operation and all PENDING parts atomically. Duplicate operation IDs never overwrite existing state.
3. `beginDispatch` atomically persists QUEUED → DISPATCHING. The caller may invoke `SmsManager` only after an `Applied` result. Any failure or other result prohibits dispatch.
4. `recordPartCallback` atomically applies one per-part outcome and the aggregate state. Identical duplicate callbacks are no-ops; conflicting callbacks are rejected.
5. Startup recovery changes persisted DISPATCHING operations with unresolved parts to RECONCILIATION_REQUIRED. Recovery never queues or dispatches them again.
6. Every `Applied` result represents a durable commit. Storage failures must be surfaced as failures and must not be converted into successful mutations.
7. Repository methods may block; callers must invoke them on an I/O executor, never the Android main thread. The contract introduces no coroutine or Android dependency.
8. Only operation identifiers, selected subscription ID, part indexes, statuses and non-sensitive failure codes belong in this repository contract. SMS bodies, destination addresses, contact data and OTP values are excluded.
9. This contract does not promise exactly-once SMS dispatch. A crash after durable DISPATCHING and before or after the framework call remains ambiguous and is conservatively reconciled.

## Consequences

- Domain tests can exercise orchestration against fake repository implementations without Android or Room.
- The Android data layer can later implement the contract with Room transactions and schema migrations.
- A repository implementation must provide atomicity, durable commit semantics and uniqueness for operation ID and (operation ID, part index).
- A future implementation must test transaction rollback, duplicate/conflicting callbacks, process recreation and migration compatibility.
- The synchronous contract requires careful executor ownership at the application boundary; a future coroutine adoption requires a separate dependency and API review.

## Validation

This change adds only platform-independent interfaces and value types. Runtime storage, Room implementation, transaction tests, migrations, receiver wiring and process-death tests remain out of scope and are tracked by Issue #28.
