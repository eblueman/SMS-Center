# ADR-0014 — معماری دریافت پایدار MMS و WAP Push

- وضعیت: Proposed؛ تصمیم parser و قرارداد Content URI تا تکمیل بررسی امنیتی و آزمون دستگاه باز است.
- تاریخ: 2026-11-29
- مرتبط: Issue #41، Issue #38، Issue #40، PR #39 / ADR-0012
- دامنه: دریافت MMS ورودی، دانلود از MMSC، ثبت Notification و RetrieveConf در Telephony Provider، نگهداری partها، ACK و بازیابی.
- خارج از دامنه: ارسال MMS خروجی، RCS، تغییر رفتار ارسال SMS چندبخشی و ثبت نهایی receiver در Manifest.

## 1. هدف و اصول غیرقابل مذاکره

1. دریافت MMS باید از مسیر واقعی WAP Push و MMSC انجام شود؛ وجود receiver یا نمایش یک placeholder به معنی پشتیبانی MMS نیست.
2. subscription دریافتی باید صریح باشد. در هیچ مرحله‌ای از `SmsManager.getDefault()`، default SMS subscription یا SIM پیش‌فرض به‌عنوان fallback استفاده نمی‌شود.
3. Android `SmsManager.downloadMultimediaMessage` برای دانلود استفاده می‌شود؛ برنامه HTTP client یا APN stack اختصاصی نمی‌سازد.
4. Telephony MMS Provider مرجع پیام و attachmentهای MMS است. Room نباید یک نسخهٔ دوم از PDU، متن یا رسانه ایجاد کند.
5. WAP Push PDU، Content-Location، MIME type، headerها و payload همگی ورودی غیرقابل‌اعتمادند.
6. هیچ محتوای پیام، شماره، آدرس MMSC، Content-Location، transaction ID، نام فایل یا PDU خام در log/analytics/crash metadata ثبت نمی‌شود.
7. Receiver فقط دادهٔ Notification را اعتبارسنجی و پایدار می‌کند؛ دانلود شبکه‌ای، parsing کامل RetrieveConf و انتقال رسانه در کار پس‌زمینهٔ قابل بازیابی انجام می‌شود.
8. هیچ‌گونه Manifest/permission/ROLE_SMS eligibility قبل از تکمیل مسیر واقعی WAP Push تا ذخیره‌سازی MMS فعال نمی‌شود.

## 2. بنچمارک نسخه‌محور محصولات

این بررسی، قابلیت مستندشده در صفحات رسمی/تغییرات نسخه را از فرضیهٔ معماری جدا می‌کند. بررسی برای تعیین معیار کیفیت است، نه تقلید UI یا رفتار داخلی.

| محصول و نسخه مشاهده‌شده | قابلیت/شاهد مستند | نکتهٔ مهندسی قابل استفاده |
|---|---|---|
| Textra SMS 4.89 — changelog مورخ 2026-11-13 | پشتیبانی SMS/MMS، گروه MMS و فشرده‌سازی خودکار تصویر/ویدئو در صفحهٔ رسمی Google Play؛ راهنمای Textra به محدودیت carrier و تنظیم Carrier Send Limit اشاره می‌کند | اندازهٔ MMS وابسته به carrier است؛ مقدار 1MB را نباید به‌صورت ثابت در برنامه hardcode کرد |
| Chomp SMS 9.31 — 2026-11-28 | changelog رسمی فقط bug fix را ثبت می‌کند؛ صفحهٔ ویژگی‌ها blacklisting، quick reply و مدیریت گروه را مستند می‌کند | کیفیت MMS باید همراه با رفتارهای پیام‌رسانی و privacy ارزیابی شود؛ changelog به‌تنهایی اثبات‌کنندهٔ جزئیات parser نیست |
| Fossify Messages 1.10.3 — 2026-11-09 | changelog منبع‌باز، پخش‌کنندهٔ صوتی درون‌خطی برای attachmentهای MMS و اصلاح خطاهای حذف SMS/MMS را ثبت می‌کند | رسانه فقط به‌صورت فایل خام کافی نیست؛ نمایش MIME-aware و سازگاری با lifecycle پیام اهمیت دارد |
| Pulse SMS — Help Center مورخ 2026-05-01 و FAQ جاری | نیاز به Default SMS app، استفاده از روش‌های سیستمی Android برای MMS، تنظیم APN و محدودیت اندازه؛ FAQ گزارش می‌کند که نبود acknowledgement می‌تواند به دریافت تکراری MMS منجر شود | استفاده از API سیستم به‌تنهایی کافی نیست؛ ACK پروتکل، retry و deduplication باید بخشی از طراحی و آزمون باشند |

### تفکیک شواهد و فرضیه‌ها

- قابلیت‌های جدول بالا از changelogها/راهنماهای عمومی محصولات استخراج شده‌اند؛ جزئیات داخلی پیاده‌سازی آن‌ها مشاهده نشده است.
- فرضیهٔ محصول: برای کیفیت رقابتی، دریافت باید subscription-aware، مقاوم در برابر redelivery، دارای وضعیت قابل فهم برای کاربر و قادر به نمایش چندین نوع attachment باشد.
- هیچ ادعایی دربارهٔ عملکرد یکسان این محصولات روی همهٔ اپراتورها یا OEMها مطرح نمی‌شود.

## 3. قرارداد ورودی WAP Push

Receiver آینده فقط پیام‌های MMS WAP Push را می‌پذیرد و ورودی را پیش از هر ذخیره‌سازی اعتبارسنجی می‌کند:

- Action باید `Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION` باشد.
- MIME باید دقیقاً `application/vnd.wap.mms-message` باشد.
- `data` باید آرایهٔ بایت غیرخالی و در سقف تعیین‌شده باشد.
- `transactionId`، `pduType` و headerهای WSP باید با قرارداد broadcast و PDU سازگار باشند.
- subscription فقط از extra مستند `subscription` و به‌صورت Long خوانده و range-check می‌شود؛ مقدار ناموجود/نامعتبر به `INVALID_SUBSCRIPTION_ID` تبدیل می‌شود و هرگز default نمی‌گیرد.
- parser باید فقط Notification-Ind را برای مسیر دریافت جدید بپذیرد؛ delivery/read report یا message type ناشناخته نباید به‌عنوان MMS جدید وارد Inbox شود.
- Notification-Ind باید دارای Content-Location معتبر، transaction ID معتبر، expiry قابل تفسیر و message-size غیرمنفی باشد.
- Content-Location ورودی غیرقابل‌اعتماد است. فقط URI مطلق با schemeهای `http` یا `https`، host غیرخالی، بدون user-info و fragment، طول محدود و بدون control character پذیرفته می‌شود. URL به log یا telemetry نمی‌رود.
- Content-Type و پارامترها باید از allowlist/قواعد parser پیروی کنند؛ هیچ MIME ناشناخته‌ای نباید به renderer یا decoder رسانه تحویل شود.

