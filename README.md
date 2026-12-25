# ARAZO AI

دستیار هوش مصنوعی شخصی و خصوصی.

**Private Android app · Text chat · Android 10+**

## وضعیت پروژه

- مخزن GitHub خصوصی است و فقط حساب‌های دارای دسترسی می‌توانند سورس، Release و فایل نصب را ببینند.
- نسخهٔ آمادهٔ انتشار: **1.1.2**
- پلتفرم: Android، حداقل API 29 (Android 10)
- شناسهٔ بستهٔ نسخهٔ رسمی: `com.mobinsharifi.arazo`
- رابط کاربری: فارسی و راست‌چین
- قابلیت فعلی: گفت‌وگوی متنی با APIهای سازگار با OpenAI Chat Completions
- کلید API: با Android Keystore و AES-GCM روی همان دستگاه رمزنگاری می‌شود.
- تاریخچهٔ گفتگو: فعلاً فقط در حافظهٔ نشست است و با بسته‌شدن برنامه پاک می‌شود.
- تبلیغ، تحلیل‌گر و سامانهٔ حساب کاربری اختصاصی در برنامه وجود ندارد.

## دریافت نسخهٔ 1.1.2

**ARAZO 1.1.2** در GitHub Releases منتشر می‌شود:

- [مشاهدهٔ Release خصوصی v1.1.2](https://github.com/Mobinshr/ARAZO/releases/tag/v1.1.2)
- [فایل APK: ARAZO-1.1.2.apk](https://github.com/Mobinshr/ARAZO/releases/download/v1.1.2/ARAZO-1.1.2.apk)

برای مشاهده یا دانلود، باید با حسابی وارد شوی که به مخزن خصوصی دسترسی دارد.

> **دربارهٔ نسخهٔ قدیمی 1.0.0:** اولین APK از نوع Debug و دارای شناسهٔ بستهٔ جداگانه با پسوند `.debug` بود و با کلید موقت CI امضا شد. نسخهٔ رسمی 1.1.2 شناسهٔ بستهٔ اصلی و امضای مشترک Mobin Apps را دارد؛ بنابراین می‌توانی آن را بدون حذف نسخهٔ Debug نصب کنی. پس از اطمینان از اجرای نسخهٔ رسمی، برای حذف آیکون اضافی می‌توانی نسخهٔ Debug را پاک کنی.

## قابلیت‌های نسخهٔ 1.1.2

- تمام قابلیت‌های به‌روزرسانی داخلی نسخهٔ 1.1.0 حفظ شده‌اند.
- مدیریت صحیح نوار وضعیت، نوار پیمایش، بریدگی نمایشگر و صفحه‌کلید در رابط Edge-to-Edge.
- محدودیت ۲۵۶ کیلوبایتی برای هر پیام، ۱ مگابایتی برای کل درخواست و ۴ مگابایتی برای پاسخ چت.
- اعتبارسنجی پیام‌ها و آدرس HTTPS، محدودیت پاسخ فرادادهٔ آپدیتر و مدیریت امن‌تر لغو دانلود.
- جداسازی رابط چت از Activity و تست‌های دستگاه Android 10.
- سخت‌سازی Worker و کنترل fingerprint گواهی Mobin Apps به‌همراه تأیید V3 برای Android 10+.

### فعال‌سازی به‌روزرسانی داخلی

چون مخزن ARAZO خصوصی است، برای خواندن Releaseها یک Fine-grained Personal Access Token لازم است:

1. از صفحهٔ [Fine-grained personal access tokens](https://github.com/settings/personal-access-tokens/new) یک توکن بساز.
2. در Repository access گزینهٔ **Only select repositories** را انتخاب کن و فقط `Mobinshr/ARAZO` را اضافه کن.
3. در Repository permissions، مجوز **Contents: Read-only** را انتخاب کن.
4. توکن را فقط در تنظیمات ARAZO وارد و ذخیره کن.

توکن روی همین دستگاه با Android Keystore و AES-GCM رمزنگاری می‌شود و در APK یا مخزن قرار نمی‌گیرد. آن را در چت، Issue، Pull Request یا فایل‌های پروژه وارد نکن. نصب و به‌روزرسانی همچنان به تأیید کاربر در پنجرهٔ نصب Android نیاز دارد.

## اتصال به سرویس هوش مصنوعی

ARAZO خودش مدل هوش مصنوعی میزبانی نمی‌کند؛ متن پیام‌ها را برای سرویس API انتخاب‌شده ارسال می‌کند. سیاست نگهداری و پردازش دادهٔ آن سرویس جدا از ARAZO است.

### OpenRouter

1. یک API Key شخصی در OpenRouter بساز.
2. در برنامه وارد تنظیمات اتصال شو.
3. آدرس را روی `https://openrouter.ai/api/v1/chat/completions` قرار بده.
4. شناسهٔ مدل را وارد کن؛ برای نمونه `openrouter/free`، در صورتی که آن مدل در حساب و زمان استفاده در دسترس باشد.
5. API Key را ذخیره کن.

### Cloudflare Workers AI

قالب درگاه شخصی در `backend/cloudflare-worker` قرار دارد. راه‌اندازی آن نیازمند Cloudflare Account، API Token، دو Secret و binding محدودکنندهٔ نرخ `ARAZO_RATE_LIMITER` است. namespace محدودکننده را مطابق حساب Cloudflare خود تنظیم کن. راهنمای کامل در `backend/cloudflare-worker/README.md` قرار دارد.

## ساخت و تست

نیازمندی‌های ساخت: JDK 17، Android SDK با Platform 35 و Gradle 8.9.

دستور ساخت نسخهٔ Debug:

```bash
./gradlew --no-daemon clean testDebugUnitTest assembleDebug
```

گردش‌کار **Android CI** تست‌های واحد، تست Worker و تست دستگاه Android 10 را اجرا می‌کند و APK را در هر Push به شاخه‌های main/feature/chore/fix، هر Pull Request به main و اجرای دستی انجام می‌دهد. Artifact آزمایشی به مدت 7 روز در همان اجرای خصوصی GitHub Actions نگهداری می‌شود.

## نسخه‌بندی و انتشار

فایل `VERSION` تنها مرجع شمارهٔ نسخه است؛ قالب آن `MAJOR.MINOR.PATCH` است. هنگام آماده‌سازی نسخهٔ جدید:

1. مقدار VERSION را افزایش بده.
2. بخش همان نسخه را در CHANGELOG.md بنویس.
3. تغییرات برنامه را در Pull Request ادغام کن.
4. پس از Push به main، گردش‌کار **Private Android Release** تست‌ها را اجرا می‌کند، APK را با امضای مشترک Mobin Apps (امضا و fingerprint گواهی و V3 را برای Android 10+ بررسی می‌کند و Release خصوصی را با یک APK می‌سازد.

گردش‌کار انتشار از یک Repository Secret با نام `MOBIN_APPS_SIGNING_BUNDLE` استفاده می‌کند؛ همان Signing Bundle مشترکی که برای پروژه‌های دیگر Mobin Apps ثبت شده است. Secretهای قدیمی و جداگانهٔ مخصوص ARAZO لازم نیستند. قالب دقیق Bundle در docs/RELEASES.md آمده است.

حداکثر چهار انتشارِ پایدارِ آخر نگه داشته می‌شوند؛ با انتشار پنجم، قدیمی‌ترین Release و تگ آن خودکار حذف می‌شود.

## حریم خصوصی و امنیت

- هرگز API Key، رمز Worker، فایل keystore یا رمز امضای APK را در Git، Issue، Pull Request یا لاگ قرار نده.
- کلید امضای مشترک فقط در GitHub Actions Secrets نگهداری می‌شود و keystore رمزگشایی‌شده فقط موقتاً روی runner قرار می‌گیرد.
- کلید API و توکن GitHub در برنامه با Android Keystore رمزنگاری می‌شوند؛ این حفاظت جایگزین اعتماد به سرویس‌دهندهٔ API نیست.
- اطلاعات گفتگو برای دریافت پاسخ به API انتخاب‌شده فرستاده می‌شود.
- مخزن خصوصی است، اما Secretها باید در **Settings → Secrets and variables → Actions** نگهداری شوند.
- راه گزارش آسیب‌پذیری در SECURITY.md آمده است.

## اسناد پروژه

- docs/RELEASES.md — راهنمای انتشار و کلید امضا
- CONTRIBUTING.md — مشارکت و روند تغییرات
- SECURITY.md — گزارش مسائل امنیتی
- CHANGELOG.md — تغییرات نسخه‌ها
