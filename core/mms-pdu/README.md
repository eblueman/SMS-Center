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
- AOSP framework malformed-PDU regression fixtures and a deterministic malformed-input stress test are included.

## Verification

From the repository root:

```sh
./gradlew :core:mms-pdu:assembleDebug :core:mms-pdu:assembleRelease
./gradlew :core:mms-pdu:assembleDebugAndroidTest :core:mms-pdu:lintDebug :core:mms-pdu:lintRelease
./gradlew :core:mms-pdu:connectedDebugAndroidTest
```

CI also runs the app inbound-SMS decoder instrumentation suite. The workflow validates Android Package Manager readiness and fails unless XML reports contain the expected executed tests. Instrumentation on a hardware-accelerated API 36 emulator is still pending.

## Provenance and status

- Exact upstream commit, directory tree IDs and per-file blob IDs: [UPSTREAM-SOURCES.md](UPSTREAM-SOURCES.md)
- Apache-2.0 notices: [NOTICE.md](NOTICE.md)
- Architecture and integration gates: [ADR-0014](../../docs/ADR-0014-INBOUND-MMS-WAP-PUSH-ARCHITECTURE-FA.md)
- Security tracking: [Issue #48](https://github.com/eblueman/SMS-Center/issues/48)
- Implementation candidate: [Draft PR #49](https://github.com/eblueman/SMS-Center/pull/49)

**Status: In Progress.** Do not integrate into production until build, API 26–36 instrumentation, fuzzing, parser/persister compatibility review, Telephony Provider tests and real-device validation are accepted.
