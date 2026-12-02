# MMS PDU parser source provenance

This module evaluates and hardens parser/model code derived from the Android Open Source Project (AOSP) Messaging application.

Upstream source tree:
- Repository: https://android.googlesource.com/platform/packages/apps/Messaging
- Directory: `src/com/android/messaging/mmslib/pdu/`
- Gitiles tree SHA observed during audit: `baa1ebce7c84fb8aa475478d0c66633dfe86b6d5`
- Source files are distributed under Apache License 2.0. The complete license text is included as `LICENSE-2.0.txt`. Original copyright notices are preserved, and every adapted source file carries an explicit modification notice pointing to `UPSTREAM-SOURCES.md`.

The source is renamed into the application namespace and is not a call to Android hidden APIs. Imported code is not approved for production use until Issue #48 acceptance criteria pass, including immutable source pinning, security hardening, fuzzing, and provider/device tests.

Security reference:
- Android Security Bulletin November 2026: https://source.android.com/docs/security/bulletin/2026/2026-11-01/
- CVE-2026-58814 patched framework parser source: https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/telephony/common/com/google/android/mms/pdu/PduParser.java

## Security hardening references

The parser hardening in this module backports checks reviewed from:
- Android framework parser: `platform/frameworks/base/telephony/common/com/google/android/mms/pdu/PduParser.java`
- Branch: `android14-security-release`
- Reference: https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/telephony/common/com/google/android/mms/pdu/PduParser.java

The regression fixtures in `MmsPduParserHardeningTest.java` are adapted from:
- `platform/frameworks/base/tests/TelephonyCommonTests/src/com/google/android/mms/pdu/PduParserTest.java`
- Branch: `android14-security-release`
- Reference: https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/tests/TelephonyCommonTests/src/com/google/android/mms/pdu/PduParserTest.java

Both framework references are Apache License 2.0. Test fixture attribution is retained here; production parser code remains based on the Messaging mmslib source tree above for compatibility evaluation with its explicit-subscription persister.
