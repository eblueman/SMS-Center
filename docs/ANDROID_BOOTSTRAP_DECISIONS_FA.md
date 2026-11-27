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
| Android Gradle Plugin | 9.5.0 | نسخه ثابت؛ سازگار با Gradle 9.6.0 و JDK 17 طبق مستندات رسمی بررسی‌شده |
| Gradle | 9.6.0 | از طریق Gradle Wrapper رسمی؛ توزیع با SHA-256 ثابت اعتبارسنجی می‌شود |
| Kotlin | 2.4.10 | نسخه ثابت مطابق نمونه پیکربندی مستند رسمی AGP |
| Compose BOM | 2026.06.01 | نسخه انتخاب‌شده برای سازگاری با compileSdk 36؛ در CI Run #11 resolve و build شده است |
| Activity Compose | 1.13.0 | نسخه stable |
| compileSdk | 36 | منطبق با دستگاه مرجع Android 16 |
| targetSdk | 36 | baseline اولیه برای آزمون روی دستگاه مرجع؛ قبل از انتشار باید سیاست Play و رفتار نسخه جدیدتر بازبینی شود |
| minSdk | 26 | **موقت**؛ هنوز تصمیم محصولی نهایی نیست و نیازمند تحلیل بازار/سازگاری است |
| JVM target | 17 | مطابق حداقل JDK اعلام‌شده برای AGP 9.5 |
| applicationId | com.eblueman.smscenter | اولیه؛ پیش از انتشار نهایی قابل تغییر با بررسی اثر مهاجرت است |
| ماژول‌ها | فقط :app | جلوگیری از خردسازی زودهنگام؛ جداسازی domain/platform پس از شکل‌گیری قراردادها |

## حریم خصوصی و مجوزها

اسکلت اولیه هیچ مجوز SMS/MMS، مخاطب، تلفن یا دسترسی ویژه درخواست نمی‌کند. هیچ کد ارسال/دریافت پیام، حذف پیام، فیلترینگ، زمان‌بندی یا ذخیره متن پیام در این مرحله وجود ندارد. اجزای حساس Manifest فقط در Issueهای مستقل و پس از بررسی نقش پیش‌فرض SMS و سیاست Google Play اضافه خواهند شد.

## تصمیم‌های باز

1. نهایی‌سازی minSdk پس از تحلیل نسخه‌های هدف و سهم بازار.
2. بررسی مجدد targetSdk و سیاست Google Play پیش از انتشار.
3. اجرای کامل و تأیید Wrapper در CI و محیط توسعه؛ بررسی تطبیق checksum فایل wrapper JAR با مرجع رسمی.
4. افزودن ماژول‌های domain/data/platform فقط همراه با قرارداد و تست.
5. تکمیل CI با instrumentation/UI tests روی emulator و بررسی dependency/security.
6. بررسی رقبا نسخه‌به‌نسخه پیش از طراحی قابلیت‌های مهم.

## منابع رسمی بررسی‌شده در 2026-11-27

- Android Gradle Plugin 9.5.0 و سازگاری Gradle 9.6.0/JDK 17: https://developer.android.com/build/releases/agp-9-5-0-release-notes
- AGP compatibility table: https://developer.android.com/build/releases/about-agp
- Compose BOM stable 2026.06.01: https://developer.android.com/develop/ui/compose/bom
- Activity Compose 1.13.0: https://developer.android.com/jetpack/androidx/releases/activity

## وضعیت اجرا

CI Run #22 روی commit `11d0ab8598e9537b309930694dafb74e58ba54ba` با موفقیت Gradle Wrapper 9.6.0، بررسی SHA-256 فایل Wrapper JAR، `:app:assembleDebug`، `:app:assembleRelease`، `:app:assembleDebugAndroidTest`، `:app:lintDebug` و `:app:lintRelease` را اجرا کرد. `:app:testDebugUnitTest` با `NO-SOURCE` پایان یافت و unit test واقعی اجرا نشد. تست UI فقط کامپایل شده و اجرای instrumentation روی emulator/device انجام نشده است. APK دیباگ و release unsigned و گزارش‌های lint به‌صورت artifact با retention برابر ۱۴ روز ذخیره شدند؛ نصب/رفتار روی Samsung A73 واقعی تأیید نشده است. Wrapper با checksum توزیع و checksum JAR pin شده است.
