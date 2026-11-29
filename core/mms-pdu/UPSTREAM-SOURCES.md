# Upstream source manifest — MMS PDU module

This manifest pins every imported AOSP source file to its immutable Gitiles blob ID. Local files are adapted (package namespace renamed, selected collection types replaced, logging disabled, parser bounds added); the upstream IDs identify the exact source used as the starting point.

## AOSP Messaging source

- Repository: `platform/packages/apps/Messaging`
- Resolved branch: `refs/heads/main`
- Commit: `40d4bfe70f40a78086f8b40b58dbd2cbf6c0d48e`
- PDU directory tree: `baa1ebce7c84fb8aa475478d0c66633dfe86b6d5`
- Support directory tree: `src/com/android/messaging/mmslib` = `3f722a19b38ca0d99149193a63a3d7e062b89a1d`
- Utility directory tree: `src/com/android/messaging/util` = `10450f9b010077aac50e601d99cad0f9184428bb`
- License: Apache License 2.0; original headers are retained.

### Imported PDU package files

| Local source file | Upstream blob ID |
|---|---|
| `AcknowledgeInd.java` | `05494c0a78e71d568e9d1ea8a629d010cab41da9` |
| `Base64.java` | `2f2711714f037d037751ce2b41d4825c759216e5` |
| `CharacterSets.java` | `3a49e3796f1af87e69deee8a71ea42f28e32bdcf` |
| `DeliveryInd.java` | `5e1d873e69d4f94b34799f1f67e7d5ec1a469826` |
| `EncodedStringValue.java` | `58700276b4e8eb1016854bddb08d140554463dfe` |
| `GenericPdu.java` | `178dc5ad2817236cb2b5c9c840a267900e40dc7f` |
| `MultimediaMessagePdu.java` | `cb8c8c7c5f9800018e478539031adc1b12031fbf` |
| `NotificationInd.java` | `4cbbd30885a8a64eea5505de6ff4e367f3b17115` |
| `NotifyRespInd.java` | `7dabd89ef3458d4fe37511342f639fa993339ea5` |
| `PduBody.java` | `8cbb2e683964c2926123c80985ea7f79cf1f9b21` |
| `PduComposer.java` | `ace49d1f223f053f6be41aa07de224432625260d` |
| `PduContentTypes.java` | `f2cebf1a7b54f6b594cea3dbbb008ea36138e1a1` |
| `PduHeaders.java` | `96d18ee56829aaad01bdf341e5c85b50eed5be8c` |
| `PduParser.java` | `e392fb5435e6163849b1c5107f433efa89c64b7f` |
| `PduPart.java` | `dcdb7a66f24f60ae66085104880c0618052b1137` |
| `QuotedPrintable.java` | `1ce9dc16fca24491e92b9d47e12bbea2cb325b75` |
| `ReadOrigInd.java` | `198e4c3fe960767158aaff3537a1c0b6f049d3d6` |
| `ReadRecInd.java` | `c1a9ae4916ac8a02e4a6750f491768a35c581a34` |
| `RetrieveConf.java` | `9e0faedc7130612ab92b554fe07a73ee63c27cde` |
| `SendConf.java` | `cf1399e726e135f43524cb82ebbe31825a8b9468` |
| `SendReq.java` | `d173c0bd45a3450a6410b1f5fc424a3c46d558f5` |

### Imported support files

| Local source file | Upstream path | Upstream blob ID |
|---|---|---|
| `MmsException.java` | `src/com/android/messaging/mmslib/MmsException.java` | `173511db0c82aecb4660db84434409ef018a02e7` |
| `InvalidHeaderValueException.java` | `src/com/android/messaging/mmslib/InvalidHeaderValueException.java` | `c141591c79013d956b63ba1d81c6a802018b2dbe` |
| `ContentType.java` | `src/com/android/messaging/util/ContentType.java` | `75fff935d56bda0b23a784442aff8a59ac3b7106` |

The upstream `PduPersister.java` blob (`436867ad9482c2ffcfcba5721037967b3af43690`) is deliberately **not imported**. Its app-private dependencies and cache/provider lifecycle need a separate port and audit; it remains a reference only.

## Framework security backport references

- Repository: `platform/frameworks/base`
- Branch: `android14-security-release`
- Branch commit: `29a5274508349a8e8649c26054b98e5b98c97b5b`
- MMS PDU directory tree: `784aaf68c88c63e7b83385b21138d53e91b97ae0`
- Patched framework `PduParser.java` blob: `46876bf526b75ba7905d12970e826fe279f58ad8`
- Regression test `PduParserTest.java` blob: `ff41634a10f436afcad09961638b8abda453ba2c`
- License: Apache License 2.0.

The negative content-type length guard, available-byte checks and recursion-depth limit are backport references. The five malformed-input regression fixtures in `MmsPduParserHardeningTest.java` are adapted from the pinned framework test blob above.

## Reproduction links

- [AOSP Messaging PDU directory](https://android.googlesource.com/platform/packages/apps/Messaging/+/40d4bfe70f40a78086f8b40b58dbd2cbf6c0d48e/src/com/android/messaging/mmslib/pdu/)
- [Framework PDU parser at pinned branch](https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/telephony/common/com/google/android/mms/pdu/PduParser.java)
- [Framework parser regression tests](https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/tests/TelephonyCommonTests/src/com/google/android/mms/pdu/PduParserTest.java)
