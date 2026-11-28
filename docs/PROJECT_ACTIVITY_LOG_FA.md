

### 2026-11-28 — شکست کامپایل آداپتر و اصلاح import مربوط به Telephony

| شناسه | فعالیت / خروجی | شواهد GitHub و CI | وضعیت |
|---|---|---|---|
| ACT-056 | Run #37 روی PR #26 پس از ورود به Gradle با خطای کامپایل در `AndroidSmsManagerGateway.kt` متوقف شد: مرجع `Telephony` unresolved بود، زیرا import از بسته اشتباه `android.telephony` آمده بود. فایل اصلاح شد و import به `android.provider.Telephony` تغییر یافت. commit اصلاحی روی همان شاخه PR ثبت شد. | [Run #37](https://github.com/eblueman/SMS-Center/actions/runs/46098943125)، [PR #26](https://github.com/eblueman/SMS-Center/pull/26)، commit `04bdf2fdbd3cd8bef02dc88b2396cb128b68ec00` | خطای کامپایل اصلاح شد؛ CI commit اصلاحی هنوز در انتظار مشاهده است؛ instrumentation همچنان به runner دارای KVM نیاز دارد |
