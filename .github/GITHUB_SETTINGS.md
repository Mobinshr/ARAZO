# تنظیمات مخزن عمومی ARAZO

## شاخهٔ main

در Settings → Rules → Rulesets یک Branch ruleset برای main تنظیم کنید:

- نام: Protect main
- هدف: شاخهٔ main
- Require a pull request before merging: روشن
- Require status checks to pass: روشن؛ Android CI / Build, test and package unsigned release APK را انتخاب کنید.
- Block force pushes: روشن
- Restrict deletions: روشن
- Require approvals: برای مخزن تک‌نفره می‌تواند خاموش بماند.
- Squash merge را مجاز نگه دارید.

از آنجا که مخزن عمومی است، مشارکت‌کنندگان می‌توانند از Fork و Pull Request استفاده کنند؛ هیچ Secret یا مجوز انتشار نباید در اختیار اجرای Pull Request از Fork قرار بگیرد.

## GitHub Actions

در Settings → Actions → General:

- Default workflow permissions را روی Read repository contents نگه دارید.
- گزینهٔ Allow GitHub Actions to create and approve pull requests لازم نیست.
- Android CI فقط به contents: read نیاز دارد.
- Android Release به actions: read برای دریافت artifact همان CI و contents: write برای ساخت Release عمومی نیاز دارد.
- Secretهای امضا فقط در Android Release روی push موفق به main خوانده می‌شوند.
- هیچ workflow مربوط به pull_request نباید به Signing Bundle دسترسی داشته باشد.

## امنیت مخزن عمومی

در Settings → Security:

- Dependabot alerts و Dependabot security updates را در صورت ارائه فعال کنید.
- Secret scanning و Push protection را در صورت پشتیبانی فعال کنید.
- Private vulnerability reporting را فعال کنید.
- در صورت امکان، Code scanning را نیز برای شاخهٔ اصلی فعال کنید.

عمومی‌بودن مخزن به این معنی است که همهٔ فایل‌ها، شاخه‌ها، تگ‌ها، Commitها و Releaseهای عمومی قابل مشاهده‌اند. اگر کلیدی قبلاً در تاریخچهٔ Git ثبت شده باشد، حذف فایل از آخرین نسخه کافی نیست؛ کلید باید باطل و تاریخچه در صورت لزوم پاک‌سازی شود.

## Secret امضا

Signing Bundle مشترک Mobin Apps فقط در Settings → Secrets and variables → Actions با نام MOBIN_APPS_SIGNING_BUNDLE نگهداری شود. مقدار آن نباید در فایل‌های مخزن، Issue، PR یا لاگ چاپ شود.

## انتشار عمومی

- Releaseها در مخزن عمومی قابل مشاهده و دانلود هستند.
- Android Release فقط پس از تکمیل موفق Android CI برای push به main اجرا می‌شود.
- Android Release همان artifact و همان commit تست‌شده را دریافت می‌کند و تست/ساخت Gradle را تکرار نمی‌کند.
- هر Release دقیقاً یک APK امضاشده دارد.
- فقط چهار Release پایدار اخیر نگهداری می‌شوند.


## وضعیت‌سنجی و نگه‌داری

- توضیح مخزن در بخش About باید به «مرورگر وب اندروید با رابط فارسی، مبتنی بر Kotlin و Android System WebView» تغییر کند؛ توضیح قدیمی «AI» با محصول فعلی هماهنگ نیست.
- Branch ruleset برای main باید اجباری کند که تغییرات فقط از Pull Request وارد شوند، Android CI موفق باشد و force-push و حذف شاخه مسدود بماند.
- CodeQL از طریق فایل `.github/workflows/codeql.yml` به‌صورت خودکار اجرا می‌شود.
- شاخه‌های قدیمی را فقط پس از بررسی اینکه Pull Request باز یا commit منحصربه‌فرد ارزشمندی ندارند حذف کنید؛ شاخه‌های تاریخیِ حاوی تغییرات ادغام‌نشده را بدون بررسی پاک نکنید.
- برای فایل LICENSE مجوز بازمتن انتخاب نشده است؛ فایل فعلی فقط تصریح می‌کند که حقوق محفوظ‌اند. انتشار عمومی به‌تنهایی مجوز بازنشر یا استفادهٔ مجدد نیست.
