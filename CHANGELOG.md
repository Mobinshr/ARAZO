## 3.0.0
- پیاده‌سازی پوستهٔ اصلی مرورگر با HTML/CSS محلی و واکنش‌گرا؛ وابستگی به CDN و فونت راه‌دور وجود ندارد.
- حذف کامل پنل تنظیمات HTML و کنترل‌های وابسته برای ساده‌سازی مسیر رابط و کاهش حالت‌های هم‌زمان WebView؛ صفحهٔ اصلی، نوار آدرس، ناوبری، تب‌ها و نشانک‌ها/تاریخچه حفظ شده‌اند.
- حفظ رندر تمام وب‌سایت‌ها در Android System WebView بومی؛ پوستهٔ HTML فقط chrome مرورگر را نمایش می‌دهد و از iframe استفاده نمی‌کند.
- حفظ تغییر سریع پوستهٔ روشن/تاریک از دکمهٔ مستقل نوار ابزار؛ تنظیمات داخلی لازم برای سازگاری با نصب‌های قبلی و مقدارهای پیش‌فرض مرورگر حفظ می‌شوند.
- حذف انیمیشن‌ها و transitionهای پوستهٔ HTML برای جلوگیری از callbackهای فریم دائمی در WebView و پایدارترشدن تست‌های instrumentation.
- حفظ رفتار شروع مرورگر، بازگردانی نشست، صفحهٔ خالی، صفحهٔ خانه، موتور جست‌وجو، نشانک‌ها، تاریخچه، دانلود، امنیت انتقال و به‌روزرسانی داخلی.
- افزودن تست‌های API 29 برای اطمینان از نبود پنل تنظیمات HTML، باقی‌ماندن کنترل‌های اصلی و خاموش‌بودن انیمیشن‌ها؛ پوشش تب‌ها و بازیابی نشست نیز حفظ شده است.

# Changelog

## 2.0.5
- حذف انتقال دستی کوکی‌های نشست WebView به Android Download Manager و اعتبارسنجی URL دانلود برای جلوگیری از نشت اطلاعات ورود در تغییرمسیرهای بین‌دامنه‌ای.
- افزودن نشانگر روشن HTTP/HTTPS کنار نوار آدرس برای تشخیص اتصال رمزنگاری‌شده از اتصال ناامن.
- افزودن بازیابی نشست مرورگر شامل URL و عنوان تب‌های باز و تب انتخاب‌شده پس از راه‌اندازی مجدد؛ نشست تا حداکثر هشت تب ذخیره می‌شود.
- افزودن سقف هشت تب هم‌زمان برای کنترل مصرف حافظه.
- افزودن بازیابی تب در صورت توقف فرایند رندر WebView.
- جداسازی ذخیره‌سازی نشست، سیاست دانلود، تشخیص امنیت انتقال و کنترل ترسیم آیکون‌ها به فایل‌های مستقل.
- افزودن تست‌های واحد برای سیاست دانلود و تشخیص HTTP/HTTPS و تست Instrumentation برای بازیابی نشست و محدودیت تعداد تب‌ها.
- افزودن GitHub CodeQL workflow و شفاف‌سازی سیاست امنیتی دانلود و نشست.

## 2.0.4
- بازطراحی یکپارچهٔ پوستهٔ مرورگر با پالت تیرهٔ هماهنگ، رنگ تأکیدی بنفش، گوشه‌ها، حاشیه‌ها و فاصله‌گذاری استاندارد.
- جایگزینی نشانه‌های متنی با آیکون‌های ترسیمی اختصاصی در نوار بالا، نوار ناوبری، صفحهٔ «بیشتر»، نشانک‌ها و ابزارها.
- ارتقای نوار آدرس، نوار ناوبری پایین و بازخورد وضعیت دکمه‌های عقب، جلو، خانه و نشانک.
- بازطراحی صفحهٔ «بیشتر» و ردیف‌های ابزارها با سلسله‌مراتب بصری و حالت لمس یکپارچه.
- بازطراحی پنجره‌های برگه‌ها، نشانک‌ها، تاریخچه، درباره، تأیید دانلود، پاک‌سازی داده‌ها و انتخاب موتور جست‌وجو.
- هماهنگ‌سازی پنجره‌های به‌روزرسانی و دریافت فایل با سبک جدید.
- حفظ صفحهٔ خانهٔ خالی، شناسه و امضای برنامه، رفتار مرورگر و سازوکار به‌روزرسانی داخلی.
- افزودن گزینهٔ پنهان‌کردن نوار ناوبری پایین در تنظیمات با ذخیره‌سازی دائمی انتخاب و امکان نمایش مجدد از صفحهٔ «بیشتر».
- افزودن تست رابط برای دسترس‌پذیری کنترل‌ها و حفظ تنظیم نوار پایین پس از راه‌اندازی دوباره در Android 10.