سقف‌های اولیهٔ پیشنهادی برای parser (قابل تغییر فقط با آزمون fixture و threat model):
- Notification PDU: حداکثر 64 KiB.
- Content-Location: حداکثر 2,048 کاراکتر.
- transaction ID: حداکثر 128 بایت.
- RetrieveConf: حداکثر 8 MiB در کل؛ این سقف با پیاده‌سازی AOSP MmsService هم‌راستا است، اما قرارداد عمومی همهٔ OEMها نیست و باید همراه محدودیت carrier بررسی شود.
- تعداد partها: حداکثر 64.
- اندازهٔ هر part و مجموع attachmentها: از سقف کلی و تنظیمات carrier تجاوز نکند.
- تعداد headerها، طول رشته‌ها، عمق/تعداد پارامترها و اندازهٔ charsetها باید bounded باشند؛ هیچ length field مستقیماً به allocation بدون range check تبدیل نمی‌شود.

## 4. Parser و امنیت

### گزینه‌های بررسی‌شده

1. **API داخلی Android مانند `com.google.android.mms.pdu.PduParser`**: رد. این API جزو SDK عمومی نیست و اتکا به reflection یا hidden API در نسخه‌های جدید شکننده و غیرقابل‌قبول است.
2. **کتابخانهٔ `klinker41/android-smsmms`**: برای استفادهٔ مستقیم رد. repository آرشیوشده/غیرفعال است و تاریخچهٔ issueها و وابستگی‌های آن نیازمند audit جداگانه است.
3. **`mms-pdu-manager`**: برای dependency مستقیم رد؛ repository قدیمی و مجوز GPL-3.0 آن با نیازهای انتشار و بررسی مجوز پروژه سازگار فرض نمی‌شود.
4. **پیاده‌سازی parser کامل از صفر**: فعلاً رد؛ دامنهٔ WSP/MMS، charset، multipart، SMIL و سازگاری carrier/OEM گسترده است و ریسک خطای پروتکلی بالایی دارد.
5. **کد parser مستقل AOSP-derived در ماژول جداگانه**: گزینهٔ پیشنهادی برای بررسی بعدی، نه مجوز کپی فوری. منبع دقیق، commit، مجوز، فایل‌های وابسته و patchهای امنیتی باید قبل از ادغام pin و review شوند.

### شرط پذیرش parser

- ماژول مستقل `:core:mms-pdu`؛ بدون وابستگی به UI، شبکه، Telephony Provider یا WorkManager.
- ورودی و خروجی immutable؛ بدون نگهداری global state و بدون cache سراسری قابل‌تغییر.
- فقط نوع‌های موردنیاز فاز دریافت (Notification-Ind و RetrieveConf) در API دامنه‌ای expose شوند.
- parser باید در برابر integer overflow/underflow، lengthهای منفی، allocationهای بزرگ، truncation، charset ناشناخته، multipart count جعلی، duplicate header و nested parameterهای غیرعادی مقاوم باشد.
- تمام طول‌ها پیش از allocation اعتبارسنجی شوند؛ مجموع دادهٔ partها باید با اندازهٔ باقی‌ماندهٔ PDU و سقف کلی سازگار باشد.
- تست fixture معتبر و malformed، property-based/fuzz، regression test برای هر CVE/bug شناخته‌شده و آزمون memory/CPU لازم است.
- AOSP-derived بودن به‌تنهایی تضمین امنیت نیست. Android Security Bulletin نوامبر 2026 دو آسیب‌پذیری Critical از نوع DoS را ثبت کرده است: CVE-2026-58814 در `PduParser.parseContentType` به‌علت integer overflow و CVE-2026-58882 در `WapPushOverSms.decodeWapPdu` به‌علت integer overflow و out-of-bounds read؛ هر دو برای Android 14 تا 17 فهرست شده‌اند. patch level برابر 2026-11-01 یا بالاتر همهٔ موارد این bulletin را پوشش می‌دهد.
- CVE-2026-58882 در decoder سیستمی WAP Push، پیش از تحویل Intent به برنامه رخ می‌دهد و برنامه قادر به patch کردن آن نیست. از APIهای hidden یا کپی `WapPushOverSms` استفاده نمی‌شود؛ آزمون روی دستگاه‌های patch‌شده و ثبت محدودیت سیستم‌عامل الزامی است.
- CVE-2026-58814 نیز در parser سیستمی Android است؛ اگر parser مستقل vendored شود، باید اصلاحات متناظر و regression fixtureها را داشته باشد.
- این CVEها به معنی آسیب‌پذیری تمام نسخه‌های parser یا همهٔ دستگاه‌ها نیستند؛ دامنهٔ نسخه و patch level باید از bulletin و OEM firmware بررسی شود.
- هیچ parserی تا زمانی که revision pin، license notice، dependency audit و fuzz suite آماده نشده، به production اضافه نمی‌شود.

## 5. State machine و دوام

هر Notification-Ind در Telephony MMS Provider یک چرخهٔ عمر مستقل دارد. وضعیت‌های دامنه‌ای پیشنهادی:

- `RECEIVED`: Notification معتبر parse شده و row پایدار است.
- `WAITING_FOR_SUBSCRIPTION`: subscription معتبر در broadcast موجود نیست؛ هیچ SIMی حدس زده نمی‌شود.
- `DOWNLOAD_QUEUED`: کار یکتای دانلود پایدار زمان‌بندی شده است.
- `DOWNLOADING`: درخواست به SmsManager تحویل شده و callback منتظر است.
- `DOWNLOADED`: RetrieveConf معتبر دریافت و تمام partها ذخیره شده‌اند.
- `RETRYABLE_FAILURE`: خطای موقت carrier/network/APN/HTTP/I/O؛ retry محدود و backoffدار.
- `PERMANENT_FAILURE`: PDU نامعتبر، نوع پشتیبانی‌نشده، expiry گذشته، subscription نامعتبر یا خطای دائمی.
- `EXPIRED`: مهلت Notification-Ind گذشته و دانلود دیگر انجام نمی‌شود.

### ترتیب پردازش

1. WAP_PUSH receiver ورودی را validate و Notification-Ind را parse می‌کند.
2. پیام Notification در `Telephony.Mms.Inbox.CONTENT_URI` با message type و headerهای لازم، timestamp، unread/ unseen و subscription صریح درج می‌شود.
3. duplicate reconciliation با ترکیب transaction ID، content-location، timestamp و subscription انجام می‌شود؛ query failure باید fail-closed باشد.
4. پس از موفقیت insert، کار یکتای WorkManager بر اساس شناسهٔ row زمان‌بندی می‌شود. receiver پیش از انجام network/download، کار را به worker تحویل می‌دهد و `PendingResult.finish()` را در تمام مسیرها دقیقاً یک‌بار اجرا می‌کند.
5. worker با SmsManager متصل به subscription صریح، `downloadMultimediaMessage` را فراخوانی می‌کند. دانلود از طریق سیستم و carrier configuration انجام می‌شود؛ هیچ HTTP/APN client اختصاصی ساخته نمی‌شود.
6. نتیجه از PendingIntent صریح و immutable به receiver اختصاصی callback بازمی‌گردد. callback فقط شناسهٔ row و generation/token عملیات را دریافت می‌کند؛ PDU/URL در extras یا log تکرار نمی‌شوند.
7. RetrieveConf با parser امن decode می‌شود؛ نوع PDU، transaction ID، retrieve status، تعداد partها، MIMEها و مجموع byteها اعتبارسنجی می‌شوند.
8. metadata و partها در Telephony MMS Provider ذخیره می‌شوند. دادهٔ هر part با stream به URI همان part نوشته می‌شود؛ هیچ فایل attachment با نام/مسیر کنترل‌شده توسط فرستنده در مسیر عمومی ذخیره نمی‌شود.
9. بعد از ذخیرهٔ موفق، پاسخ پروتکلی مناسب ارسال می‌شود و Notification row به status نهایی به‌روزرسانی می‌شود.
10. فایل موقت PDU پس از تکمیل پایدار و موفق پاک می‌شود. در failure، retention کوتاه و پاک‌سازی قطعی اعمال می‌شود.

