# قرارداد فنی سامانه ثبت رخداد جعبه‌سیاه

- نسخه: 0.1.0
- وضعیت: طراحی پیشنهادی؛ نیازمند بازبینی پیش از پیاده‌سازی
- مرتبط: Issue #12، PR #13، ADR-0004
- ماژول مالک: diagnostics-logging (نام ماژول Gradle نهایی نشده)

## 1. مرز مسئولیت

سامانه Logging فقط رخدادهای فنی پالایش‌شده را ثبت می‌کند. این سامانه:
- منبع حقیقت وضعیت پیام یا حذف نیست؛ وضعیت واقعی باید از SMS Core و Message Deletion Engine دریافت شود.
- نباید تصمیم فیلتر، ارسال، دریافت یا حذف را تغییر دهد.
- نباید متن پیام یا داده مخاطب را دریافت کند؛ API باید به‌جای مدل پیام، event code و attributeهای allowlist شده بگیرد.
- نباید در صورت شکست، استثنا را به مسیر عملیاتی پیام‌رسانی منتقل کند.

## 2. قرارداد دامنه Kotlin

این قطعه قرارداد مفهومی است، نه کد آماده کامپایل. نام package و محل نهایی پس از تثبیت ماژول‌بندی تعیین می‌شود.

```kotlin
enum class LogSeverity { DEBUG, INFO, WARN, ERROR, CRITICAL }

enum class LogModule {
    APP_LIFECYCLE, PERMISSIONS, SMS_CORE, MULTIPART,
    SIM_SELECTION, FILTERING, DELETION, SCHEDULING,
    NOTIFICATIONS, STORAGE, SECURITY
}

@JvmInline
value class EventCode(val value: String)

@JvmInline
value class CorrelationId(val value: String)

sealed interface SafeValue {
    data class Text(val value: String) : SafeValue
    data class Integer(val value: Long) : SafeValue
    data class Decimal(val value: Double) : SafeValue
    data class Flag(val value: Boolean) : SafeValue
}

data class DiagnosticEvent(
    val occurredAtEpochMs: Long,
    val severity: LogSeverity,
    val module: LogModule,
    val code: EventCode,
    val correlationId: CorrelationId?,
    val durationMs: Long?,
    val attributes: Map<String, SafeValue>
)

interface BlackBoxLogger {
    fun tryRecord(event: DiagnosticEvent): RecordEnqueueResult
    suspend fun flush(): FlushResult
}

sealed interface RecordEnqueueResult {
    data object Enqueued : RecordEnqueueResult
    data object DroppedByBackpressure : RecordEnqueueResult
    data object RejectedBySchema : RecordEnqueueResult
    data object LoggerUnavailable : RecordEnqueueResult
}

data class FlushResult(
    val persistedCount: Int,
    val failedCount: Int
)
```

قواعد قرارداد:
- `tryRecord` باید سریع، non-blocking و بدون I/O باشد.
- پیاده‌سازی نباید exception مربوط به storage را به caller پرتاب کند.
- `flush` فقط برای lifecycle/test/diagnostics مجاز است و نباید در Main Thread فراخوانی شود.
- هر event code باید در registry مستند و دارای schema attribute مشخص باشد.
- استفاده از پیام آزاد، map دلخواه خارج از registry یا ثبت مستقیم Throwable ممنوع است.
- ورودی‌های رشته‌ای محدودیت طول دارند و پیش از enqueue پالایش می‌شوند.

## 3. Event Registry اولیه

| کد رخداد | ماژول | سطح معمول | Attributeهای مجاز نمونه |
|---|---|---|---|
| APP_PROCESS_STARTED | APP_LIFECYCLE | INFO | process_role |
| APP_RECOVERED_AFTER_RESTART | APP_LIFECYCLE | INFO | recovery_state |
| PERMISSION_STATE_CHANGED | PERMISSIONS | INFO/WARN | permission_code, granted |
| SMS_SEND_REQUESTED | SMS_CORE | INFO | subscription_slot, recipient_count |
| SMS_SEND_RESULT | SMS_CORE | INFO/ERROR | result_code, elapsed_ms |
| MULTIPART_SEND_STARTED | MULTIPART | INFO | part_count, encoding_family |
| MULTIPART_PART_RESULT | MULTIPART | INFO/ERROR | part_index, result_code |
| SIM_SELECTION_CHANGED | SIM_SELECTION | INFO | subscription_slot |
| FILTER_RULE_EVALUATED | FILTERING | DEBUG/INFO | rule_id_internal, outcome_code |
| DELETE_REQUESTED | DELETION | INFO | candidate_count |
| DELETE_PROVIDER_RESULT | DELETION | INFO/WARN/ERROR | affected_count, provider_result |
| DELETE_READBACK_VERIFIED | DELETION | INFO | verified_count |
| DELETE_READBACK_MISMATCH | DELETION | ERROR | expected_count, observed_count |
| SCHEDULE_EXECUTION_RESULT | SCHEDULING | INFO/ERROR | work_result |
| LOGGER_STORAGE_FAILURE | STORAGE | ERROR | failure_code |
| LOGGER_BACKPRESSURE | STORAGE | WARN | dropped_count, queue_depth |

مقادیر بالا نمونه‌اند و قبل از پیاده‌سازی باید به registry نهایی تبدیل شوند. شناسه قاعده فقط شناسه داخلی تصادفی/غیرقابل‌شناسایی است و نباید شامل شماره یا متن پیام باشد.

## 4. مدل ذخیره‌سازی

