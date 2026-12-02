# MMS PDU parser candidate

This module is an isolated, non-production candidate for parsing inbound MMS PDU data. It is deliberately not added as an `:app` dependency and does not register a WAP Push receiver, request SMS/MMS permissions, write to the Telephony Provider, or change the production Manifest.

## Public entry points

- `MmsPduParser.parseNotificationInd(byte[])` parses an MMS Notification-Ind PDU.
- `MmsPduParser.parseRetrieveConf(byte[])` parses a downloaded Retrieve-Conf PDU.
- Malformed, unsupported, oversized or structurally invalid input returns `null`; callers must treat null as a parse failure, not as an empty message.

The imported low-level PDU model classes remain package-scoped to this module. No hidden Android APIs are used.

## Resource limits

| Input/resource | Limit |
|---|---:|
| Notification-Ind PDU | 64 KiB |
| Retrieve-Conf / general PDU | 8 MiB |
| Total parts, including nested multipart parts | 64 |
| Individual part | 8 MiB |
| Aggregate decoded part data | 8 MiB |
| Individual part header block | 64 KiB |
| Top-level header fields | 128 |
| Header fields per part | 64 |
| Content-Type parameters | 32 |
| WAP text string | 4 KiB |
| Nested multipart depth | 4 |

These are product safety limits, not MMS protocol maxima. Messages exceeding a limit are rejected.

## Security properties in this candidate

- Parser mutable `type` and `start` parameters are instance-local.
- Parser entry resets state for each PDU.
- Notification-Ind and Retrieve-Conf have separate entry-point byte limits (64 KiB and 8 MiB respectively).
- PDU-controlled counts and lengths are checked before allocation or iteration.
- Integer and long-integer encodings are range-checked.
- Malformed input exceptions are contained at the parser boundary.
- Java `assert` is not used as runtime input validation.
- PDU-derived Android Log output is disabled.
- `multipart/alternative` Retrieve-Conf retains the first representation; `multipart/mixed` and `multipart/related` retain all parts.
- AOSP framework malformed-PDU regression fixtures, deterministic random-byte stress, and reproducible seeded mutation fuzzing from valid Notification-Ind and Retrieve-Conf seeds are included. The mutation test executes 8,192 parser entry-point calls across truncation, bit flips, byte replacement, insertion, duplication and boundary-byte mutations.

## Verification

From the repository root:

```sh
./gradlew :core:mms-pdu:assembleDebug :core:mms-pdu:assembleRelease
./gradlew :core:mms-pdu:assembleDebugAndroidTest :core:mms-pdu:lintDebug :core:mms-pdu:lintRelease
./gradlew :core:mms-pdu:connectedDebugAndroidTest
```

CI also runs the app inbound-SMS decoder instrumentation suite. The workflow validates Android Package Manager readiness and fails unless XML reports contain the expected executed tests. Current-head CI run #206 on API 36 passed on PR head `e1c4f5f8ad535f33bbdb6d2c1ffeb3c94b0598c3`: app/PDU instrumentation 15/15 and parser instrumentation 21/21, with zero failures, errors or skipped tests; Build/JVM/Lint also passed. The seeded mutation test executed successfully. API 26–35 and real-device/OEM/carrier validation remain outstanding.

## Provenance and status

- Full canonical Apache License 2.0 (Version 2.0, January 2004) text for redistribution: [LICENSE-2.0.txt](LICENSE-2.0.txt)
- Source notices, adapted-file modification notices and framework test-fixture attribution: [NOTICE.md](NOTICE.md)
- Exact upstream commit, directory tree IDs and per-file blob IDs: [UPSTREAM-SOURCES.md](UPSTREAM-SOURCES.md)
- Architecture, PduPersister compatibility assessment and integration gates: [ADR-0014](../../docs/ADR-0014-INBOUND-MMS-WAP-PUSH-ARCHITECTURE-FA.md)
- Security tracking: [Issue #48](https://github.com/eblueman/SMS-Center/issues/48)
- Implementation candidate: [Draft PR #49](https://github.com/eblueman/SMS-Center/pull/49)

**Status: In Progress.** API 36 emulator instrumentation and seeded mutation fuzz coverage pass on the current PR head. This is not coverage-guided fuzzing and does not replace API 26–35, real-device/OEM/carrier validation, parser/persister compatibility review, Telephony Provider tests or license review. Do not integrate into production until all release gates are accepted.