### بازیابی process death

- Telephony MMS Provider مرجع state پیام باقی می‌ماند؛ Room نسخهٔ دوم body/PDU/attachment نمی‌سازد.
- WorkManager unique work برای هر notification row از اجرای هم‌زمان duplicate جلوگیری می‌کند.
- هنگام startup و پس از بازیابی connectivity، rowهای Notification با statusهای pending/retryable اسکن و کارهای یتیم دوباره enqueue می‌شوند.
- فایل موقت با شناسهٔ row نام‌گذاری می‌شود، نه نام/مسیر برگرفته از پیام؛ فایل ناقص قبل از retry حذف یا truncate می‌شود.
- crash بعد از insert Notification و قبل از enqueue با reconciliation در startup پوشش داده می‌شود.
- crash بعد از دانلود فایل و قبل از callback/persist باید با تلاش مجدد امن یا parse مجدد فایل موقت بازیابی شود؛ اگر نتیجه مبهم است، پیام duplicate یا attachment ناقص نباید به‌عنوان موفق نمایش داده شود.
- retry محدود است؛ retry نامحدود، حلقهٔ download و مصرف بی‌پایان باتری/داده ممنوع است.

## 6. Subscription و API رسمی

- API دانلود: `SmsManager.downloadMultimediaMessage(context, locationUrl, contentUri, configOverrides, downloadedIntent)`.
- API 31+: `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)`.
- API 26–30: `SmsManager.getSmsManagerForSubscriptionId(subId)`.
- هر دو مسیر فقط با subscription معتبر و فعال که از broadcast/کاربر به‌طور صریح مشخص شده اجرا می‌شوند.
- از `SmsManager.getDefault()` یا `SubscriptionManager.getDefaultSmsSubscriptionId()` برای fallback استفاده نمی‌شود.
- در API 33+، قابلیت `FEATURE_TELEPHONY_MESSAGING` بررسی می‌شود؛ برای API 26–32 نباید یک feature constant جدیدتر به‌عنوان تنها gate استفاده شود. قابلیت واقعی دانلود با آزمون API/OEM و مدیریت خطای رسمی بررسی می‌شود.
- configOverrides به‌صورت پیش‌فرض null می‌ماند تا CarrierConfig سیستم برای همان subscription اعمال شود. APN/MMSC/user-agent ثابت در برنامه hardcode نمی‌شود.
- result codeهای SmsManager به خطاهای دامنه‌ای retryable/permanent نگاشت می‌شوند؛ متن exception، URL و دادهٔ پیام در diagnostic ذخیره نمی‌شود.

## 7. ACK، redelivery و semantics اپراتور

- دریافت موفق MMS فقط با دانلود فایل کامل تمام نمی‌شود؛ Notification-Ind نیازمند پاسخ پروتکلی مناسب است.
- AOSP Messaging پس از دانلود موفق، بسته به حالت دریافت از `M-NotifyResp.ind` با status مناسب یا `M-Acknowledge.ind` استفاده می‌کند؛ در خطای auto-download نیز status deferred را بررسی می‌کند.
- Pulse SMS در FAQ خود دریافت تکراری MMS را در بعضی carrierها به نبود acknowledgement نسبت می‌دهد. این گزارش، شاهدی از ریسک interoperability است، نه تضمین اینکه همهٔ carrierها رفتار یکسان دارند.
- نوع پاسخ و status دقیق باید با نوع Notification، حالت auto/manual و نتیجهٔ RetrieveConf تعیین شود؛ پاسخ قبل از persist کامل و اعتبارسنجی RetrieveConf ارسال نمی‌شود.
- شکست ACK باید به وضعیت قابل مشاهده/قابل retry تبدیل شود؛ نباید به‌عنوان موفقیت کامل ثبت شود.
- تست carrier واقعی برای redelivery پس از نبود ACK، ACK موفق، deferred و duplicate الزامی است.

## 8. ذخیره‌سازی و رسانه

- Notification-Ind و RetrieveConf در Telephony MMS Provider ذخیره می‌شوند؛ partها در `Telephony.Mms.Part.CONTENT_URI` و addressها در مسیر رسمی provider قرار می‌گیرند.
- برای هر part، Content-Type، charset، Content-ID، Content-Location و filename فقط پس از validation ثبت می‌شوند.
- MIMEهای تصویری/صوتی/ویدئویی/متنی/SMIL از هم تفکیک می‌شوند. MIME ناشناخته به renderer خودکار یا decoder native تحویل داده نمی‌شود.
- نام فایل sanitize و فقط به‌عنوان metadata نمایش داده می‌شود؛ path هرگز از filename ساخته نمی‌شود.
- تصاویر/ویدئوها قبل از preview با decoder امن و محدودیت dimension/size خوانده می‌شوند؛ metadata/EXIF حساس به‌صورت پیش‌فرض نمایش یا export نمی‌شود.
- Attachment URIها با URI permission محدود و قابل revoke ارائه می‌شوند؛ provider داخلی برنامه exported=false و grantUriPermissions محدود خواهد داشت.
- PDU موقت و فایل‌های part ناقص در app-private no-backup storage نگهداری و با retention مشخص حذف می‌شوند.
- هیچ attachment به public Downloads/DCIM منتقل نمی‌شود مگر با اقدام صریح کاربر.

## 9. نتیجه‌های خطا و UX

- خطاهای موقت: no data network، APN/MMSC unavailable، HTTP transient، I/O، carrier temporarily unavailable.
- خطاهای دائمی: invalid subscription، unsupported PDU type، malformed PDU، invalid Content-Location، expired notification، oversize payload، unsupported MIME، carrier disabled MMS.
- UI باید وضعیت‌هایی مانند «در انتظار دریافت»، «در حال دریافت»، «نیازمند انتخاب سیم‌کارت»، «دریافت ناموفق—تلاش دوباره» و «منقضی شده» را نمایش دهد؛ متن خطا نباید URL یا اطلاعات شبکه را افشا کند.
- Retry دستی از UI فقط برای پیام دارای state retryable مجاز است و باید از همان subscription صریح استفاده کند.
- notification privacy باید در lock screen قابل تنظیم باشد؛ متن/تصویر MMS به‌طور پیش‌فرض در log یا notification preview غیرمجاز ظاهر نمی‌شود.
- نمایش موفقیت فقط پس از ثبت همهٔ metadata و partهای لازم انجام می‌شود؛ فایل ناقص یا صرفاً دانلودشده، پیام کامل محسوب نمی‌شود.

## 10. معیارهای پذیرش

