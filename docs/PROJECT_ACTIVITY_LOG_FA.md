

### 2026-11-28 — شکست کامپایل آداپتر و اصلاح import مربوط به Telephony

| شناسه | فعالیت / خروجی | شواهد GitHub و CI | وضعیت |
|---|---|---|---|
| ACT-056 | Run #37 روی PR #26 پس از ورود به Gradle با خطای کامپایل در `AndroidSmsManagerGateway.kt` متوقف شد: مرجع `Telephony` unresolved بود، زیرا import از بسته اشتباه `android.telephony` آمده بود. فایل اصلاح شد و import به `android.provider.Telephony` تغییر یافت. commit اصلاحی روی همان شاخه PR ثبت شد. | [Run #37](https://github.com/eblueman/SMS-Center/actions/runs/46098943125)، [PR #26](https://github.com/eblueman/SMS-Center/pull/26)، commit `04bdf2fdbd3cd8bef02dc88b2396cb128b68ec00` | خطای کامپایل اصلاح شد؛ CI commit اصلاحی هنوز در انتظار مشاهده است؛ instrumentation همچنان به runner دارای KVM نیاز دارد |


### 2026-11-28 — تکمیل معیارهای امنیتی PendingIntent برای callbackهای Multipart

| شناسه | فعالیت / خروجی | شواهد GitHub و منابع | وضعیت |
|---|---|---|---|
| ACT-057 | پس از بازبینی مستندات امنیتی Android، معیارهای ساخت sent PendingIntent به Issue #25 افزوده شد: Intent صریح به receiver داخلی، هویت یکتا برای هر part با requestCode/ویژگی‌های filterEquals (نه صرفاً extras)، ترجیح FLAG_IMMUTABLE و FLAG_ONE_SHOT، و اعتبارسنجی operationId/partIndex با پردازش idempotent. این تغییر صرفاً تکمیل طراحی و معیار پذیرش است و به معنی پیاده‌سازی receiver یا persistence نیست. | [Issue #25](https://github.com/eblueman/SMS-Center/issues/25)، [PendingIntent API](https://developer.android.com/reference/android/app/PendingIntent)، [Intent security guidance](https://developer.android.com/guide/components/intents-filters)، [PendingIntent security risks](https://developer.android.com/privacy-and-security/risks/pending-intent) | PLANNED برای receiver و persistence؛ الزامات امنیتی طراحی مستند شد |


### 2026-11-28 — طبقه‌بندی خطاهای synchronous در آداپتر Multipart

| شناسه | فعالیت / خروجی | شواهد GitHub و CI | وضعیت |
|---|---|---|---|
| ACT-058 | SmsMultipartSender اکنون خطاهای synchronous شناخته‌شده هنگام divide و dispatch را به دسته‌های غیرحساس تبدیل می‌کند: نیاز به permission/role، پلتفرم/سرویس در دسترس نیست، argument/subscription نامعتبر و operation پشتیبانی‌نشده. متن exception وارد result نمی‌شود. سه تست جدید mapping و عدم افشای متن خطا را پوشش می‌دهند؛ مجموع تست‌های این فایل ۹ مورد است. PR #26 و Issue #25 به‌روز شدند. | [PR #26](https://github.com/eblueman/SMS-Center/pull/26)، [Issue #25](https://github.com/eblueman/SMS-Center/issues/25)، commit `dfd141d4dc7e80cfcbe37327462e373e042a6904` و `67c441d9c8aa4c562b5da3ed9c97938f0bad9cb7`، [CI Run #40](https://github.com/eblueman/SMS-Center/actions/runs/46099720415) | IN_PROGRESS؛ CI روی head جدید در حال اجراست؛ تست دستگاه/receiver/persistence همچنان باقی است |


### 2026-11-28 — تفکیک کارهای callback و persistence به Issueهای مستقل

| شناسه | فعالیت / خروجی | شواهد GitHub و CI | وضعیت |
|---|---|---|---|
| ACT-059 | برای کوچک‌سازی دامنه و امکان پذیرش مستقل، کارهای باقی‌مانده ارسال multipart تفکیک شدند: Issue #27 برای PendingIntent factory و receiver داخلی امن؛ Issue #28 برای ذخیره پایدار قبل از dispatch، ثبت idempotent callback و recovery بدون retry کورکورانه. Issue #25 به‌عنوان parent به‌روز شد و ارتباط زیرکارها را ثبت می‌کند. | [Issue #25](https://github.com/eblueman/SMS-Center/issues/25)، [Issue #27](https://github.com/eblueman/SMS-Center/issues/27)، [Issue #28](https://github.com/eblueman/SMS-Center/issues/28) | PLANNED؛ طراحی/معیار پذیرش ثبت شده، پیاده‌سازی شروع نشده |
