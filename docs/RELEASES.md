# راهنمای نسخه‌بندی و انتشار ARAZO

ساخت از طریق Gradle Wrapper نسخهٔ 8.9 انجام می‌شود تا نسخهٔ Gradle محلی و CI یکسان باشد.

## مرجع نسخه

فایل \`VERSION\` مرجع واحد شمارهٔ نسخه است. قالب مورد قبول:

    MAJOR.MINOR.PATCH

Gradle مقدار \`versionName\` و \`versionCode\` را از همین فایل استخراج می‌کند. کد نسخه از فرمول زیر به دست می‌آید:

    MAJOR * 1,000,000 + MINOR * 1,000 + PATCH

برای جلوگیری از نسخه‌های تکراری، هر Release باید مقدار VERSION جدید داشته باشد.

## گردش‌کار یکپارچهٔ CI و انتشار

انتشار از طریق دو گردش‌کار انجام می‌شود:

### Android CI

1. روی push به main و شاخه‌های توسعه، Pull Request به main و اجرای دستی اجرا می‌شود.
2. تست‌های واحد و buildهای Debug و Release بدون امضا را یک‌بار اجرا می‌کند.
3. emulator با API 29 (Android 10) را راه‌اندازی و تست‌های instrumentation را اجرا می‌کند.
4. فقط پس از موفقیت کل job، فایل \`app-release-unsigned.apk\` را با نام \`ARAZO-VERSION-unsigned-release\` به‌عنوان artifact بارگذاری می‌کند.

### Android Release

1. فقط پس از تکمیل موفق Android CI روی push به شاخهٔ main فعال می‌شود؛ اجرای Pull Request از Fork یا شاخه‌های دیگر نمی‌تواند Release بسازد.
2. همان unsigned APK را با \`workflow_run.id\` از همان اجرای CI دانلود می‌کند.
3. commit checkout شده را با \`workflow_run.head_sha\` تطبیق می‌دهد.
4. هیچ Gradle build، unit test، Worker test یا emulator دیگری اجرا نمی‌کند.
5. APK را با signing bundle مشترک Mobin Apps امضا می‌کند.
6. شناسهٔ برنامه، versionCode، minSdk، targetSdk، SHA-1، SHA-256 و امضای V3 را بررسی می‌کند.
7. فقط پس از موفقیت تمام بررسی‌ها، Release عمومی GitHub را می‌سازد.

این طراحی تضمین می‌کند APK امضاشده از همان unsigned artifact ساخته شود که در Android CI تولید و همراه همان commit تست شده است؛ مرحلهٔ انتشار APK دیگری نمی‌سازد.

## امضای یکپارچهٔ Mobin Apps

گردش‌کار انتشار از همان امضای مشترک پروژه‌های Mobin Apps استفاده می‌کند. تنها یک Repository Actions Secret با نام زیر لازم است:

\`MOBIN_APPS_SIGNING_BUNDLE\`

مقدار این Secret باید متن کامل Signing Bundle باشد و چهار بخش را با همین نام‌ها دربر بگیرد؛ نام هر متغیر در یک خط مستقل و مقدار آن در خط یا خطوط بعدی قرار می‌گیرد:

\`\`\`text
ANDROID_KEYSTORE_BASE64
[محتوای کامل Base64 فایل keystore]
ANDROID_KEYSTORE_PASSWORD
[رمز keystore]
ANDROID_KEY_ALIAS
[نام alias کلید]
ANDROID_KEY_PASSWORD
[رمز کلید]
\`\`\`

این چهار بخش باید داخل **یک Secret** قرار بگیرند؛ مقدار واقعی keystore یا رمزها را در Git، Issue، Pull Request، پیام یا لاگ قرار نده.

keystore فقط در runner انتشار بازیابی می‌شود. هیچ Secretی در Android CI یا workflow مربوط به Pull Request استفاده نمی‌شود.

## مشخصات Release

- فایل APK با نام \`ARAZO-VERSION.apk\` منتشر می‌شود.
- Releaseها عمومی هستند و برای مشاهده یا دانلود به PAT نیاز ندارند.
- تنها یک APK نهایی در هر Release قرار می‌گیرد.
- چهار Release پایدار اخیر حفظ می‌شوند؛ با انتشار Release پنجم، قدیمی‌ترین Release و tag آن پاک می‌شوند.
- فایل و tag نسخهٔ قدیمی v1.1.2 به‌عنوان آرشیو نسل قبلی حفظ شده‌اند.

## به‌روزرسانی داخلی برنامه

آپدیتر نسخهٔ مرورگر از GitHub Releases عمومی استفاده می‌کند و از کاربر PAT یا API Key نمی‌خواهد:

- آخرین Release پایدار را از GitHub API دریافت می‌کند و Draft/Pre-release را نادیده می‌گیرد.
- tag، versionCode، package name، نام فایل و SHA-256 را با metadata انتشار تطبیق می‌دهد.
- فقط لینک رسمی \`https://github.com/Mobinshr/ARAZO/releases/download/...\` را به‌عنوان URL اولیهٔ APK می‌پذیرد.
- تغییرمسیر فقط به میزبان‌های HTTPS مورد اعتماد GitHub اجازه داده می‌شود.
- اندازهٔ APK، timeout کل و idle timeout محدود هستند.
- دانلود با قابلیت لغو انجام می‌شود؛ فایل نیمه‌کاره پاک می‌شود.
- SHA-256 پیش از تحویل فایل به Android installer محاسبه و مقایسه می‌شود.
- نصب همچنان به تأیید کاربر Android نیاز دارد.
- بررسی خودکار هر شش ساعت انجام می‌شود؛ دکمهٔ نوار بالا بررسی دستی دارد.
- پنجره فقط شمارهٔ نسخهٔ نصب‌شده/جدید و بخش \`## Changes\` را نمایش می‌دهد.
- گزینهٔ «بعداً» نسخهٔ فعلی را به تعویق می‌اندازد و انتشار جدیدتر دوباره اعلان می‌شود.
- فایل‌های موقت و partial به‌صورت دوره‌ای پاک می‌شوند و فایل نصب پس از جایگزینی برنامه حذف می‌شود.

نسخهٔ قدیمی 1.1.2 آپدیتر خصوصی و نیازمند PAT داشت. در مهاجرت به 2.0.0 تنظیمات و tokenهای محلی چت/API نسل قبلی پاک می‌شوند؛ آپدیتر جدید عمومی است.

## حریم خصوصی و امضا

- کلید امضا فقط در GitHub Actions Secrets نگهداری می‌شود.
- keystore رمزگشایی‌شده فقط در فضای موقت runner قرار می‌گیرد.
- رمزها در خروجی workflow چاپ نمی‌شوند.
- Release عمومی برای همه قابل مشاهده و دانلود است.
- از همان Bundle و همان keystore در همهٔ پروژه‌های Mobin Apps استفاده می‌شود. فایل keystore و Bundle را در مکانی امن و آفلاین نیز پشتیبان‌گیری کن.
