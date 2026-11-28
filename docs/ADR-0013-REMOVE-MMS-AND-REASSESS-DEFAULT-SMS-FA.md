# ADR-0013 — حذف MMS از دامنه محصول و بازنگری معماری Default SMS

- وضعیت: Accepted (تصمیم دامنه محصول؛ پیامدهای پلتفرمی نیازمند طراحی تکمیلی)
- تاریخ: 2026-11-28
- مالک تصمیم: Product
- مرتبط: ADR-0012 (Superseded)، PR #39، Issues #37، #38، #40، #41، #42
- دامنه: محصول، معماری Android، مجوزها و انتشار؛ بدون تغییر کد اجرایی یا Manifest

## زمینه

در baseline اولیه، ارسال/دریافت MMS و مدیریت پیوست‌ها در دامنه محصول و در طرح معماری دریافت ورودی قرار گرفته بود. پس از بازبینی اولویت محصول، تصمیم گرفته شد SMS-Center قابلیت MMS نداشته باشد. این تصمیم حذف موقت یا Coming Soon نیست؛ MMS از محدوده محصول خارج است و برنامه نباید برای ارسال، دریافت، دانلود، نمایش، ذخیره یا مدیریت رسانه‌های MMS توسعه یابد.

## تصمیم‌های قطعی محصول

1. SMS-Center یک محصول SMS-only است؛ پشتیبانی MMS در roadmap فعال یا آتی محصول قرار ندارد.
2. هرگونه قابلیت ارسال/دریافت MMS، WAP Push/MMS retrieval، MMSC/APN management، MMS media/parts، media viewer و تنظیمات MMS خارج از دامنه است.
3. ارسال متن بلند باید فقط از مسیر Multipart SMS انجام شود؛ تقسیم با `SmsManager.divideMessage()` و ارسال با `sendMultipartTextMessage()`. تبدیل خودکار، fallback یا dispatch از مسیر MMS ممنوع است.
4. مستندات طراحی و پیاده‌سازی MMS که دیگر مبنای کار نیستند، بدون حذف سابقه در `docs/archive/mms/` نگهداری می‌شوند. لینک‌های قدیمی به ADR-0012 به یک فایل راهنما هدایت می‌شوند.
5. هیچ permission، receiver، intent-filter، سرویس، dependency یا UI مختص MMS/WAP Push نباید برای پشتیبانی قابلیت MMS به محصول افزوده شود.
6. مستندات جاری، README، issueها و معیارهای پذیرش باید MMS را خارج از دامنه اعلام کنند؛ عبارت Coming Soon نباید استفاده شود.

## پیامد مهم Android — ROLE_SMS

مستندات رسمی Android برای احراز صلاحیت Default SMS handler، علاوه بر مسیر SMS، مؤلفه دریافت `WAP_PUSH_DELIVER` با MIME مربوط به MMS و permission محافظتی مربوط را نیز در قرارداد role ذکر می‌کنند. بنابراین حذف MMS با هدف داشتن Default SMS role تعارض پلتفرمی ایجاد می‌کند.

بر این اساس:

- افزودن receiver صوری، no-op یا stub برای `WAP_PUSH_DELIVER` صرفاً به‌منظور عبور از eligibility ممنوع است.
- تا زمانی که مسیر محصولی سازگار با تصمیم SMS-only و سیاست رسمی Android/Google Play اثبات نشده، نباید ادعا شود برنامه واجد شرایط ROLE_SMS است یا onboarding این نقش نمایش داده شود.
- دریافت مستقیم SMS از مسیر `SMS_DELIVER`، نوشتن در Telephony Provider، حذف واقعی پیام، و مجوزهای محدودشده ممکن است به Default SMS role وابسته باشند؛ این قابلیت‌ها تا تعیین مسیر معتبر، Blocked هستند.
- ارسال مستقیم با `SEND_SMS` نیز باید از نظر مجوز، نقش، سیاست Google Play و امکان توزیع مجدداً بررسی شود. وجود کد SmsManager یا موفقیت build، مجازبودن انتشار را اثبات نمی‌کند.
- گزینه‌های جایگزین مانند بازکردن برنامه SMS پیش‌فرض سیستم با `ACTION_SENDTO`، یا محدودکردن محصول به قابلیت‌هایی که بدون نقش مجاز و قابل انتشارند، باید در ADR جداگانه با ارزیابی UX، حریم خصوصی، قابلیت فیلتر/حذف و سیاست انتشار مقایسه شوند. هیچ گزینه‌ای بدون شواهد رسمی و آزمون پذیرفته نیست.

