# دفتر ثبت فعالیت پروژه (Project Activity Log)

> وضعیت سند: فعال  
> منطقه زمانی ثبت: UTC  
> مرجع شواهد: تاریخچه Git، GitHub Issues، Pull Requests، نتایج CI و گزارش‌های آزمون  
> دامنه: تصمیم‌ها و پیشرفت چرخه عمر توسعه؛ نه رخدادهای زمان اجرای برنامه

## 1. هدف و اصول ثبت

این دفتر، خط زمانی فشرده و قابل ممیزی از فعالیت‌های مهم پروژه SMS-Center است. تاریخچه Git و رویدادهای بومی GitHub (Issue، PR، Review، Commit، Workflow و Release) شواهد اصلی و تغییرناپذیر محسوب می‌شوند؛ این سند فقط نمایه و خلاصه مدیریتی آن شواهد است و جایگزین آن‌ها نیست.

اصول:
- هر تغییر مهم باید به Issue، PR، commit، ADR، اجرای CI یا گزارش آزمون قابل ارجاع باشد.
- وضعیت‌های `PLANNED`، `IN_PROGRESS`، `IMPLEMENTED`، `TESTED`، `ACCEPTED` و `BLOCKED` از هم تفکیک شوند.
- «مستند شد» به معنی «پیاده‌سازی شد» نیست؛ «Build/CI تعریف شد» به معنی «Build/CI موفق بود» نیست.
- آزمون فقط با نتیجه ثبت‌شده و قابل ردیابی `TESTED` محسوب می‌شود؛ پذیرش نیازمند معیارهای پذیرش و شواهد مربوط است.
- محتوای پیامک، شماره تلفن، OTP، اطلاعات مخاطب، شناسه‌های دستگاه و سایر داده‌های حساس در این دفتر ثبت نمی‌شوند.
- زمان‌ها بر اساس UTC هستند. اگر زمان دقیق رویداد در دسترس نباشد، فقط تاریخ یا ترتیب مستندشده ثبت می‌شود.
- این دفتر به‌صورت افزایشی نگهداری می‌شود؛ اصلاح خطای تاریخی باید با یادداشت اصلاحی جدید انجام شود، نه حذف بی‌ردپا.

## 2. خط زمانی فعالیت‌ها

