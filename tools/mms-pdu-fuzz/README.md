# MMS PDU Jazzer prototype

This is an isolated, non-release prototype for Issue #56. It does not replace AndroidJUnit4 instrumentation, the deterministic seeded mutation test, API 26–36 device testing, or physical-device validation.

## Runtime architecture

The first host-JVM prototype used the raw `org.robolectric:android-all` JAR directly. Its first real run failed in `SparseArray.put` with `UnsatisfiedLinkError: dalvik.system.VMRuntime.newUnpaddedArray`. A raw Android framework JAR is not a complete ART runtime on a plain JVM.

The current prototype uses:

- Jazzer JUnit 5 integration: `com.code-intelligence:jazzer-junit:0.30.0`.
- Robolectric JUnit Platform sandbox: `org.robolectric:junit-platform:4.19-beta-1`.
- Instrumented Android framework API 36, loaded by Robolectric's sandbox and framework shadows.
- JDK 21 for the API 36 Robolectric runtime; production parser sources are still compiled with Java 17 bytecode compatibility.
- The exact production sources under `core/mms-pdu/src/main/java`; no parser copy or custom Android shim. The SDK `android.jar` is compile-only. A pinned raw API 36 `android-all` artifact is present only on the test-worker classpath so Robolectric's JUnit discovery can resolve Android annotation types; the test code executes in Robolectric's separate pre-instrumented framework sandbox.
- Google Maven and Maven Central repositories for the pinned Robolectric and AndroidX test dependencies.

The test performs a framework smoke check against `SparseArray` and `Uri` inside the Robolectric sandbox before fuzzing. This is Android framework bytecode execution under Robolectric, **not ART execution on a device**. The separate API 36 AndroidJUnit4 instrumentation workflow remains the evidence for actual emulator/ART behavior.

Robolectric 4.19-beta-1 has experimental JUnit 5 support. It is intentionally confined to this non-release fuzz prototype; it is not an application runtime dependency and must not become a required release gate until the integration is proven, the dependency/SCA and license review is complete, and a stable compatible Robolectric release is available.

## What the fuzz target executes

For every non-empty input, the Jazzer target invokes both public parser entry points using independent fresh parser instances:

- `MmsPduParser.parseNotificationInd(byte[])`
- `MmsPduParser.parseRetrieveConf(byte[])`

Jazzer instruments the production parser package and explicitly excludes the fuzz test and seed-provider classes from coverage accounting.

The corpus contains:
- A valid synthetic Notification-Ind generated from the existing parser fixture shape.
- Valid synthetic Retrieve-Conf fixtures for multipart/related and multipart/alternative.
- The checked-in malformed hexadecimal regression seeds under `corpus/`, decoded to raw bytes by a JUnit ArgumentsProvider.

All generated values are synthetic. Never add real user PDUs, message content, phone numbers, or private carrier samples.

## Run locally

Requires JDK 21, Android SDK platform 36, Build Tools 36.0.0, and the repository Gradle wrapper.

```bash
./gradlew --no-daemon :core:mms-pdu:assembleDebug
MMS_FUZZ_RUNS=10000 bash tools/mms-pdu-fuzz/run-fuzz.sh
```

Bounded defaults:
- 10,000 fuzz executions.
- 1 MiB maximum input.
- 10 seconds per input.
- 2 GiB libFuzzer RSS limit.
- 1 GiB JVM heap.
- 10-minute maximum fuzz duration.
- 30-minute GitHub Actions job timeout.

The script fails unless Jazzer produces a coverage report containing non-zero branch and line coverage for both `MmsPduParser.java` and `PduParser.java`. It uploads `coverage.txt`, the JaCoCo coverage dump, the generated/mutated corpus, crash artifacts, and JUnit reports under `artifacts/mms-pdu-fuzz` and `tools/mms-pdu-fuzz/build`.

## Prototype acceptance gates

- Confirm the Robolectric API 36 framework smoke test passes.
- Confirm Jazzer instruments the actual parser source and completes the requested execution count.
- Confirm non-zero branch and line coverage for both parser entry-point implementation files.
- Inspect run statistics, corpus growth, memory/time behavior, and crash artifact handling.
- Ensure valid Notification-Ind and Retrieve-Conf seeds are retained and every finding is minimized into a deterministic regression fixture.
- Keep AndroidJUnit4 API 26–36 and physical-device validation separate; Robolectric is not a substitute for ART/device testing.
- Complete dependency/SCA and license review before making this a required CI gate.

Until those checks pass, this is a prototype workflow, not an accepted security control. Keep Issue #56 Planned and preserve the existing deterministic mutation instrumentation test.

## GitHub Actions registration

The prototype workflow is registered on `main` by PR #59. The branch-scoped `push` trigger runs only for `security/mms-pdu-jazzer-prototype` and only when parser, fuzz harness, or workflow files change. This registration remains separate from the required Android CI workflow.

The executable fuzz test is `MmsPduFuzzTest`; malformed hexadecimal seeds are supplied by `HexCorpusArgumentsProvider`, while valid synthetic seeds are generated in the Robolectric test lifecycle and placed in the writable libFuzzer corpus directory.

The standalone harness resolves AndroidX test dependencies through Google's Maven repository. Coverage instrumentation excludes `MmsPduFuzzTest` and `HexCorpusArgumentsProvider`, so the required coverage counters describe production parser classes rather than harness plumbing.

The parent test-worker dependency is pinned to `org.robolectric:android-all:16-robolectric-13921718-2` (API 36). It exists for JUnit annotation discovery only; parser execution and coverage instrumentation remain inside Robolectric's API 36 sandbox.
