# Changelog

## 1.1.1
- Replace the launcher artwork with the exact original 1536×1536 WebP asset, preserving the original file bytes and resolution.
- Retain the successful Mobin Apps signing verification for supported Android versions.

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
