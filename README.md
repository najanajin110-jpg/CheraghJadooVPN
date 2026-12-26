# NovaShield 2090 — Android 3.14.2

NovaShield 2090 یک ابزار دفاعی اندروید برای **غربالگری ایستای APK، بررسی محدود برنامه‌های نصب‌شده، هشدارهای مبتنی بر شاخص تهدید و فیلتر محدود DNS** است.

- شناسه برنامه: `com.novashield.guardian2090`
- نسخه: `3.14.2` (versionCode: 46)
- حداقل اندروید: 6.0 / API 23
- Target SDK: API 36
- Compile SDK: API 36

پایش انتخابی پس‌زمینه با Foreground Service قابل‌مشاهده از نوع `specialUse` انجام می‌شود؛ اعلان دائمی وضعیت اتصال، وضعیت حرارتی API 29+ و دمای باتری را نشان می‌دهد. فعال‌سازی آن نیازمند اقدام کاربر و اجازه اعلان است و انتشار در Google Play ممکن است به بررسی و تأیید کاربرد specialUse نیاز داشته باشد.


## قابلیت‌های افزوده‌شده در نسخهٔ ۳.۹.۰

- قرنطینهٔ انتخابی فایل با انتخاب مستقیم کاربر از Android Storage Access Framework؛ فایل در فضای خصوصی برنامه کپی می‌شود، سقف هر فایل ۲۵۶ مگابایت است و SHA-256 آن ثبت می‌شود.
- فهرست‌کردن و حذف نسخهٔ کپی‌شدهٔ فایل از قرنطینه. حذف نسخهٔ قرنطینه، فایل اصلی را حذف نمی‌کند و برنامهٔ نصب‌شده را غیرفعال یا حذف نمی‌کند.
- ثبت محلی تغییرات وضعیت اتصال شبکه و وضعیت حرارتی دستگاه در سرویس پایش قابل‌مشاهده؛ محتوای ترافیک، برنامه‌های در حال اجرا و پیام‌ها جمع‌آوری نمی‌شوند.
- نمایش جزئیات بیشتر هشدارها، شامل یافته‌ها، ناقص‌بودن اسکن و دلیل ارزیابی پیوند.
- هدایت کاربر به صفحهٔ تنظیمات Android برای بازبینی مجوزها و حذف دستی برنامه، فقط پس از تأیید کاربر.

## لایه‌های دفاعی فعلی

- محاسبه SHA-256 و غربالگری APK انتخاب‌شده با سقف اندازه و خواندن محدود.
- بررسی ایستای فراداده بسته، مجوزها، سرویس‌ها، گیرنده‌ها و رشته‌های قابل‌استخراج از DEX.
- بررسی محدود کتابخانه‌های بومی، اعتبارسنجی سرآیند ELF و جست‌وجوی چند نشانگر شناخته‌شده instrumentation.
- بررسی APK پایه و split APKهای برنامه‌های تازه نصب یا به‌روزرسانی‌شده، در محدوده دسترسی مجاز Android.
- غربالگری دوره‌ای پس‌زمینهٔ برنامه‌های غیرسیستمی با WorkManager پس از فعال‌سازی زمان‌بندی توسط کاربر؛ هر نوبت حداکثر ۲۰ برنامه و حداکثر ۸ فایل APK برای هر برنامه را بررسی می‌کند و یافته‌ها را در مرکز هشدار ذخیره می‌کند.
- دریافت شاخص‌های تهدید از منابع عمومی با کنترل قالب داده، محدودیت اندازه و انقضای cache.
- بررسی پیش‌نمایش اعلان‌های مجاز برای استخراج حداکثر یک پیوند و تطبیق محلی آن با فهرست تازه URLhaus و فهرست مسدودسازی کاربر؛ متن اعلان به سرور ارسال نمی‌شود.
- امکان انتخاب NovaShield به‌عنوان مقصد اختیاری پیوندهای HTTP/HTTPS از طریق منوی بازکردن اندروید، برای بررسی پیش از بازکردن در مرورگر.
- هشدارهای پیوند بین «تهدید شناخته‌شده»، «نیازمند احتیاط» و «تطبیق محلی پیدا نشد» تفاوت می‌گذارند؛ نبود تطبیق به معنی سلامت قطعی نیست.
- پایش پیامک ورودی پس از رضایت صریح کاربر و اعطای مجوز زمان اجرا؛ فقط پیامک تازه‌دریافت‌شده از طریق broadcast بررسی می‌شود و متن کامل پیامک ذخیره یا ارسال نمی‌شود.
- بررسی محلی نشانه‌های فیشینگ، درخواست رمز/کد، فشار زمانی و دامنه‌های تازه URLhaus در پیامک ورودی؛ هشدارهای الگویی از تطبیق قطعی با فهرست تهدید جدا هستند.
- غربالگری تماس ورودی از طریق نقش اختیاری Android Call Screening؛ شماره تماس فقط به‌صورت ماسک‌شده در رویداد ثبت می‌شود و هیچ صدای مکالمه‌ای ضبط یا تحلیل نمی‌شود.
- راه‌اندازی هر مجوز از داخل پنل «مرکز فعال‌سازی پایش امنیتی» انجام می‌شود و وضعیت فعال‌بودن مجوزها در برنامه نمایش داده می‌شود.
- پیامک خروجی، تماس خروجی، تاریخچه پیامک، گزارش کامل تماس و محتوای خصوصی پیام‌رسان‌ها در این نسخه پایش نمی‌شوند؛ این محدودیت‌ها از سوی Android و نقش‌های سیستمی اعمال می‌شوند.
- اعتبارسنجی شناسه تراکنش و پرسش DNS در پاسخ بالادستی و محدودسازی بسته‌های پشتیبانی‌نشده.
- جلوگیری از ساخت Release بدون کلید امضای معتبر؛ خروجی Debug فقط برای اعتبارسنجی و آزمایش شخصی است.

