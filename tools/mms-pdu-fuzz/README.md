# Standalone MMS PDU Jazzer prototype

This is an isolated, non-release prototype for Issue #56. It does not replace AndroidJUnit4 instrumentation, the deterministic seeded mutation test, API 26–36 testing, or physical-device validation.

## Runtime and supply-chain pins

- Jazzer standalone: v0.30.0 Linux x86_64 release archive.
- SHA-256: `6eeaf0026d75599b07527d93b576593ce847cfca8b337a579971a5a9cdf792d0`.
- Android framework runtime: `org.robolectric:android-all:14-robolectric-10818077` (API 34).
- SHA-256: `6be2218c6a53fe3c57bc22ebdc723edcb7270a8a6f187545708aa5c0ed813977`.
- Both archives are downloaded over HTTPS and verified before use. The framework runtime is Apache-2.0; the Jazzer project and release are Apache-2.0.
- Provenance: [Jazzer v0.30.0 release](https://github.com/CodeIntelligenceTesting/jazzer/releases/tag/v0.30.0), [android-all API 34 artifact and license](https://central.sonatype.com/artifact/org.robolectric/android-all/14-robolectric-10818077), [pinned Maven Central SHA-256 sidecar](https://repo.maven.apache.org/maven2/org/robolectric/android-all/14-robolectric-10818077/android-all-14-robolectric-10818077.jar.sha256), and [Robolectric Android/Java compatibility table](https://robolectric.org/compatibility_table/) (API 34 requires Java 17).

The API 34 framework JAR is used only to execute Android framework APIs referenced by the parser on a JVM. It is not a substitute for API 36 instrumentation or API 26–36 device coverage.

## What the target executes

For every non-empty input, the target calls both public entry points on a fresh parser:
- `MmsPduParser.parseNotificationInd(byte[])`
- `MmsPduParser.parseRetrieveConf(byte[])`

The target performs a startup smoke test against the actual Android `SparseArray` and `Uri` classes. No Android SDK mockable JAR, custom shim, copied parser implementation, Robolectric test runner, or JUnit migration is used.

The script compiles the source files under `core/mms-pdu/src/main/java` directly with Java 17 and the pinned Android framework runtime. Jazzer instruments only `com.eblueman.smscenter.mms.pdu.**`, keeping coverage focused on the parser rather than framework internals.

## Run locally

Requires Linux x86_64, JDK 17, curl, tar, sha256sum, Python 3, and the repository Gradle wrapper.

```bash
./gradlew --no-daemon :core:mms-pdu:assembleDebug
MMS_FUZZ_RUNS=10000 bash tools/mms-pdu-fuzz/run-fuzz.sh
```

Defaults are deliberately bounded: 10,000 executions, 1 MiB maximum input, 10 seconds per input, and a 2 GiB RSS limit. The longer scheduled budget and API 26–36 matrix are not configured by this prototype.

Synthetic hexadecimal seeds are decoded into `artifacts/mms-pdu-fuzz/corpus`; Jazzer-mutated corpus entries, crash artifacts and the coverage report remain under that same uploadable artifact directory. Never add real user PDUs, message content, phone numbers, or private carrier samples.

## Prototype acceptance gates

- Confirm CI can download and checksum both pinned artifacts.
- Confirm the Android framework smoke test passes on the JVM.
- Confirm Jazzer instruments actual `PduParser` classes and reports non-zero parser coverage.
- Inspect run statistics, corpus growth, memory/time behavior and crash artifact handling.
- Convert every finding into a minimized deterministic regression fixture.
- Complete dependency/SCA and license review before making this a required CI gate.

Until those checks pass, this is a prototype workflow, not an accepted security control. Keep Issue #56 Planned and preserve the existing deterministic mutation instrumentation test.

## GitHub Actions registration

The prototype workflow is registered on `main` by PR #59. The branch-scoped `push` trigger runs only for `security/mms-pdu-jazzer-prototype` and only when parser, fuzz harness, or workflow files change. This registration is separate from the required Android CI workflow. A documentation commit in this directory is used to request the first post-registration push run; it does not change parser behavior.
