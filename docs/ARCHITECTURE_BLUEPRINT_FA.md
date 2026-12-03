# مبانی معماری فنی SMS-Center
- وضعیت: پیش‌نویس معماری برای بازبینی (PLANNED)
- نسخه سند: 0.1
- تاریخ: 2026-11-27
- شاخه: docs/architecture-foundation
- Issueها: #3 معماری، #4 بنچمارک و الزامات پلتفرم
- مرجع نیازمندی: PROJECT_KNOWLEDGE_BASE_FA.md

> این سند مبنای تصمیم‌گیری اولیه است، نه تأیید پیاده‌سازی. انتخاب‌های پیشنهادی تا زمان تکمیل ماتریس سازگاری، بررسی رقبا و بازبینی فنی قطعی نیستند.

## 1. اصول معماری
1. Android platform APIs فقط در adapterهای مرزی استفاده شوند؛ منطق دامنه مستقل از Android باشد.
2. Telephony Provider منبع حقیقت پیامک‌های سیستم است؛ پایگاه داده برنامه جایگزین آن نیست.
3. هر عملیات خارجی دارای وضعیت، شناسه هم‌بستگی، خطای قابل طبقه‌بندی و امکان بازیابی باشد.
4. ارسال SMS و MMS دو مسیر مستقل دامنه و زیرساختی هستند.
5. هیچ عملیات حذف تا قبل از read-back موفق، «حذف‌شده» گزارش نمی‌شود.
6. داده پیام و شماره تلفن در log عادی، analytics یا گزارش قابل اشتراک ثبت نشود.
7. قابلیت‌های حساس باید fail-closed باشند؛ ابهام در مجوز یا هویت پیام به حذف منجر نشود.
8. طراحی برای دستگاه فاقد telephony، تک‌سیم‌کارته، چندسیم‌کارته و تغییر وضعیت SIM مقاوم باشد.

## 2. معماری لایه‌ای پیشنهادی
### Presentation
- UI، navigation، state holders و دسترس‌پذیری
- پیشنهاد اولیه: Kotlin + Jetpack Compose؛ تصمیم نهایی پس از نمونه‌سازی RTL، اندازه فونت و ماتریس سازگاری
- هیچ دسترسی مستقیم UI به ContentResolver، SmsManager یا دیتابیس

### Application
- Use caseها و orchestration: SendSms, ReceiveSms, EvaluateFilters, DeleteMessage, ScheduleMessage, Backup/Restore
- کنترل مجوزها و وضعیت نقش پیش‌فرض از طریق interfaceهای پلتفرم
- مدیریت idempotency و تراکنش‌های چندمرحله‌ای

### Domain
- مدل‌های مستقل از Android: Message, Conversation, SubscriptionRef, FilterRule, FilterDecision, SendOperation, DeleteOperation
- سیاست اولویت قواعد، فهرست سفید/سیاه، اعتبارسنجی ورودی و ماشین حالت
- pure Kotlin؛ بدون Android SDK و بدون I/O

### Data
- repository interface implementationها
- Room برای داده‌های متعلق به برنامه: قواعد، تنظیمات، metadata عملیات، زمان‌بندی، audit امن
- Telephony Provider adapter برای داده پیام‌های سیستم
- migration نسخه‌دار و آزمون مهاجرت؛ از ذخیره بی‌دلیل کپی متن پیام اجتناب شود

### Platform adapters
- platform-telephony: SmsManager, SubscriptionManager, Telephony Provider, RoleManager
- platform-permissions: runtime و special access
- platform-scheduling: AlarmManager و WorkManager
- platform-notifications: NotificationManager و PendingIntent
- platform-contacts: Contacts Provider در صورت مجوز و نیاز واقعی

