# ADR-0015 — MMS PDU coverage-guided fuzzing harness architecture

- Status: Proposed — implementation blocked pending architecture spike evidence
- Date: 2026-12-03
- Related: Issue #56, PR #58, PR #59, ADR-0014
- Branch: `security/mms-pdu-fuzz-architecture-spike`
- Scope: coverage-guided fuzzing of the production `:core:mms-pdu` parser. This ADR does not change parser behavior, AndroidJUnit4 instrumentation, application integration, or release gates.

## Context and verified evidence

PR #58 head `e17db23f84bfc3156c47adb6972d5ac76e1d02aa` attempted Jazzer JUnit 5 inside the Robolectric API 36 sandbox.

The GitHub Actions run `46975617496` completed with failure. Its artifact `15657297867` showed that the production parser module assembled and the non-fuzzing valid-seed smoke test passed, but all four `@FuzzTest` invocations failed at the host-JVM/Robolectric sandbox class-loader boundary. Reported failures included `ClassNotFoundException: com.code_intelligence.jazzer.runtime.JazzerInternal` and `NoClassDefFoundError` for Jazzer runtime classes. No usable parser coverage report was produced. This is a harness integration failure, not evidence of a parser vulnerability.

The independent Android CI run `46975617530` passed its build, JVM tests and lint steps. The API 36 parser instrumentation result must be evaluated separately from that run and from Robolectric.

The AndroidX AAR extraction changes addressed dependency resolution but did not solve the runtime boundary. Further speculative classpath additions to the Robolectric harness are therefore not an accepted direction.

## Options and evidence status

| Option | Current evidence | Assessment |
|---|---|---|
| Jazzer JUnit 5 inside Robolectric | Actual CI run fails at class-loader boundary; no valid coverage | Reject this integration for the next iteration |
| Jazzer on Android ART / emulator | Upstream Jazzer and rules_fuzzing documentation demonstrate Java fuzz targets, but the reviewed material does not establish a supported Android ART launcher | Unproven; permit only a bounded feasibility spike |
| Host-JVM Jazzer against a platform-independent parser core | Avoids Robolectric sandbox if production parsing code and its model dependencies can run on a normal JVM without Android framework runtime classes | Candidate; requires source/dependency analysis and no copied parser |
| Android instrumentation with deterministic mutation | Existing Android instrumentation/mutation tests remain useful and execute in Android runtime, but deterministic mutation is not coverage-guided fuzzing | Preserve as regression evidence; does not close Issue #56 |
| Reimplement parser as native C/C++ for libFuzzer | Would fuzz a second implementation rather than the production Java parser | Reject; unacceptable semantic drift and duplicate parser maintenance |

## Decision for this spike

Do not make an implementation or release-gate decision yet. Evaluate two bounded candidates in isolation:

1. **ART feasibility:** determine whether the pinned Jazzer version and its supported launcher can actually run a Java fuzz target on the API 36 emulator/ART, instrument the production parser classes, and export meaningful line and branch coverage. Verify the launcher from upstream-supported documentation and a minimal proof of execution; do not infer ART support from generic Bazel Android support.
2. **Platform-independent host harness:** map every Android framework dependency reachable from both public parser entry points. Determine whether a small production refactor can isolate framework-dependent value/model operations behind stable interfaces or replace inappropriate framework collection/URI dependencies with standard Java types without changing parser semantics. Compile and fuzz the actual production sources; no copied parser, fake Android framework stubs, or custom framework shims.

The spike must compare feasibility, coverage fidelity, maintenance burden, runtime stability, dependency/SCA and licensing, CI cost, and compatibility with API 26–36. Select one architecture only after evidence is recorded.

## Initial production dependency map

A source inspection of the production parser tree on `security/harden-mms-pdu-parser` confirms that the Android framework boundary is narrower than the full module:

- `PduParser.java` imports and instantiates `android.util.SparseArray` in its header/value parsing paths (including the maps passed to value parsers).
- `PduHeaders.java` stores its header map as `SparseArray<Object>`.
- `PduPart.java` uses `SparseArray<Object>` for part headers and exposes `android.net.Uri` in its data-URI field and public getter/setter.
- `PduBody.java` uses `java.util.Vector` and has no direct Android framework import.
- `MmsPduLog.java` has no Android import in the inspected source.
- `MmsPduParser.java` itself has no Android import; it delegates to `PduParser`.