### 2026-11-27 — ایجاد خط مبنا و حاکمیت پروژه

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-001 | ایجاد مخزن و شاخه اصلی `main` | مخزن `eblueman/SMS-Center`؛ commit اولیه `f8a0c6919da7171adb9fe8a7e5c1960e2e9f3318` | ثبت‌شده |
| ACT-002 | افزودن سند مدیریت دانش و نیازمندی‌های محصول | commit در `main`: `98c978e43b11c27ce1617f915db3599db2177daf`؛ فایل `PROJECT_KNOWLEDGE_BASE_FA.md` | ثبت‌شده |
| ACT-003 | ثبت Issue خط مبنای فنی و ممیزی منبع | [Issue #1](https://github.com/eblueman/SMS-Center/issues/1) | باز / نیازمند تکمیل |
| ACT-004 | ثبت اصول حاکم بر محصول، مهندسی، کیفیت و انتشار | [Issue #2](https://github.com/eblueman/SMS-Center/issues/2) | باز / مرجع حاکم |
| ACT-005 | تدوین اولیه معماری و تصمیم‌های پایه | [Issue #3](https://github.com/eblueman/SMS-Center/issues/3)، [PR #5](https://github.com/eblueman/SMS-Center/pull/5)، commit شاخه: `5abc346374516cbbd7d6a168a79bb1c6db81446d` | PR باز و Draft؛ مستندات مقدماتی |
| ACT-006 | ثبت بنچمارک رقبا و الزامات Android / Google Play | [Issue #4](https://github.com/eblueman/SMS-Center/issues/4) | باز / نیازمند شواهد نسخه‌محور |
| ACT-007 | تهیه ماتریس آزمون دستگاه Samsung A73، Android 16 و One UI 8 | [Issue #6](https://github.com/eblueman/SMS-Center/issues/6)، [PR #7](https://github.com/eblueman/SMS-Center/pull/7)، commit شاخه: `daf0b083ce8c04b5fc6555b656c0b9230715b51e` | PR باز و Draft؛ آزمون‌ها برنامه‌ریزی شده‌اند، اجرا نشده‌اند |
| ACT-008 | ایجاد اسکلت اولیه پروژه Android و گردش CI | [Issue #8](https://github.com/eblueman/SMS-Center/issues/8)، [PR #9](https://github.com/eblueman/SMS-Center/pull/9)، commit شاخه فعلی: `4bf982810bb9b5082cd61d9af038c39d1899c38a` | PR باز و Draft؛ Build، نصب APK و اجرای آزمون تأیید نشده؛ Wrapper کامل نیست |
| ACT-009 | تعریف حاکمیت طراحی و نقش بازبینی UI با عنوان Katayoun | [Issue #10](https://github.com/eblueman/SMS-Center/issues/10)، [PR #11](https://github.com/eblueman/SMS-Center/pull/11)، commit شاخه: `64af6cc0e7dd792e1c15ce38f6969e0307e7b193` | PR باز و Draft؛ فرایند مستند شده، بازبینی انسانی انجام‌شده تلقی نمی‌شود |
| ACT-010 | تعریف نیازمندی‌های ثبت رخداد جعبه‌سیاه برنامه | [Issue #12](https://github.com/eblueman/SMS-Center/issues/12)، [PR #13](https://github.com/eblueman/SMS-Center/pull/13)، آخرین commit مشاهده‌شده: `a9b528f8bd22d09a335d867a7d23c95e74e66adb` | PR باز و Draft؛ مستندات/قرارداد مفهومی؛ logger پیاده‌سازی یا آزمون نشده است |

### 2026-11-27 — استقرار دفتر فعالیت پروژه

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-011 | ایجاد این دفتر برای ثبت رویدادهای چرخه توسعه و تفکیک آن از Black-box Runtime Logging | شاخه `docs/project-activity-log`؛ PR مرتبط در همین شاخه | در انتظار بازبینی و ادغام |

## 3. نمای وضعیت فعلی در زمان آخرین بازبینی

- شاخه پیش‌فرض: `main`
- آخرین commit شناخته‌شده شاخه اصلی: `98c978e43b11c27ce1617f915db3599db2177daf`
- PRهای باز و Draft مرتبط با فعالیت‌های بالا: #5، #7، #9، #11 و #13.
- قابلیت ثبت رخداد جعبه‌سیاه در برنامه: `PLANNED` در سطح پیاده‌سازی؛ نیازمندی و طراحی اولیه مستند شده است.
- اسکلت Android: تغییرات در PR #9 موجود است؛ وضعیت Build/CI/نصب با شواهد موفق تأیید نشده است.
- آزمون دستگاه واقعی: `PLANNED`؛ هیچ نتیجه اجرای آزمون در این دفتر ادعا نمی‌شود.
- نسخه قابل انتشار و Release پایدار: هنوز ثبت نشده است.

این نما یک snapshot در زمان ثبت است؛ وضعیت زنده باید پیش از هر گزارش مدیریتی از GitHub بازخوانی شود.

## 4. روال ثبت از این پس

برای هر فعالیت معنادار، پیش از پایان همان نوبت کاری:
1. Issue مربوط ایجاد یا به‌روزرسانی شود و معیار پذیرش روشن داشته باشد.
2. تغییرات در شاخه کاری و commitهای معنادار ثبت شوند.
3. PR شامل خلاصه، دامنه، ریسک‌ها، روش آزمون و نتایج واقعی باشد.
4. وضعیت قابلیت فقط با شواهد تغییر کند؛ در صورت شکست یا نبود امکان آزمون، محدودیت و مانع ثبت شود.
5. یک ردیف جدید در این دفتر اضافه شود که به شواهد GitHub لینک دهد.
6. پس از ادغام، commit ادغام‌شده و وضعیت نهایی PR ثبت شود؛ پس از انتشار نیز tag، Release Notes، CI و artefact درج شوند.

## 5. تفکیک دو نوع رخدادنگاری

- **Project Activity Log:** این سند به‌همراه تاریخچه GitHub، پیشرفت توسعه، تصمیم‌ها، بازبینی‌ها، آزمون‌ها و انتشار را ثبت می‌کند.
- **Runtime Black-box Logging:** سامانه داخل خود اپلیکیشن برای ثبت رخدادهای فنی زمان اجرا مانند دریافت/ارسال SMS، قطعات Multipart، فیلتر، SIM، حذف و خطاها است. طراحی آن در ADR-0004 و قرارداد `BLACK_BOX_LOGGING_CONTRACT_FA.md` پیشنهاد شده، اما هنوز پیاده‌سازی نشده است.

ثبت در این دفتر هنگام انجام فعالیت‌های پروژه توسط عامل/تیم توسعه صورت می‌گیرد؛ این سند به‌تنهایی به معنی پایش خودکار و پیوسته مخزن یا دستگاه نیست.


### 2026-11-27 — تشخیص و اصلاح مانع اولیه CI

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-012 | بررسی Workflow Runهای PR #9؛ چهار اجرا مشاهده شد و آخرین اجرا شکست خورد. در Run #4 اکشن راه‌اندازی Android SDK به‌علت درخواست بسته منسوخ `tools` متوقف شد؛ مرحله Gradle اجرا نشد. | [Workflow Run #4](https://github.com/eblueman/SMS-Center/actions/runs/46045905045) | مانع شناسایی شد؛ Build هنوز ارزیابی نشده |
| ACT-013 | اصلاح ورودی setup-android برای نصب `platform-tools` بدون بسته قدیمی `tools` | [PR #15](https://github.com/eblueman/SMS-Center/pull/15)، commit `6a7125ed8e3d9e535646f4e6460bef5c0861ac2d` | PR باز و Draft؛ منتظر CI |


### 2026-11-27 — نتیجه میانی اصلاح CI

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-014 | اجرای CI مربوط به PR #15 با موفقیت از مراحل Set up Android SDK و نصب Android SDK Platform 36 / Build Tools 36.0.0 عبور کرد؛ مرحله Verify Android project هنگام آخرین مشاهده همچنان در حال اجرا بود. | [Workflow Run](https://github.com/eblueman/SMS-Center/actions/runs/46046922097) | راه‌اندازی SDK موفق؛ نتیجه Build و آزمون‌ها نامشخص / در حال اجرا |


### 2026-11-27 — نتیجه CI و رفع ناسازگاری API سطح Compose

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-015 | تکمیل Run #5 با شکست در `:app:checkDebugAarMetadata`. لاگ نشان داد ۱۱ وابستگی AndroidX Compose نسخه 1.12.1 به compileSdk سطح 37 نیاز دارند؛ پروژه روی API 36 بود. راه‌اندازی SDK و نصب بسته‌ها موفق بود. | [Workflow Run #5](https://github.com/eblueman/SMS-Center/actions/runs/46046922097) | علت شکست با لاگ تأیید شد؛ تست‌ها و Lint به تأیید نرسیدند |
| ACT-016 | ارتقای compileSdk به 37 و تغییر بسته نصب CI به `platforms;android-37`؛ targetSdk=36 و minSdk=26 بدون تغییر ماندند. | [PR #16](https://github.com/eblueman/SMS-Center/pull/16)، commit نهایی `6d61f2b063371ffbde40a35bd5f670ba53c4260a` | PR باز و Draft؛ Run #6 آغاز شده و نتیجه هنوز تأیید نشده است |



### 2026-11-27 — شکست نصب SDK سطح 37 و اصلاح مبنای وابستگی

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-017 | Run #6 پس از موفقیت setup-android در نصب بسته `platforms;android-37` شکست خورد؛ sdkmanager اعلام کرد بسته در مخزن قابل‌دسترسی Runner یافت نشد و Gradle اجرا نشد. | [Workflow Run #6](https://github.com/eblueman/SMS-Center/actions/runs/46047703987) | علت شکست مرحله نصب SDK با لاگ مشخص شد |
| ACT-018 | در PR #16 مسیر اصلاح شد: compileSdk و بسته SDK به سطح 36 برگشتند و Compose BOM از 2026.09.00 به 2026.07.00 تغییر کرد تا از خط Compose پیش از الزام API 37 استفاده شود. توضیح PR اصلاح شد. | [PR #16](https://github.com/eblueman/SMS-Center/pull/16)، آخرین commit مشاهده‌شده `50809ec2c044e48ce1853f3bb8fdcbaaa4dd88fe` | تغییر ثبت شده؛ اجرای CI روی commit جدید هنوز انجام/تأیید نشده است |


### 2026-11-27 — افزودن اصل تداوم اجرا و انتظار فعال

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-019 | افزودن بخش «تداوم اجرای کار و مدیریت انتظار» به دستورالعمل حاکم پروژه: انتظار حداقل یک دقیقه‌ای پیش از بازبینی مجدد عملیات در حال اجرا، پیگیری تا نتیجه نهایی یا مانع واقعی، تحلیل علت شکست و مسیر جایگزین، منع retry کورکورانه، و ارجاع به مالک محصول فقط در موارد نیازمند تصمیم/مجوز همراه با گزینه‌ها و پیشنهاد کارشناسی. | [Issue #2 — اصول حاکم پروژه](https://github.com/eblueman/SMS-Center/issues/2) | دستورالعمل حاکم به‌روزرسانی شد؛ ثبت تغییر در دفتر فعالیت در همین PR |


### 2026-11-27 — نخستین اجرای موفق زنجیره CI یکپارچه

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-020 | اجرای Android CI روی PR #18 و commit `54491e58ee21ba4e625f359661de89e2a3faf531` با نتیجه `success`. همه مراحل setup JDK/Gradle/Android SDK و نصب Platform 36/Build Tools 36.0.0 موفق بودند؛ فرمان Gradle شامل `:app:assembleDebug`، `:app:testDebugUnitTest`، `:app:assembleDebugAndroidTest` و `:app:lintDebug` با موفقیت خاتمه یافت. | [Android CI Run #11](https://github.com/eblueman/SMS-Center/actions/runs/46048356922)، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | `TESTED` برای build، unit tests، lint و کامپایل تست‌های Android؛ اجرای instrumentation روی emulator/device و آزمون دستگاه واقعی هنوز انجام نشده است |


### 2026-11-27 — تثبیت وضعیت CI و پیگیری قابلیت بازتولید Build

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-021 | تکمیل ممیزی مرحله صفر: ساختار پروژه و پیکربندی Android بررسی شد؛ موارد دارای شواهد در Issue #1 علامت‌گذاری شدند. قابلیت‌های SMS/MMS هنوز وجود ندارند و Wrapper رسمی همچنان یک بدهی فنی باز است. | [Issue #1](https://github.com/eblueman/SMS-Center/issues/1)، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | ممیزی اولیه تکمیل؛ Wrapper و آزمون دستگاه واقعی باز |
| ACT-022 | ایجاد کار مستقل برای افزودن Gradle Wrapper رسمی با checksum معتبر، تغییر CI به `./gradlew` و حذف نیاز به نصب سراسری Gradle در توسعه محلی. | [Issue #19](https://github.com/eblueman/SMS-Center/issues/19) | `PLANNED` |


### 2026-11-27 — افزودن Gradle Wrapper رسمی با اعتبارسنجی checksum

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-023 | افزودن اسکریپت‌های رسمی Gradle 9.6.0، فایل Wrapper JAR از مخزن رسمی Gradle و `gradle-wrapper.properties` با checksum توزیع رسمی؛ CI و README به `./gradlew` منتقل شدند. SHA-256 فایل Wrapper JAR به‌صورت مستقل محاسبه و با مرجع رسمی تطبیق داده شد. | commit `6db94fc3ce629c6a48b40100f39ca484460949cd` و تغییرات بعدی در [PR #18](https://github.com/eblueman/SMS-Center/pull/18)؛ مرجع checksum: https://gradle.org/release-checksums/ | فایل‌ها و checksum بررسی شدند؛ اجرای CI مبتنی بر Wrapper در حال اعتبارسنجی است |


### 2026-11-27 — برنامه‌ریزی اجرای واقعی تست‌های instrumentation

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-024 | ایجاد کار مستقل برای اجرای تست‌های Android instrumentation/UI روی emulator API 36؛ تفکیک صریح کامپایل تست از اجرای واقعی آن و الزام به گزارش تست بدون داده حساس. | [Issue #20](https://github.com/eblueman/SMS-Center/issues/20) | `PLANNED` |


### 2026-11-27 — بازبینی سیاست جاری Google Play برای مجوزهای SMS

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-025 | ثبت یافته رسمی سیاست Google Play: مجوزهای SMS فقط پس از ثبت فعال نقش Default SMS/Assistant درخواست شوند؛ با از دست رفتن Role، استفاده فوراً متوقف شود؛ نیازمندی‌های core functionality، Permission Declaration و privacy policy رعایت شوند. همچنین تغییر آتی 2027-01-27 درباره use case خاص `READ_CALL_LOG` مستند شد. | [Issue #4](https://github.com/eblueman/SMS-Center/issues/4)، [سیاست Google Play](https://support.google.com/googleplay/android-developer/answer/10208820)، [راهنمای Android](https://developer.android.com/guide/topics/permissions/default-handlers) | یافته مستند شد؛ تصمیم‌های معماری و آزمون‌های Role lifecycle باید در ADR/QA منعکس شوند |


### 2026-11-27 — ثبت بنچمارک اولیه محصولات پیام‌رسانی

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-026 | ثبت مشاهدات مستندشده از Textra، Fossify Messages 1.10.2، Google Messages و Microsoft SMS Organizer در Issue #4؛ نسخه/تاریخ نامشخص از قابلیت مشاهده‌شده تفکیک شد و آزمون عملی به‌عنوان انجام‌شده ادعا نشد. | [Issue #4](https://github.com/eblueman/SMS-Center/issues/4) و منابع رسمی درج‌شده در آن | بنچمارک اولیه مستند؛ آزمون عملی رقبا و بررسی بازخورد کاربران باز است |


### 2026-11-27 — اعتبارسنجی Gradle Wrapper و اصلاح gate امنیتی CI

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-027 | CI مبتنی بر Wrapper روی commit `31ae7a2ad0b8d42f772c26da5236bda753e8cf76` موفق شد؛ Gradle 9.6.0 اجرا شد و taskهای assembleDebug، testDebugUnitTest، assembleDebugAndroidTest و lintDebug با موفقیت خاتمه یافتند. لاگ نشان داد `testDebugUnitTest` با `NO-SOURCE` پایان یافته؛ بنابراین هنوز unit test واقعی وجود ندارد. | [Workflow Run](https://github.com/eblueman/SMS-Center/actions/runs/46049634125) | `TESTED` برای Wrapper و build؛ unit-test coverage واقعی وجود ندارد |
| ACT-028 | افزودن gate بررسی SHA-256 فایل Wrapper JAR به CI؛ اولین پیاده‌سازی فرمان shell به‌علت escape نادرست newline شکست خورد و Gradle اجرا نشد. | [Workflow Run](https://github.com/eblueman/SMS-Center/actions/runs/46050125376) | شکست gate شناسایی و علت از لاگ مشخص شد |
| ACT-029 | اصلاح فرمان checksum به ورودی ساده `echo` و افزودن timeout/retry مناسب برای دانلود Gradle؛ اجرای مجدد CI آغاز شد. همچنین تست Compose به API v2 مهاجرت داده شد تا هشدار deprecation رفع شود. | commit `b78b88f8624e7ca0cc169f34220f8cb5683820dc`، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | `IN_PROGRESS`؛ منتظر نتیجه Run جدید |
| ACT-030 | ایجاد Issue مستقل برای افزودن JVM unit testهای معنادار و جلوگیری از تعبیر `NO-SOURCE` به‌عنوان پوشش تست. | [Issue #21](https://github.com/eblueman/SMS-Center/issues/21) | `PLANNED` |


### 2026-11-27 — اصلاح فرمت پیکربندی Wrapper پس از شکست CI

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-031 | Run قبلی نشان داد رشته literal حاوی `\n` در مقدار `networkTimeout` نوشته شده و Wrapper نتوانست properties را parse کند. فایل با newline واقعی و هر property در خط مستقل اصلاح شد؛ اجرای مجدد روی commit `7240e4b1d55309031e76d5f076bc4cacd672447f` آغاز شد. | [Workflow Run](https://github.com/eblueman/SMS-Center/actions/runs/46050273493)، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | `IN_PROGRESS`؛ منتظر نتیجه Wrapper و CI |


### 2026-11-27 — توسعه ماتریس QA بر اساس سیاست Role و سناریوهای شکست

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-032 | افزودن سناریوهای آزمون Role granted/denied/revoked، permission order، دستگاه فاقد telephony، Dual-SIM، Multipart failure/process death، scheduling recovery، حذف با read-back و دسترس‌پذیری RTL به ماتریس QA. | [Issue #6](https://github.com/eblueman/SMS-Center/issues/6)، [Issue #20](https://github.com/eblueman/SMS-Center/issues/20) | `PLANNED`؛ اجرا روی emulator/device هنوز انجام نشده |


### 2026-11-27 — موفقیت CI مبتنی بر Wrapper و یکپارچه‌سازی PRها

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-033 | اجرای CI روی commit `7240e4b1d55309031e76d5f076bc4cacd672447f` موفق شد. gate بررسی SHA-256 Wrapper JAR، اجرای Gradle 9.6.0 از طریق Wrapper، assembleDebug، assembleDebugAndroidTest و lintDebug موفق بودند؛ `testDebugUnitTest` همچنان `NO-SOURCE` است. تست UI با API جدید Compose v2 کامپایل شد و هشدار deprecation قبلی برطرف شد. | [Android CI Run](https://github.com/eblueman/SMS-Center/actions/runs/46050273493)، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | `TESTED` برای Wrapper checksum، build، lint و کامپایل instrumentation؛ unit test واقعی و اجرای instrumentation هنوز انجام نشده‌اند |
| ACT-034 | PRهای #9، #15 و #17 به‌عنوان شاخه‌های تکراری/پله‌ای بسته شدند؛ تغییرات آن‌ها در PR یکپارچه #18 نگهداری می‌شوند تا مسیر بازبینی به یک PR مستقیم به main محدود شود. | [PR #9](https://github.com/eblueman/SMS-Center/pull/9)، [PR #15](https://github.com/eblueman/SMS-Center/pull/15)، [PR #17](https://github.com/eblueman/SMS-Center/pull/17)، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | PRهای قدیمی superseded و بسته؛ PR #18 باز و Draft |


### 2026-11-27 — اصلاح شواهد مستندات و افزودن artifactهای قابل ردیابی

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-035 | اصلاح README و ADR برای حذف ادعای نادرست unit-test coverage؛ صریحاً ثبت شد که `testDebugUnitTest` در CI فعلی `NO-SOURCE` است و تست instrumentation فقط کامپایل شده است. نسخه Compose BOM نیز به 2026.06.01 اصلاح شد. | [PR #18](https://github.com/eblueman/SMS-Center/pull/18)، commitهای `55d3db52e0fd4d681f8d2aeaac0977499ba89d5e` و `55fda44f4d3ce4235fd8e38bcb8bbbbdffb13b17` | مستندات هم‌تراز با شواهد CI |
| ACT-036 | افزودن مرحله upload برای APK دیباگ و گزارش‌های HTML/SARIF lint با retention برابر ۱۴ روز؛ اجرای CI برای اعتبارسنجی artifactها آغاز شد. | commit `d9d6b97c56c9687343cd9f15390b68a49af40950`، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | `IN_PROGRESS`؛ منتظر بررسی وجود artifactها |


### 2026-11-27 — تأیید artifact و ارتقای زنجیره CI

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-037 | Run #21 روی commit `d9d6b97c56c9687343cd9f15390b68a49af40950` موفق شد؛ checksum Wrapper، build debug، کامپایل AndroidTest، lint و بارگذاری artifact تأیید شدند. Artifact شامل APK دیباگ و گزارش‌های lint با retention تا 2026-12-11 است. | [Workflow Run #21](https://github.com/eblueman/SMS-Center/actions/runs/46051014456)، artifact ID `15224796728` | `TESTED`؛ artifact در GitHub Actions موجود است |
| ACT-038 | اکشن‌های CI به نسخه‌های Node 24 ارتقا یافتند و build/lint نوع release نیز به taskهای الزامی افزوده شد؛ artifact شامل APK unsigned release هم خواهد بود. | commit `11d0ab8598e9537b309930694dafb74e58ba54ba`، [PR #18](https://github.com/eblueman/SMS-Center/pull/18) | `IN_PROGRESS`؛ منتظر CI جدید |


### 2026-11-27 — موفقیت کامل دروازه Debug/Release و ارتقای اکشن‌ها

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-039 | Run #22 با اکشن‌های Node 24 موفق شد: checksum Wrapper JAR، assembleDebug، assembleRelease، assembleDebugAndroidTest، lintDebug و lintRelease. Artifact شامل APK دیباگ، APK unsigned ریلیز و گزارش‌های lint با retention تا 2026-12-11 ذخیره شد. هشدار deprecation مربوط به Node 20 در لاگ جدید مشاهده نشد. | [Workflow Run #22](https://github.com/eblueman/SMS-Center/actions/runs/46051519735)، artifact ID `15224647798` | `TESTED` برای buildهای debug/release، lint و artifact؛ unit tests هنوز `NO-SOURCE` و instrumentation فقط compile شده است |


### 2026-11-27 — آغاز ماژول دامنه Multipart SMS و تست‌های JVM

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-040 | ایجاد ماژول pure Kotlin به نام `:core:domain`، مدل operation و وضعیت مستقل هر part، ماشین حالت dispatch، رد callback تکراری/نامعتبر، قرارداد subscriptionId حل‌شده و ۹ تست JVM؛ ADR-0005 نیز افزوده شد. | [Issue #22](https://github.com/eblueman/SMS-Center/issues/22)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23) | `IN_PROGRESS`؛ منتظر CI برای build و اجرای واقعی تست‌های JVM |


### 2026-11-27 — تحلیل SARIF و رفع یافته‌های lint قابل اقدام

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-041 | SARIF مربوط به Run #22 بررسی شد: ۱۱ finding شامل هشدار API target قدیمی، نسخه‌های جدیدتر ابزارها، backup rules، نبود launcher icon، عدم resource shrinking و ObsoleteLintCustomCheck بود. موارد قابل اقدام در PR #23 اصلاح شدند: AGP/Kotlin/Gradle patch update، backup/data-extraction exclusions، adaptive icon، resource shrinking و invariantهای مدل دامنه. targetSdk/compileSdk و Compose BOM فعلاً به‌دلیل محدودیت SDK 37 ثابت ماندند. | [Run #22](https://github.com/eblueman/SMS-Center/actions/runs/46051519735)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23) | اصلاحات اعمال شد؛ نتیجه lint جدید در CI در انتظار است |


### 2026-11-27 — ثبت بدهی‌های lint وابسته به SDK و upstream

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-042 | پس از اصلاحات، یافته‌های باقیمانده به‌صورت مستقل triage شدند: نیاز به API 37 برای target/compile و Compose BOM جدیدتر، و ObsoleteLintCustomCheck در lifecycle lint. کار پیگیری برای جلوگیری از ارتقای بی‌آزمون targetSdk ثبت شد. | [Issue #24](https://github.com/eblueman/SMS-Center/issues/24) | `PLANNED`؛ محدودیت پیش از انتشار |


### 2026-11-27 — موفقیت ماژول دامنه Multipart و رفع بخش عمده lint

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-043 | CI Run #26 روی commit `d7763fb427698d5bb6d79866b14361d9ce6bda0c` موفق شد: Gradle Wrapper 9.9.3، AGP 9.5.3، Kotlin 2.4.21، checksum Wrapper، debug/release assemble و lint، کامپایل AndroidTest و ۱۰ تست JVM در `:core:domain:test`. artifactهای APK و گزارش‌های lint/test بارگذاری شدند. | [Workflow Run #26](https://github.com/eblueman/SMS-Center/actions/runs/46054039005)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23)، artifact ID `15226695299` | `TESTED` برای domain state machine و build؛ پذیرش نهایی پس از بازبینی/ادغام |
| ACT-044 | SARIF جدید به ۴ finding کاهش یافت: هشدار upstream در androidx.lifecycle.lint و سه مورد وابسته به SDK/Compose BOM. دو هشدار icon و یک هشدار qualifier و همچنین backup/resource shrinking رفع شدند. | [Issue #24](https://github.com/eblueman/SMS-Center/issues/24)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23) | موارد باقی‌مانده مستند و برای قبل از انتشار پیگیری شدند |


### 2026-11-27 — افزودن اجرای instrumentation واقعی به CI

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-045 | workflow به اجرای تست UI روی emulator API 36 با action نسخه v2.37.0 و commit pin شده منتقل شد؛ task connectedDebugAndroidTest و ذخیره گزارش‌های XML/HTML اضافه شدند. | [Issue #20](https://github.com/eblueman/SMS-Center/issues/20)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23)، [Workflow Run](https://github.com/eblueman/SMS-Center/actions/runs/46055338091) | `IN_PROGRESS`؛ منتظر بوت emulator و اجرای تست |


### 2026-11-27 — یکپارچه‌سازی مسیر bootstrap و domain

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-046 | PR #18 به‌عنوان مسیر bootstrap مستقل بسته شد؛ تغییرات آن در PR #23 که مستقیماً به main باز است ادغام منطقی شده‌اند تا یک مسیر بازبینی واحد باقی بماند. | [PR #18](https://github.com/eblueman/SMS-Center/pull/18)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23) | PR #18 بسته / superseded؛ PR #23 باز و Draft |


### 2026-11-27 — تشخیص علت شکست Emulator CI و اصلاح fallback شتاب‌دهی CPU

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-047 | لاگ Run #28 بررسی شد. علت واقعی timeout این بود که action شتاب‌دهی سخت‌افزاری را غیرفعال کرده بود، اما Android Emulator بدون accelerator و بدون فعال‌سازی صریح TCG متوقف می‌شد: `Software CPU emulation (-accel off) is not supported`. در workflow متغیر `ANDROID_I_WANT_MY_TCG=yes` به step اجرای emulator اضافه شد تا fallback نرم‌افزاری مجاز شود؛ این تغییر صرفاً اصلاح پیکربندی است و هنوز موفقیت بوت یا اجرای instrumentation را ثابت نمی‌کند. | [Run #28](https://github.com/eblueman/SMS-Center/actions/runs/46055338091)، commit `5cfd1b4317d9e309c75c9278df6ef02c386e64fc` در [PR #23](https://github.com/eblueman/SMS-Center/pull/23) | `IN_PROGRESS`; منتظر CI جدید و شواهد اجرای connected tests |


### 2026-11-28 — نتیجه Run #29 و محدودیت شبیه‌ساز بدون KVM

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-048 | Run #29 پس از اصلاح TCG اجرا شد. مرحله checksum و تمام build/unit-test/lintهای پروژه با موفقیت تمام شدند؛ اما emulator API 36 روی runner لینوکسی فاقد KVM در وضعیت offline ماند و پس از ۶۰۰ ثانیه boot timeout شد. لاگ صریحاً نبود hardware acceleration و هشدارهای محدودیت TCG را نشان می‌دهد. بنابراین تست instrumentation اصلاً آغاز نشده است؛ این شکست را نباید به شکست تست اپلیکیشن تعبیر کرد. اجرای emulator با TCG روی این runner برای gate الزامی قابل اتکا نیست و باید به runner دارای شتاب‌دهی سخت‌افزاری منتقل یا به مسیر مستقل device testing تبدیل شود. | [Run #29](https://github.com/eblueman/SMS-Center/actions/runs/46060026764)، [PR #23](https://github.com/eblueman/SMS-Center/pull/23) | build/domain tests/lint: TESTED؛ emulator instrumentation: BLOCKED به‌علت زیرساخت runner؛ PR همچنان Draft و باز |


### 2026-11-28 — جداسازی آزمون Instrumentation از Runner عمومی و سخت‌سازی snapshot دامنه

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-049 | بر اساس لاگ Run #29، اجرای emulator از job عمومی Ubuntu حذف شد. job اصلی PR فقط build، JVM tests، lint و artifact را روی hosted runner اجرا می‌کند. اجرای instrumentation به اجرای دستی workflow و runner اختصاصی self-hosted با labelهای `linux`, `x64`, `android-emulator` منتقل شد؛ action و نسخه آن pin شده و اجرای connected tests همچنان یک کار مستقل است. این تغییر شکست زیرساخت را به موفقیت تست تعبیر نمی‌کند؛ تا زمان فراهم بودن runner دارای KVM، instrumentation همچنان `BLOCKED` است. | [PR #23](https://github.com/eblueman/SMS-Center/pull/23)، commit `0f3ebcc9345233a1f019e210b562c67ebfb7dfcd` | Workflow اصلاح شد؛ hosted CI و اجرای دستی hardware runner منتظر شواهد Run جدید |
| ACT-050 | رفع ضعف immutability در `MultipartSendOperation`: ورودی parts اکنون در زمان ساخت snapshot می‌شود و getter یک کپی جداشده برمی‌گرداند؛ API داخلی copy نیز برای reducer جایگزین data-class copy شد. دو تست جدید برای تغییر لیست ورودی پس از ساخت و تلاش برای تغییر لیست خروجی اضافه شد. | [PR #23](https://github.com/eblueman/SMS-Center/pull/23)، commitهای `83c222da17f2b4f9d14fcc331e713a3b048ec574` و `8d54251cb3e8157598d142ac1a88e2bfa443042a` | پیاده‌سازی و تست‌ها ثبت شدند؛ نتیجه CI جدید هنوز در انتظار است |


### 2026-11-28 — موفقیت CI پس از جداسازی Emulator و تأیید ۱۲ تست دامنه

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-051 | Run #32 روی commit `0f3ebcc9345233a1f019e210b562c67ebfb7dfcd` با موفقیت خاتمه یافت. checksum Wrapper، نصب SDK، assembleDebug، assembleRelease، assembleDebugAndroidTest، lintDebug، lintRelease و taskهای تست دامنه موفق شدند. گزارش JUnit داخل artifact نشان می‌دهد ۱۲ تست اجرا شده، ۰ شکست، ۰ خطا و ۰ مورد skipped؛ دو تست immutability نیز در همین اجرا PASS شدند. `:app:testDebugUnitTest` همچنان NO-SOURCE است. job مربوط به instrumentation به‌صورت مورد انتظار skipped شد و connected tests اجرا نشدند. SARIF دارای ۴ finding باقی‌مانده است که در Issue #24 پیگیری می‌شوند. artifact شامل APKهای debug/release و گزارش‌های lint/test با retention تا 2026-12-12 است. | [Run #32](https://github.com/eblueman/SMS-Center/actions/runs/46097627623)، artifact ID `15244007939`، [Issue #24](https://github.com/eblueman/SMS-Center/issues/24) | `TESTED` برای build، lint و ۱۲ تست JVM؛ instrumentation همچنان `BLOCKED` به‌علت نبود self-hosted KVM runner |



### 2026-11-28 — تعریف کار آداپتر Android برای ارسال Multipart SMS بدون fallback به MMS

| شناسه | فعالیت / خروجی | شواهد GitHub و منابع | وضعیت |
|---|---|---|---|
| ACT-052 | پس از بازبینی مجدد CI و تأیید اینکه workflow از قبل action شبیه‌ساز را pin کرده و مانع واقعی، نبود self-hosted runner دارای KVM است، کار مستقل آداپتر Android ثبت شد. دامنه شامل تقسیم متن با `SmsManager.divideMessage()`، انتخاب صریح subscription با `getSmsManagerForSubscriptionId()`، ارسال صرفاً با `sendMultipartTextMessage()`، callback مستقل هر part، مدیریت خطا و ممنوعیت MMS fallback است. مجوزهای SMS تا تکمیل جریان Default SMS role و رضایت کاربر به Manifest افزوده نمی‌شوند. | [Issue #25](https://github.com/eblueman/SMS-Center/issues/25)، [Android SmsManager API](https://developer.android.com/reference/android/telephony/SmsManager)، [راهنمای Default handlers](https://developer.android.com/guide/topics/permissions/default-handlers)، [Google Play SMS policy](https://support.google.com/googleplay/android-developer/answer/10208820) | `PLANNED`؛ نیازمندی و معیار پذیرش ثبت شد؛ کد و آزمون اجرایی هنوز وجود ندارد |



### 2026-11-28 — افزودن آداپتر اولیه Android برای Multipart SMS

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-053 | ایجاد شاخه مستقل `feat/android-multipart-sms-adapter` بر مبنای head فعلی PR #23 و Draft PR #26 به‌صورت stacked روی PR #23. افزوده شد: مرز `SmsPlatformGateway`، orchestration مستقل `SmsMultipartSender`، آداپتر `AndroidSmsManagerGateway` با تقسیم متن توسط `SmsManager.divideMessage()` و dispatch صرفاً از مسیر `sendMultipartTextMessage()`، انتخاب صریح `getSmsManagerForSubscriptionId()`، بررسی telephony feature و Default SMS role/SEND_SMS، و ۵ تست JVM fake-gateway. Issue #25 به `IN_PROGRESS` تغییر کرد. | [PR #26](https://github.com/eblueman/SMS-Center/pull/26)، [Issue #25](https://github.com/eblueman/SMS-Center/issues/25)، commit head: `6c7eabea41607306bd8e3003e344a5353febdece` | `IMPLEMENTED` برای اسکلت adapter/orchestration؛ CI هنوز در انتظار؛ receiver/persistence و اتصال callback به state machine، process recovery و آزمون دستگاه واقعی هنوز انجام نشده‌اند |


### 2026-11-28 — ثبت ADR آداپتر Android و اصلاح API انتخاب Subscription

| شناسه | فعالیت / خروجی | شواهد GitHub و منابع | وضعیت |
|---|---|---|---|
| ACT-054 | ADR-0006 برای مرزبندی adapter، SMS-only dispatch، نقش پیش‌فرض و بدهی callback/persistence ثبت شد. پس از بازبینی مستندات جاری Android، انتخاب SmsManager به API جدید `createForSubscriptionId()` در API 31+ منتقل شد و مسیر سازگار قدیمی فقط برای API 26–30 نگه داشته شد؛ snapshot قطعات نیز در برابر cast/mutation سخت‌سازی و تست مربوط افزوده شد. | [ADR-0006](https://github.com/eblueman/SMS-Center/blob/feat/android-multipart-sms-adapter/docs/ADR-0006-ANDROID-MULTIPART-SMS-ADAPTER-FA.md)، [PR #26](https://github.com/eblueman/SMS-Center/pull/26)، Android API reference: https://developer.android.com/reference/android/telephony/SmsManager | ADR: Proposed؛ کد اصلاح شد؛ CI Run #36 هنوز در حال اجرا در آخرین بازبینی بود |


### 2026-11-28 — پیگیری اجرای CI آداپتر و اصلاح وضعیت Run

| شناسه | فعالیت / خروجی | شواهد GitHub | وضعیت |
|---|---|---|---|
| ACT-055 | Run #36 که روی commit میانی اجرا شده بود، در اثر به‌روزرسانی branch و اجرای جدید لغو شد؛ این لغو به‌عنوان شکست Build تفسیر نمی‌شود. Run #37 روی head فعلی PR #26 یعنی `9f7dbd973cd21da2130aac4354e499db20836c83` آغاز شد. در آخرین بازبینی، SDK setup و Wrapper checksum موفق بودند، task اصلی Gradle در حال اجرا بود و instrumentation به‌دلیل نبود self-hosted KVM runner skipped ماند. | [Run #36](https://github.com/eblueman/SMS-Center/actions/runs/46098900378)، [Run #37](https://github.com/eblueman/SMS-Center/actions/runs/46098943125)، [PR #26](https://github.com/eblueman/SMS-Center/pull/26) | CI: IN_PROGRESS؛ هیچ نتیجه نهایی Build/test برای PR #26 ادعا نمی‌شود |