- [ ] WAP_PUSH_DELIVER با MIME صحیح، format معتبر، extras ناقص/خراب و subscription مشخص/ناموجود آزموده شود.
- [ ] Notification-Ind معتبر، منقضی، malformed، duplicate، دارای Content-Location نامعتبر و message-size غیرعادی آزموده شود.
- [ ] Parser در برابر integer overflow/underflow، length منفی، truncation، allocation بزرگ، part count جعلی و charset ناشناخته fuzz شود.
- [ ] Download با SmsManager روی API 26، 28، 29، 31، 33 و 36 و دست‌کم دو OEM آزموده شود.
- [ ] SIM مشخص، SIM غیرفعال، subscription ناموجود، جابه‌جایی SIM و dual-SIM واقعی آزموده شوند؛ هیچ fallback خودکاری رخ ندهد.
- [ ] APN نامعتبر، MMSC unavailable، داده خاموش، airplane mode، carrier-disabled MMS، timeout، HTTP error و redelivery آزموده شوند.
- [ ] PendingIntent callback پس از process death، duplicate callback، callback دیررس و callback با generation قدیمی آزموده شود.
- [ ] فایل موقت، URI permission، revocation، cleanup، backup exclusion و مسیر traversal آزموده شوند.
- [ ] RetrieveConf تک‌part و چندpart، SMIL، متن UTF-8/charsetهای دیگر، تصویر، صوت، ویدئو و MIME ناشناخته آزموده شوند.
- [ ] Notification row، RetrieveConf row، part row و address row در Telephony Provider با مقادیر درست و بدون duplicate بررسی شوند.
- [ ] M-NotifyResp.ind و M-Acknowledge.ind در سناریوهای موفق/شکست/دریافت دستی/خودکار روی حداقل دو carrier واقعی آزموده شوند.
- [ ] process death در هر مرز بین دریافت، insert، enqueue، download، callback، parse، persist و ACK آزموده شود.
- [ ] هیچ PDU، متن، شماره، URL، APN، attachment bytes یا شناسهٔ قابل ردیابی در log/analytics/crash metadata وجود نداشته باشد.
- [ ] Instrumentation واقعاً اجرا شود؛ skipped یا compile-only PASS نیست.
- [ ] Manifest/permissions/ROLE_SMS فقط در PR eligibility هماهنگ و پس از PASS تمام معیارها تغییر کند.

## 11. تصمیم‌های باز و گیت قبل از پیاده‌سازی

1. انتخاب revision دقیق parser و ثبت license/provenance؛ audit امنیتی و backport اصلاحات لازم.
2. اثبات دسترسی MmsService به `contentUri` خروجی در API 26–36 و OEMهای هدف، بدون provider exported یا grant گسترده.
3. تعیین دقیق result code برای WAP_PUSH_DELIVER و semantics redelivery از AOSP source و دستگاه واقعی.
4. تعیین اینکه Notification row چگونه به RetrieveConf row و partهای Telephony Provider متصل می‌شود و آیا provider OEMها قرارداد یکسانی دارند.
5. اثبات اینکه `SmsManager.downloadMultimediaMessage` در نسخه‌های هدف ACK را خودکار ارسال نمی‌کند/می‌کند؛ سپس پیاده‌سازی ACK بدون ارسال تکراری.
6. تعیین سقف carrier config و hard cap نهایی با شواهد دستگاه و محدودیت storage.
7. تعیین سیاست auto-download در roaming، mobile data disabled، metered network و اندازهٔ بزرگ.
8. تعیین سیاست سازگاری/هشدار برای دستگاه‌های Android 14–17 با security patch level پایین‌تر از 2026-11-01؛ این آسیب‌پذیری‌های سیستمی در اختیار برنامه نیستند.

تا بسته‌شدن این گیت‌ها، هیچ parser یا receiver اجرایی MMS وارد production branch نمی‌شود و Issue #41 در وضعیت In Progress/Blocked باقی می‌ماند.

## منابع Android و AOSP

- Android Security Bulletin — November 2026: https://source.android.com/docs/security/bulletin/2026/2026-11-01/
- CVE-2026-58814 / PduParser integer overflow fix: https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/telephony/common/com/google/android/mms/pdu/PduParser.java
- CVE-2026-58882 / WapPushOverSms decodeWapPdu fix: https://android.googlesource.com/platform/frameworks/opt/telephony/+/735d9672603fa206c4b43cb668c1aa273db70b97
- Additional WAP Push DoS fix/tests: https://android.googlesource.com/platform/frameworks/opt/telephony/+/735d9672603fa206c4b43cb668c1aa273db70b97
- Telephony.Sms.Intents / WAP_PUSH_DELIVER: https://developer.android.com/reference/android/provider/Telephony.Sms.Intents
- SmsManager.downloadMultimediaMessage: https://developer.android.com/reference/android/telephony/SmsManager#downloadMultimediaMessage(android.content.Context,java.lang.String,android.net.Uri,android.os.Bundle,android.app.PendingIntent)
- SmsManager.createForSubscriptionId: https://developer.android.com/reference/android/telephony/SmsManager#createForSubscriptionId(int)
- Telephony.Mms: https://developer.android.com/reference/android/provider/Telephony.Mms
- Telephony.Mms.Part: https://developer.android.com/reference/android/provider/Telephony.Mms.Part
- AOSP MmsService download flow and service-side size bound: https://android.googlesource.com/platform/packages/services/Mms/+/refs/heads/master/src/com/android/mms/service/MmsService.java
- AOSP Messaging download, persistence and M-NotifyResp/M-Acknowledge handling: https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/sms/MmsUtils.java
- AOSP Messaging PDU parser source tree: https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/mmslib/pdu/
- Archived third-party candidate (not approved): https://github.com/klinker41/android-smsmms
- GPL-3.0 candidate (not approved): https://github.com/yasmanillanes/mms-pdu-manager

## بنچمارک نسخه‌ای

- Textra 4.89 changelog: https://inapp.textra.me/changelog
- Chomp 9.31 changelog: https://inapp.chompsms.com/changelog
- Fossify Messages changelog: https://github.com/FossifyOrg/Messages/blob/main/CHANGELOG.md
- Pulse SMS MMS FAQ: https://home.pulsesms.app/faq.html
- Pulse SMS Help Center (2026-05-01): https://support.pulsesms.app/hc/en-us/articles/49854924944155-Pulse-SMS-Help-Center-Guide


## اصلاحیهٔ API رسمی دانلود MMS — 2026-11-29

بازبینی مجدد API reference رسمی `SmsManager` موارد زیر را تثبیت کرد:

- `downloadMultimediaMessage` از API 21 در دسترس است و `contentUri` مقصد نوشتن PDU دانلودشده است.
- مستندات فعلی این API نیاز به `PackageManager.FEATURE_TELEPHONY_MESSAGING` را اعلام می‌کنند و در نبود قابلیت، `UnsupportedOperationException` را مستند کرده‌اند.
- ثابت `FEATURE_TELEPHONY_MESSAGING` از API 33 در SDK قابل ارجاع است. برای minSdk 26 تا API 32، فقط `FEATURE_TELEPHONY` می‌تواند gate اولیه باشد؛ قابلیت واقعی باید با اجرای API و گرفتن `UnsupportedOperationException` به‌صورت fail-closed تشخیص داده شود. وجود `FEATURE_TELEPHONY` به‌تنهایی تضمین MMS نیست.
- overload دارای `messageId` از API 31 در دسترس است؛ در صورت استفاده فقط شناسهٔ row محلی و غیرحساس ارسال شود، نه URL یا دادهٔ پیام.
- مستندات رسمی صراحتاً هشدار می‌دهند که `SmsManager.getDefault()` روی multi-SIM ممکن است subscription مناسبی پیدا نکند؛ این پروژه فقط manager متصل به subscription صریح را مجاز می‌داند.
- خطاهای `MMS_ERROR_INVALID_SUBSCRIPTION_ID`، `MMS_ERROR_INACTIVE_SUBSCRIPTION` و `MMS_ERROR_DATA_DISABLED` از API 33 و `MMS_ERROR_MMS_DISABLED_BY_CARRIER` از API 35 مستند شده‌اند؛ mapping باید بر اساس SDK level انجام شود و هیچ ثابت جدیدتر بدون guard به APIهای قدیمی ارجاع داده نشود.
- `SmsManager.getCarrierConfigValues()` طبق API reference برای استفادهٔ داخلی carrier apps و Telephony framework در نظر گرفته شده است؛ برنامه از آن برای خواندن تنظیمات carrier استفاده نمی‌کند و `configOverrides=null` را به system service می‌سپارد.