## 2.0.3
- جایگزینی منوی سه‌نقطه با دکمهٔ چهار‌نقطه‌ای و افزودن صفحهٔ مستقل «بیشتر» برای ابزارهای مرور، تنظیمات، درباره و به‌روزرسانی.
- انتقال تب جدید، نشانک‌ها، تاریخچه، نمایش دسکتاپ و بارگذاری مجدد به صفحهٔ «بیشتر».
- انتقال انتخاب موتور جست‌وجو، پاک‌سازی داده‌های مرور، بررسی به‌روزرسانی و اطلاعات برنامه به همان صفحه.
- بازطراحی پنجرهٔ معرفی نسخهٔ جدید و نمایش نسخهٔ فعلی/جدید و یادداشت تغییرات در کارت‌های هماهنگ.
- بازطراحی پنجرهٔ پیشرفت دریافت به‌روزرسانی با نشانگر پیشرفت و ظاهر یکپارچه.
- افزودن تست رابط برای بازکردن صفحهٔ چهار‌نقطه‌ای و بازگشت به مرورگر در Android 10.

# Changelog

## 2.0.2
- خلوت‌سازی کامل صفحهٔ خانه و حذف کارت معرفی، میانبرهای سایت‌ها، دکمه‌های تاریخچه و نشانک و متن پایانی.
- حذف نشان حرف A و زیرعنوان مرورگر از سربرگ؛ نام ARAZO و دکمه‌های منو و بررسی به‌روزرسانی حفظ شدند.
- حذف دکمهٔ پیکانی کنار نوار آدرس؛ جست‌وجو همچنان از طریق کلید Go صفحه‌کلید انجام می‌شود.
- حفظ نوار جست‌وجو و نوار ناوبری پایین؛ فضای محتوای صفحهٔ خانه عمداً خالی است.

## 2.0.1
- بازطراحی رابط صفحهٔ خانه با سربرگ برند ARAZO و چیدمان بصری منسجم‌تر.
- بهبود نوار یکپارچهٔ آدرس و جست‌وجو، دکمهٔ اجرای جست‌وجو و کنترل‌های سربرگ.
- بازطراحی نوار ناوبری پایین با دکمه‌های خواناتر برای عقب، جلو، خانه، نشانک‌ها و برگه‌ها.
- بهبود کارت‌های میانبر وب‌سایت‌ها، نشانک‌ها، عنوان بخش‌ها، فاصله‌گذاری و رنگ‌بندی.
- حفظ عملکرد مرورگر، شناسه‌های اجزای رابط، منطق به‌روزرسانی داخلی و هویت امضای برنامه.

## 2.0.0
- تبدیل ARAZO از دستیار چت به مرورگر وب اندروید.
- افزودن نوار آدرس و جست‌وجوی یکپارچه با انتخاب موتور جست‌وجو.
- افزودن صفحهٔ خانه و میانبرهای وب‌سایت‌ها.
- افزودن چندبرگه‌ای، بازگشت/جلو، بارگذاری مجدد و مدیریت برگه‌ها.
- افزودن نشانک‌ها و تاریخچهٔ محلی.
- افزودن دانلود فایل با تأیید کاربر و اعلان پیشرفت سیستم.
- افزودن نمایش دسکتاپ و پاک‌سازی داده‌های مرور.
- محدودکردن WebView با رد خطای TLS، مسدودکردن Mixed Content و غیرفعال‌کردن دسترسی فایل محلی و مجوزهای وب به‌صورت پیش‌فرض.
- یکپارچه‌سازی به‌روزرسانی داخلی با GitHub Releases عمومی؛ بدون نیاز به PAT.
- حفظ شناسهٔ برنامه و گواهی امضای Mobin Apps برای ارتقا از نسخه‌های رسمی قبلی.

## 1.1.2
- Bound chat input/request sizes and validate message roles; bound private Release metadata reads.
- Harden the Cloudflare Worker with bounded JSON input/output, schema validation, per-client rate limiting, and a timeout covering the complete upstream response.
- Split chat view presentation out of MainActivity and add Android API 29 instrumentation coverage.
- Verify the Mobin Apps certificate fingerprint and V3 signature for the supported Android API range; use the checked-in Gradle Wrapper.

## 1.1.1
- Handle system-bar, display-cutout, and keyboard insets so the interface remains usable with Android 15+ edge-to-edge enforcement.
- Limit chat API response bodies to 4 MiB to avoid unbounded memory use when an upstream service returns an unexpectedly large response.
- Keep the shared Mobin Apps signing certificate; the release workflow verifies V3 for Android 10+.

## 1.1.0
- Add an in-app updater for stable releases in the private ARAZO repository, with manual checks and automatic checks every six hours.
- Store the repository-scoped, read-only GitHub token encrypted with Android Keystore.
- Show installed and available versions with only the Changes section from release notes.
- Download APK updates with progress reporting, SHA-256 verification, Android installer handoff, and temporary-file cleanup.
- Refresh the ARAZO launcher icon with the supplied purple-to-blue artwork.

## 1.0.0
- Initial private Android app scaffold.
- Persian RTL chat interface.
- OpenAI-compatible text chat API client.
- Android Keystore encrypted API-key storage.
- Private GitHub Actions debug APK artifact.
- Optional Cloudflare Workers AI gateway template.
