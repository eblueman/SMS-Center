> این سند برای حفظ سابقه تصمیم‌های قبلی بایگانی شده است. از تاریخ 2026-11-28، قابلیت MMS از دامنه محصول SMS-Center حذف شده و این سند مبنای پیاده‌سازی نیست. تصمیم جاری در [ADR-0013](../../ADR-0013-REMOVE-MMS-AND-REASSESS-DEFAULT-SMS-FA.md) ثبت شده است.

---

# ADR-0012 — معماری احراز صلاحیت Default SMS و دریافت پیام‌ها

- وضعیت: Proposed
- تاریخ: 2026-11-28
- مرتبط: Issue #38، Issue #37، ADR-0011، PR #36
- دامنه: تصمیم معماری؛ بدون تغییر Manifest، مجوزها یا کد اجرایی

## زمینه و وضعیت موجود

در شاخه مبنای این تصمیم، ماژول‌ها شامل `:app`، `:core:domain` و `:core:data` هستند. برنامه با `minSdk=26` و `targetSdk=36` ساخته می‌شود. `SmsCenterDatabase` در Room نسخه ۱ فقط عملیات و partهای ارسال Multipart را ذخیره می‌کند. قرارداد ارسال صراحتاً بدنه پیام، شماره مقصد و اطلاعات مخاطب را خارج از این مخزن نگه می‌دارد.

Manifest فعلی فقط Activity لانچر و receiver داخلی callback ارسال را ثبت کرده است. اجزای کامل لازم برای نقش Default SMS هنوز وجود ندارند. بنابراین درخواست نقش یا افزودن مجوزهای SMS در وضعیت فعلی مجاز نیست.

## شواهد پلتفرم

1. مستند رسمی Android برای Default SMS handler چهار مؤلفه را فهرست می‌کند: Activity با `ACTION_SENDTO` و schemeهای `sms`، `smsto`، `mms`، `mmsto`؛ Service با `RESPOND_VIA_MESSAGE` و مجوز `SEND_RESPOND_VIA_MESSAGE`؛ receiver برای `SMS_DELIVER` با `BROADCAST_SMS`؛ و receiver برای `WAP_PUSH_DELIVER` با MIME نوع `application/vnd.wap.mms-message` و `BROADCAST_WAP_PUSH`.
2. `SMS_DELIVER` فقط به برنامه پیش‌فرض SMS تحویل می‌شود و آن برنامه مسئول ذخیره پیام و آگاه‌سازی کاربر است. داده‌های PDU و subscription ممکن است در Intent باشند.
3. `WAP_PUSH_DELIVER` مسیر دریافت MMS است؛ وجود receiver بدون پردازش واقعی WAP/MMS، دریافت، ذخیره و مدیریت خطا، پشتیبانی MMS محسوب نمی‌شود.
4. `BroadcastReceiver.goAsync()` فقط اجرای کوتاه را به thread دیگر منتقل می‌کند؛ مهلت broadcast همچنان برقرار است و `PendingResult.finish()` باید در تمام مسیرها اجرا شود.
5. Google Play دسترسی به گروه مجوزهای SMS را به برنامه‌ای محدود می‌کند که فعالانه Default SMS یا Assistant handler باشد؛ برنامه باید پیش از درخواست مجوز، نقش را کسب کرده باشد و پس از ازدست‌دادن نقش فوراً استفاده از مجوزها را متوقف کند.

## تصمیم‌ها

### 1. احراز صلاحیت نقش