- بازبینی محلی وضعیت امنیتی دستگاه هنگام شروع پایش: وضعیت USB debugging و Developer options، برچسب ساخت آزمایشی سیستم و سن تقریبی وصله امنیتی Android بررسی می‌شوند؛ رویدادهای تکراری حداکثر روزی یک‌بار ثبت می‌شوند. این سیگنال‌ها قطعی نیستند و هیچ داده خصوصی برنامه‌ها یا محتوای ترافیک خوانده نمی‌شود.\n- پایش انتخابی شبکه و وضعیت حرارتی با `NetworkCallback` و اعلان رویدادمحور در Foreground Service نوع `specialUse` انجام می‌شود؛ فعال‌سازی کاربرمحور است و سیاست‌های باتری سازنده دستگاه ممکن است بر تداوم آن اثر بگذارد.


## قابلیت‌های افزوده‌شده در نسخهٔ ۳.۱۱.۰

- مرکز عملیات محلی شامل چک‌لیست خوداظهاری وضعیت امنیتی، گزارش‌های رویداد ۲۴ ساعته و هفتگی و خروجی JSON است؛ امتیاز چک‌لیست اثبات سلامت دستگاه یا نبود بدافزار نیست.
- فهرست سفید و سیاه بسته‌ها در فضای خصوصی برنامه ذخیره می‌شوند و به غربالگری نصب/به‌روزرسانی و اسکن دوره‌ای متصل‌اند. فهرست سفید فقط هشدارهای heuristic را می‌تواند کنار بگذارد؛ تطبیق دقیق SHA-256 با شاخص بدافزار هرگز با فهرست سفید پنهان نمی‌شود. فهرست سیاه فقط یک برچسب محلی برای بررسی است و برنامه را مسدود یا حذف نمی‌کند.
- زمان‌بندی اختیاری اسکن برنامه‌های نصب‌شده با WorkManager و بازهٔ ۲۴ تا ۱۶۸ ساعت ثبت می‌شود؛ اسکن دستی نیز یک نوبت محدود به صف WorkManager می‌فرستد. هر نوبت حداکثر ۲۰ برنامه و حداکثر ۸ APK برای هر برنامه را بررسی می‌کند.
- زمان اجرای WorkManager دقیق و تضمین‌شده نیست؛ Doze، محدودیت باتری و سیاست سازنده دستگاه می‌توانند آن را به تعویق بیندازند. نصب و به‌روزرسانی همچنان غربالگری جداگانه خود را دارند.
- فهرست‌های سفید/سیاه و زمان‌بندی در SharedPreferences بومی نگهداری می‌شوند و به‌صورت داده محلی باقی می‌مانند؛ پشتیبان‌گیری فعلی گزارش مرورگر این داده‌ها را صادر نمی‌کند.

## قابلیت‌های افزوده‌شده در نسخهٔ ۳.۱۳.۰

