# SMS-Center

برنامه اندروید مدیریت SMS با تمرکز بر پیام‌رسانی قابل اتکا، Multipart SMS، فیلترینگ قابل تنظیم و حریم خصوصی.

## وضعیت فعلی

**0.1.0-alpha01 — اسکلت اولیه در حال بازبینی**

در این مرحله ساختار پایه Android، نقطه ورود Compose و یک تست UI اولیه ایجاد شده است. ارسال/دریافت SMS، MMS، فیلترینگ، حذف پیام و زمان‌بندی هنوز پیاده‌سازی نشده‌اند. هیچ مجوز SMS/MMS در Manifest اولیه درخواست نمی‌شود.

## ابزارهای ساخت

- JDK 17
- Gradle Wrapper 9.9.3 (با checksum رسمی)
- Android SDK Platform 36 و Build Tools 36.0.0
- Android Gradle Plugin 9.5.3
- Kotlin 2.4.21
- Jetpack Compose BOM 2026.06.01

Gradle Wrapper رسمی در مخزن قرار گرفته و توزیع Gradle با `distributionSha256Sum` قفل شده است. برای ساخت محلی، نصب سراسری Gradle لازم نیست؛ JDK 17 و Android SDK کافی است.

## ساخت

```bash
./gradlew --version
./gradlew :app:assembleDebug
./gradlew :core:domain:test
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebugAndroidTest
./gradlew :app:lintDebug
```

## نصب روی دستگاه

پس از build موفق، APK دیباگ در مسیر زیر تولید می‌شود:

`app/build/outputs/apk/debug/app-debug.apk`

CI Run #26 با Gradle Wrapper 9.9.3، بررسی SHA-256 فایل Wrapper JAR، assembleDebug، assembleRelease، assembleDebugAndroidTest، lintDebug، lintRelease و ۱۰ تست JVM واقعی در :core:domain:test موفق شد. task مربوط به :app:testDebugUnitTest همچنان NO-SOURCE است. تست UI فقط کامپایل شده و اجرای آن روی emulator در Issue #20 پیگیری می‌شود. APK دیباگ و release unsigned، گزارش‌های lint و گزارش تست دامنه به‌صورت artifact با retention برابر ۱۴ روز ذخیره شده‌اند؛ نصب روی دستگاه واقعی انجام نشده است.

## ساختار فعلی

- `:app`: نقطه ورود برنامه و پوسته Compose
- `:core:domain`: مدل و ماشین حالت pure Kotlin برای ارسال Multipart SMS؛ مستقل از Android SDK و دارای تست‌های JVM
- `gradle/libs.versions.toml`: نسخه‌های ثابت وابستگی‌ها
- `.github/workflows/android-ci.yml`: build، unit tests و lint در CI

مرزبندی domain آغاز شده است؛ ماژول‌های data و platform پس از تثبیت قراردادها و همراه با تست اضافه خواهند شد.

## مستندات

- `PROJECT_KNOWLEDGE_BASE_FA.md`: سند نیازمندی‌ها و چشم‌انداز محصول
- `docs/ANDROID_BOOTSTRAP_DECISIONS_FA.md`: تصمیم‌های پایه ساخت
- پیش‌نویس معماری و ماتریس آزمون دستگاه در PRهای مستقل #5 و #7 در حال بازبینی‌اند و پس از ادغام در این شاخه در دسترس خواهند بود.

## حریم خصوصی

از ثبت شماره تلفن، IMEI، Serial Number یا متن واقعی پیام در issueها، commitها، لاگ‌ها و artefactهای عمومی خودداری کنید.