منبع: https://developer.android.com/reference/android/telephony/SmsManager


### اصلاحیهٔ منبع و شدت CVEها — 2026-11-29

بررسی مستقیم Android Security Bulletin نوامبر 2026 و patchهای AOSP، موارد زیر را دقیق‌تر می‌کند:

- هر دو CVE-2026-58814 و CVE-2026-58882 در جدول System بولتن رسمی با Severity برابر Critical و نسخه‌های Android 14، 15، 16، 16-qpr2 و 17 فهرست شده‌اند. patch level رسمی این bulletin برابر 2026-11-01 است؛ اشارهٔ قبلی به 2026-11-05 اصلاح شد.
- برای CVE-2026-58814، patch در شاخهٔ `android14-security-release` شرط `length < 0 || length > startPos` را در `PduParser.parseContentType` اضافه می‌کند و تست‌های TelephonyCommonTests را به‌روزرسانی می‌کند.
- برای CVE-2026-58882، commit `735d9672603fa206c4b43cb668c1aa273db70b97` در `WapPushOverSms` دامنهٔ catch را به RuntimeException گسترش می‌دهد تا decode failure باعث crash سرویس تلفنی و باقی‌ماندن poison message در صف نشود. این patch mitigation سیستمی است؛ برنامه نمی‌تواند آن را جایگزین یا backport کند.
- لینک قبلی به ApiDemos نمونهٔ parser بود و منبع canonical patch سیستمی محسوب نمی‌شود؛ لینک آن با فایل واقعی framework parser در شاخهٔ امنیتی جایگزین شد.

منابع دقیق:
- Android Security Bulletin November 2026: https://source.android.com/docs/security/bulletin/2026/2026-11-01/
- Framework PduParser patched source: https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/telephony/common/com/google/android/mms/pdu/PduParser.java
- Framework PduParser regression tests: https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/tests/TelephonyCommonTests/src/com/google/android/mms/pdu/PduParserTest.java
- WapPushOverSms system mitigation commit: https://android.googlesource.com/platform/frameworks/opt/telephony/+/735d9672603fa206c4b43cb668c1aa273db70b97


## بررسی تکمیلی AOSP Messaging برای parser و persistence — 2026-11-29

بررسی کد AOSP Messaging یک مسیر عملی‌تر از نوشتن PduPersister از صفر مشخص کرد:

- ماژول `com.android.messaging.mmslib.pdu` شامل `PduParser`، `PduComposer`، `PduPersister`، `NotificationInd`، `RetrieveConf`، `PduBody` و `PduPart` است. header فایل‌های PduPersister مجوز Apache 2.0 را اعلام می‌کند.
- این package کد application-level در AOSP Messaging است؛ استفاده از نسخهٔ vendored و auditشدهٔ آن با فراخوانی hidden API سیستم یکسان نیست. packageهای framework مانند `com.google.android.mms.pdu` و binderهای داخلی `IMms` همچنان مستقیم/reflective فراخوانی نمی‌شوند.
- `MmsUtils.insertReceivedMmsMessage` در AOSP Messaging نمونهٔ صریحی از `PduPersister.persist(retrieveConf, Mms.Inbox.CONTENT_URI, subId, subPhoneNumber, null)` دارد؛ یعنی subscription ID صریح به persister داده می‌شود. سپس `DATE`، `TRANSACTION_ID` و `EXPIRY` از Notification-Ind روی row ذخیره‌شده update می‌شوند تا deduplication پس از حذف WAP Push نیز ممکن بماند.
- `MmsUtils.sendNotifyResponseForMmsDownload` و `sendAcknowledgeForMmsDownload` نمونه‌های مرجع ساخت/ارسال ACK هستند. این توابع باید به‌عنوان reference protocol review شوند، نه کپی بدون بررسی.
- `MmsService.importMms` داخلی است و از PduParser/PduPersister سیستم استفاده می‌کند؛ برنامه به آن API یا Binder داخلی وابسته نمی‌شود.
- تصمیم اجرایی پیشنهادی اکنون دقیق‌تر است: parser/PDU model از AOSP Messaging با commit ثابت و Apache NOTICE در ماژول مستقل `:core:mms-pdu` ارزیابی شود؛ adapter ذخیره‌سازی مبتنی بر PduPersister در لایهٔ platform جدا بماند. وابستگی‌های اختصاصی Messaging (LogUtil، ParticipantData، UriUtil و غیره) باید حذف یا با abstractionهای کوچک و تست‌پذیر جایگزین شوند.
- قبل از استفاده، `PduParser` باید با patchهای امنیتی Android 2026 تطبیق داده شود؛ هیچ تضمینی نیست که شاخهٔ جاری Messaging همان patchهای framework را به‌صورت خودکار داشته باشد.
- بعد از `PduPersister.persist`، مقادیر `READ=0` و `SEEN=0` و subscription/transaction/expiry باید با update صریح و بررسی تعداد rowهای update شده تثبیت شوند. failure در update باید به‌عنوان persistence failure ثبت شود؛ row ناقص نباید موفق نمایش داده شود.
- source reference:
  - AOSP Messaging PDU classes: https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/mmslib/pdu/
  - AOSP Messaging PduPersister (Apache 2.0 header and explicit subId persist): https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/mmslib/pdu/PduPersister.java
  - AOSP Messaging receive persistence and ACK helpers: https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/sms/MmsUtils.java
  - AOSP MmsService import path (internal reference only): https://android.googlesource.com/platform/packages/services/Mms/+/refs/heads/master/src/com/android/mms/service/MmsService.java

این بررسی parser را برای پیاده‌سازی انتخاب‌پذیر می‌کند، اما تا pin شدن commit، بررسی license/dependency، audit CVE، fuzz و تست Telephony Provider، این گزینه هنوز Approved نیست.


### اصلاحیهٔ API 36: MmsManager سیستمی hidden است — 2026-11-29

بازبینی SDK surface و source نشان داد `android.telephony.MmsManager` در source framework دارای annotation `@hide` است؛ بنابراین حتی اگر framework آن را به‌عنوان system service ارائه کند، برنامهٔ third-party مجاز به فراخوانی مستقیم یا reflection آن نیست.

