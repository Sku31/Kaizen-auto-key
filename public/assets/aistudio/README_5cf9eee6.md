# Kaizen Authenticator

Android-first, offline-oriented TOTP/HOTP authenticator project scaffold.

## Current implementation
- Kotlin + Jetpack Compose premium dark interface.
- RFC 6238 TOTP engine (SHA-1/SHA-256/SHA-512).
- Base32 secret decoding.
- `otpauth://totp` and `otpauth://hotp` URI parsing foundation.
- Manual secret/URI entry.
- In-memory account list for this initial build.
- RFC 6238 SHA-1 test vectors.

## Important status and security notes
This is a starter implementation, not yet a production-ready authenticator. The current UI keeps accounts in memory only: it does **not** persist or encrypt them yet. QR scanning, HOTP counter persistence, biometric lock, encrypted backup/restore, and clipboard integration are not wired into the UI. Do not use it as the only 2FA device for important accounts.

Before production release:
1. Add a Room database with encrypted secret fields.
2. Wrap a random AES-256-GCM data-encryption key with Android Keystore.
3. Add biometric-gated key access and recovery-safe key management.
4. Implement HOTP counter state and atomic counter updates.
5. Integrate CameraX + ML Kit QR scanning and validate provisioning URIs.
6. Implement encrypted backup with authenticated integrity checks.
7. Add lifecycle locking, clipboard clearing, screenshot protection, and security review.
8. Run tests on physical devices and validate against RFC vectors.

## Build
Requirements: Android Studio Ladybug or newer, JDK 17, Android SDK 35.

Open this folder in Android Studio, allow Gradle sync, then:
- Build > Make Project
- Build > Build Bundle(s) / APK(s) > Build APK(s)

Command line:
```bash
gradle :app:assembleDebug
gradle :app:bundleRelease
```

The debug APK is normally generated at:
`app/build/outputs/apk/debug/app-debug.apk`

## GitHub setup
In GitHub: Settings → Password and authentication → Set up authenticator app. Scan the QR code with a QR scanner (to be integrated) or use the displayed setup key. Never enter your GitHub password into an authenticator app. Save GitHub recovery codes separately and securely.

## License
MIT for original project files. Third-party dependency licenses remain applicable.
