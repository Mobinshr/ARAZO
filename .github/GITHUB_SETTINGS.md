# تنظیمات مخزن عمومی ARAZO

این مخزن عمومی است. تنظیمات زیر را در GitHub بررسی و در صورت امکان اعمال کنید.

## شاخهٔ اصلی

در Settings → Rules → Rulesets یک Branch ruleset برای main تنظیم کنید:

- نام: Protect main
- هدف: شاخهٔ main
- Require a pull request before merging: روشن
- Require status checks to pass: روشن؛ Android CI / Build and test Android app را انتخاب کنید.
- Block force pushes: روشن
- Restrict deletions: روشن
- Require approvals: برای مخزن تک‌نفره می‌تواند خاموش بماند.
- Squash merge را مجاز نگه دارید.

از آنجا که مخزن عمومی است، مشارکت‌کنندگان می‌توانند از Fork و Pull Request استفاده کنند؛ هیچ Secret یا مجوز انتشار نباید در اختیار اجرای Pull Request از Fork قرار بگیرد.

## GitHub Actions

در Settings → Actions → General:

- Default workflow permissions را روی Read repository contents نگه دارید.
- گزینهٔ Allow GitHub Actions to create and approve pull requests لازم نیست.
- گردش‌کار CI فقط به مجوز خواندن محتوا نیاز دارد.
- مجوز contents: write فقط در گردش‌کار انتشار و برای ساخت GitHub Release استفاده شود.
- Secretهای امضا هرگز در workflow مربوط به pull_request در دسترس نباشند.

## امنیت مخزن عمومی

در Settings → Security:

- Dependabot alerts را در صورت ارائه فعال کنید.
- Dependabot security updates را در صورت ارائه فعال کنید.
- Secret scanning و Push protection را در صورت پشتیبانی برای مخزن فعال کنید.
- Private vulnerability reporting را فعال کنید تا گزارش آسیب‌پذیری در Issue عمومی منتشر نشود.
- در صورت امکان، Code scanning را نیز برای شاخهٔ اصلی فعال کنید.

عمومی‌بودن مخزن به این معنی است که تمام فایل‌ها، شاخه‌ها، تگ‌ها، Commitها و Releaseهای عمومی قابل مشاهده‌اند. پیش از انتشار هر تغییر، تاریخچه و فایل‌های جدید را از نظر Secret بررسی کنید. اگر قبلاً کلیدی در Git Commit شده باشد، حذف فایل از آخرین نسخه کافی نیست؛ کلید باید باطل و در صورت لزوم تاریخچه پاک‌سازی شود.

## Secretهای انتشار

Signing Bundle مشترک Mobin Apps فقط در Settings → Secrets and variables → Actions با نام MOBIN_APPS_SIGNING_BUNDLE نگهداری شود. مقدار آن نباید در فایل‌های مخزن، Issue، PR یا لاگ چاپ شود.

برای نسخه‌های مرورگر، به‌روزرسانی داخلی باید از GitHub Releases عمومی استفاده کند و برای دریافت Release عمومی از کاربر PAT درخواست نکند. کد فعلی نسخهٔ 1.1.2 هنوز متعلق به نسل قبلی برنامه است و این تغییر باید همراه بازطراحی برنامه اعمال شود.

## انتشار

- Releaseها در مخزن عمومی قابل مشاهده و دانلود خواهند بود.
- نام گردش‌کار انتشار باید با انتشار عمومی سازگار باشد.
- فقط چهار Release پایدار اخیر نگهداری شوند.
- قبل از انتشار نسخهٔ مرورگر، CI باید تست‌های WebView و Android 10 را اجرا کند.
