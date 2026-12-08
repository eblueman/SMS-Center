# ADR-0015 — قرارداد ارزیابی محلی و قطعی قواعد فیلترینگ SMS

- وضعیت: Proposed
- تاریخ: 2026-12-08
- مرتبط: Issue #74، Issue #73، `PROJECT_KNOWLEDGE_BASE_FA.md`
- شاخه پیاده‌سازی اولیه: `feat/issue-74-domain-filter-evaluator`

## ۱. زمینه و شواهد بنچمارک

این بررسی بر اسناد رسمی و فهرست‌های فروشگاه برنامه‌ها متکی است؛ قابلیت مستندشده را نباید با آزمون مستقیم نسخه نصب‌شده یکسان دانست.

| محصول | قابلیت مستندشده | نوع شاهد و محدودیت |
|---|---|---|
| Google Messages | مسدودسازی مکالمه، گزارش اختیاری spam، پوشه Spam & blocked؛ حفاظت spam روی دستگاه و در بعضی سناریوها بررسی URL/سرویس ابری | مستندات رسمی پشتیبانی Google؛ جزئیات ممکن است برحسب کشور/دستگاه فرق کند. گزارش spam می‌تواند شماره و پیام‌های اخیر را با Google به اشتراک بگذارد. |
| Pulse SMS | Blocklist برای شماره و عبارت؛ عبارت‌ها case-insensitive و بدون Regex؛ پوشه پیام‌های مسدودشده، بازگردانی پیام و Allowed Messages برای عبور از Blocklist | مقالات رسمی پشتیبانی Pulse؛ صفحات در ۲۰۲۵ منتشر/به‌روزرسانی شده‌اند، اما شماره نسخه برنامه در مقاله مشخص نیست. |
| Textra SMS | message blocker / blocklisting، pin، زمان‌بندی و امکانات تجربه پیام‌رسانی | فهرست Google Play با تاریخ به‌روزرسانی ۲۷ ژوئیه ۲۰۲۶؛ نسخه دقیق مشاهده‌شده در این بررسی ثبت نشده است. |
| Microsoft SMS Organizer | مسدودسازی فرستندگان spam، فیلتر پیام‌های خوانده‌نشده و عملکرد آفلاین | فهرست Google Play؛ نسخه دقیق مشاهده‌شده در این بررسی ثبت نشده است. |

### نتیجه طراحی

1. Blocklist بر اساس شماره و عبارت، قابلیت پایه و قابل فهمی است؛ برای Beta باید در کنار آن نتیجه قابل توضیح و پوشه/قرنطینه داخلی داشته باشیم.
2. Allowlist باید بتواند به‌طور پیش‌فرض بر Blocklist غلبه کند؛ این رفتار در مستندات Pulse برای Allowed Messages صریح است.
3. Pulse برای Blocklist از Regex استفاده نمی‌کند و دلیل ایمنی را ذکر می‌کند؛ بااین‌حال سند نیازمندی SMS-Center صراحتاً Regex را با اعتبارسنجی و محدودیت زمان اجرا جزو دامنه موتور فیلتر می‌داند. بنابراین Regex از دامنه کامل محصول حذف نمی‌شود؛ فقط در PR اولیه evaluator پیاده‌سازی نشده و باید در مرحله مستقل با موتور linear-time یا زیرمجموعه امن، اعتبارسنجی، سقف اندازه و آزمون الگوهای پرهزینه اضافه شود. استفاده مستقیم از Regex backtracking نامحدود روی receiver/Main Thread مجاز نیست.
4. گزارش spam و پردازش ابری Google را نباید بدون رضایت کاربر تقلید کرد. موتور این پروژه local-first است و داده پیام/شماره را به بیرون ارسال نمی‌کند.
5. مسدودسازی، قرنطینه، mute و حذف، عملیات یکسانی نیستند. تصمیم evaluator صرفاً نتیجه قاعده است و هیچ side effect یا ادعای حذف موفق ایجاد نمی‌کند.

منابع رسمی:
- Google Messages — Block and report spam: https://support.google.com/messages/answer/9061432
- Google Messages — Spam and scam protection/privacy: https://support.google.com/messages/answer/9327903
- Pulse SMS — BlockList: https://support.pulsesms.app/hc/en-us/articles/15932867200155-Pulse-SMS-How-does-the-BlockList-work
- Pulse SMS — Allowed Messages: https://support.pulsesms.app/hc/en-us/articles/31768198343835-Pulse-SMS-Allowed-Messages-Whitelist-Feature
- Pulse SMS — Managing Blocked Messages: https://support.pulsesms.app/hc/en-us/articles/31767343073819-Pulse-SMS-Managing-Blocked-Messages
- Textra SMS — Google Play: https://play.google.com/store/apps/details?id=com.textra
- Microsoft SMS Organizer — Google Play: https://play.google.com/store/apps/details?id=com.microsoft.android.smsorganizer

## ۲. تصمیم معماری

1. هسته ارزیابی در `:core:domain` و بدون وابستگی به Android، Room، UI یا شبکه قرار می‌گیرد.
2. ورودی evaluator شامل فرستنده (در صورت موجود بودن)، متن و جهت پیام است. زمان ارزیابی به‌صورت پارامتر صریح تزریق می‌شود تا آزمون قطعی باشد.
3. شرط‌های نسخه اول:
   - فرستنده دقیق؛
   - پیش‌شماره فرستنده؛
   - متن شامل عبارت؛
   - متن دقیق؛
   - وجود حداقل یکی از کلمات کلیدی؛
   - جهت پیام.
