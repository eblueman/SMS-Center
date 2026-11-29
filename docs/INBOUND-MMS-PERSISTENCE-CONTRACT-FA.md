# قرارداد دامنه‌ای ذخیره‌سازی MMS ورودی

- وضعیت: In Progress؛ قرارداد اولیه پیاده‌سازی شده، بازبینی و اجرای CI لازم است.
- مرتبط: Issue #41، PR #47 / ADR-0014، ADR-0013
- شاخه: feat/inbound-mms-provider-contract

## هدف و مرز

این سند قرارداد بین parser امن MMS و آداپتور Android برای نوشتن در Telephony MMS Provider را تعریف می‌کند. این قرارداد جایگزین Provider نیست و به‌تنهایی دریافت MMS را کامل نمی‌کند.

ورودی Provider Writer باید از نوع ValidatedInboundMms باشد. هیچ raw PDU، GenericPdu، PduPart یا collection کنترل‌نشده‌ای نباید مستقیماً به writer داده شود.

## قرارداد پیاده‌سازی‌شده

در :core:domain و بدون وابستگی Android:

- ValidatedInboundMms: snapshot معتبر یک عملیات ذخیره‌سازی RetrieveConf.
- InboundMmsAddress: آدرس با نقش FROM/TO/CC/BCC.
- InboundMmsPart: metadata بخش با payload باینری کپی‌شده و stream قابل بازگشایی، یا متن inline برای text/plain و application/smil.
- ایجاد message فقط با subscription ID صریح و غیرمنفی مجاز است.
- دقیقاً یک آدرس FROM لازم است.
- لیست‌ها پس از ساخت به‌صورت unmodifiable نگهداری می‌شوند.
- payload باینری ورودی در زمان ساخت کپی می‌شود و آرایهٔ داخلی به caller ارائه نمی‌شود؛ متن و SMIL به‌صورت textContent نگهداری می‌شوند.
- text/plain و application/smil باید از مسیر ستون TEXT ذخیره شوند؛ openStream برای این دو نوع مجاز نیست. سایر MIMEها payload باینری دارند.
- charset و content-disposition هر part حفظ و محدود می‌شوند.
- نام فایل فقط metadata است؛ مسیر یا separator در آن پذیرفته نمی‌شود.

## سقف‌های فعلی قرارداد

| فیلد | حد |
|---|---:|
| تعداد partها | 64 |
| تعداد آدرس‌ها | 32 |
| مجموع payload تمام partها | 8 MiB |
| message size اعلام‌شده | 8 MiB |
| transaction ID | 128 بایت UTF-8 |
| subject | 1,024 کاراکتر |
| آدرس | 512 کاراکتر |
| Content-ID | 256 کاراکتر |
| Content-Location مربوط به part | 2,048 کاراکتر |
| filename metadata | 255 کاراکتر |

این سقف‌ها با ADR-0014 هم‌راستا هستند، اما جایگزین محدودیت‌های carrier، decoder یا parser نیستند. parser باید پیش از allocation و پیش از ساخت این مدل همان سقف‌ها را اعمال کند.

## قراردادهایی که هنوز پیاده‌سازی نشده‌اند

1. Parser adapter باید فقط پس از Issue #48 و PR #49 پذیرفته‌شده، ValidatedInboundMms را بسازد.
2. Content-Location مربوط به دانلود Notification-Ind باید جداگانه با policy سخت‌گیرانهٔ URL در ADR-0014 اعتبارسنجی شود؛ این مدل آن را به URL دانلود تبدیل یا resolve نمی‌کند.
3. MmsMessageWriter باید یک message row بسازد و subscription ID را در همان insert صریح بنویسد.
4. MmsAddressWriter باید فقط address rowهای معتبر را به message ID همان عملیات متصل کند.
5. MmsPartWriter باید part row را از URI بازگشتی Provider ایجاد کند. برای text/plain و application/smil مقدار TEXT را بنویسد؛ برای partهای باینری payload را فقط با ContentResolver.openOutputStream(partItemUri) بنویسد.
6. استفاده از _data، URI-to-path، نام فایل برای ساخت مسیر، File بر اساس ورودی فرستنده و Provider write بدون subscription صریح ممنوع است. AOSP Provider خودش برای part باینری مسیر خصوصی می‌سازد؛ Content-Location خام نباید بدون سیاست basename امن به آن داده شود.
7. چون عملیات Provider تراکنش اتمیک مشترک ندارند، writer باید URI/ID هر row ایجادشده را در یک ledger موقت عملیات ثبت کند و در شکست، cleanup معکوس و best-effort انجام دهد.
8. شکست cleanup باید نتیجهٔ جداگانه و قابل reconciliation باشد؛ موفقیت ناقص نباید به‌عنوان پیام کامل گزارش شود.
9. پیام فقط پس از درج message، address و تمام partها و موفقیت close streamها قابل اعلام به UI است.
10. مسیر unresolved own-number/group-thread باید صریح باقی بماند؛ شمارهٔ خط یا default SIM حدس زده نمی‌شود.

## آزمون‌های افزوده‌شده

- subscription نامعتبر رد می‌شود.
- نبود دقیقاً یک FROM رد می‌شود.
- تعداد part بیش از حد رد می‌شود.
- filename دارای path separator رد می‌شود.
- text/plain و SMIL از payload باینری جدا شده‌اند؛ charset/disposition حفظ می‌شود.
- payload با تغییر آرایهٔ ورودی تغییر نمی‌کند.
- stream هر بار از ابتدا قابل خواندن است.
- collectionهای معتبر از طریق cast قابل تغییر نیستند.
- MIME نامعتبر و control character در address/metadata رد می‌شود.

این تست‌ها فعلاً authored هستند؛ تا اجرای موفق CI، وضعیت آن‌ها Tested نیست.

## دروازهٔ پذیرش بعدی

- اجرای موفق :core:domain:test در CI.
- unit tests برای هر validation boundary و مرز اندازه.
- fake ContentResolver/ContentProvider tests برای ترتیب insert، subscription صریح، stream close و خطا در هر write.
- instrumentation روی API 26–36 با اپ انتخاب‌شده به‌عنوان Default SMS handler.
- بررسی rowهای واقعی MMS/address/part در Provider، dual-SIM و حداقل یک OEM واقعی.
- آزمون process death و cleanup/reconciliation پس از شکست بین هر دو مرحله.
- عدم تغییر Manifest، permission، ROLE_SMS یا مسیر Multipart SMS در این PR.

## وضعیت

- قرارداد دامنه‌ای: Implemented (در شاخهٔ کاری؛ هنوز merge نشده).
- تست‌های واحد: Implemented / Awaiting CI.
- Provider adapter: Planned.
- Compensation و reconciliation: Planned.
- API 26–36 و دستگاه واقعی: Planned.
- پذیرش Issue #41: Blocked تا تکمیل معیارهای انتهابه‌انتها.
