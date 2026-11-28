

### 2026-11-28 — شکست کامپایل آداپتر و اصلاح import مربوط به Telephony

| شناسه | فعالیت / خروجی | شواهد GitHub و CI | وضعیت |
|---|---|---|---|
| ACT-056 | Run #37 روی PR #26 پس از ورود به Gradle با خطای کامپایل در `AndroidSmsManagerGateway.kt` متوقف شد: مرجع `Telephony` unresolved بود، زیرا import از بسته اشتباه `android.telephony` آمده بود. فایل اصلاح شد و import به `android.provider.Telephony` تغییر یافت. commit اصلاحی روی همان شاخه PR ثبت شد. | [Run #37](https://github.com/eblueman/SMS-Center/actions/runs/46098943125)، [PR #26](https://github.com/eblueman/SMS-Center/pull/26)، commit `04bdf2fdbd3cd8bef02dc88b2396cb128b68ec00` | خطای کامپایل اصلاح شد؛ CI commit اصلاحی هنوز در انتظار مشاهده است؛ instrumentation همچنان به runner دارای KVM نیاز دارد |


### 2026-11-28 — تکمیل معیارهای امنیتی PendingIntent برای callbackهای Multipart

| شناسه | فعالیت / خروجی | شواهد GitHub و منابع | وضعیت |
|---|---|---|---|
| ACT-057 | پس از بازبینی مستندات امنیتی Android، معیارهای ساخت sent PendingIntent به Issue #25 افزوده شد: Intent صریح به receiver داخلی، هویت یکتا برای هر part با requestCode/ویژگی‌های filterEquals (نه صرفاً extras)، ترجیح FLAG_IMMUTABLE و FLAG_ONE_SHOT، و اعتبارسنجی operationId/partIndex با پردازش idempotent. این تغییر صرفاً تکمیل طراحی و معیار پذیرش است و به معنی پیاده‌سازی receiver یا persistence نیست. | [Issue #25](https://github.com/eblueman/SMS-Center/issues/25)، [PendingIntent API](https://developer.android.com/reference/android/app/PendingIntent)، [Intent security guidance](https://developer.android.com/guide/components/intents-filters)، [PendingIntent security risks](https://developer.android.com/privacy-and-security/risks/pending-intent) | PLANNED برای receiver و persistence؛ الزامات امنیتی طراحی مستند شد |