تصمیم اجرایی:
- مسیر مجاز برنامه همچنان API عمومی `SmsManager.downloadMultimediaMessage` است؛ این متد در API 36 deprecated شده و framework آن را به MmsManager داخلی delegate می‌کند، اما تا وقتی جایگزین public SDK وجود ندارد، استفاده از API عمومی deprecated بهتر از hidden API است.
- API 31+: `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)`.
- API 26–30: `SmsManager.getSmsManagerForSubscriptionId(subId)`.
- هیچ فراخوانی مستقیم به `Context.MMS_SERVICE`، `android.telephony.MmsManager`، `IMms`، `ServiceManager` یا reflection مجاز نیست.
- overload دارای `messageId` از API 31 در public SmsManager موجود است؛ فقط شناسهٔ row محلی و غیرحساس به آن داده می‌شود.
- feature gate همان قرارداد بخش 6 است: API 33+ از `FEATURE_TELEPHONY_MESSAGING` استفاده می‌کند؛ API 26–32 از `FEATURE_TELEPHONY` فقط به‌عنوان gate اولیه استفاده کرده و `UnsupportedOperationException` را fail-closed مدیریت می‌کند.

منابع:
- Public SmsManager API و deprecation: https://developer.android.com/reference/android/telephony/SmsManager
- Framework MmsManager با annotation `@hide`: https://android.googlesource.com/platform/frameworks/base/+/main/mms/java/android/telephony/MmsManager.java
- API diff مربوط به MmsManager در framework: https://android.googlesource.com/platform/frameworks/base/%2B/adb9ce4ffe87c91cd0cc35ac1d30bc17ce316661%5E2..adb9ce4ffe87c91cd0cc35ac1d30bc17ce316661/


## نتیجهٔ audit اولیهٔ کد AOSP Messaging — Issue #48

بررسی ایستا روی sourceهای AOSP Messaging نشان داد candidate بدون تغییر برای استفادهٔ مستقیم امن نیست:

- `PduParser` دو field قابل‌تغییر static به نام‌های `mTypeParam` و `mStartParam` دارد؛ اجرای هم‌زمان چند parser می‌تواند state دو پیام را با هم مخلوط کند.
- تعداد partها و طول header/data از PDU خوانده می‌شوند. مسیر `new byte[dataLength]` پس از parse یک unsigned length، سقف سخت برنامه‌ای برای هر part/کل پیام ندارد؛ قبل از تبدیل به Int یا allocation باید count، per-part و aggregate size محدود شوند.
- برخی guardها فقط Java `assert` هستند؛ در build عادی production نباید به آن‌ها اتکا کرد.
- `Log.v` در parser مقدارهای decoded header، متن و Content-Type را log می‌کند؛ این با سیاست privacy پروژه ناسازگار است و باید حذف شود.
- `PduPersister` از singleton و global `PduCache` استفاده می‌کند و cache را با synchronized مدیریت می‌کند؛ همچنین URI/path conversion برای schemeهای content/file/http و cleanup DRM باید audit شود.
- `PduPersister.persist` در API 22+ مقدار `subId` صریح را در `Telephony.Mms.SUBSCRIPTION_ID` قرار می‌دهد؛ مسیر قدیمی‌تر از `DEFAULT_SELF_SUB_ID` استفاده می‌کند، اما minSdk پروژه 26 است. بااین‌حال هر fallback باید در نسخهٔ vendored حذف و با تست اثبات شود.
- AOSP-specific helperها مانند `SqliteWrapper`، `ParticipantData` و `OsUtil` باید جایگزین یا محدود شوند؛ انتقال کورکورانهٔ کل package مجاز نیست.
- source blobهای بررسی‌شده در زمان audit: PduParser `e392fb...`، PduPersister `436867...`، MmsUtils `32f061...` و MmsFileProvider `eb498029...`. این hashها شناسهٔ محتوای فایل‌اند، نه commit pin نهایی.

جزئیات و معیارهای hardening در Issue #48 آمده است: https://github.com/eblueman/SMS-Center/issues/48

نتیجه: AOSP Messaging همچنان بهترین candidate برای بررسی است، اما parser و persister آن **برای vendor کردن یا استفادهٔ production تأیید نشده‌اند**. Issue #48 باید قبل از شروع پیاده‌سازی کامل #41 بسته شود.


## بررسی Content URI دانلود بر اساس AOSP Messaging — 2026-11-29

AOSP Messaging مسیر عملی و محدودتری برای `contentUri` نشان می‌دهد:

- `MmsFileProvider` به‌صورت app-private با `android:exported=false` و `android:grantUriPermissions=true` ثبت شده است.
- فایل خام MMS در یک مسیر private با نام تولیدشده توسط برنامه ساخته می‌شود؛ `getFile(path)` مسیر canonical را با directory پایه مقایسه می‌کند تا path traversal ممکن نباشد.
- `MmsSender` از `MmsFileProvider.buildRawMmsUri()` استفاده می‌کند و آن را به wrapper دانلود می‌دهد؛ این الگو نیازی به exported provider یا grant گسترده به packageهای ثابت OEM ندارد.
- wrapper قدیمی AOSP `androidx.appcompat.mms.MmsManager` دارای `DEFAULT_SUB_ID=-1` و مسیر legacy با hidden API است؛ این wrapper به‌صورت کامل vendor نمی‌شود. برنامه مستقیماً API عمومی SmsManager را با subId صریح فراخوانی می‌کند.
- تصمیم پیشنهادی: provider اختصاصی app-private، `exported=false`، `grantUriPermissions=true`، URI opaque، فایل در `noBackupFilesDir` و cleanup صریح. نام/مسیر از sender، filename یا content-location ساخته نمی‌شود.
- AOSP pattern نشان می‌دهد API عمومی SmsManager با FileProvider app-private قابل استفاده است؛ بااین‌حال دسترسی نوشتن MmsService و lifecycle URI باید روی API 26–36 و OEMهای هدف instrumentation شود. تا آن زمان این تصمیم Proposed باقی می‌ماند.

منابع:
- AOSP Messaging MmsFileProvider: https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/datamodel/MmsFileProvider.java
- AOSP Messaging manifest provider declaration: https://android.googlesource.com/platform/packages/apps/Messaging/+/d755ff51da45d8458177136fdefbdb91db1c7777/AndroidManifest.xml
- AOSP Messaging MmsSender: https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/sms/MmsSender.java
- AOSP compatibility wrapper (reference only; not approved for vendor): https://android.googlesource.com/platform/packages/apps/Messaging/+/master/src/android/support/v7/mms/MmsManager.java


## مقایسهٔ parser نسخهٔ framework با AOSP Messaging — 2026-11-29

برای backport امنیتی، source parser در `frameworks/base/telephony/common/com/google/android/mms/pdu/PduParser.java` از شاخهٔ `android14-security-release` نیز بررسی شد:

- نسخهٔ framework دارای guard صریح `length < 0 || length > startPos` برای CVE-2026-58814 است.
- این نسخه recursion depth را با پارامتر `depth` و `MAX_PARSING_DEPTH` محدود می‌کند.
- قبل از allocation، `dataLength` را با `ByteArrayInputStream.available()` مقایسه می‌کند.
- بااین‌حال همچنان static mutable fieldهای `mTypeParam` و `mStartParam` دارد و برای تعداد partها/مجموع byteها سقف محصولی کافی ندارد؛ بنابراین این نسخه نیز بدون hardening کامل قابل vendor نیست.
- راهبرد فعلی: PDU model و persister از AOSP Messaging به‌عنوان candidate سازگار با subId صریح بررسی شوند؛ guardهای امنیتی framework parser به‌عنوان مرجع backport به parser انتخابی اعمال شوند. سازگاری API بین دو source tree باید با compile و fixture tests اثبات شود.
- هیچ‌یک از sourceها صرفاً به‌دلیل AOSP بودن، بدون pin، license review، حذف logها، تبدیل static state به instance state، hard limit و fuzz test پذیرفته نمی‌شوند.