## 3. مرزبندی Gradle modules پیشنهادی
- :app — composition root و پیکربندی برنامه
- :core:common — Result، Clock، dispatcher abstraction و primitiveهای عمومی
- :core:model — مدل‌های دامنه
- :core:domain — use caseها و repository contractها
- :core:testing — fixture و test utilities
- :data:local — Room و migration
- :data:telephony — adapter خواندن/نوشتن مجاز Telephony Provider
- :platform:sms — SmsManager و callback receiverها
- :platform:roles — RoleManager و تشخیص default handler
- :feature:inbox — صندوق ورودی
- :feature:conversation — مکالمه و composer
- :feature:filters — قواعد فیلتر
- :feature:diagnostics — گزارش عملیات و سلامت
- :feature:settings — تنظیمات
- ماژول‌های MMS، scheduling، backup و notifications پس از تثبیت قراردادهای پایه جدا می‌شوند؛ از خردکردن زودهنگام ماژول‌ها پرهیز شود.

قانون وابستگی: featureها به domain/model وابسته‌اند؛ domain به Android و data implementation وابسته نیست؛ adapterها contractهای domain را پیاده می‌کنند؛ :app وابستگی‌ها را به هم متصل می‌کند.

## 4. قراردادهای کلیدی دامنه
### ارسال
SendOperation شامل operationId، destination، subscriptionId انتخابی، payload reference امن، transport=SMS|MMS، partCount و timestamps است.
وضعیت‌ها: DRAFT → QUEUED → DISPATCHING → SENT_TO_NETWORK | PARTIALLY_SENT | FAILED | CANCELLED.
برای Multipart، نتیجه هر part جداگانه ذخیره می‌شود. SENT_TO_NETWORK به معنی تحویل به گیرنده نیست. DELIVERED فقط در صورت دریافت delivery report معتبر ثبت می‌شود.

### حذف
DeleteOperation وضعیت‌های MATCHED، AWAITING_AUTHORIZATION، REQUESTED، PROVIDER_DELETE_REPORTED، VERIFIED_DELETED، FAILED، BLOCKED_BY_PLATFORM و VERIFICATION_INCONCLUSIVE دارد.
فقط VERIFIED_DELETED در UI معادل حذف موفق است. تعداد ردیف‌های حذف‌شده به تنهایی کافی نیست؛ read-back با شناسه/شرایط دقیق رکورد لازم است. خطای provider یا عدم قطعیت باید وضعیت مستقل داشته باشد.

### فیلتر
FilterDecision باید ruleId، نتیجه، دلیل قابل نمایش، نسخه قواعد و timestamp را ثبت کند؛ در حالت عادی متن پیام را در audit ذخیره نکند. تقدم allowlist و ترتیب قواعد باید deterministic و versioned باشد.

## 5. ارسال Multipart SMS
- قطعه‌بندی در adapter با SmsManager.divideMessage انجام می‌شود؛ ظرفیت ثابت hard-code نمی‌شود.
- ارسال با sendMultipartTextMessage و SmsManager مرتبط با subscription انتخاب‌شده انجام می‌شود.
- از API مدرن createForSubscriptionId در API 31+ استفاده می‌شود و برای نسخه‌های پایین‌تر adapter سازگار، پس از تعیین minSdk طراحی خواهد شد.
- تعداد callbackها باید با تعداد قطعات هم‌تراز باشد؛ هر قطعه شناسه PendingIntent یکتا و قابل بازیابی داشته باشد.
- پیام اصلی و ترتیب قطعات در operation metadata حفظ شود؛ از ارسال مجدد کورکورانه کل پیام پس از شکست بخشی جلوگیری شود.
- شکست جزئی، timeout و process death وضعیت‌های مستقل دارند. retry فقط با سیاست صریح و آگاهی از خطر ارسال تکراری انجام می‌شود.
- مسیر MMS هرگز fallback خودکار Multipart SMS نیست. اگر SMS قابل ارسال نباشد، خطای روشن نشان داده می‌شود؛ تبدیل به MMS تنها با انتخاب صریح کاربر و پشتیبانی فنی/اپراتوری ممکن است.