This makes `SparseArray` the first concrete host-runtime blocker to investigate, while `Uri` is a model/API compatibility boundary that must be traced through all module and app call sites before any change. Do not assume that `Uri` is unreachable merely because the fuzz target does not explicitly call its accessors; class verification and public model compatibility must be tested.

The next source-analysis task is to trace every `PduPart.getDataUri()/setDataUri()` call site and every `SparseArray` operation, then compare a platform-independent representation against the existing API contract. A collection replacement or URI representation change is a production API/behavior change and requires focused contract tests plus existing parser/instrumentation regression tests. No such refactor has been made in this spike.

## Required invariants

- Keep `core/mms-pdu` production behavior unchanged during the initial feasibility stage.
- Fuzz the exact production parser implementation, including both `MmsPduParser.parseNotificationInd(byte[])` and `MmsPduParser.parseRetrieveConf(byte[])`.
- Treat malformed-input rejection (`null`/documented parse failure) as expected; fail on uncaught exceptions, hangs, stack overflow, excessive allocation, state leakage, or nondeterministic behavior.
- Use only synthetic/public fixtures. Never add real user PDUs, message content, phone numbers, carrier samples, or private transaction identifiers.
- Preserve the existing deterministic mutation and AndroidJUnit4 instrumentation suites.
- Keep the fuzz workflow isolated from required Android CI until acceptance and supply-chain review pass.
- Do not merge PR #58 or mark Issue #56 accepted based on compilation, seed smoke tests, or zero/empty coverage.

## Acceptance criteria for a future implementation

1. A reproducible CI run invokes both public parser entry points against the actual production classes.
2. Coverage instrumentation is shown to include production `MmsPduParser` and `PduParser`; line and branch coverage are both non-zero and attributable to those source files.
3. A bounded PR run completes at a documented execution/time/memory budget (initial target: 10,000 executions, subject to measured CI limits).
4. A deliberately seeded test-only fault proves that the selected harness detects a finding and writes a reproducible crash artifact; the fault must not enter production code or the default branch.
5. Crash minimization and replay as a deterministic regression test are demonstrated.
6. Corpus, coverage and crash artifacts are inspectable and contain no sensitive content.
7. Process isolation, memory/time bounds, dependency versions, licenses and SCA results are documented.
8. Existing Android/JVM tests remain green; API 26–36 instrumentation and physical-device validation remain separate evidence and are not replaced by fuzzing.

## Work plan and status

| Work item | Status | Exit evidence |
|---|---|---|
| Record Robolectric/Jazzer failure from actual artifact | Implemented | Run `46975617496`, artifact `15657297867` |
| Preserve existing Android CI and parser tests | In Progress | Confirm latest relevant run and instrumentation results |
| ART/Jazzer launcher feasibility spike | Planned | Minimal target executes on API 36 ART and reports production coverage |
| Host-JVM dependency boundary analysis | Planned | Dependency map and compile/run proof without Robolectric or framework shims |
| Compare options and finalize ADR | Planned | Evidence-based decision and reviewed ADR update |
| Implement chosen harness | Blocked | Architecture decision accepted |
| Close Issue #56 | Blocked | All acceptance criteria pass |

## References

- [Jazzer upstream](https://github.com/CodeIntelligenceTesting/jazzer)
- [rules_fuzzing upstream Java fuzzing documentation](https://github.com/bazel-contrib/rules_fuzzing)
- [Android NDK/libFuzzer documentation](https://source.android.com/docs/security/test/libfuzzer) — describes Android's native `cc_fuzz` path; it is not evidence that the production Java parser can be fuzzed by that path.
- [Android AIDL fuzzing documentation](https://source.android.com/docs/core/architecture/aidl/aidl-fuzzing)
- [PR #58 — Jazzer prototype](https://github.com/eblueman/SMS-Center/pull/58)
- [Issue #56 — coverage-guided fuzzing and regression corpus](https://github.com/eblueman/SMS-Center/issues/56)
- [PR #59 — workflow registration](https://github.com/eblueman/SMS-Center/pull/59)
- [ADR-0014 — inbound MMS and PDU parsing boundary](ADR-0014-INBOUND-MMS-WAP-PUSH-ARCHITECTURE-FA.md)