- ماتریس manifest مطابق چهار مؤلفه رسمی بالا پیاده‌سازی و با آزمون PackageManager/RoleManager بررسی می‌شود.
- در API 29 و بالاتر، قبل از نمایش درخواست نقش، `RoleManager.isRoleAvailable(ROLE_SMS)` و `isRoleHeld(ROLE_SMS)` بررسی می‌شود؛ درخواست از طریق `createRequestRoleIntent(ROLE_SMS)` و فقط با اقدام آگاهانه کاربر انجام می‌شود.
- برای API 26 تا 28 که RoleManager در دسترس نیست، مسیر سازگار قدیمی `Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT` با نام package برنامه بررسی و پیاده‌سازی می‌شود. نبود امکان تغییر نقش باید وضعیت صریح Unsupported/Blocked ایجاد کند؛ نباید وانمود شود APIهای RoleManager در این نسخه‌ها موجودند.
- RoleManagerCompat فقط ثابت‌ها/قراردادهای نقش را مستند می‌کند؛ نباید به‌عنوان جایگزین APIهای پلتفرم یا راه‌حل سازگاری API 26 تا 28 فرض شود.
- وضعیت نقش در شروع برنامه و هر بار بازگشت Activity به foreground دوباره بررسی می‌شود. از دست‌رفتن نقش، مسیرهای حساس دریافت/خواندن/نوشتن/ارسال را فوراً غیرفعال می‌کند.
- نمایش درخواست نقش فقط پس از آن مجاز است که تمام مؤلفه‌های لازم واقعاً پیاده‌سازی و قابل استفاده باشند. افزودن فیلترهای Manifest نمایشی یا receiverهای no-op برای عبور از eligibility ممنوع است.

### 2. مجوزها و سیاست انتشار

- هیچ‌یک از `READ_SMS`، `SEND_SMS`، `WRITE_SMS`، `RECEIVE_SMS`، `RECEIVE_MMS` یا `RECEIVE_WAP_PUSH` پیش از تکمیل قابلیت متناظر و احراز صلاحیت واقعی در Manifest اضافه نمی‌شود.
- مجوزهای لازم دقیقاً بر اساس قابلیت‌های فعال و مستندشده انتخاب می‌شوند؛ درخواست runtime فقط پس از ثبت موفق نقش انجام می‌شود.
- مجوز سرویس `SEND_RESPOND_VIA_MESSAGE` به‌عنوان permission محافظت‌کننده روی declaration سرویس قرار می‌گیرد؛ این مورد با مجوزهای runtime کاربر یکسان نیست.
- برنامه در صورت از دست دادن نقش، خواندن/نوشتن Telephony Provider و dispatch پیامک را متوقف می‌کند و وضعیت UI را به کاربر اعلام می‌کند.
- انتشار در Google Play منوط به تکمیل Privacy Policy، توصیف شفاف قابلیت اصلی و در صورت لزوم فرم/بازبینی مجوزهای SMS است.

### 3. مرزبندی مسیرهای ورودی

- مسیر SMS ورودی مستقل از مدل ارسال Multipart طراحی می‌شود. هیچ entity یا state ارسال موجود برای ذخیره پیام دریافتی بازاستفاده نمی‌شود.
- `SMS_DELIVER` به adapter پلتفرم محدود می‌شود: اعتبارسنجی action/extras، decode با API رسمی `Telephony.Sms.Intents.getMessagesFromIntent`، حفظ اطلاعات subscription در صورت وجود، تبدیل به command دامنه و تحویل به pipeline پایدار.
- receiver هیچ منطق تجاری فیلترینگ یا دسترسی مستقیم UI ندارد.
- receiver با `goAsync()` فقط کار کوتاه و ضروری را به executor اختصاصی دریافت می‌سپارد. `finish()` باید در finally و برای همه مسیرهای exception/rejection اجرا شود؛ هیچ کار شبکه‌ای یا طولانی در broadcast انجام نمی‌شود.
- ذخیره‌سازی پیام و نمایش notification باید با مسئولیت Default SMS handler سازگار باشد. Telephony Provider مرجع یکپارچگی پیامک سیستم است؛ دادهٔ پیام نباید بی‌دلیل در چند مخزن مستقل کپی شود.
- deduplication و بازیابی crash باید به‌صورت پایدار طراحی شود. تراکنش Room و Telephony Provider یک تراکنش مشترک نیستند؛ بنابراین exactly-once بین این دو تضمین نمی‌شود و وضعیت‌های میانی/reconciliation لازم‌اند.
- متن پیام، شماره تلفن، نام مخاطب، OTP، PDU خام و محتوای MMS در log، analytics، crash metadata یا diagnostic event ثبت نمی‌شود. هر شناسه مشتق‌شده برای dedupe نیز باید حداقلی، غیرقابل‌خواندن و محدود به کاربرد محلی باشد.