منبع patch‌شدهٔ framework:
https://android.googlesource.com/platform/frameworks/base/+/android14-security-release/telephony/common/com/google/android/mms/pdu/PduParser.java


## وضعیت پیاده‌سازی parser candidate — PR #49

برای جلوگیری از توقف در سطح طراحی، یک module کاملاً جداگانه در PR #49 ساخته شده است:
https://github.com/eblueman/SMS-Center/pull/49

این module هنوز به app متصل نیست و فقط candidate آزمایشی parser است. محدودیت‌های فعلی:
- حداکثر PDU: 8 MiB
- حداکثر part: 64
- حداکثر header هر part: 64 KiB
- حداکثر دادهٔ هر part و مجموع دادهٔ decodeشده: 8 MiB
- حداکثر top-level header: 128
- حداکثر header field در هر part: 64
- حداکثر content-type parameter: 32
- حداکثر WAP string: 4 KiB
- حداکثر عمق multipart تو در تو: 4

state قابل‌تغییر parser از static به instance تبدیل شده، logهای parser به no-op تبدیل شده‌اند، guard منفی/بازهٔ طول و recursion از framework parser backport شده و ورودی malformed در مرز parser به نتیجهٔ null تبدیل می‌شود. آزمون‌های instrumentation برای Notification-Ind، multipart، حد part، رشتهٔ بیش‌ازحد و corpus تصادفی اضافه شده‌اند.

وضعیت: In Progress. تا زمانی که CI و آزمون API 26–36، fuzzing گسترده، بررسی کامل URI/persister و تست واقعی provider تمام نشده، این parser پذیرفته‌شده یا production-ready نیست.


## Telephony MMS Provider writer — source audit and constraints

بررسی کد AOSP `platform/packages/providers/TelephonyProvider/MmsProvider.java` نشان می‌دهد:
- اگر `sub_id` در مقادیر insert پیام وجود نداشته باشد، provider از `getDefaultSmsSubscriptionId()` استفاده می‌کند. بنابراین در تمام عملیات پیام MMS باید subscription معتبر و صریح ارسال شود؛ حذف این فیلد یا fallback ممنوع است.
- اگر `thread_id` مشخص نشده باشد، provider تنها در صورت وجود ستون `address` می‌تواند thread را ایجاد کند. برای group MMS باید مجموعهٔ شرکت‌کنندگان و حذف شمارهٔ خود دستگاه به‌صورت قابل اتکا حل شود؛ استفاده از sender-only یا حدس شمارهٔ خود دستگاه پذیرفته نیست.
- درج part از مسیر `content://mms/{messageId}/part` انجام می‌شود. provider مسیر فایل را در فضای خصوصی خودش ایجاد می‌کند و `openFile` مسیر canonical را کنترل می‌کند. نوشتن مستقیم ستون داخلی `_data` یا تبدیل URI به مسیر فایل ممنوع است.
- برای دادهٔ باینری باید پس از insert ردیف part، از `ContentResolver.openOutputStream(partUri)` استفاده شود؛ برای text/plain و application/smil، ستون `text` مسیر متنی provider است.
- provider برای نام فایل از basename مقدار Content-Location استفاده می‌کند. در writer باید نام فایل تولیدشدهٔ امن استفاده شود؛ اگر حفظ Content-Location اصلی لازم باشد، تنها پس از ایجاد فایل و با آزمون سازگاری provider می‌توان metadata را به‌روزرسانی کرد.
- درج message، part، address و نوشتن stream یک تراکنش اتمیک واحد نیست. طراحی باید staging/compensation و redelivery reconciliation داشته باشد و ادعای exactly-once نکند.

### تصمیم موقت
`PduPersister` از AOSP Messaging مستقیماً port نمی‌شود؛ به‌دلیل استفاده از URI-to-`_data` conversion، cache سراسری، helperهای اختصاصی اپ و lifecycle پیچیده. writer محدود و مبتنی بر public `Telephony.Mms` APIs طراحی خواهد شد. اجرای آن تا تعیین سیاست group-thread و آزمون روی API 26–36 و دستگاه واقعی متوقف نمی‌شود، اما پذیرش نهایی تا حل thread و provider failure/recovery باقی می‌ماند.

