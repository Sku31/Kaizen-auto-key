# Kaizen Authenticator

A production-ready, 100% offline Android Two-Factor Authentication (2FA) application built with Kotlin, Jetpack Compose, Material 3, Room, Android Keystore, CameraX, and ZXing.

## Core Capabilities

- **RFC 6238 TOTP & RFC 4226 HOTP**: Full support for SHA-1, SHA-256, and SHA-512 algorithms, 6 / 7 / 8-digit verification codes, configurable periods (default 30s), leading-zero preservation, clock drift compensation, and atomic HOTP counter increments.
- **GitHub 2FA Compatibility**: Full compatibility with GitHub `otpauth://totp/GitHub:username?...` provisioning URIs and QR codes.
- **Hardware-Backed Security (`EncryptionManager`)**:
  - Uses `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit key) with envelope encryption to wrap a random 256-bit Data Encryption Key.
  - Every account secret is encrypted individually with AES-256-GCM, a unique random 96-bit IV, and account-ID AAD binding before storage in Room.
  - Zero `INTERNET` permission declared, `android:allowBackup="false"`, `FLAG_SECURE` screenshot protection, Android 13+ sensitive clipboard flag with automatic timed clearing, and zero secret logging.
- **Biometric & PIN Vault Lock**: `BiometricPrompt` integration plus optional PBKDF2-HMAC-SHA256 salted PIN protection with auto-lock timeouts (`Immediately`, `30 s`, `1 min`, `5 min`, `Off`).
- **Offline QR Scanning & Migration**: Real-time CameraX + ZXing QR scanner, zero-permission Android Photo Picker QR screenshot import, and single-account `otpauth://` QR export.
- **Password-Protected Encrypted Backups**: Exports and restores `.kaizen.json` backups encrypted with PBKDF2-HMAC-SHA256 (310,000 iterations), AES-256-GCM, and SHA-256 integrity checks using Android Storage Access Framework (zero storage permissions).

## Clean Architecture

```text
app/src/main/java/com/example/
├── backup/         # EncryptedBackupManager & serializable backup envelopes
├── crypto/         # Base32Codec, Base64Codec, OtpEngine (RFC 4226/6238), AesGcmCipher
├── data/           # SettingsDataStore & VaultRepositoryImpl
├── database/       # Room AccountEntity, parameterized AccountDao, KaizenDatabase
├── domain/         # Domain models, OtpAuthUriParser, VaultRepository interface
├── navigation/     # Type-safe @Serializable Navigation Compose routes
├── presentation/   # MainViewModel, screens (Vault, Lock, Scanner, Manual, Edit, Security, Backup, Privacy)
├── scanner/        # Offline CameraX QrCodeAnalyzer & ZXing QrCodeGenerator
├── security/       # EncryptionManager, KeyStoreManager, PinManager, BiometricAuthManager, ClipboardSecurityManager
└── ui/theme/       # Obsidian Dark & Precision Daylight Material 3 themes (Space Grotesk, Inter, JetBrains Mono)
```

## Build & Test Instructions

```bash
# Run all unit tests & Robolectric persistence tests
gradle :app:testDebugUnitTest

# Build debug APK
gradle :app:assembleDebug

# Build release Android App Bundle (.aab)
gradle :app:bundleRelease
```

Outputs:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release AAB: `app/build/outputs/bundle/release/app-release.aab`

## GitHub 2FA Setup

1. Open GitHub → **Settings** → **Password and authentication** → **Authenticator app**.
2. Tap **+ Add account** in Kaizen Authenticator and scan the displayed QR code (or tap **Enter setup key**).
3. Verify the live 6-digit code in Kaizen Authenticator matches GitHub's verification prompt.
4. Store your GitHub recovery codes separately in a safe offline location. Never enter your GitHub password into an authenticator app.

## License

MIT License (subject to third-party dependency licenses).