### 4. دریافت MMS و WAP Push

- `WAP_PUSH_DELIVER` جزئی از معیار احراز صلاحیت است و receiver آن نمی‌تواند placeholder باشد.
- پیاده‌سازی باید WAP Push notification را اعتبارسنجی و decode کند، دریافت payload از MMSC را با تنظیمات معتبر carrier/subscription مدیریت کند، نتیجه را پایدار کند، رسانه‌ها را ایمن ذخیره کند و پیام را در مسیر مناسب Telephony Provider/مخزن رسانه ثبت کند.
- هیچ فرضی مبنی بر وجود API عمومی سطح‌بالا برای دانلود MMS از روی broadcast پذیرفته نمی‌شود؛ جزئیات پروتکل، APN/MMSC، محدودیت‌های carrier و سازگاری OEM باید پیش از پیاده‌سازی با منابع معتبر و آزمون دستگاه تعیین شود.
- اگر دریافت end-to-end MMS هنوز قابل پیاده‌سازی و آزمون نیست، #38 در این بخش Blocked می‌ماند و درخواست نقش/فیلتر WAP Push به‌صورت ناقص منتشر نمی‌شود. شکستن کار به فازهای مستقل مجاز است، اما ادعای Default SMS eligibility پیش از تکمیل تمام مؤلفه‌ها ممنوع است.
- مسیر MMS ورودی کاملاً مستقل از ارسال خروجی است. هیچ‌یک از این تصمیم‌ها اجازه تبدیل SMS خروجی به MMS یا fallback از `sendMultipartTextMessage()` را نمی‌دهد.

### 5. ACTION_SENDTO و RESPOND_VIA_MESSAGE

- Activity مقصدهای خارجی را فقط به‌عنوان ورودی compose دریافت می‌کند؛ بازکردن URI به‌تنهایی هرگز ارسال را آغاز نمی‌کند.
- schemeهای موردنیاز مطابق ماتریس رسمی role ثبت می‌شوند و ورودی‌ها پیش از نمایش به کاربر اعتبارسنجی می‌شوند.
- Service مربوط به `RESPOND_VIA_MESSAGE` باید قرارداد واقعی Android را اجرا کند و فقط درخواست معتبر و آغازشده از مسیر مجاز سیستم را بپذیرد. هیچ ورودی ناشناس یا ناقص نباید به dispatch منجر شود.
- dispatch همچنان باید از dispatcher پایدار فعلی، subscription ID صریح، readiness startup و state machine موجود عبور کند. ارسال از مسیر موازی یا bypass ممنوع است.

### 6. ذخیره‌سازی و نسخه‌بندی داده

- مدل دریافت در bounded context مستقل از `MultipartSendOperation` طراحی می‌شود.
- پیش از افزودن entityها، تصمیم گرفته شود که کدام داده باید در Telephony Provider باقی بماند و کدام metadata حداقلی برای dedupe، filtering و reconciliation در Room لازم است.
- بدنه و شماره در جدول metadata عملیاتی ارسال یا log ذخیره نمی‌شوند. اگر ذخیرهٔ محلی مستقل برای پیام‌ها ضرورت پیدا کرد، threat model، رمزنگاری، retention، backup exclusion و حذف امن باید در ADR جداگانه تصویب شوند.
- هر تغییر در دیتابیس فعلی باید migration صریح از schema version 1 داشته باشد؛ destructive migration ممنوع است. جداسازی دیتابیس دریافت از دیتابیس ارسال ترجیح دارد مگر آنکه توجیه فنی مستند، خلاف آن را نشان دهد.
- migration، crash window بین Provider و Room، duplicate delivery، process death و بازیابی باید با database file-backed آزموده شوند.

## گزینه‌های ردشده

