# ADR-0006 — آداپتر Android برای ارسال Multipart SMS

- وضعیت: Proposed
- تاریخ: 2026-11-28
- وابسته به: ADR-0005، PR #23، Issue #25، PR #26

## زمینه
ماژول `:core:domain` ماشین حالت ارسال و نتیجه مستقل هر قطعه را بدون وابستگی به Android تعریف می‌کند. نیاز است dispatch واقعی Android در مرزی جداگانه پیاده‌سازی شود تا انتخاب SIM، segmentation و callbackهای framework قابل آزمون باشند.

## تصمیم‌های فعلی
1. لایه app/platform/sms از طریق `SmsPlatformGateway` به منطق orchestration متصل می‌شود؛ ماژول domain هیچ import از Android SDK ندارد.
2. segmentation فقط با `SmsManager.divideMessage()` انجام می‌شود. طول segment یا حداکثر تعداد segment به‌صورت ثابت در برنامه تعریف نمی‌شود.
3. ارسال فقط با `SmsManager.sendMultipartTextMessage()` انجام می‌شود؛ هیچ API MMS یا fallback خودکار وجود ندارد.
4. Subscription باید از قبل resolve شده باشد. در API 31+ از `Context.getSystemService(SmsManager::class.java).createForSubscriptionId(id)` و در API 26–30 از `SmsManager.getSmsManagerForSubscriptionId(id)` استفاده می‌شود. `SmsManager.getDefault()` در مسیر Dual-SIM ممنوع است.
5. برای هر part دقیقاً یک sent callback handle متمایز لازم است. ساخت PendingIntentهای explicit و یکتا، receiver، ذخیره durable نتیجه و بازیابی پس از process death در مرحله بعد تکمیل می‌شود؛ adapter فعلی این قابلیت‌ها را ادعا نمی‌کند.
6. نتیجه بازگشت synchronous از API فقط پذیرش درخواست توسط framework است؛ نتیجه واقعی هر part از sent callback می‌آید و معادل delivery report نیست.
7. قبل از dispatch، وجود FEATURE_TELEPHONY_MESSAGING، نقش فعال Default SMS و مجوز SEND_SMS بررسی می‌شود. مجوز SMS تا آماده‌شدن UX درخواست Role و مجوز در Manifest قرار نمی‌گیرد.
8. هیچ متن پیام، مقصد، OTP، اطلاعات مخاطب یا شناسه دستگاه نباید در log یا toString اشیا ثبت شود.

## پیامدها و بدهی‌های باز
- adapter اولیه برای JVM fake قابل آزمون است، اما Android framework call و callbackها هنوز به‌صورت instrumentation روی device/emulator آزموده نشده‌اند.
- callback tokenهای PendingIntent باید توسط لایه‌ای durable و مبتنی بر operationId/partIndex ساخته شوند؛ uniqueness باید با requestCode و identity صریح تضمین شود.
- برای callbackهای دیررس/تکراری و process death، persistence و reducer idempotent لازم است.
- خطاهای synchronous مانند SecurityException، IllegalArgumentException و UnsupportedOperationException باید در use case به وضعیت‌های دامنه نگاشت شوند؛ نه اینکه نادیده گرفته شوند.
- Subscription حذف‌شده/غیرفعال باید به نتیجه ناموفق یا نامشخص منجر شود، نه انتخاب خودکار سیم‌کارت دیگر.

## شواهد و منابع
- Android SmsManager: https://developer.android.com/reference/android/telephony/SmsManager
- Google Play SMS permission policy: https://support.google.com/googleplay/android-developer/answer/10208820
- Default handlers: https://developer.android.com/guide/topics/permissions/default-handlers

## وضعیت پذیرش
این ADR تا تکمیل callback receiver/persistence، آزمون‌های خطا، CI موفق و آزمون دستگاه واقعی پذیرفته‌شده نیست.
