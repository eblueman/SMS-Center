# تصمیم‌های پایه ساخت پروژه Android

- شناسه: ADR-BOOTSTRAP-001
- نسخه: 0.1.0
- تاریخ: 2026-11-27
- وضعیت: Proposed / نیازمند بازبینی PR

## تصمیم‌های فعلی

| موضوع | مقدار | وضعیت و توضیح |
|---|---|---|
| زبان | Kotlin | انتخاب اولیه |
| UI toolkit | Jetpack Compose + Material 3 | انتخاب اولیه؛ ارزیابی RTL و دسترس‌پذیری ادامه دارد |
| Build system | Gradle Kotlin DSL | انتخاب اولیه |
| Android Gradle Plugin | 9.5.3 | نسخه patch فعلی؛ سازگار با Gradle 9.6.0+ و JDK 17 |
| Gradle | 9.9.3 | از طریق Gradle Wrapper رسمی؛ توزیع با SHA-256 ثابت اعتبارسنجی می‌شود |
| Kotlin | 2.4.21 | نسخه patch فعلی برای Android و JVM domain |
| Compose BOM | 2026.06.01 | نسخه انتخاب‌شده برای سازگاری با compileSdk 36؛ در CI Run #11 resolve و build شده است |
| Activity Compose | 1.13.0 | نسخه stable |
| compileSdk | 36 | منطبق با دستگاه مرجع Android 16 |
| targetSdk | 36 | baseline اولیه برای آزمون روی دستگاه مرجع؛ قبل از انتشار باید سیاست Play و رفتار نسخه جدیدتر بازبینی شود |
| minSdk | 26 | **موقت**؛ هنوز تصمیم محصولی نهایی نیست و نیازمند تحلیل بازار/سازگاری است |
| JVM target | 17 | مطابق حداقل JDK اعلام‌شده برای AGP 9.5 |
| applicationId | com.eblueman.smscenter | اولیه؛ پیش از انتشار نهایی قابل تغییر با بررسی اثر مهاجرت است |
| ماژول‌ها | :app و :core:domain | domain مستقل از Android برای مدل‌ها و ماشین حالت؛ data/platform بعداً با قرارداد و تست اضافه می‌شوند |

## حریم خصوصی و مجوزها

اسکلت اولیه هیچ مجوز SMS/MMS، مخاطب، تلفن یا دسترسی ویژه درخواست نمی‌کند. هیچ کد ارسال/دریافت پیام، حذف پیام، فیلترینگ، زمان‌بندی یا ذخیره متن پیام در این مرحله وجود ندارد. اجزای حساس Manifest فقط در Issueهای مستقل و پس از بررسی نقش پیش‌فرض SMS و سیاست Google Play اضافه خواهند شد.

## تصمیم‌های باز

1. نهایی‌سازی minSdk پس از تحلیل نسخه‌های هدف و سهم بازار.
2. بررسی مجدد targetSdk و سیاست Google Play پیش از انتشار.
3. اجرای کامل و تأیید Wrapper در CI و محیط توسعه؛ بررسی تطبیق checksum فایل wrapper JAR با مرجع رسمی.
4. افزودن ماژول‌های data/platform فقط همراه با قرارداد و تست.
5. تکمیل CI با instrumentation/UI tests روی emulator و بررسی dependency/security.
6. بررسی رقبا نسخه‌به‌نسخه پیش از طراحی قابلیت‌های مهم.

## منابع رسمی بررسی‌شده در 2026-11-27

- Android Gradle Plugin 9.5.3 و سازگاری Gradle 9.6.0/JDK 17: https://developer.android.com/build/releases/agp-9-5-0-release-notes
- AGP compatibility table: https://developer.android.com/build/releases/about-agp
- Compose BOM stable 2026.06.01: https://developer.android.com/develop/ui/compose/bom
- Activity Compose 1.13.0: https://developer.android.com/jetpack/androidx/releases/activity

## وضعیت اجرا

CI Run #26 روی commit `d7763fb427698d5bb6d79866b14361d9ce6bda0c` با موفقیت Wrapper 9.9.3، بررسی SHA-256 Wrapper JAR، debug/release assemble، debug/release lint، کامپایل AndroidTest و ۱۰ تست JVM واقعی در `:core:domain:test` را اجرا کرد. `:app:testDebugUnitTest` همچنان `NO-SOURCE` است. تست UI فقط کامپایل شده و اجرای instrumentation روی emulator/device انجام نشده است. APK دیباگ و release unsigned و گزارش‌های lint/test به‌صورت artifact با retention برابر ۱۴ روز ذخیره شدند؛ نصب/رفتار روی Samsung A73 واقعی تأیید نشده است. چهار finding باقی‌مانده در Issue #24 ثبت شده‌اند.
