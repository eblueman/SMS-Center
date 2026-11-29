# قرارداد Writer برای Telephony MMS Provider

**وضعیت:** پیاده‌سازی اولیه در PR #51؛ هنوز آزموده یا پذیرفته نشده است  
**دامنه:** ذخیره‌سازی یک پیام ورودی RetrieveConf در Provider رسمی اندروید  
**وابستگی ورودی:** `:core:domain` و `ValidatedInboundMms` از PR #50

## 1. مرز مسئولیت

`AndroidTelephonyMmsProviderWriter` فقط یک ورودی از قبل اعتبارسنجی‌شده را به ساختار MMS در Telephony Provider تبدیل می‌کند. این کلاس مسئول دریافت WAP Push، اعتبارسنجی Notification-Ind، دانلود از اپراتور، تشخیص تکرار پایدار، بازیابی پس از مرگ فرایند یا حل thread نیست.

شناسه thread باید پیش از فراخوانی و بر اساس مجموعه مشارکت‌کنندگان و subscription دقیق حل شده باشد. مقدار نامعتبر یا نامشخص پذیرفته نمی‌شود. شناسه subscription نیز فقط از `ValidatedInboundMms.subscriptionId` گرفته می‌شود؛ هیچ fallback به SIM پیش‌فرض مجاز نیست.

## 2. توالی نوشتن

1. بررسی قابلیت Telephony و اینکه برنامه SMS handler پیش‌فرض فعلی است.
2. درج ردیف والد در `Telephony.Mms.Draft.CONTENT_URI` با نوع PDU برابر RetrieveConf و subscription صریح.
3. استخراج شناسه پیام فقط از URI بازگشتی Provider.
4. درج تمام آدرس‌ها در `content://mms/{messageId}/addr`.
5. درج partها در `content://mms/{messageId}/part` با ترتیب قطعی.
6. برای `text/plain` و `application/smil`، قراردادن متن در ستون `TEXT`.
7. برای partهای باینری، بازکردن stream فقط روی URI همان part که Provider از insert برگردانده است.
8. انتقال ردیف والد به Inbox و تنظیم `READ=0` و `SEEN=0`.
9. بازگرداندن URI والد فقط پس از موفقیت همه مراحل.

## 3. قواعد امنیت داده و مسیر

- ورودی فقط `ValidatedInboundMms` است؛ parser object خام در این لایه پذیرفته نمی‌شود.
- هیچ مقدار sender-controlled به `_data` نوشته نمی‌شود.
- از تبدیل URI به filesystem path، ساخت مسیر از نام فایل، یا ذخیره مستقیم در مسیر قابل‌کنترل توسط فرستنده استفاده نمی‌شود.
- `Content-Location` و `filename` در این نسخه عمداً به Provider منتقل نمی‌شوند؛ هر دو می‌توانند در رفتار نام‌گذاری/پسوند فایل اثر بگذارند و تا تعریف سیاست canonicalization نباید وارد مسیر persistence شوند.
- داده باینری فقط از `InboundMmsPart.openStream()` و به stream URI برگشتی Provider منتقل می‌شود.
- متن پیام، آدرس‌ها، subject، transaction ID و payload نباید log شوند.
- مقدار subscription در ردیف والد اجباری است. ستون subscription در جدول Addr و Part استفاده نمی‌شود.

## 4. مدل شکست و محدودیت اتمیک بودن

Telephony Provider برای درج والد، آدرس‌ها و partها یک تراکنش عمومی و اتمیک در اختیار برنامه قرار نمی‌دهد. درج در Drafts و انتقال به Inbox فقط یک الگوی staging/compensation است، نه تضمین ACID.

| نقطه شکست | رفتار این adapter | نیاز باقی‌مانده |
|---|---|---|
| درج والد ناموفق | خطا؛ هیچ child ایجاد نشده | retry کنترل‌شده توسط orchestrator |
| درج آدرس/part ناموفق | تلاش برای حذف URI والد | ثبت خطای compensation |
| شکست نوشتن stream | تلاش برای حذف والد و childهای Provider-managed | آزمون OEM و پاکسازی orphan |
| شکست promotion به Inbox | تلاش برای حذف والد | reconciliation پایدار |
| مرگ process بعد از درج Draft و قبل از promotion | این کلاس اجرا نمی‌شود و cleanup ندارد | durable operation journal و recovery worker |

بنابراین این adapter به‌تنهایی exactly-once، crash-atomic یا crash-recoverable نیست و نباید قبل از پیاده‌سازی journal پایدار و reconciliation به receiver متصل شود.

## 5. مواردی که عمداً خارج از دامنه مانده‌اند

- WAP_PUSH_DELIVER receiver و Manifest intent filter
- مجوزها و درخواست نقش برنامه SMS پیش‌فرض
- دانلود MMS با SmsManager و callback پایدار
- Notification-Ind validation و سیاست Content-Location
- thread resolution و کشف شماره خط متعلق به subscription
- notification کاربر و unread count
- outgoing MMS، RCS و تغییر در segmentation پیامک

## 6. دروازه پذیرش

این قابلیت تا تحقق همه موارد زیر فقط **Implemented / Awaiting CI** محسوب می‌شود:

- [ ] Build، lint و unit tests موفق روی head دقیق PR
- [ ] تست fake-provider برای ترتیب insertها، mapping آدرس‌ها، مقادیر ContentValues و promotion
- [ ] تست شکست در هر مرحله و اطمینان از compensation
- [ ] تست stream باینری با چند part و اطمینان از استفاده از URI بازگشتی part
- [ ] تست inline text و SMIL بدون stream باینری
- [ ] instrumentation روی API 26 تا 36 برای URIهای child و رفتار Provider
- [ ] تأیید اینکه subscription روی پیام درج می‌شود و fallback به default SIM رخ نمی‌دهد
- [ ] آزمون OEM/carrier و dual-SIM روی دستگاه واقعی
- [ ] durable operation journal، crash recovery و orphan reconciliation
- [ ] بررسی thread ID برای پیام فردی و گروهی، بدون حدس شماره خود کاربر

## 7. منابع پلتفرم

- [Android API: Telephony.Mms](https://developer.android.com/reference/android/provider/Telephony.Mms)
- [Android API: Telephony.Mms.Draft](https://developer.android.com/reference/android/provider/Telephony.Mms.Draft)
- [Android API: Telephony.Mms.Part](https://developer.android.com/reference/android/provider/Telephony.Mms.Part)
- [AOSP: Telephony.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/master/core/java/android/provider/Telephony.java)

این منابع قرارداد API عمومی را مستند می‌کنند؛ رفتار OEM و اپراتور باید با آزمون دستگاه واقعی تأیید شود.