- مرکز ممیزی حریم خصوصی، فهرست حداکثر ۱۰۰ برنامهٔ غیرسیستمیِ قابل مشاهده را همراه با مجوزهای حساس اعطاشده و وضعیت debuggable نمایش می‌دهد؛ در صورت بیشتر بودن موارد، محدودیت جزئیات در گزارش اعلام می‌شود.
- گزارش امنیتی محلی از طریق Android PrintManager به مسیر چاپ سیستم سپرده می‌شود تا کاربر بتواند مقصد ذخیره PDF را انتخاب کند؛ این گزارش فقط داده‌های محلی موجود را چاپ می‌کند و اسکن تازه‌ای آغاز نمی‌کند.
- نمای کلی امنیت دستگاه تعداد رویدادهای ثبت‌شده در هفت روز اخیر، وجود گزارش اسکن برنامه‌ها، تعداد سوابق بررسی فایل و وضعیت زمان‌بندی WorkManager را در یک صفحه خلاصه می‌کند. این نما داده جدیدی جمع‌آوری نمی‌کند و سلامت دستگاه را تضمین نمی‌کند.

## کنترل‌های امنیتی مخزن

- آزمون‌های regression برای invariants حساس امنیتی در هر build.
- GitHub CodeQL برای تحلیل ایستای کد Java/Kotlin در push، pull request و اجرای هفتگی.
- Dependabot برای پیشنهاد به‌روزرسانی وابستگی‌های Gradle و GitHub Actions.
- بررسی امضای APK و شناسه بسته و SDKها در فرایند Release.

## محدودیت‌های مهم

این پروژه هنوز یک آنتی‌ویروس تجاری کامل یا محصول دارای گواهی مستقل نیست. اسکن فعلی ایستا و مبتنی بر قواعد/heuristics است؛ کد APK را اجرا نمی‌کند، همه رفتارهای زمان اجرا را نمی‌بیند و تشخیص همه بدافزارها یا zero-day را تضمین نمی‌کند. پیدا نشدن نشانه مشکوک به معنی سالم بودن قطعی فایل نیست.

Android sandbox مانع دسترسی نامحدود یک برنامه عادی به داده‌های خصوصی برنامه‌های دیگر می‌شود. VPN محلی فعلی فقط بخش محدودی از DNS را بررسی می‌کند و بازرسی HTTPS، DoH یا DoT و تمام ترافیک دستگاه را انجام نمی‌دهد. پاک‌سازی خودکار بدافزار یا حذف برنامه‌های دیگر نیز در اختیار این برنامه نیست.

بازبینی پیوند در همه مرورگرها به‌طور خودکار و بدون تعامل کاربر تضمین نمی‌شود؛ کاربر می‌تواند NovaShield را از منوی اشتراک‌گذاری/بازکردن انتخاب کند. بررسی اعلان فقط پیش‌نمایشی را می‌بیند که خود برنامهٔ مبدأ در اعلان ارائه می‌کند.

مجوز `QUERY_ALL_PACKAGES` برای قابلیت غربالگری برنامه‌های نصب‌شده درخواست شده است؛ توزیع از طریق Google Play تابع سیاست‌های مجوز مشاهده بسته‌ها و الزامات افشای کاربرد آن است.

## ساخت و آزمایش

GitHub Actions در شاخه توسعه، build آزمایشی Debug را می‌سازد. برای نصب آزمایشی فقط از artifact اجرای موفق و تازه استفاده کنید. Debug APK با کلید توسعه امضا می‌شود و جایگزین Release نیست؛ برای به‌روزرسانی نصب Release باید همان کلید امضای Release در دسترس باشد.

Release فقط پس از فراهم بودن کلید امضای معتبر ساخته می‌شود. هرگز فایل keystore یا رمز آن را در مخزن commit نکنید.


## محدوده و حریم خصوصی پایش ارتباطات

مجوز پیامک فقط برای دریافت broadcast پیامک‌های جدید است و مجوز خواندن تاریخچه پیامک درخواست نمی‌شود. نقش Call Screening فقط هنگام تماس ورودی فراخوانی می‌شود؛ این سرویس تماس را رد یا قطع نمی‌کند. برای پیامک/تماس خروجی یا بررسی کامل محتوای برنامه‌های پیام‌رسان، NovaShield نقش برنامه پیش‌فرض پیامک/تلفن یا دسترسی Accessibility درخواست نمی‌کند. هیچ‌یک از وضعیت‌های «تطبیق شناخته‌شده پیدا نشد» تضمین سلامت نیست.

## تحلیل اختیاری Gemini

