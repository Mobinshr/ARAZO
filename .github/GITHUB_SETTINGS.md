# تنظیمات مالک مخزن

این مخزن private است. پس از ادغام آماده‌سازی GitHub، این چند گزینه را یک‌بار در تنظیمات حساب بررسی کن.

## قواعد شاخهٔ main

در Settings → Rules → Rulesets یک Branch ruleset بساز. بررسی فعلی API برای مخزن خصوصی خطای 403 با پیام نیاز به GitHub Pro برگرداند؛ بنابراین این بخش روی طرح فعلی قابل اعمال نبود. مخزن را برای دور زدن این محدودیت عمومی نکن. تا زمان ارتقا به Pro، Pull Request و CI را به‌صورت دستی رعایت کن:

- نام: Protect main
- هدف: شاخهٔ main
- Require a pull request before merging: روشن
- Require status checks to pass: روشن؛ Android CI / Build and test Android app را انتخاب کن.
- Block force pushes: روشن
- Restrict deletions: روشن
- Require approvals: برای مخزن تک‌نفره خاموش بماند تا خودت پشت تأیید همکار متوقف نشوی.
- اجازهٔ Squash merge را نگه دار؛ در صورت تمایل Merge commit و Rebase را خاموش کن.

## Actions

در Settings → Actions → General:
- Default workflow permissions را روی Read repository contents نگه دار.
- گزینهٔ Allow GitHub Actions to create and approve pull requests لازم نیست.
- گردش‌کار انتشار مجوز contents: write را فقط در فایل workflow اعلام می‌کند.

## امنیت وابستگی‌ها

در Settings → Advanced Security، در صورت در دسترس بودن برای مخزن:
- Dependabot alerts را روشن کن.
- Dependabot security updates را روشن کن.
- Secret scanning و Push protection را در صورت پشتیبانی طرح/مخزن فعال کن.

## امضای APK

در Settings → Secrets and variables → Actions باید یک Repository Secret با نام \`MOBIN_APPS_SIGNING_BUNDLE\` موجود باشد. مقدار آن باید Signing Bundle کامل مشترک Mobin Apps باشد و چهار بخش \`ANDROID_KEYSTORE_BASE64\`، \`ANDROID_KEYSTORE_PASSWORD\`، \`ANDROID_KEY_ALIAS\` و \`ANDROID_KEY_PASSWORD\` را دربر بگیرد.

برای این مخزن Secretهای جداگانهٔ ARAZO لازم نیست. مقدار Secret، keystore یا رمزها را در فایل‌های مخزن، Issue یا لاگ قرار نده.
