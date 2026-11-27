# SMS-Center

برنامه اندروید مدیریت SMS با تمرکز بر پیام‌رسانی قابل اتکا، Multipart SMS، فیلترینگ قابل تنظیم و حریم خصوصی.

## وضعیت فعلی

**0.1.0-alpha01 — اسکلت اولیه در حال بازبینی**

در این مرحله ساختار پایه Android، نقطه ورود Compose و یک تست UI اولیه ایجاد شده است. ارسال/دریافت SMS، MMS، فیلترینگ، حذف پیام و زمان‌بندی هنوز پیاده‌سازی نشده‌اند. هیچ مجوز SMS/MMS در Manifest اولیه درخواست نمی‌شود.

## ابزارهای ساخت

- JDK 17
- Gradle 9.6.0
- Android SDK Platform 36 و Build Tools 36.0.0
- Android Gradle Plugin 9.5.0
- Kotlin 2.4.10
- Jetpack Compose BOM 2026.06.01

**محدودیت فعلی:** Gradle Wrapper رسمی (اسکریپت‌ها و wrapper JAR) هنوز به مخزن افزوده نشده است. CI از Gradle 9.6.0 نصب‌شده در runner استفاده می‌کند؛ برای ساخت محلی نیز Gradle 9.6.0 باید نصب باشد. اضافه‌کردن Wrapper با checksum معتبر، کار باز است.

## ساخت

```bash
gradle --version
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
gradle :app:assembleDebugAndroidTest
gradle :app:lintDebug
```

## نصب روی دستگاه

پس از build موفق، APK دیباگ در مسیر زیر تولید می‌شود:

`app/build/outputs/apk/debug/app-debug.apk`

CI در Run #11 با موفقیت taskهای assembleDebug، testDebugUnitTest، assembleDebugAndroidTest و lintDebug را اجرا کرده است. APK روی runner ساخته شده، اما artifact آن در این Run منتشر/ذخیره نشده و نصب روی دستگاه واقعی هنوز انجام نشده است.

## ساختار فعلی

- `:app`: نقطه ورود برنامه و پوسته Compose
- `gradle/libs.versions.toml`: نسخه‌های ثابت وابستگی‌ها
- `.github/workflows/android-ci.yml`: build، unit tests و lint در CI

در این مرحله عمداً فقط یک ماژول ایجاد شده است. مرزبندی domain/data/platform پس از تثبیت قراردادها و همراه با تست اضافه خواهد شد.

## مستندات

- `PROJECT_KNOWLEDGE_BASE_FA.md`: سند نیازمندی‌ها و چشم‌انداز محصول
- `docs/ANDROID_BOOTSTRAP_DECISIONS_FA.md`: تصمیم‌های پایه ساخت
- پیش‌نویس معماری و ماتریس آزمون دستگاه در PRهای مستقل #5 و #7 در حال بازبینی‌اند و پس از ادغام در این شاخه در دسترس خواهند بود.

## حریم خصوصی

از ثبت شماره تلفن، IMEI، Serial Number یا متن واقعی پیام در issueها، commitها، لاگ‌ها و artefactهای عمومی خودداری کنید.