## 6. نقش پیش‌فرض SMS و دسترسی‌ها
- درخواست نقش با RoleManager و ROLE_SMS در نسخه‌های پشتیبانی‌شده انجام شود.
- پیش از درخواست مجوز حساس، توضیح درون‌برنامه‌ای و بررسی واجد شرایط بودن برای role انجام شود.
- تغییر یا از دست رفتن نقش باید فوراً دسترسی‌ها و عملیات وابسته را بازبینی کند.
- Manifest فقط اجزای لازم برای نقش SMS را declare کند؛ دریافت SMS/MMS با receiverهای حفاظت‌شده و intent filterهای رسمی.
- در دستگاه فاقد FEATURE_TELEPHONY_MESSAGING، قابلیت ارسال غیرفعال و علت توضیح داده شود.
- مجوزها حداقلی و Just-in-time باشند؛ هیچ permission صرفاً برای احتمال استفاده آینده افزوده نشود.

- ترتیب قطعی: ابتدا eligibility و درخواست ثبت `ROLE_SMS`؛ فقط پس از فعال‌شدن Role، درخواست مجوزهای SMS لازم و متناسب با قابلیت اصلی.
- اگر Role از دست رفت یا اپ دیگر default handler نبود، دسترسی به داده و عملیات SMS باید فوراً متوقف شود؛ state machine مجوز/Role باید این وضعیت را به همه adapterها منتقل کند.
- Manifest فاقد permissionهای SMS تا زمانی باقی بماند که جریان کامل role، disclosure، privacy policy و نیازمندی core functionality آماده و بازبینی شده باشد؛ placeholder permission ممنوع است.
- برای انتشار Google Play، Permission Declaration و توضیح روشن قابلیت اصلی در listing لازم است؛ استفاده از داده SMS برای تبلیغات، analytics نامرتبط یا انتقال ثانویه ممنوع است.
- استثناهای Play مانند anti-smishing و backup/restore فقط پس از تأیید موردی Play قابل اتکا هستند؛ معماری پایه نباید بر استثنا فرض شود.
- تست‌های Role granted/denied/revoked، تغییر default handler از Settings، لغو مجوز، process restart و توقف فوری adapterها باید معیار پذیرش باشند.
- Snapshot سیاست 2026-11-27: Google Play گروه مجوزهای SMS را به default SMS/Assistant handler محدود می‌کند؛ تغییر مؤثر 2027-01-27 درباره use case تأیید حساب از طریق `READ_CALL_LOG` است و مستقیماً به قابلیت اصلی SMS-Center مربوط نیست، اما بازبینی سیاست پیش از انتشار الزامی است.


## 7. زمان‌بندی و بازیابی
- WorkManager برای کارهای قابل‌تعویق، پایدار و قابل retry؛ نه تضمین زمان دقیق ارسال.
- AlarmManager فقط برای زمان‌بندی دقیق کاربرمحور، پس از بررسی مجوز exact alarm و سیاست جاری Play.
- پس از boot، تغییر ساعت/منطقه زمانی، تغییر SIM، تغییر نقش، لغو مجوز یا توقف فرایند، صف از منبع پایدار بازسازی شود.
- ارسال زمان‌بندی‌شده دارای idempotency key و وضعیت پایدار باشد؛ پس از dispatch نامطمئن، retry خودکار بدون تشخیص نتیجه قبلی ممنوع است.
- زمان واقعی اجرا ممکن است تحت محدودیت‌های سیستم، Doze و سازنده تغییر کند؛ UI باید دقت تضمین‌شده را بیش از واقعیت وعده ندهد.

## 8. امنیت و حریم خصوصی
- threat model اولیه: دسترسی غیرمجاز به پیام‌ها، نشت log، export ناخواسته، PendingIntent ناامن، replay/duplicate send، rule regex پرهزینه، backup سرقت‌شده و تغییر role/permission.
- شماره و متن پیام در logها حذف یا mask شوند؛ crash report نباید payload پیام داشته باشد.
- فایل پشتیبان رمزنگاری‌شده و export با رضایت و مقصد انتخابی کاربر باشد.
- Regex باید محدودیت زمان/حجم داشته باشد و ورودی‌های pathological در آزمون قرار گیرند.
- تمام ورودی‌های خارجی و داده‌های Provider untrusted تلقی شوند.
- هیچ داده SMS به سرویس ابری/analytics ارسال نشود مگر با هدف مشخص، disclosure و رضایت معتبر.