## اثر بر کارهای جاری

| مورد | تصمیم/وضعیت |
|---|---|
| Issue #41 — دریافت MMS/WAP Push | بستن با دلیل not planned؛ قابلیت از محصول حذف شده است |
| Issue #38 — زیرساخت Default SMS | باز می‌ماند اما Blocked تا تعیین معماری سازگار با SMS-only |
| Issue #42 — ROLE_SMS lifecycle | Blocked؛ نباید role prompt یا WAP Push stub اضافه شود |
| Issue #40 — دریافت پایدار SMS | Blocked تا اثبات مسیر مجاز دریافت و persistence بدون قابلیت MMS |
| Issue #37 — ارسال Multipart SMS در UI | Blocked تا تعیین تکلیف مجوز/نقش و سیاست توزیع برای ارسال مستقیم |
| PR #39 / ADR-0012 | تصمیم قبلی Superseded؛ تاریخچه در archive نگهداری می‌شود |

## الزامات پاکسازی دامنه

- نام MMS Manager از معماری فعال حذف شود.
- تنظیمات و صفحات MMS از فهرست UI فعال حذف شوند.
- مراحل توسعه و تست نباید شامل قابلیت MMS باشند.
- آزمون متن بلند باید اثبات کند همه قطعات از مسیر SMS ارسال می‌شوند و هیچ fallback چندرسانه‌ای رخ نمی‌دهد.
- مستندات بایگانی‌شده نباید در README یا roadmap به‌عنوان قابلیت برنامه معرفی شوند.
- هر dependency یا permission فقط پس از بررسی استفاده واقعی و توجیه فنی نگه داشته شود؛ پاکسازی Manifest/کد فقط در PR اجرایی مستقل و پس از بررسی کامل انجام می‌شود.

## معیار پذیرش این تصمیم مستنداتی

- [ ] README و سند مدیریت دانش، محصول را SMS-only معرفی کنند.
- [ ] قابلیت MMS از فهرست قابلیت‌ها، معماری فعال، صفحات UI، مراحل توسعه و آزمون‌های فعال حذف شود.
- [ ] ADR-0012 و مستندات تاریخی MMS در مسیر archive حفظ شوند.
- [ ] Issue #41 با not_planned بسته شود و Issueهای وابسته با وضعیت Blocked به‌روزرسانی شوند.
- [ ] هیچ تغییر اجرایی، Manifest یا permission در این تغییر مستنداتی اعمال نشده باشد.
- [ ] یک ADR بعدی، گزینه‌های معماری ارسال/دریافت SMS بدون MMS را با بررسی رسمی Android و Google Play تعیین کند.

## منابع

- Android Telephony / Creating an SMS app: https://developer.android.com/reference/android/provider/Telephony
- Android RoleManager: https://developer.android.com/reference/android/app/role/RoleManager
- Android default handlers and permissions: https://developer.android.com/guide/topics/permissions/default-handlers
- Google Play SMS and Call Log permissions policy: https://support.google.com/googleplay/android-developer/answer/10208820

## یادداشت وضعیت

این ADR یک تصمیم دامنه و ثبت پیامد معماری است، نه اثبات امکان‌پذیری کامل محصول SMS-only در قالب Default SMS app. تا زمان تکمیل بررسی معماری و آزمون‌های لازم، هیچ‌یک از قابلیت‌های وابسته به role یا مجوزهای محدودشده Tested یا Accepted محسوب نمی‌شوند.
