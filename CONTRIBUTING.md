# مشارکت در ARAZO

ARAZO یک پروژهٔ عمومی برای ساخت مرورگر وب اندروید است. پیش از شروع تغییرات، [نقشهٔ راه مرورگر](docs/BROWSER_ROADMAP.md) و [سیاست امنیتی](SECURITY.md) را بررسی کنید.

## روند مشارکت

1. از شاخهٔ main یک شاخهٔ مستقل با نام روشن بسازید؛ مانند feature/browser-tabs یا fix/webview-security.
2. تغییرات را کوچک، متمرکز و قابل بررسی نگه دارید.
3. برای هر تغییر رفتاری، تست واحد یا تست دستگاه مناسب اضافه کنید.
4. برای تغییرات قابل مشاهده، CHANGELOG.md را به‌روزرسانی کنید.
5. هرگز مستقیماً روی main کار نکنید؛ تغییرات را از طریق Pull Request ارسال کنید.
6. پیش از ادغام، موفقیت Android CI و بررسی تغییرات را تأیید کنید.
7. ادغام پیشنهادی پروژه، Squash merge است.

## اصول فنی

- زبان: Kotlin
- رابط کاربری: Android native
- نمایش وب: Android System WebView
- حداقل Android: 10 (API 29)
- شناسهٔ بسته و کلید امضای برنامه باید حفظ شوند تا ارتقای نسخهٔ نصب‌شده ممکن بماند.
- هیچ قابلیت اصلی مرورگر نباید به API هوش مصنوعی یا سرویس ابری اجباری وابسته باشد.
- تغییرات WebView باید با ملاحظات امنیتی مستندشده در SECURITY.md سازگار باشند.
- حالت ناشناس را تا زمان پیاده‌سازی و تست جداسازی storage و cookies به‌عنوان قابلیت فعال معرفی نکنید.

## ساخت و تست

- JDK 17
- Android SDK Platform 35
- Gradle Wrapper موجود در مخزن

ساخت و تست واحد:

    ./gradlew --no-daemon clean testDebugUnitTest assembleDebug assembleRelease

تست دستگاه Android 10:

    ./gradlew --no-daemon connectedDebugAndroidTest

Android CI پس از موفقیت تست‌ها، unsigned release APK را artifact می‌کند. Android Release همان artifact را با همان commit امضا می‌کند و build/test تکراری انجام نمی‌دهد.

## امنیت

هرگز token، رمز، keystore، فایل امضا، URL خصوصی، دادهٔ مرور شخصی یا اطلاعات کاربران را Commit نکنید. آسیب‌پذیری‌ها را در Issue عمومی منتشر نکنید؛ از Private Vulnerability Reporting در صورت فعال‌بودن استفاده کنید.