- پنل تحلیل متنی Gemini به‌صورت دستی و فقط با فشردن دکمه فعال می‌شود؛ هیچ فایل APK، اطلاعات خصوصی برنامه‌ها یا تله‌متری دستگاه ارسال نمی‌شود.
- کلید Google Gemini فقط در Secret سمت Cloudflare Worker نگهداری می‌شود و داخل APK یا مخزن قرار نمی‌گیرد.
- فعال‌سازی نهایی به تنظیم Secret با نام `GEMINI_API_KEY` در Worker نیاز دارد؛ تا پیش از آن، سرویس وضعیت «تنظیم‌نشده» می‌دهد و تحلیل محلی برنامه همچنان قابل استفاده است.
- مدل پیش‌فرض `gemini-3.8-flash` از Gemini Interactions API استفاده می‌کند؛ درخواست‌ها با `store:false` ارسال می‌شوند و متن در Worker ذخیره نمی‌شود. خطاهای upstream با کد و پیام محدودشده برای عیب‌یابی نمایش داده می‌شوند. دسترسی و سهمیه تابع حساب Google است و تضمین نمی‌شود.
- کد Worker و دستورالعمل راه‌اندازی در `backend/cloudflare/novashield-gemini/` قرار دارد. محدودکننده درون‌حافظه‌ای Worker همچنان best-effort است؛ برای انتشار عمومی باید Cloudflare Rate Limiting در سطح حساب فعال شود.
- گزارش ممیزی و محدودیت‌های باقی‌مانده در `SECURITY_AUDIT_3.6.0.md` ثبت شده است.


## قابلیت‌های نسخهٔ ۳.۱۰.۰

- گسترش فرمان صوتی فارسی تک‌مرحله‌ای برای اسکن برنامه‌ها، ممیزی حریم خصوصی، شروع/توقف پایش دستگاه، فعال/توقف محافظ DNS، بررسی وضعیت شبکه و دمای دستگاه، مشاهده هشدارها، گزارش اسکن قبلی، بازکردن گاوصندوق و ورود به بخش بررسی پیوند.
- فرمان صوتی فقط پس از لمس دکمه میکروفون فعال می‌شود؛ همیشه‌شنوا نیست و برای اجرای هر فرمان از تشخیص گفتار اندروید استفاده می‌کند.
- مسیرهای صوتی از همان توابع و مجوزهای موجود برنامه استفاده می‌کنند؛ فرمان صوتی مجوز جدید یا دسترسی پنهانی اضافه نمی‌کند.
- به‌روزرسانی خودکار فید تهدید با WorkManager زمان‌بندی می‌شود. از نسخهٔ ۳.۱۱.۰، اسکن دوره‌ای برنامه‌ها فقط پس از فعال‌سازی صریح کاربر زمان‌بندی می‌شود؛ این اسکن، تحلیل ایستا و محدود است نه پایش رفتاری لحظه‌ای.
- محافظت هنگام نصب به دریافت رویداد نصب/به‌روزرسانی و غربالگری محدود APK در محدوده دسترسی Android وابسته است؛ اجرای خودکار حذف بدافزار یا مشاهده رفتار داخلی همه برنامه‌ها ارائه نمی‌شود.


## تکمیل پاک‌سازی هدایت‌شده و پایش رویدادهای برنامه در نسخهٔ ۳.۱۰.x

- هنگام نصب یا به‌روزرسانی یک برنامهٔ غیرسیستمی، نتیجه غربالگری ایستای APK به‌صورت رویداد محلی در مرکز هشدار ثبت می‌شود؛ نام بسته، نام نمایشی، امتیاز، تعداد فایل‌های بررسی‌شده، وضعیت ناقص بودن و یافته‌های محدود ثبت می‌شوند.
- رویداد نصب/به‌روزرسانی با پایش رفتار زمان اجرای برنامه یکی نیست؛ محتوای خصوصی، حافظه، ورودی کاربر یا فعالیت داخلی برنامه‌های دیگر مشاهده نمی‌شود.
- برای رویدادهای نصب/به‌روزرسانی، کاربر می‌تواند از مرکز هشدار صفحه تنظیمات برنامه یا درخواست حذف را باز کند. درخواست حذف فقط رابط تأیید سیستمی Android را فراخوانی می‌کند و حذف بدون تأیید کاربر انجام نمی‌شود.
- پاک‌سازی فایل انتخابی همچنان از مسیر قرنطینه و تأیید کاربر انجام می‌شود؛ فایل اصلی یا برنامه نصب‌شده به‌طور خودکار حذف نمی‌شود.


## قابلیت‌های افزوده‌شده در نسخهٔ ۳.۱۲.۰