منابع بررسی‌شده:
- [AOSP TelephonyProvider MmsProvider.java](https://android.googlesource.com/platform/packages/providers/TelephonyProvider/+/refs/heads/main/src/com/android/providers/telephony/MmsProvider.java)
- [Android Telephony.Mms API](https://developer.android.com/reference/android/provider/Telephony.Mms)
- [Android Telephony.Threads API](https://developer.android.com/reference/android/provider/Telephony.Threads)


### حل موقت برای تشخیص شمارهٔ خود SIM در group MMS

بررسی Android API reference نشان می‌دهد:
- `TelephonyManager.createForSubscriptionId(subId).getLine1Number()` مسیر عمومی و subscription-scoped است و مستندات صراحتاً دسترسی Default SMS app را مجاز می‌دانند؛ مقدار ممکن است `null` باشد. این API از سطح 33 deprecated شده، اما برای سازگاری API 26–36 می‌تواند adapter موقت باشد.
- `SubscriptionManager.getPhoneNumber(subId)` از API 33 موجود است، اما به `READ_PHONE_NUMBERS` یا carrier privilege نیاز دارد؛ صرفاً برای thread calculation این مجوز را اضافه نمی‌کنیم.
- شماره فقط برای حذف شمارهٔ خود از مجموعهٔ اعضای thread استفاده می‌شود؛ در log، analytics یا backup قرار نمی‌گیرد.
- اگر شماره برای subscription موجود نباشد، هیچ شماره‌ای حدس زده نمی‌شود و از default subscription استفاده نمی‌شود. group-thread resolution باید با وضعیت صریح `UNRESOLVED` یا مقدار محلی تأییدشدهٔ کاربر مدیریت شود؛ این مورد تا آزمون دستگاهی باز می‌ماند.

منابع:
- [TelephonyManager.getLine1Number](https://developer.android.com/reference/android/telephony/TelephonyManager#getLine1Number())
- [SubscriptionManager.getPhoneNumber](https://developer.android.com/reference/android/telephony/SubscriptionManager#getPhoneNumber(int))


## MMS download execution and recovery

طبق Android API و CDD، دانلود MMS باید از مسیر عمومی `SmsManager.downloadMultimediaMessage()` انجام شود؛ استفاده از HTTP client مستقل یا API مخفی مجاز نیست. API رسمی:
- API 26–30: `SmsManager.getSmsManagerForSubscriptionId(subId)`
- API 31–36: `context.getSystemService(SmsManager.class).createForSubscriptionId(subId)`
- هر دو مسیر فقط با subscription معتبر استخراج‌شده از WAP Push اجرا می‌شوند. `SmsManager.getDefault()` و fallback به default subscription ممنوع است.
- overload دارای `messageId` از API 31 قابل استفاده است؛ شناسه باید opaque و غیرحساس باشد.
- callback result code به `Activity.RESULT_OK` و خطاهای `MMS_ERROR_*` نگاشت می‌شود. `MMS_ERROR_RETRY` به‌معنای امکان retry است، نه مجوز retry خودکار؛ retry شبکه فقط با اقدام کاربر انجام می‌شود.

### خروجی دانلود و URI provider
- خروجی PDU در فایل app-private زیر `filesDir/mms-downloads/{random-id}.pdu` نگهداری می‌شود؛ نه در external storage و نه در Telephony Provider به‌عنوان raw PDU.
- یک `MmsDownloadProvider` محدود با `exported=false` و `grantUriPermissions=true` فقط یک path segment با شناسهٔ تصادفی را می‌پذیرد. `openFile` فقط modeهای موردنیاز را مجاز می‌کند و canonical-path containment را بررسی می‌کند؛ query/insert/update/delete پشتیبانی نمی‌شوند.
- الگوی provider از نمونهٔ AOSP `MmsFileProvider` الهام می‌گیرد، اما path traversal و پذیرش path دلخواه آن نمونه را ندارد.
- `PendingIntent` به receiver صریح و operation ID یکتا متصل می‌شود؛ URL یا محتوای پیام در intent قرار نمی‌گیرد. Immutable بودن آن ترجیح دارد و نتیجه از result code خوانده می‌شود؛ نیاز به mutable extras فقط در صورت اثبات در آزمون دستگاهی پذیرفته می‌شود.

### دوام و process death
- پیش از فراخوانی SmsManager، رکورد durable `MmsDownloadOperation` با subId، operation ID، content-location و فایل خروجی ثبت می‌شود.
- callback receiver فقط نتیجه را ثبت و کار پردازش را به unique durable work واگذار می‌کند؛ parsing و Telephony Provider write در worker انجام می‌شود.
- در startup، operationهای نیمه‌تمام و فایل‌های خروجی موجود reconcile می‌شوند تا مرگ فرایند بین callback و enqueue باعث از دست رفتن دائمی دانلود نشود.
- Worker فقط فایل دانلودشده را parse/persist می‌کند؛ شبکه را دوباره فراخوانی نمی‌کند. شکست مبهم به وضعیت قابل reconciliation می‌رود، نه retry خودکار.
- فایل خام پس از persistence موفق یا انقضای سیاست نگهداری پاک می‌شود؛ فایل و URL در log یا crash metadata ظاهر نمی‌شوند.

### مراجع
- [SmsManager.downloadMultimediaMessage](https://developer.android.com/reference/android/telephony/SmsManager#downloadMultimediaMessage(android.content.Context,java.lang.String,android.net.Uri,android.os.Bundle,android.app.PendingIntent))
- [Android Compatibility Definition — telephony messaging](https://source.android.com/docs/compatibility/17/android-17-cdd#7_4_1_telephony)
- [AOSP API demo MmsFileProvider pattern](https://github.com/THEONE10211024/ApiDemos/blob/master/app/src/main/java/com/example/android/apis/os/MmsFileProvider.java)


### Provider writer transaction strategy (candidate)

برای کاهش نمایش پیام ناقص، writer پیشنهادی:
1. پیش از دانلود، `MmsDownloadOperation` را با شناسهٔ opaque و subscription صریح ثبت می‌کند.
2. پس از دانلود موفق، PDU را parse و همهٔ metadata/partها را validate می‌کند.
3. یک ردیف staging در `Mms.Drafts.CONTENT_URI` ایجاد می‌کند؛ `READ/SEEN` تا پایان persistence در حالت staging می‌مانند.
4. part و address rowها را با URIهای child مربوط به همان message ID درج می‌کند؛ دادهٔ binary فقط از stream مربوط به part URI نوشته می‌شود.
5. پس از موفقیت همهٔ part/addressها، ردیف message به Inbox منتقل و `READ=0, SEEN=0` می‌شود؛ سپس UI notification منتشر می‌شود.
6. اگر هر مرحله شکست بخورد، cleanup جبرانی برای part/address/message انجام می‌شود. اگر cleanup هم شکست بخورد، operation در وضعیت قابل reconciliation باقی می‌ماند.
7. پس از restart، operationهای نیمه‌تمام با query روی `MESSAGE_ID`, `TRANSACTION_ID`, `CONTENT_LOCATION` و `SUBSCRIPTION_ID` بررسی می‌شوند. هیچ تضمین exactly-once ادعا نمی‌شود.

این طرح هنوز باید با نسخه‌های واقعی TelephonyProvider روی API 26–36 آزمایش شود؛ پشتیبانی update از `MESSAGE_BOX`، cascade delete و notify timing در همهٔ OEMها اثبات نشده است. اگر staging از Drafts به Inbox قابل اتکا نباشد، مسیر جایگزین باید قبل از پیاده‌سازی انتخاب شود.


### AOSP TelephonyProvider source audit — 2026-11-29

The current public API reference and AOSP TelephonyProvider source were checked to refine the candidate writer contract:

- Telephony.Mms.Part.CONTENT_URI is documented from API 29; getPartUriForMessage(String) is documented from API 30. Since minSdk is 26, API 26–28 must use the documented URI pattern built from Telephony.Mms.CONTENT_URI and the message ID; API 30+ may use the public helper. API 29 may use Part.CONTENT_URI plus the part path.
- Address insertion URI is content://mms/{messageId}/addr. AOSP MmsProvider assigns Addr.MSG_ID from the URI path; the app must not independently set a caller-controlled foreign key.
- Part insertion URI is content://mms/{messageId}/part. AOSP assigns Part.MSG_ID from the URI path and returns the part-item URI content://mms/part/{partId}. Binary output is opened on the returned item URI, not the collection URI.
- AOSP handles text/plain and application/smil as inline data in Telephony.Mms.Part.TEXT; those types must not use _data or openOutputStream. Other supported MIME parts are Provider-managed binary files.
- For binary parts without _data, AOSP MmsProvider allocates the file inside its private parts directory. It derives an optional filename suffix from the basename of Content-Location. The app must never provide _data, construct a filesystem path, query _data, or perform URI-to-path conversion. Raw sender Content-Location must not be allowed to influence app-created paths; the adapter must either omit the optional column or pass only a separately validated basename if device compatibility requires it.
- openFile is accepted for a part-item URI and AOSP checks the canonical path is under its own parts directory. The app must use ContentResolver streams and leave path creation, containment and file lifecycle to the Provider.
- AOSP MmsProvider reads the message subscription ID from Telephony.Sms.SUBSCRIPTION_ID; when omitted, it calls SmsManager.getDefaultSmsSubscriptionId() and may insert that fallback. The message/PDU insert must always carry the explicit incoming subId. The AOSP MMS Addr/Part subscription ID fields are hidden and must not be used by this app.
- AOSP inserts address/part rows with no Provider-level transaction spanning the PDU, addresses and parts. Staging and compensation remain required; runtime behavior must be checked across API 26–36 and OEM Provider implementations.

References:
- https://developer.android.com/reference/android/provider/Telephony.Mms
- https://developer.android.com/reference/android/provider/Telephony.Mms.Part
- https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/provider/Telephony.java
- https://android.googlesource.com/platform/packages/providers/TelephonyProvider/+/master/src/com/android/providers/telephony/MmsProvider.java

This is a source audit, not API 26–36 instrumentation or OEM/carrier acceptance. It does not authorize production Manifest registration or Default SMS role requests.