جدول پیشنهادی `diagnostic_events`:
- `id INTEGER PRIMARY KEY`
- `occurred_at_ms INTEGER NOT NULL`
- `severity INTEGER NOT NULL`
- `module TEXT NOT NULL`
- `event_code TEXT NOT NULL`
- `correlation_id TEXT NULL`
- `duration_ms INTEGER NULL`
- `schema_version INTEGER NOT NULL`
- `attributes_json TEXT NOT NULL`

شاخص‌های پیشنهادی:
- `(occurred_at_ms)`
- `(severity, occurred_at_ms)`
- `(correlation_id, occurred_at_ms)`
- `(module, occurred_at_ms)`

ترتیب زمانی باید با `id` به‌عنوان tie-breaker پایدار شود. attribute JSON فقط serialization از SafeValueهای registry است؛ این ستون مجوز ذخیره arbitrary JSON نیست.

## 5. صف و سیاست فشار

- صف bounded و تک‌نویسنده باشد.
- writer با batch محدود و transaction کوتاه بنویسد.
- در پرشدن صف، ابتدا DEBUG و سپس INFO قابل حذف/ادغام هستند.
- برای WARN/ERROR/CRITICAL سهمیه رزروشده مستقل در نظر گرفته شود.
- رخدادهای CRITICAL نباید موجب blocking یا crash مسیر اصلی شوند؛ اگر حتی سهمیه رزرو نیز پر شد، شمارنده افت رخداد افزایش یابد و logger وضعیت degraded بگیرد.
- رخدادهای پرتکرار یکسان می‌توانند در بازه کوتاه تجمیع شوند؛ شمارنده تعداد تکرار و اولین/آخرین زمان حفظ شود.
- هیچ تضمینی برای eventهای هنوز flush‌نشده پس از process kill داده نمی‌شود.

## 6. Retention و ظرفیت

Retention پس از batch و در startup به‌صورت محدود اجرا می‌شود، نه پس از هر رکورد.

برای هر کلاس نگهداری، سه حد مستقل اعمال می‌شود:
1. `max_rows`
2. `max_bytes`
3. `max_age_ms`

سیاست دو کلاس:
- عمومی: DEBUG و INFO
- مهم: WARN و ERROR و CRITICAL

مقادیر واقعی تا اجرای benchmark تعیین نمی‌شوند. benchmark باید نرخ رخداد و اندازه رکورد در سناریوهای دریافت/ارسال عادی، Multipart با چندین بخش، خطاهای تکراری، burst و فعالیت طولانی را اندازه بگیرد. ظرفیت به‌گونه‌ای تعیین شود که پنجره تشخیصی هدف در سناریوی خطای واقعی پوشش داده شود، نه بر اساس یک عدد قراردادی.

## 7. قرارداد حریم خصوصی

موارد ممنوع:
- body یا snippet پیام
- شماره تلفن یا آدرس ایمیل
- نام/شناسه مخاطب یا thread ID قابل نگاشت
- OTP، رمز، token، header احراز هویت
- محتوای MMS و نام فایل پیوست
- URIهای حاوی شماره یا query حساس
- exception message خام بدون پالایش

مجاز با allowlist:
- شمارنده‌ها، مدت عملیات، enumهای نتیجه، تعداد بخش‌ها، نوع encoding، slot سیم‌کارت به‌صورت index محلی و وضعیت مجوز.
- correlation ID تصادفی و فاقد معنای شخصی.

آزمون privacy باید از داده‌های canary استفاده کند و با جست‌وجوی بایت/متن در DB، WAL، فایل export و گزارش‌های تست، عدم نشت را اثبات کند.

## 8. APIهای تکمیلی موردنیاز

- `LoggerHealthSnapshot`: وضعیت writer، عمق صف، آخرین flush، شمارنده dropped/evicted/failures، حجم فعلی.
- `RetentionPolicy`: حدود ردیف/بایت/سن برای هر کلاس.
- `DiagnosticExportUseCase`: تولید گزارش موقت پالایش‌شده فقط پس از تأیید کاربر.
- `EventCodeRegistry`: تعریف event code و schema attributeها.
- `CorrelationIdFactory`: تولید شناسه تصادفی برای یک عملیات؛ شناسه باید در تمام لایه‌های مرتبط پاس داده شود.

این APIها فقط در لایه diagnostics قابل دسترسی‌اند؛ ماژول UI نباید مستقیم به DAO یا فایل DB دسترسی داشته باشد.

## 9. آزمون‌های الزامی

### Unit
- اعتبارسنجی event code و attribute schema
- رد attribute ناشناخته و طول نامعتبر
- تولید و propagation شناسه همبستگی
- ترتیب اولویت و backpressure
- retention مستقل بر اساس rows/bytes/age

### Integration
- transaction و batch write
- query بر اساس correlation ID و بازه زمانی
- migration نسخه schema
- بازیابی DB با آخرین رکورد ناقص
- export و redaction

### Stress / Fault injection
- burstهای پیوسته و صف پر
- فضای ذخیره‌سازی ناکافی و خطای I/O
- writer متوقف یا کند
- حجم بالای ERROR و CRITICAL
- process kill پیش از commit، حین commit و بعد از commit

### Device
- اندازه‌گیری enqueue latency، writer throughput، CPU، RAM، I/O و battery
- اجرای سناریو روی Galaxy A73 / Android 16 / One UI 8
- اجرای مقایسه‌ای روی یک دستگاه میان‌رده دیگر
- اطمینان از عدم انجام I/O در Main Thread

## 10. معیار تکمیل

این قابلیت فقط پس از عبور از تمام آزمون‌های امنیت، حریم خصوصی، عملکرد، بازیابی و دستگاه واقعی می‌تواند از IMPLEMENTED به TESTED و سپس ACCEPTED ارتقا یابد. وجود کلاس logger یا ذخیره چند رکورد به‌تنهایی معیار تکمیل نیست.