4. چند شرط با ALL یا ANY ترکیب می‌شوند. در ANY، ترتیب شرط‌ها بخشی از قرارداد reason-code است و اولین شرط منطبق گزارش می‌شود.
5. قاعده دارای شناسه یکتا، enabled، priority، effect، match mode، conditions و زمان انقضا است.
6. قاعده منقضی است اگر `expiresAtEpochMillis <= nowEpochMillis`.
7. Allowlist با effect برابر ALLOW است و به‌صورت پیش‌فرض پیش از قواعد دیگر ارزیابی می‌شود. تنها با تنظیم صریح `allowlistOverridesRules=false` همه قواعد در یک ترتیب اولویت رقابت می‌کنند.
8. ترتیب قطعی قواعد: priority نزولی، سپس rule ID صعودی. شناسه تکراری به‌عنوان پیکربندی نامعتبر رد می‌شود.
9. effectهای دامنه: ALLOW، BLOCK، QUARANTINE و MARK_ONLY. این مقادیر صرفاً intent هستند؛ مجوز و موفقیت عملیات Android را تضمین نمی‌کنند.
10. evaluator هیچ داده حساس را در نتیجه بازنمی‌گرداند؛ فقط rule ID، effect و reason code. متن پیام، شماره و keyword منطبق در diagnostics قرار نمی‌گیرد.
11. Regex ایمن، شرط‌های contact/time/SIM و شرط contains-not در زیرمرحله‌های بعدی evaluator اضافه می‌شوند. شبکه و ML خارج از این دامنه‌اند. ذخیره‌سازی، اعلان، حذف از Telephony Provider و تغییر نقش پیش‌فرض side effectهای لایه‌های جدا هستند.
12. ارزیابی باید خارج از Main Thread انجام شود.

## ۳. نرمال‌سازی متن و شماره

- Unicode NFKC و lowercase با Locale.ROOT.
- تبدیل Arabic Yeh به Persian Yeh و Arabic Kaf به Persian Kaf.
- حذف Tatweel و اعراب عربی در بازه‌های تعریف‌شده.
- تبدیل ارقام ده‌دهی Unicode به رقم ASCII.
- فشرده‌سازی دنباله whitespace و trim.
- برای شماره، علاوه بر موارد فوق فاصله و جداکننده‌های رایج `-`, `(`, `)`, `.` حذف می‌شوند؛ علامت `+` حفظ می‌شود.
- هیچ تبدیل country-code، حذف صفر ابتدایی یا حدس کشور انجام نمی‌شود.

این نرمال‌سازی به معنی یکسان‌بودن تمام شماره‌های محلی/بین‌المللی نیست؛ داده شماره باید از منبع معتبر و با فرمت مشخص به evaluator داده شود.

## ۴. محدودیت‌های منابع

برای محدودکردن هزینه ارزیابی:
- حداکثر ۲۵۶ قاعده در هر فراخوانی؛
- حداکثر ۸ شرط در هر قاعده؛
- حداکثر ۱۶ keyword در شرط KeywordAny؛
- حداکثر ۶۵٬۵۳۶ واحد UTF-16 برای متن پیام؛
- حداکثر ۲۵۶ نویسه برای phrase/keyword؛
- حداکثر ۴٬۰۹۶ نویسه برای BodyExact.

ورودی خارج از این حدود در زمان ساخت مدل رد می‌شود؛ تعداد قواعد بیش از حد و شناسه تکراری نتیجه InvalidConfiguration می‌دهد. قبل از پذیرش نهایی، benchmark با مجموعه‌های واقعی اما بدون PII روی دستگاه هدف الزامی است.

## ۵. آزمون و معیار پذیرش

- تست exact/prefix، contains/not-contains/exact body، keywords، direction، time، SIM، contact permission و ALL/ANY.\n- تست Regex معتبر/نامعتبر/پرهزینه با تضمین زمان محدود یا موتور linear-time؛ هیچ regex ناامن نباید روی receiver اجرا شود.
- تست تقدم allowlist حتی در برابر block با priority بالاتر و تست خاموش‌کردن صریح این تقدم.
- تست ترتیب priority و tie-breaker شناسه.
- تست enabled، expiry و مرز دقیق زمان انقضا.
- تست normalization فارسی/عربی، ارقام فارسی/عربی/لاتین، فاصله و جداکننده شماره.
- تست شناسه تکراری، تعداد قواعد بیش از حد و زمان منفی.
- تست defensive copy برای مجموعه شروط و keywordها.
- benchmark در برابر حداکثر اندازه ورودی و تعداد قواعد؛ اجرای production باید روی executor مناسب باشد.
- تست integration برای persistence، restart، migration و UI در PRهای بعدی لازم است.
- آزمون end-to-end باید نشان دهد BLOCK/QUARANTINE بدون مجوز مناسب به حذف واقعی پیام تبدیل نمی‌شود و نتیجه حذف فقط پس از read-back تأییدشده اعلام می‌شود.

## ۶. وضعیت تحویل

این ADR و evaluator اولیه فقط زیرمجموعه pure-domain را پوشش می‌دهند. شرط‌های contains-not، Regex ایمن، نام مخاطب با مجوز، زمان، SIM، Rule persistence/version migration، repository، UI ساخت/ویرایش، پوشه قرنطینه، اتصال به inbound receiver، کنترل اعلان، عملیات مجاز Telephony Provider، benchmark دستگاه و آزمون end-to-end هنوز تکمیل نشده‌اند. تا تکمیل این موارد، Issue #74 و قابلیت Filtering در وضعیت Accepted قرار نمی‌گیرند.