## 9. راهبرد آزمون
- Unit: domain rules، priority، state machines، multipart orchestration، idempotency
- Integration: Room، migration، repository، persistence و recovery
- Instrumentation: RoleManager، SmsManager adapter، receivers، permissions و Provider
- Device matrix: نسخه Android، OEM، اپراتور، تک/دو SIM، roaming، Doze، reboot و permission revoke
- UI: RTL فارسی/عربی، فونت بزرگ، TalkBack، contrast، حالت تاریک و ورودی‌های ترکیبی
- آزمون واقعی ارسال/تحویل فقط با سیم‌کارت و دستگاه آزمایشی کنترل‌شده؛ داده واقعی کاربر در CI استفاده نشود.
- CI: Gradle build، unit tests، lint، static analysis، dependency vulnerability/license checks، secret scanning و تولید artifact قابل ردیابی.

## 10. نسخه و انتشار
- Semantic Versioning؛ تا پیش از اولین انتشار عمومی 0.x با pre-releaseهای alpha/beta/rc.
- هر نسخه به commit/tag، workflow CI، گزارش آزمون و artifact متصل باشد.
- تغییر schema دارای migration و آزمون upgrade/rollback باشد.
- release gate: هیچ build/test/lint/security gate الزامی ناموفق نباشد.

## 11. شواهد پلتفرم بررسی‌شده در 2026-11-27
| موضوع | یافته | وضعیت |
|---|---|---|
| نوشتن در SMS Provider | مستند رسمی Android آن را به default SMS app محدود می‌کند | تأییدشده در مستند رسمی |
| دریافت SMS/MMS تحویلی | مسیر SMS_DELIVER و WAP_PUSH_DELIVER برای default SMS app تعریف شده | تأییدشده در مستند رسمی |
| Multipart | SmsManager دارای divideMessage و sendMultipartTextMessage است | تأییدشده در API reference |
| چندسیم‌کارته | API createForSubscriptionId برای Subscription مشخص وجود دارد؛ default مبهم می‌تواند خطر انتخاب SIM نادرست داشته باشد | تأییدشده در API reference |
| Google Play SMS permissions | فقط پس از ثبت فعال Default SMS/Assistant؛ توقف فوری دسترسی پس از از دست‌دادن Role؛ نیازمند Permission Declaration و core functionality مجاز | مستندشده در policy رسمی 2026-11-27 |
| زمان‌بندی دقیق | exact alarm نیازمند مجوز/دسترسی مناسب و مصرف باتری بیشتر است؛ کارهای قابل‌تعویق به WorkManager واگذار شوند | تأییدشده در مستند رسمی |
| بنچمارک اولیه رقبا | Textra، Fossify 1.10.2، Google Messages و SMS Organizer در Issue #4 با تفکیک نسخه/منبع ثبت شدند؛ آزمون عملی هنوز انجام نشده | مستندشده در listingها و راهنماهای رسمی |

## 12. منابع رسمی اولیه
- Android Telephony: https://developer.android.com/reference/android/provider/Telephony
- SmsManager: https://developer.android.com/reference/android/telephony/SmsManager
- RoleManager: https://developer.android.com/reference/android/app/role/RoleManager
- Google Play SMS/Call Log policy: https://support.google.com/googleplay/android-developer/answer/10208820
- Android alarms: https://developer.android.com/develop/background-work/services/alarms
- Background work restrictions: https://developer.android.com/develop/background-work/background-tasks/bg-work-restrictions

## 13. تصمیم‌های باز
- زبان و UI toolkit نهایی پس از نمونه‌سازی و بازبینی.
- minSdk و targetSdk پس از تحلیل سهم بازار، الزامات Play و قابلیت‌های API.
- حداقل OEM/device matrix و دستگاه‌های آزمایشی.
- مدل نهایی ذخیره metadata و سیاست retention.
- سطح دقت زمان‌بندی قابل وعده به کاربر.
- نتایج بنچمارک نسخه‌محور رقبا.
- روش دقیق حذف و read-back روی نسخه‌های Android هدف و دستگاه‌های واقعی.

## 14. وضعیت
PLANNED — هیچ کد محصولی در این مرحله پیاده‌سازی یا روی دستگاه واقعی آزموده نشده است.
