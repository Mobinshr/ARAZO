# مشارکت در ARAZO

این مخزن خصوصی و برای نگهداری دستیار شخصی ARAZO است.

## روند تغییرات

1. از main یک شاخه با نام روشن بساز؛ مانند feature/chat-history یا fix/api-errors.
2. تغییرات را کوچک و قابل بررسی نگه دار.
3. برای تغییرات برنامه، تست مناسب اضافه یا اصلاح کن.
4. در صورت تغییر رفتار قابل مشاهده، CHANGELOG.md را به‌روزرسانی کن.
5. برای هر Release جدید، VERSION را به MAJOR.MINOR.PATCH افزایش بده.
6. Pull Request را به main باز کن و منتظر موفقیت Android CI بمان.
7. تغییرات را با Squash merge کن.

## ساخت محلی

- JDK 17
- Android SDK Platform 35
- Gradle 8.9

دستور بررسی و ساخت:
./gradlew --no-daemon clean testDebugUnitTest assembleDebug

تست درگاه Cloudflare:
`cd backend/cloudflare-worker && npm test`

تست دستگاه Android 10:
`./gradlew connectedDebugAndroidTest`

## امنیت

هرگز کلید API، رمز Worker، keystore، فایل‌های امضا یا داده‌های شخصی را Commit نکن. فایل‌های محلی و کلیدهای Android در .gitignore قرار گرفته‌اند.
