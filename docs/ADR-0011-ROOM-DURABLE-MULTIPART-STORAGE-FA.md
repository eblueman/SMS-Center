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
8. startup recovery تمام DISPATCHINGهای unresolved را به RECONCILIATION_REQUIRED منتقل کند؛ هیچ redispatch خودکاری انجام نشود.
9. تمام APIهای repository synchronous باقی بمانند تا قرارداد domain مستقل از coroutine بماند؛ فراخوانی فقط روی I/O executor مجاز است.
10. schema export در مسیر `core/data/schemas` فعال است تا نسخه‌های schema در ادامه همراه migrationها commit شوند.

## حریم خصوصی

هیچ message body، destination address، contact name، OTP، payload یا متن پیام در جداول این repository ذخیره نمی‌شود. این storage صرفاً metadata عملیاتی و نتیجه هر part را نگهداری می‌کند.

## تضمین‌ها و محدودیت‌ها

- Applied فقط پس از بازگشت موفق transaction گزارش می‌شود.
- شکست درج یا transition پایدار، dispatch را متوقف می‌کند.
- callback تکراری یکسان no-op و callback متعارض رد می‌شود.
- callback دیررس می‌تواند part unresolved را در وضعیت reconciliation حل کند.
- تراکنش SQLite و اثر خارجی SmsManager/network یک تراکنش مشترک نیستند؛ Exactly-once قابل تضمین نیست.
- crash پس از ثبت DISPATCHING ممکن است قبل یا بعد از فراخوانی framework رخ داده باشد؛ وضعیت باید مبهم بماند.
- هیچ migration مخرب یا fallback به destructive migration مجاز نیست.

## اعتبارسنجی

- آزمون transaction و uniqueness در Room instrumentation.
- آزمون callbackهای out-of-order، duplicate و conflicting.
- آزمون process recreation با database file-backed.
- آزمون startup reconciliation و منع شروع dispatch مجدد.
- آزمون orchestration که ثابت کند شکست commit باعث عدم فراخوانی SmsManager می‌شود.
- اجرای build، lint، JVM tests و compile شدن instrumentation در CI.
- آزمون instrumentation فقط زمانی PASS است که روی emulator/runner واقعی اجرا شود؛ skipped به‌عنوان PASS گزارش نمی‌شود.

## پیامدها

Room وابستگی و هزینه schema/migration ایجاد می‌کند، اما دسترسی تراکنشی و queryهای type-safe را فراهم می‌کند. اندازه و retention این metadata در مرحله بعد با نیازهای diagnostics هماهنگ می‌شود؛ این دیتابیس فعلاً جایگزین سامانه Black-box Logging نیست.
