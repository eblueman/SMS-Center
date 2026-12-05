# ADR-0015 — MMS PDU coverage-guided fuzzing harness architecture

- Status: Proposed — host-JVM feasibility implementation in progress; fuzz harness and release-gate decisions remain blocked pending evidence
- Date: 2026-12-04
- Related: Issue #56, Issue #60, Issue #62, PR #58, PR #59, ADR-0014
- Branch: `security/mms-pdu-fuzz-architecture-spike`
- Scope: coverage-guided fuzzing of the production `:core:mms-pdu` parser. This ADR does not change parser behavior, AndroidJUnit4 instrumentation, application integration, or release gates.

## Context and verified evidence

PR #58 head `e17db23f84bfc3156c47adb6972d5ac76e1d02aa` attempted Jazzer JUnit 5 inside the Robolectric API 36 sandbox.

The GitHub Actions run `46975617496` completed with failure. Its artifact `15657297867` showed that the production parser module assembled and the non-fuzzing valid-seed smoke test passed, but all four `@FuzzTest` invocations failed at the host-JVM/Robolectric sandbox class-loader boundary. Reported failures included `ClassNotFoundException: com.code_intelligence.jazzer.runtime.JazzerInternal` and `NoClassDefFoundError` for Jazzer runtime classes. No usable parser coverage report was produced. This is a harness integration failure, not evidence of a parser vulnerability.

