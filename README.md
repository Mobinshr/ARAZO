# ARAZO AI

دستیار هوش مصنوعی شخصی و خصوصی.

**Private Android project · Text chat MVP · Android 10+**

## وضعیت پروژه

- مخزن GitHub خصوصی است و فقط حساب‌های دارای دسترسی می‌توانند سورس، Release و فایل نصب را ببینند.
- نسخهٔ فعلی: **1.0.0**
- پلتفرم: Android، حداقل API 29 (Android 10)
- رابط کاربری: فارسی و راست‌چین
- قابلیت فعلی: گفت‌وگوی متنی با APIهای سازگار با OpenAI Chat Completions
- کلید API: با Android Keystore و AES-GCM روی همان دستگاه رمزنگاری می‌شود.
- تاریخچهٔ گفتگو: فعلاً فقط در حافظهٔ نشست؛ با بسته‌شدن برنامه پاک می‌شود.
- تبلیغ، تحلیل‌گر و سامانهٔ حساب کاربری اختصاصی در برنامه وجود ندارد.

## دریافت نسخهٔ فعلی

**ARAZO 1.0.0** در GitHub Releases منتشر شده است:

- [مشاهدهٔ Release خصوصی v1.0.0](https://github.com/Mobinshr/ARAZO/releases/tag/v1.0.0)
- [فایل APK: ARAZO-1.0.0-debug.apk](https://github.com/Mobinshr/ARAZO/releases/download/v1.0.0/ARAZO-1.0.0-debug.apk)

برای مشاهده یا دانلود، باید با حسابی وارد شوی که به مخزن خصوصی دسترسی دارد.

> **مهم دربارهٔ نسخهٔ 1.0.0:** این اولین APK از نوع Debug است و با کلید موقت GitHub Actions امضا شده است. شناسهٔ بستهٔ آن پسوند .debug دارد؛ بنابراین نسخهٔ Debug و نسخهٔ اصلی دو برنامهٔ جدا هستند و می‌توانند هم‌زمان نصب باشند. پس از نصب نسخهٔ اصلی با امضای یکپارچهٔ Mobin Apps، می‌توانی نسخهٔ Debug را برای حذف آیکون اضافی پاک کنی. به‌روزرسانی‌های بعدی نسخهٔ اصلی با همان امضا روی نصب فعلی انجام می‌شوند.

## اتصال به سرویس هوش مصنوعی

ARAZO خودش مدل هوش مصنوعی میزبانی نمی‌کند؛ متن پیام‌ها را برای سرویس API انتخاب‌شده ارسال می‌کند. سیاست نگهداری و پردازش دادهٔ آن سرویس جدا از ARAZO است.

### OpenRouter

1. یک API Key شخصی در OpenRouter بساز.
2. در برنامه وارد تنظیمات اتصال شو.
3. آدرس را روی https://openrouter.ai/api/v1/chat/completions قرار بده.
4. شناسهٔ مدل را وارد کن؛ برای نمونه openrouter/free، در صورتی که آن مدل در حساب و زمان استفاده در دسترس باشد.
5. API Key را ذخیره کن.

### Cloudflare Workers AI

قالب درگاه شخصی در backend/cloudflare-worker قرار دارد. راه‌اندازی آن نیازمند Cloudflare Account، API Token و دو Secret سمت Worker است. جزئیات در راهنمای انتشار و فایل Worker نوشته شده‌اند.

## ساخت و تست

نیازمندی‌های ساخت: JDK 17، Android SDK با Platform 35 و Gradle 8.9.

دستور ساخت: gradle --no-daemon clean testDebugUnitTest assembleDebug

گردش‌کار **Android CI** همین تست‌ها و ساخت APK را در هر Push به main/feature/chore، هر Pull Request به main و اجرای دستی انجام می‌دهد. Artifact آزمایشی به مدت 7 روز در همان اجرای خصوصی GitHub Actions نگهداری می‌شود.

## نسخه‌بندی و انتشار

فایل VERSION تنها مرجع شمارهٔ نسخه است؛ قالب آن MAJOR.MINOR.PATCH است. هنگام آماده‌سازی نسخهٔ جدید:
1. مقدار VERSION را افزایش بده.
2. بخش همان نسخه را در CHANGELOG.md به‌روزرسانی کن.
3. تغییرات برنامه را در Pull Request ادغام کن.
4. پس از Push به main، گردش‌کار **Private Android Release** تست‌ها را اجرا، APK را با امضای مشترک Mobin Apps (V1/V2/V3) امضا و Release خصوصی را با یک APK می‌سازد.

گردش‌کار انتشار از یک Repository Secret با نام `MOBIN_APPS_SIGNING_BUNDLE` استفاده می‌کند؛ همان Signing Bundle مشترکی که برای پروژه‌های دیگر Mobin Apps ثبت شده است. Secretهای قدیمی و جداگانهٔ مخصوص ARAZO لازم نیستند. قالب دقیق Bundle در docs/RELEASES.md آمده است.

## حریم خصوصی و امنیت

- هرگز API Key، رمز Worker، فایل keystore یا رمز امضای APK را در Git، Issue، Pull Request یا لاگ قرار نده.
- کلید امضای مشترک فقط در GitHub Actions Secrets نگهداری می‌شود و keystore رمزگشایی‌شده فقط موقتاً روی runner قرار می‌گیرد.
- کلید API واردشده در برنامه در Android Keystore رمزنگاری می‌شود؛ این حفاظت جایگزین اعتماد به سرویس‌دهندهٔ API نیست.
- اطلاعات گفتگو برای دریافت پاسخ به API انتخاب‌شده فرستاده می‌شود.
- مخزن خصوصی است، اما Secretها باید در **Settings → Secrets and variables → Actions** نگهداری شوند.
- راه گزارش آسیب‌پذیری در SECURITY.md آمده است.

## اسناد پروژه

- docs/RELEASES.md — راهنمای انتشار و کلید امضا
- CONTRIBUTING.md — مشارکت و روند تغییرات
- SECURITY.md — گزارش مسائل امنیتی
- CHANGELOG.md — تغییرات نسخه‌ها
