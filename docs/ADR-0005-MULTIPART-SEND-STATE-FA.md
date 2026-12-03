# ADR-0005 — ماشین حالت دامنه برای ارسال Multipart SMS

- وضعیت: Proposed
- تاریخ: 2026-11-27
- Issue: #22
- وابستگی: معماری اولیه در PR #5

## زمینه
ارسال چندبخشی SMS از دید کاربر یک عملیات واحد، اما از دید Android مجموعه‌ای از ارسال‌ها و callbackهای مستقل است. callback تکراری، شکست بخشی، process death و انتخاب SIM اشتباه می‌توانند باعث گزارش نادرست یا ارسال تکراری شوند.

## تصمیم
- منطق وضعیت در ماژول pure Kotlin با نام :core:domain پیاده‌سازی می‌شود؛ هیچ Android API، I/O، متن پیام یا شماره تلفنی در این ماژول وجود ندارد.
- هر عملیات باید operationId و subscriptionId حل‌شده داشته باشد؛ ایجاد عملیات بدون subscription معتبر مجاز نیست.
- هر part دارای index صفرمبنا و وضعیت مستقل PENDING، SENT_TO_NETWORK یا FAILED است.
- وضعیت کلی از reducer قطعی محاسبه می‌شود: DRAFT به QUEUED و DISPATCHING، سپس یکی از SENT_TO_NETWORK، PARTIALLY_SENT یا FAILED.
- callback تکراری، index خارج از محدوده یا callback پس از وضعیت نهایی رد می‌شود.
- لغو فقط پیش از شروع dispatch مجاز است؛ پس از dispatch نتیجه نامطمئن نباید با cancel ظاهری پنهان شود.
- SENT_TO_NETWORK به معنی تحویل به گیرنده نیست. delivery report و وضعیت DELIVERED در قرارداد مستقل آینده بررسی می‌شوند.
- هیچ retry خودکار کل عملیات پس از شکست جزئی در این ماژول تعریف نمی‌شود.

## پیامدها
- domain مستقل از Android و قابل آزمون JVM است.
- adapter آینده باید callbackهای SmsManager را به eventهای این ماشین حالت تبدیل کند.
- ذخیره پایدار operation/part state و recovery پس از process death در لایه data/application جداگانه پیاده‌سازی خواهد شد.
- subscriptionId باید پیش از dispatch resolve شود؛ fallback مبهم به default SIM در این قرارداد مجاز نیست.

## آزمون
تست‌های JVM برای ایجاد، ترتیب transitionها، موفقیت کامل، شکست کامل/جزئی، callback تکراری، index نامعتبر، cancel و terminal state اضافه شده‌اند. اجرای واقعی SMS/MMS و آزمون دستگاه در این ADR نیست.

## وضعیت پذیرش
تا موفقیت CI و بازبینی PR، این ADR و ماژول :core:domain در وضعیت Proposed باقی می‌مانند.