- انتخاب زبان رابط بین فارسی و انگلیسی از دکمه بالای برنامه؛ انتخاب زبان روی دستگاه ذخیره می‌شود و جهت صفحه بین RTL و LTR تغییر می‌کند.
- ترجمه انگلیسی برای ناوبری، صفحات اصلی، عملیات امنیتی متداول، گزارش‌ها، زمان‌بندی اسکن و پیام‌های پرتکرار اضافه شده است. برخی متن‌های تخصصی، پیام‌های سیستمی و فرمان‌های صوتی ممکن است همچنان فارسی باشند؛ این نسخه را نباید ترجمه کامل همه رشته‌ها تلقی کرد.
- نسخه برنامه به 3.12.1 و versionCode به 42 ارتقا یافته است.

### اعتبارسنجی نسخه ۳.۱۲.۰
- CI شامل آزمون رگرسیون، بررسی JavaScript، ساخت Debug و Release و بررسی امضای APK است.
- آزمون فیزیکی روی گوشی واقعی از محیط GitHub Actions قابل انجام نیست؛ بررسی مجوزها، اجرای WorkManager، محدودیت باتری و رفتار روی سازندگان مختلف باید روی دستگاه واقعی تکمیل شود.


## NovaShield 3.12.1 — Gemini timeout and transient failure handling

- Bumped Android version to 3.12.1 (versionCode 42).
- The Cloudflare Worker retries transient Gemini 5xx/network failures once, with a 14-second per-attempt deadline and bounded backoff; quota/validation responses are not retried.
- The app's end-to-end test and analysis request timeout is 38 seconds so the Worker can return a structured result before the client gives up.
- The Worker reads the full upstream response body within each attempt deadline and reports bounded error details without exposing the API key.
- These changes improve resilience but cannot guarantee availability during Google outages, quota exhaustion, or Cloudflare connectivity failures.


## NovaShield 3.13.0 — privacy inventory and printable security report

- Android version bumped to 3.13.0 (versionCode 43).
- The local privacy audit now lists up to 100 visible non-system apps with granted sensitive permissions and debuggable status. Package labels and package identifiers are shown locally; details beyond the cap are explicitly marked as truncated.
- Added Android PrintManager integration for the existing local security report. Users can select **Save as PDF** in the Android print dialog. The report reflects already stored local data and does not trigger a new scan.
- Permission exposure remains an advisory indicator, not a malware verdict. Android package visibility and OEM restrictions may limit the inventory.


## NovaShield 3.14.0 — alert triage, scan history and local controls

- Android version bumped to 3.14.0 (versionCode 44).
- Added a local alert triage view that filters stored alerts into advisory high, medium and informational groups using recorded malware-match, score and incomplete-scan fields. These labels are not a definitive malware verdict.
- Added a permission review panel based on the latest local privacy audit. It can open the Android app settings page for a listed package; permission changes remain under Android and user control.
- Added a bounded local history of completed app and file scans, with a comparison of the two most recent entries when numeric finding counts can be extracted from their reports. Text-only reports are not presented as a reliable numeric comparison.
- Added a network-protection status summary for the current network check and DNS Guard's reported state. DNS Guard's documented limitations remain unchanged: it does not filter HTTPS, DoH, DoT or direct-IP traffic.
- Expanded local backup/restore to include scan history and user-selected interface preferences while retaining the 2 MB import limit, key allowlist and explicit restore confirmation. Android Keystore data and secrets are excluded.
- Added local controls for scan-history retention (30 days, 90 days or no automatic pruning) and optional alert guidance. These settings do not change Android permissions or enable background monitoring.
- No silent app removal, covert monitoring or always-on microphone behavior is introduced.


## NovaShield 3.14.2 — Android UI and Gemini handler fixes

- Android version bumped to 3.14.2 (versionCode 45).
- Fixed JavaScript syntax errors by declaring the Gemini health-check and end-to-end test handlers as async functions before their awaited network calls.
- Removed the extra positional click-handler map from native module buttons. Their explicit button actions already handle pointer and keyboard activation; the additional map could invoke an unrelated second action on the same tap.
- Added regression checks to prevent these JavaScript handler and module-action wiring regressions.
- CI validation does not replace testing on a physical Android device; VPN consent and OEM-specific behavior still require device verification.


## NovaShield 3.14.2 security response updates

Validation for this release is tied to the exact branch head and must pass before publishing the signed APK.

- Install/upgrade screening notifications now include direct actions to review the flagged app in Android settings or open Android's explicit uninstall confirmation. NovaShield never silently uninstalls an app.
- WebView Safe Browsing hits are handled fail-closed with `backToSafety(true)` and recorded in the local operations event store.
- These additions improve user-confirmed remediation and Safe Browsing telemetry; they do not add a commercial real-time malware engine or HTTPS traffic inspection. DNS Guard remains limited to supported UDP/53 traffic.