1. **ثبت receiverهای صوری فقط برای ظاهر شدن در انتخابگر نقش:** رد؛ قابلیت واقعی ایجاد نمی‌کند و تجربه/سیاست انتشار را نقض می‌کند.
2. **قرار دادن SMS ورودی در جدول Multipart ارسال:** رد؛ دو چرخه عمر، مالکیت داده و مدل امنیتی متفاوت‌اند.
3. **ذخیرهٔ دائمی همه PDUها و متن پیام در diagnostics:** رد؛ داده حساس و غیرضروری است.
4. **فرض exactly-once میان Room و Telephony Provider:** رد؛ این دو سیستم تراکنش مشترک ندارند.
5. **درخواست مجوزهای SMS پیش از کسب نقش:** رد؛ با ترتیب موردنیاز Google Play ناسازگار است.
6. **ثبت WAP Push receiver بدون پیاده‌سازی MMS:** رد؛ نقش و پشتیبانی واقعی را ناقص جلوه می‌دهد.

## معیارهای پذیرش برای پیاده‌سازی

- ماتریس eligibility روی API 26، 28، 29، نسخه‌های جدید و دستگاه فاقد telephony آزموده شود.
- نقش فقط پس از تأیید واقعی کاربر فعال شود؛ رد درخواست و از دست‌رفتن نقش، قابلیت‌های حساس را متوقف کند.
- چهار مؤلفهٔ ROLE_SMS در Manifest و رفتار runtime دقیقاً با معیارهای رسمی تطبیق داشته باشند.
- SMS ورودی تک‌قسمتی و چندقسمتی، 3GPP و 3GPP2، subscription مشخص/ناموجود، PDU خراب و extras ناقص آزموده شوند.
- duplicate، out-of-order، process death، crash در هر نقطهٔ persist و شکست Telephony Provider آزموده شوند.
- هر مسیر `goAsync()` دقیقاً یک بار `finish()` را اجرا کند؛ exception و executor rejection نیز پوشش داده شوند.
- دریافت MMS واقعی روی چند carrier/SIM و دستگاه انجام شود؛ صرف compile یا mock، PASS محسوب نمی‌شود.
- هیچ پیام یا اطلاعات شناسایی‌کننده در log/analytics/crash report ظاهر نشود.
- تست instrumentation فقط در صورت اجرا و نتیجه موفق PASS است؛ skipped، compile-only یا emulator فاقد قابلیت telephony، PASS نیست.
- هیچ تغییر Manifest/permission/role در این ADR انجام نمی‌شود؛ اجرای آن نیازمند PR پیاده‌سازی مستقل و Draft است.

## منابع رسمی

- Android Telephony — Creating an SMS app: https://developer.android.com/reference/android/provider/Telephony
- Telephony.Sms.Intents: https://developer.android.com/reference/android/provider/Telephony.Sms.Intents
- RoleManager: https://developer.android.com/reference/android/app/role/RoleManager
- AndroidX RoleManagerCompat: https://developer.android.com/reference/androidx/core/role/RoleManagerCompat
- BroadcastReceiver.PendingResult: https://developer.android.com/reference/android/content/BroadcastReceiver.PendingResult
- Default handler permissions: https://developer.android.com/guide/topics/permissions/default-handlers
- Google Play SMS/Call Log permission policy: https://support.google.com/googleplay/android-developer/answer/10208820

## پیامدها

این تصمیم احتمال درخواست زودهنگام نقش و انتشار غیرمنطبق را حذف می‌کند، اما مسیر دریافت را به یک کار معماری واقعی و چندمرحله‌ای تبدیل می‌کند. تا زمانی که MMS ورودی و چهار مؤلفه role به‌طور واقعی کار نکنند، قابلیت Default SMS در وضعیت Planned/Blocked باقی می‌ماند. Issue #37 ارسال UIمحور تا آماده‌شدن پیش‌نیازهای #38 شروع نمی‌شود.


## اصلاحیهٔ مستندات پلتفرم — 2026-11-28

بازبینی API referenceهای رسمی، جزئیات زیر را روشن کرد و این موارد بر هر عبارت کلی‌تر در بخش‌های قبلی اولویت دارند:

### ماتریس مجوز دریافت

