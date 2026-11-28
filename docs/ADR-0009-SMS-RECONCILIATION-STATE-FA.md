# ADR-0009 — Explicit reconciliation state for ambiguous multipart SMS sends

- Status: Proposed
- Date: 2026-11-28
- Related: ADR-0005, ADR-0007, ADR-0008, Issue #28

## Context

The original multipart state model contains DISPATCHING and terminal outcomes but has no representation for an operation whose external dispatch outcome cannot be established after process death. Treating that operation as FAILED would be false; treating it as DISPATCHING indefinitely would hide that automatic dispatch is prohibited.

## Decision (proposed)

1. Add aggregate state RECONCILIATION_REQUIRED. It means at least one part remains unresolved and the application cannot safely infer whether every unresolved part reached the Android SMS framework/network.
2. Enter this state only from DISPATCHING through an explicit requireReconciliation transition. It is not a retry queue and must never authorize redispatch.
3. Permit a validated late callback to resolve an individual PENDING part while the aggregate remains RECONCILIATION_REQUIRED.
4. Keep the aggregate in RECONCILIATION_REQUIRED while any part remains PENDING. Once all parts resolve, derive the ordinary terminal aggregate deterministically: SENT_TO_NETWORK, PARTIALLY_SENT, or FAILED.
5. Reject duplicate callbacks, invalid indexes, and callbacks after terminal completion using existing transition rejection semantics.
6. Preserve the meaning of SENT_TO_NETWORK: framework sent-result success only, not a delivery receipt.

## Consequences

- Persistence and recovery can represent uncertainty without lying to the user or misclassifying it as a definite failure.
- Repository implementations must persist aggregate and part changes atomically.
- A process restart must not turn RECONCILIATION_REQUIRED back into QUEUED or DISPATCHING.
- This domain transition alone does not provide durable storage, callback durability, or exactly-once dispatch.

## Validation

JVM tests cover entering reconciliation, partial late callback resolution, successful and mixed final resolution, duplicate late callbacks, and invalid entry from queued/terminal states. CI results are required before acceptance.
