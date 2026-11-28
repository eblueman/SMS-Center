# ADR-0011 — ذخیره‌سازی پایدار وضعیت Multipart SMS با Room

- وضعیت: Proposed
- تاریخ: 2026-11-28
- مرتبط: Issue #28، ADR-0005 تا ADR-0010، PR #32

## زمینه

قرارداد پایدار Repository در `:core:domain` تعریف شده است، اما پیاده‌سازی storage باید Android-specific باقی بماند. نیازمندی‌ها شامل تراکنش اتمیک، کلید یکتا، بازیابی process death، callbackهای idempotent و migration قابل آزمون است.

## تصمیم پیشنهادی

1. ماژول مستقل `:core:data` با Android Library Plugin ایجاد شود.
2. Room روی SQLite با schema version صریح و بدون destructive migration استفاده شود.
3. جدول operation فقط شناسه عملیات، subscription ID، وضعیت و timestamp را نگهداری کند.
4. جدول part با کلید مرکب `(operation_id, part_index)` و foreign key با cascade delete ایجاد شود.
5. درج operation و تمام partها در یک transaction انجام شود.
6. شروع dispatch فقط با commit پایدار QUEUED → DISPATCHING مجاز است.
7. callback و aggregate state در یک transaction به‌روزرسانی شوند.
8. startup recovery عملیات QUEUED باقی‌مانده را به NOT_DISPATCHED (پایان قطعی بدون عبور از مرز SmsManager) و عملیات DISPATCHING را به RECONCILIATION_REQUIRED (نتیجه مبهم) منتقل کند؛ هیچ redispatch خودکاری انجام نشود.
9. تمام APIهای repository synchronous باقی بمانند تا قرارداد domain مستقل از coroutine بماند؛ فراخوانی فقط روی I/O executor مجاز است.
10. schema export در مسیر `core/data/schemas` فعال است تا نسخه‌های schema در ادامه همراه migrationها commit شوند.

## حریم خصوصی

هیچ message body، destination address، contact name، OTP، payload یا متن پیام در جداول این repository ذخیره نمی‌شود. این storage صرفاً metadata عملیاتی و نتیجه هر part را نگهداری می‌کند.

## تضمین‌ها و محدودیت‌ها

- Applied فقط پس از بازگشت موفق transaction گزارش می‌شود.
- شکست درج یا transition پایدار، dispatch را متوقف می‌کند.
- درج QUEUED پیش از ایجاد PendingIntent انجام می‌شود؛ در نتیجه هر callback reservation بالقوه به یک operation پایدار قابل بازیابی متصل است.
- اگر آماده‌سازی callback یا ثبت DISPATCHING شکست بخورد، PendingIntentهای ساخته‌شده لغو و QUEUED به NOT_DISPATCHED منتقل می‌شود.
- در startup recovery، برای هر عملیات NOT_DISPATCHED، PendingIntentهای موجود با هویت دقیق و بدون ساخت توکن جدید (`FLAG_NO_CREATE`) پاک‌سازی می‌شوند. عملیات DISPATCHING پاک‌سازی نمی‌شود، چون ممکن است framework ارسال را پذیرفته باشد.
- callback تکراری یکسان no-op و callback متعارض رد می‌شود.
- callback دیررس می‌تواند part unresolved را در وضعیت reconciliation حل کند.
- عملیات QUEUED باقی‌مانده پس از process death به NOT_DISPATCHED تبدیل می‌شود؛ چون قرارداد اجازه فراخوانی SmsManager را پیش از commit وضعیت DISPATCHING نمی‌دهد. این وضعیت terminal است و beginDispatch/callback را نمی‌پذیرد.
- startup recovery باید پیش از فعال شدن dispatchهای جدید اجرا شود؛ dispatcher تا دریافت readiness موفق، درخواست ارسال را بدون انتظار مسدودکننده رد می‌کند. شکست recovery readiness را غیرفعال نگه می‌دارد و عملیات بازیابی هرگز به صف ارسال مجدد وارد نمی‌شود.
- تراکنش SQLite و اثر خارجی SmsManager/network یک تراکنش مشترک نیستند؛ Exactly-once قابل تضمین نیست.
- crash پس از ثبت DISPATCHING ممکن است قبل یا بعد از فراخوانی framework رخ داده باشد؛ وضعیت باید مبهم بماند.
- هیچ migration مخرب یا fallback به destructive migration مجاز نیست.

## اعتبارسنجی

- آزمون transaction و uniqueness در Room instrumentation.
- آزمون callbackهای out-of-order، duplicate و conflicting.
- آزمون process recreation با database file-backed.
- آزمون startup recovery برای هر دو حالت QUEUED و DISPATCHING، و اثبات عدم امکان beginDispatch مجدد.
- آزمون process recreation با یک عملیات QUEUED باقی‌مانده که باید NOT_DISPATCHED شود.
- آزمون لغو PendingIntent فقط در صورت وجود و با هویت دقیق operation/part.
- آزمون ترتیب پایدارسازی QUEUED پیش از ساخت callback و پاک‌سازی callbackهای نیمه‌آماده در شکست.
- آزمون orchestration که ثابت کند شکست commit باعث عدم فراخوانی SmsManager می‌شود.
- اجرای build، lint، JVM tests و compile شدن instrumentation در CI.
- آزمون instrumentation فقط زمانی PASS است که روی emulator/runner واقعی اجرا شود؛ skipped به‌عنوان PASS گزارش نمی‌شود.

## وضعیت پیاده‌سازی recovery

در تغییر تکمیلی PR بعدی، وضعیت دامنه NOT_DISPATCHED و transition امن QUEUED → NOT_DISPATCHED اضافه شده است. پیاده‌سازی Room در یک transaction، QUEUEDها را terminalize و DISPATCHINGها را reconcile می‌کند. این تغییر هنوز نیازمند اجرای واقعی instrumentation روی emulator است. `SmsCenterApplication` فقط پس از commit موفق recovery، readiness را فعال می‌کند. `PersistedMultipartSmsDispatcher` این readiness را پیش از هرگونه persistence یا آماده‌سازی callback بررسی می‌کند؛ در حالت not-ready هیچ ذخیره‌سازی یا فراخوانی SmsManager انجام نمی‌شود. پس از readiness، ابتدا QUEUED به‌صورت durable ثبت می‌شود و سپس PendingIntentها ساخته می‌شوند. شکست آماده‌سازی، callbackهای ساخته‌شده را لغو و operation را NOT_DISPATCHED می‌کند. recovery نیز PendingIntentهای باقی‌مانده برای عملیات NOT_DISPATCHED را با FLAG_NO_CREATE پاک‌سازی می‌کند. این بررسی غیرمسدودکننده است و dispatch را روی main thread منتظر I/O نمی‌گذارد. recovery علاوه بر عملیات تازه terminal شده، عملیات NOT_DISPATCHED قبلی را نیز برای تلاش مجدد پاک‌سازی callbackها برمی‌گرداند؛ این رفتار idempotent است و از ساخت PendingIntent جدید جلوگیری می‌کند.

## پیامدها

Room وابستگی و هزینه schema/migration ایجاد می‌کند، اما دسترسی تراکنشی و queryهای type-safe را فراهم می‌کند. اندازه و retention این metadata در مرحله بعد با نیازهای diagnostics هماهنگ می‌شود؛ این دیتابیس فعلاً جایگزین سامانه Black-box Logging نیست.