| مسیر | مجوزی که برای دریافت لازم است | permission محافظتی receiver |
|---|---|---|
| `SMS_DELIVER` | `RECEIVE_SMS` | `BROADCAST_SMS` |
| `WAP_PUSH_DELIVER` برای MMS | `RECEIVE_MMS` یا `RECEIVE_WAP_PUSH` مطابق نوع WAP Push | `BROADCAST_WAP_PUSH` |

permission محافظتی روی receiver، مجوز runtime برنامه نیست. مجوزهای `RECEIVE_SMS` و `RECEIVE_MMS`/`RECEIVE_WAP_PUSH` باید در چارچوب role eligibility و سیاست Google Play مدیریت شوند. این جدول مجوزهای لازم را مستند می‌کند و به معنی مجاز بودن افزودن آن‌ها پیش از آماده‌شدن قابلیت نیست.

### دریافت MMS با API رسمی Android

- Android API عمومی `SmsManager.downloadMultimediaMessage(context, locationUrl, contentUri, configOverrides, downloadedIntent)` را از API 21 ارائه می‌کند. بنابراین ADR نباید فرض کند که برنامه الزاماً باید خودش کلاینت HTTP/MMSC را از صفر بسازد.
- برای dual-SIM، از `SmsManager` متصل به subscription صریح استفاده شود: در API 31+، `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)`؛ در API 22 تا 30، API سازگار `SmsManager.getSmsManagerForSubscriptionId(subId)` (deprecated از API 31) بررسی شود. استفاده از `SmsManager.getDefault()` در دستگاه چندسیم‌کارته، وقتی default subscription مشخص نیست، می‌تواند دانلود را شکست دهد.
- `locationUrl` از دادهٔ WAP Push باید به‌عنوان ورودی غیرقابل‌اعتماد تلقی شود؛ scheme/host/طول/ساختار آن اعتبارسنجی شود و نباید به URL دلخواه یا مسیر خروج داده تبدیل شود.
- `contentUri` باید به مقصد امن و موقت تحت کنترل برنامه اشاره کند؛ مجوزها، lifecycle فایل، پاک‌سازی فایل ناقص و انتقال امن محتوای دریافت‌شده باید مشخص شوند.
- نتیجهٔ دانلود از PendingIntent دریافت می‌شود و باید کدهای خطای رسمی، از جمله APN نامعتبر، اتصال، HTTP، I/O، subscription نامعتبر/غیرفعال و غیرفعال‌بودن داده/MMS توسط اپراتور، به وضعیت‌های دامنه‌ای پایدار نگاشت شود.
- این API دریافت را انجام می‌دهد؛ مسئولیت ثبت metadata/parts در Telephony Provider، اعلان کاربر، deduplication و بازیابی همچنان باید در pipeline برنامه طراحی و آزموده شود. وجود API به معنی تضمین عملکرد همهٔ اپراتورها/OEMها نیست.

### قابلیت دستگاه

- دستگاه ممکن است اصلاً قابلیت telephony نداشته باشد؛ وجود `android.hardware.telephony` و `FEATURE_TELEPHONY_MESSAGING` باید در زمان اجرا بررسی شود.
- عدم وجود قابلیت سخت‌افزاری/سیستمی باید به وضعیت Unsupported منجر شود، نه crash یا مسیر جایگزین ناامن.
- `Telephony.Carriers` مستندات MMSC و APN را ارائه می‌کند؛ از APIهای رسمی و داده‌های subscription-aware استفاده شود و هیچ APN/MMSC ثابت یا حدس‌زده‌شده‌ای در برنامه hardcode نشود.

### منابع رسمی تکمیلی

- Telephony.Sms.Intents: https://developer.android.com/reference/android/provider/Telephony.Sms.Intents
- SmsManager.downloadMultimediaMessage: https://developer.android.com/reference/android/telephony/SmsManager#downloadMultimediaMessage(android.content.Context,java.lang.String,android.net.Uri,android.os.Bundle,android.app.PendingIntent)
- Telephony.Mms: https://developer.android.com/reference/android/provider/Telephony.Mms
- Telephony.Carriers: https://developer.android.com/reference/android/provider/Telephony.Carriers
- TelephonyManager.getCarrierConfig: https://developer.android.com/reference/android/telephony/TelephonyManager#getCarrierConfig()