The independent Android CI run `46975617530` passed its build, JVM tests and lint steps. A subsequent rerun, workflow run [47087796516](https://github.com/eblueman/SMS-Center/actions/runs/47087796516), completed both `Build, JVM tests, and lint` and `Android PDU decoder and MMS parser instrumentation (API 36 emulator)` successfully, including report upload. The separate `Full Android instrumentation (hardware-accelerated runner)` job was skipped, not passed. This is API 36 emulator evidence for the tests executed by that job only; it is not API 26–35 or physical-device/OEM/carrier evidence.

The AndroidX AAR extraction changes addressed dependency resolution but did not solve the runtime boundary. Further speculative classpath additions to the Robolectric harness are therefore not an accepted direction.

## Options and evidence status

| Option | Current evidence | Assessment |
|---|---|---|
| Jazzer JUnit 5 inside Robolectric | Actual CI run fails at class-loader boundary; no valid coverage | Reject this integration for the next iteration |
| Jazzer on Android ART / emulator | Exact upstream v0.30.0 source contains a documented Android build path (`CONTRIBUTING.md`), `//launcher/android:jazzer_android` (min SDK 26), an Android standalone APK, and AndroidRuntime initialization. However, the general README platform matrix lists only Linux/macOS/Windows and Android Bazel targets are tagged `manual`. | Upstream-provided manual Android launcher exists; not a standard released-platform guarantee. v0.30.0 explicitly rejects `--coverage_report` and `--coverage_dump` on Android, so source-attributed line/branch reporting is blocked unless a separately documented supported mechanism is found. |
| Plain host-JVM Jazzer with raw `android-all` | PR #58 prototype README records a prior raw-JVM attempt failing in `SparseArray.put` with `UnsatisfiedLinkError: dalvik.system.VMRuntime.newUnpaddedArray`; raw framework JAR is not a complete ART runtime | Reject as-is; do not retry by merely adding `android-all` to the host classpath |
| Host-JVM Jazzer against an isolated production parser core | The parser's actual reachable Android dependencies are now narrowed to `SparseArray` collection operations plus `PduPart`'s `Uri` model/API boundary; the outgoing composer also consumes that URI | Candidate only after a behavior-preserving production boundary refactor and plain-JVM proof; no copied parser or Android shims |
| Android instrumentation with deterministic mutation | Existing Android instrumentation/mutation tests remain useful and execute in Android runtime, but deterministic mutation is not coverage-guided fuzzing | Preserve as regression evidence; does not close Issue #56 |
| Reimplement parser as native C/C++ for libFuzzer | Would fuzz a second implementation rather than the production Java parser | Reject; unacceptable semantic drift and duplicate parser maintenance |

## Decision for this spike

Do not make an implementation or release-gate decision yet. Evaluate two bounded candidates in isolation:

1. **ART feasibility:** the pinned v0.30.0 source contains a documented manual Android launcher and ART initialization path, but explicitly disables `--coverage_report` and `--coverage_dump` on Android. Determine whether a separately documented/supported mechanism can still produce required production-source line and branch attribution. If not, stop the ART route for this acceptance criterion rather than weakening it or adding unsupported instrumentation.
2. **Platform-independent host harness:** map every Android framework dependency reachable from both public parser entry points. Determine whether a small production refactor can isolate framework-dependent value/model operations behind stable interfaces or replace inappropriate framework collection/URI dependencies with standard Java types without changing parser semantics. Compile and fuzz the actual production sources; no copied parser, fake Android framework stubs, or custom framework shims.

The spike must compare feasibility, coverage fidelity, maintenance burden, runtime stability, dependency/SCA and licensing, CI cost, and compatibility with API 26–36. Select one architecture only after evidence is recorded.

## Upstream ART launcher evidence (2026-12-04)

The exact upstream Jazzer tag `v0.30.0` was inspected through the official `CodeIntelligenceTesting/jazzer` repository:

- [`CONTRIBUTING.md`](https://github.com/CodeIntelligenceTesting/jazzer/blob/v0.30.0/CONTRIBUTING.md) documents Android builds on Linux and macOS, requires the Android SDK and side-by-side NDK, and gives the build command `bazel build //launcher/android:jazzer_android`.
- [`launcher/android/BUILD.bazel`](https://github.com/CodeIntelligenceTesting/jazzer/blob/v0.30.0/launcher/android/BUILD.bazel) defines the `jazzer_android` Android binary with `min_sdk_version = 26`. The target is tagged `manual` and excluded on Windows.
- [`src/main/java/com/code_intelligence/jazzer/android/BUILD.bazel`](https://github.com/CodeIntelligenceTesting/jazzer/blob/v0.30.0/src/main/java/com/code_intelligence/jazzer/android/BUILD.bazel) defines `jazzer_standalone_android`, `dex_file_manager` and Android-specific runtime/native tooling targets, also tagged `manual`.
- [`Jazzer.java`](https://github.com/CodeIntelligenceTesting/jazzer/blob/v0.30.0/src/main/java/com/code_intelligence/jazzer/Jazzer.java) initializes `AndroidRuntime` when `IS_ANDROID` is true before starting the in-process fuzz driver.
- The public [`README.md`](https://github.com/CodeIntelligenceTesting/jazzer/blob/v0.30.0/README.md) platform matrix lists Linux, macOS and Windows, but not Android.

**Conclusion:** the pinned upstream source provides an explicit, documented, manually built Android/ART launcher path. It is not accurate to call Android wholly unsupported; it is equally inaccurate to claim Android is a standard released platform with the same support status as the README-listed platforms. Classify it as an upstream-provided manual Android path pending a reproducible build and device proof.

**Additional constraint:** the exact v0.30.0 [`Driver.java`](https://github.com/CodeIntelligenceTesting/jazzer/blob/v0.30.0/src/main/java/com/code_intelligence/jazzer/driver/Driver.java) explicitly rejects both `--coverage_report` and `--coverage_dump` when `IS_ANDROID` is true. Therefore the standard source-attributed coverage report/dump interfaces are unavailable on this Android path. Internal libFuzzer coverage-guided feedback may still operate, but it does not by itself satisfy this project's required non-zero line and branch coverage attributed to production parser sources. Do not patch Jazzer or create an unsupported custom coverage exporter to bypass this limitation.

**Still unproven:** successful Bazel build in our CI environment, installation/launch on API 36, execution of the actual SMS-Center fuzz target, and whether a separately documented/supported Android coverage mechanism can provide production-source line and branch attribution. Bounded crash artifact/replay and SCA/license/runtime assessment are also unproven. Before spending CI effort on APK deployment, determine whether the coverage acceptance criterion can be met without unsupported tooling. If not, stop the ART route for this requirement and prioritize Issue #60's host-JVM parser-core proof, where Jazzer's standard coverage reporting is available. No full fuzz campaign or required CI gate is authorized yet.

## Initial production dependency map

A source inspection of the production parser tree on `security/harden-mms-pdu-parser` confirms that the Android framework boundary is narrower than the full module:

- `PduParser.java` imports and instantiates `android.util.SparseArray` in its content-type parameter parsing paths.
- `PduHeaders.java` stores its header map as `SparseArray<Object>`.
- `PduPart.java` uses `SparseArray<Object>` for part headers and exposes `android.net.Uri` in its data-URI field and public getter/setter.
- **`CharacterSets.java` also uses `SparseArray<String>`** for its static MIB-enum-to-MIME-name lookup table. This class is reached during charset interpretation, so it is part of the actual parser dependency closure and must be included in any collection-boundary refactor.
- `PduBody.java` uses `java.util.Vector` and has no direct Android framework import.
- `MmsPduLog.java` has no Android import in the inspected source.
- `MmsPduParser.java` itself has no Android import; it delegates to `PduParser`.

This makes `SparseArray` the first concrete host-runtime blocker to investigate, while `Uri` is a model/API compatibility boundary that must be traced through all module and app call sites before any change. Do not assume that `Uri` is unreachable merely because the fuzz target does not explicitly call its accessors; class verification and public model compatibility must be tested.

## Follow-up source trace (2026-12-03)

The call graph for the two fuzz entry points is:

`MmsPduParser.parseNotificationInd/parseRetrieveConf` → `PduParser.parse` → `PduHeaders`, and for multipart content `PduPart` + `PduBody` → `RetrieveConf`.

The framework collection usage on the inspected parser dependency path includes four production classes:

- `PduParser.java`: two local `SparseArray<Object>` instances are used for content-type parameter maps. The observed operations are `put(key, value)` and `get(key)`; no iteration or index-based ordering API is used.
- `PduHeaders.java`: the header map uses construction, `put(key, value)`, `get(key)`, and `get(key, null)`. No `keyAt`, `valueAt`, `indexOfKey`, or iteration use was found in this class.
- `PduPart.java`: the part-header map uses construction, `put(key, value)`, and `get(key)`. No ordered/indexed traversal was found in this class.
- `CharacterSets.java`: the static MIB-enum lookup map uses construction, `put(key, value)`, and `get(key)`. It is exercised by charset parsing and must not be omitted from the dependency inventory.
- `PduBody.java` uses `Vector<PduPart>`; this is standard Java and is not an Android runtime dependency.

The URI boundary is distinct from parsing:

- `PduPart` stores `android.net.Uri` and exposes `getDataUri()/setDataUri(Uri)`.
- The parser's part construction populates byte-array data and header values; the inspected parser path does not call either URI accessor.
- `PduComposer.java` calls `part.getDataUri()` at line 1059 to open outgoing part data through `ContentResolver`. Therefore the URI API cannot simply be deleted or changed without updating the composer contract and its tests. The Android app's inbound SMS decoder uses the public Telephony SMS API and does not invoke this MMS parser path.
- A source-tree audit of the repository's Java/Kotlin production and test files found `PduComposer.java` as the only call site of `PduPart.getDataUri()` (line 1059). No call site of `setDataUri()` was found; only its declaration was found in `PduPart`. No app-layer or test-layer use of either accessor was found in the inspected source tree. This is a repository snapshot audit, not a guarantee about external consumers of this public module API.
- No production parser change has been made. The URI API is part of the module's public source contract and must be handled deliberately even though no in-repository setter caller was found.

## Additional API compatibility boundary (2026-12-04)

A direct inspection of the production `PduParser.java` source found two additional Android-typed API descriptors that must be included in the compatibility review:

- `protected static parseContentTypeParams(..., SparseArray<Object>, ...)` (source line 1401 on the inspected branch snapshot).
- `protected static parseContentType(..., SparseArray<Object>)` (source line 1591 on the inspected branch snapshot).

These are protected static methods on a public class. Replacing their parameter type with `Map<Integer, Object>` changes their source and JVM method descriptors and can break external subclasses or already-compiled consumers, even if all in-repository call sites are updated. The existing URI audit does not cover this separate compatibility boundary.

Before implementation, record whether `:core:mms-pdu` promises compatibility to external consumers and choose/document a source- and binary-compatibility strategy. Do not retain an Android-typed compatibility overload in the host-JVM parser dependency closure unless its class-resolution/runtime impact is explicitly proven. If compatibility cannot be preserved without reintroducing an Android runtime dependency, treat that as a deliberate API migration requiring separate review rather than silently changing the contract.

The Issue #60 test matrix must additionally cover these method descriptors, `PduHeaders.hasHeader` semantics (currently based on a non-null retrieved value), and an audit proving that the host-JVM runtime closure contains no `android.*` classes. The Android SDK `android.jar` must be compile-only and absent from the runtime classpath.

## Updated architecture assessment

The PR #58 prototype README records an earlier plain-host-JVM attempt using raw `android-all` that failed in `SparseArray.put` with `UnsatisfiedLinkError: dalvik.system.VMRuntime.newUnpaddedArray`. This is direct evidence that putting the raw framework JAR on a host JVM classpath is not a viable replacement for ART or Robolectric. The Robolectric sandbox attempt separately failed at the Jazzer class-loader boundary, so neither of those existing configurations is accepted.

A narrowly scoped production refactor may make a genuine host-JVM harness possible. Use the least invasive sequence and do not change the URI API speculatively:

1. Replace all parser-reachable integer-keyed `SparseArray` usages in `PduParser`, `PduHeaders`, `PduPart`, and `CharacterSets` with standard Java map behavior, after proving equivalent key lookup, missing-key/default-value, and null handling. No code may depend on SparseArray's sorted index access. Before changing the two protected `PduParser` method descriptors that currently accept `SparseArray<Object>`, record the module's external compatibility promise and the source/binary compatibility strategy.
2. First compile the actual parser dependency closure with the Android SDK `android.jar` as compile-only, but omit Android-only composer/runtime sources from the host-JVM source set. Keep the public `PduPart.getDataUri()/setDataUri(Uri)` signatures unchanged in this first experiment and prove whether JVM class loading and both parser entry points work without Android classes at runtime. This is a feasibility test, not an assumption that lazy class resolution will succeed.
3. If the Uri type prevents class loading, stop and design an explicit Android-side data-URI adapter/composer boundary as a separately reviewed compatibility change. Do not introduce fake `android.net.Uri`, custom framework shims, or silently remove public methods.
4. Build the fuzz target from the actual production parser and its dependency closure, with checked-in synthetic valid PDU seeds. Do not require Android `Context`/composer initialization in the host harness.
5. Demonstrate that the resulting harness loads and executes both production parser entry points on a plain JVM before adding Jazzer. Then prove non-zero line and branch coverage on the real parser classes and retain Android instrumentation tests for Android-runtime compatibility.

This refactor is not approved yet. It changes production model implementation and may affect the public API, so it requires a dedicated PR, contract tests for header/part storage, charset lookup and URI-backed outgoing parts, parser regression tests, API 26–36 instrumentation, and a reviewed compatibility assessment. The fuzz harness remains blocked until this evidence exists.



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
| Preserve existing Android CI and parser tests | In Progress | API 26 and API 36 app instrumentation 15/15 and MMS parser instrumentation 22/22 passed in run `47454629685`; full self-hosted Android instrumentation was skipped |
| ART/Jazzer launcher feasibility spike | In Progress | Upstream v0.30.0 manual Android launcher and ART path verified; standard `--coverage_report`/`--coverage_dump` are rejected on Android. Issue #62 must determine whether a supported source-attributed coverage alternative exists; otherwise recommend stopping this route |
| Host-JVM dependency boundary analysis | Implemented | Actual production parser source compiles and both entry points execute on plain JVM; host runtime test confirms `android.util.SparseArray` and `android.net.Uri` absent. Run `47286698843`, host suite 4/4 passed |
| Compare options and finalize ADR | Planned | Evidence-based decision and reviewed ADR update |
| Isolate parser runtime dependencies | In Progress | Dedicated PR #63; initial Map refactor and host runtime closure; host-JVM suite 4/4 passed in run `47286698843`; API 26 + API 36 emulator matrix (22/22 MMS and 15/15 app tests on each API) reverified on documentation head in run `47476473600`; performance, SCA/license, physical-device validation and broader review remain open |
| Implement chosen harness | Blocked | Architecture decision accepted |
| Close Issue #56 | Blocked | All acceptance criteria pass |

## References

- [Jazzer upstream](https://github.com/CodeIntelligenceTesting/jazzer)
- [rules_fuzzing upstream Java fuzzing documentation](https://github.com/bazel-contrib/rules_fuzzing)
- [Android NDK/libFuzzer documentation](https://source.android.com/docs/security/test/libfuzzer) — describes Android's native `cc_fuzz` path; it is not evidence that the production Java parser can be fuzzed by that path.
- [Android AIDL fuzzing documentation](https://source.android.com/docs/core/architecture/aidl/aidl-fuzzing)
- [PR #58 — Jazzer prototype](https://github.com/eblueman/SMS-Center/pull/58)
- [Issue #56 — coverage-guided fuzzing and regression corpus](https://github.com/eblueman/SMS-Center/issues/56)
- [Issue #62 — Android ART Jazzer feasibility](https://github.com/eblueman/SMS-Center/issues/62)
- [PR #59 — workflow registration](https://github.com/eblueman/SMS-Center/pull/59)
- [ADR-0014 — inbound MMS and PDU parsing boundary](ADR-0014-INBOUND-MMS-WAP-PUSH-ARCHITECTURE-FA.md)


## API compatibility policy decision (2026-12-04)

**Owner decision recorded:** `:core:mms-pdu` is an internal, pre-release module. The project does **not** promise source or binary compatibility to external consumers for this module at this stage.

Consequences for Issue #60:

- The two `protected static` `PduParser` methods that currently accept `SparseArray<Object>` may be changed to standard-Java collection descriptors as part of the bounded refactor. Their source/JVM descriptors are not treated as externally stable API.
- Do not add Android-typed compatibility overloads solely to preserve those pre-release descriptors; such overloads would undermine the host-JVM runtime-closure objective.
- This decision is limited to the module's external source/binary compatibility promise. It does **not** authorize parser semantic changes or silently changing the outgoing MMS data-URI behavior.
- Keep `PduPart.getDataUri()/setDataUri(Uri)` unchanged in the first feasibility implementation. Preserve and test the URI-backed `PduComposer` path. Any later URI API migration requires its own explicit design and review.
- Preserve the existing behavior of `PduHeaders.hasHeader`, including its non-null-value semantics, and prove map behavior for absent keys, defaults, explicit nulls where applicable, and same-key overwrite.

This owner decision resolves the compatibility-policy prerequisite recorded in the Additional API compatibility boundary section. Issue #60's expanded test plan has received architecture review comments, and the bounded implementation may now proceed on a dedicated branch/PR. The implementation remains subject to all acceptance tests, code review, CI gates, and separate API/runtime evidence; this is not approval to merge or release.



## Owner decision and bounded implementation authorization (2026-12-04)

The owner has decided that `:core:mms-pdu` is an internal, pre-release module and that the project does **not** promise source or binary compatibility to external consumers at this stage.

This resolves the compatibility-policy prerequisite for the two `protected static` `PduParser` methods whose descriptors currently accept `SparseArray<Object>`:

- Their descriptors may change to standard-Java collection types in the bounded Issue #60 refactor.
- Do not retain Android-typed compatibility overloads solely to preserve pre-release descriptors; they would undermine the host-JVM dependency boundary.
- This decision does not authorize parser semantic changes, wire-format changes, or an unreviewed migration of the `PduPart.getDataUri()/setDataUri(Uri)` API.
- Keep the `PduPart` Uri API unchanged in the first feasibility implementation and retain an Android instrumentation regression for URI-backed `PduComposer` serialization.
- Preserve `PduHeaders.hasHeader`'s current non-null-value semantics and explicitly test absent keys, same-key overwrite, and explicit-null behavior where applicable.

The bounded, behavior-preserving feasibility implementation is authorized on dedicated branch `security/issue-60-host-jvm-parser-core`, tracked by [PR #63](https://github.com/eblueman/SMS-Center/pull/63) and [Issue #60](https://github.com/eblueman/SMS-Center/issues/60). This supersedes the earlier block on beginning the Issue #60 compatibility feasibility work only.

**This is not a final architecture selection.** The host-JVM route remains a candidate until the actual production parser passes plain-JVM execution, regression, runtime-closure, dependency/SCA/license and CI evidence. It does not authorize Jazzer integration, a required fuzz CI gate, production app integration, merge, or release.

## Implementation checkpoint (2026-12-04)

The current PR #63 implementation branch contains the initial feasibility slice:

- The four parser-reachable `SparseArray` usages in `PduParser`, `PduHeaders`, `PduPart`, and `CharacterSets` are replaced by standard Java `Map`/ `HashMap` storage.
- The actual production source tree is compiled by a Java 17 host-JVM module; Android-only `PduComposer.java` is excluded from that source set, and SDK API 36 `android.jar` is compile-only (including test compilation), not a runtime dependency.
- Host tests include synthetic valid Notification-Ind and multipart Retrieve-Conf fixtures, exercise real `PduPart` creation and data parsing, check header/charset map semantics, and assert Android framework classes are absent from the host runtime.
- Android instrumentation includes a file-URI-backed composer serialization regression that checks the exact part payload bytes.

**CI evidence (2026-12-04):** PR #63 head `8195d9ae6cbaa7dde470554e7b91ac8565230f60` passed [workflow run 47286698843](https://github.com/eblueman/SMS-Center/actions/runs/47286698843). The host-JVM parser suite passed 4/4 tests (zero failures/errors/skips), including both production parser entry points, successful multipart Retrieve-Conf with a real `PduPart`, map/null semantics, charset lookup, and Android runtime-class absence. API 36 emulator instrumentation passed 22/22 MMS PDU tests (including the URI-backed `PduComposer` regression) and 15/15 app tests. The Build/JVM/lint and API 36 PDU instrumentation jobs succeeded. Full self-hosted Android instrumentation was skipped by workflow conditions and is not counted as passed.

This validates the first host-JVM feasibility slice, not final acceptance of Issue #60 or selection of the fuzz architecture. Full regression parity beyond the current suite, performance/memory comparison of `HashMap` versus `SparseArray`, dependency/SCA/license review, API 26–36 and physical-device compatibility, and code review remain separate evidence requirements.



## API 26–36 matrix verification checkpoint (2026-12-05)

PR #63 head `35517f14c84222795d2a2c6a72af80821793bcee` passed GitHub Actions run [47454629685](https://github.com/eblueman/SMS-Center/actions/runs/47454629685).

Artifact-backed test results:

| Runtime | MMS PDU instrumentation | App instrumentation | Result |
|---|---:|---:|---|
| Android API 26 (Android 8.0 emulator) | 22 passed, 0 failed/errors/skipped | 15 passed, 0 failed/errors/skipped | Passed |
| Android API 36 emulator | 22 passed, 0 failed/errors/skipped | 15 passed, 0 failed/errors/skipped | Passed |

The API 26 rerun includes the PendingIntent immutability test correction: the test verifies the exact immutable/one-shot creation flags on all supported API levels and invokes the framework `isImmutable()` accessor only on API 31+. The factory continues to create one-shot immutable callbacks and uses the same flags for cancellation lookup.

The Build/JVM/lint job also passed. The separate full Android instrumentation job remained **skipped** by workflow conditions; this is not counted as a pass. These results establish emulator coverage at the configured minSdk and compileSdk API levels, not physical-device/OEM/carrier validation.

The API 26–36 emulator matrix criterion is now evidenced for the current PR head. Remaining Issue #60 work includes HashMap-versus-SparseArray performance/memory measurement, dependency/SCA/license review, physical-device validation, broader review and the final full-regression acceptance decision. The host-JVM feasibility implementation is not yet a selected fuzz architecture and does not authorize Jazzer integration, a required fuzz gate, merge or release.


## Documentation-head verification checkpoint (2026-12-05)

The documentation-only PR #63 head `cd5f492d8a5caede8e815ba1f5f7411ccc0b4d86` completed [GitHub Actions run 47476473600](https://github.com/eblueman/SMS-Center/actions/runs/47476473600) successfully.

The uploaded API-specific XML artifacts were inspected directly:
- API 26 emulator (Android 8.0): MMS PDU 22 tests, 0 failures/errors/skips; app 15 tests, 0 failures/errors/skips.
- API 36 emulator: MMS PDU 22 tests, 0 failures/errors/skips; app 15 tests, 0 failures/errors/skips.
- Build/JVM/lint job: success.
- Full self-hosted Android instrumentation: skipped by workflow conditions; not counted as passed.

This repeats the green API 26/API 36 emulator evidence on the latest documentation head. It is not physical-device/OEM/carrier validation. The host-JVM 4/4 test evidence remains from the earlier successful implementation run 47286698843; the documentation-only run's build job also completed successfully. Remaining gates are HashMap-versus-SparseArray performance/memory measurement, dependency/SCA/license review, physical-device validation, broader code review and full parser regression parity. No final fuzz architecture is selected; no Jazzer integration, required fuzz gate, merge or release is authorized.


## Current PR-head verification checkpoint (2026-12-05)

PR #63 head `60280ce90ba806b6a8e4fbef7f2c8ec0341ee73e` passed [GitHub Actions run 47499217262](https://github.com/eblueman/SMS-Center/actions/runs/47499217262).

The uploaded API-specific XML artifacts were inspected directly:

| Runtime | MMS PDU instrumentation | App instrumentation | Result |
|---|---:|---:|---|
| Android API 26 (Android 8.0 emulator) | 22 passed, 0 failures/errors/skips | 15 passed, 0 failures/errors/skips | Passed |
| Android API 36 emulator | 22 passed, 0 failures/errors/skips | 15 passed, 0 failures/errors/skips | Passed |

Build/JVM tests/lint also passed. The separate full self-hosted Android instrumentation job was skipped by workflow conditions and is not counted as passed. This is emulator CI evidence only, not physical-device/OEM/carrier validation.

This confirms the current PR head's configured API 26/API 36 matrix. Remaining Issue #60 gates are unchanged: HashMap-versus-SparseArray performance/memory measurement, dependency/SCA/license review, physical-device validation, broader code review and full parser regression parity. This checkpoint does not close Issue #60, select the final fuzz architecture, authorize Jazzer integration, a required fuzz CI gate, merge or release.


## ART collection benchmark evidence (2026-12-05)

PR #63 head `6c02892fca9e8ee1e8037df3f68c4ccd7219b682` passed [Android CI run 47543870264](https://github.com/eblueman/SMS-Center/actions/runs/47543870264). The dedicated benchmark Logcat was retained in the API-specific instrumentation artifacts and inspected.

### API 26 emulator (Android 8.0, x86_64)

| Keys | SparseArray median µs/cycle | HashMap median µs/cycle | SparseArray allocated bytes/cycle | HashMap allocated bytes/cycle |
|---:|---:|---:|---:|---:|
| 4 | 83.24 | 56.65 | 109 | 327 |
| 8 | 46.20 | 34.94 | 163 | 546 |
| 16 | 103.58 | 31.38 | 327 | 1201 |
| 32 | 146.96 | 55.43 | 764 | 2293 |
| 64 | 263.59 | 97.76 | 1529 | 4642 |

### API 36 emulator

| Keys | SparseArray median µs/cycle | HashMap median µs/cycle | SparseArray allocated bytes/cycle | HashMap allocated bytes/cycle |
|---:|---:|---:|---:|---:|
| 4 | 17.23 | 32.95 | 109 | 327 |
| 8 | 269.39 | 16.84 | 109 | 546 |
| 16 | 455.17 | 57.58 | 218 | 1201 |
| 32 | 311.48 | 379.71 | 655 | 2402 |
| 64 | 701.82 | 332.87 | 1419 | 4915 |

### Interpretation and limitations

- The measured ART allocation counter reports lower allocation volume for SparseArray at all tested cardinalities on both emulators. This is consistent with the expected boxing/node overhead of HashMap, but the counter is process-wide and approximate; it is not retained-heap or peak-memory measurement.
- API 26 latency measurements favor HashMap in this single run at each tested cardinality. API 36 results are inconsistent across cardinalities (including large reversals between adjacent sizes), indicating substantial emulator/runtime noise or measurement interference. Do not treat these timings as a stable comparative performance result.
- The benchmark creates a new collection for each cycle, inserts and retrieves synthetic integer-keyed values, and verifies a checksum. It does not measure end-to-end MMS parsing, GC pause impact, retained heap, concurrent access, or production workload distributions.
- These results are directional emulator observations only. They do not establish that HashMap is universally faster, nor that the storage refactor is performance-neutral. Repeat on multiple representative physical devices and profile realistic parser workloads before making product-level performance claims.
- The benchmark is non-gating; its success proves execution and checksum/latency assertions, not a performance threshold.

### CI evidence for this checkpoint

- Build/JVM tests/lint: passed.
- API 26 emulator: MMS PDU 23/23 and app 15/15, zero failures/errors/skips.
- API 36 emulator: MMS PDU 23/23 and app 15/15, zero failures/errors/skips.
- The 23 MMS PDU tests comprise 22 parser/composer regression tests plus the benchmark test.
- Host-JVM parser suite: 4/4 passed in the same verification task.
- Full self-hosted Android instrumentation: skipped by workflow conditions; not counted as passed.

This checkpoint satisfies the requirement to retain and inspect emulator benchmark output. It does not satisfy physical-device validation or final performance acceptance.
