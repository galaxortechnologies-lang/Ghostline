# Ghostline

Privacy-first, local-first social messaging Android application built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, and Firebase Firestore/Auth (Google Sign-In via Credential Manager).

## Security & Architecture Highlights

- **App Lock & Panic Lock:** PBKDF2-HMAC-SHA256 + AndroidKeyStore-wrapped local keys with escalating lockout delays.
- **Local-First Encrypted Storage:** App-private sandbox (`Room` + `DataStore`) with `allowBackup="false"`, explicit backup/device-transfer exclusions, and zero broad storage/location/contacts permissions.
- **End-to-End Encrypted Messaging:** On-device EC P-256 ECDH + HKDF-SHA256 + AES-256-GCM with 60-digit safety numbers, disappearing timers, and per-chat PIN locks.
- **Call Signaling Notice:** Firestore handles `call_sessions` signaling; live peer-to-peer WebRTC media relay requires deploying a STUN/TURN (`coturn`) server.

## Automatic APK Builds & GitHub Releases

Every push to `main` or `master` (or any `v*` tag, or manual run under **Actions**) automatically builds, verifies, and publishes an installable Android APK:

1. Downloads/upgrades official Google Android `cmdline-tools;latest`, `platform-tools`, `platforms;android-37.0`, and `build-tools;37.0.0`.
2. Builds the APK with JDK 21 and Gradle 9.3.1 (signed automatically with the project's `debug.keystore.base64` so Google Sign-In works immediately, or with your release keystore when configured).
3. Verifies the APK signature with `apksigner`.
4. Uploads the raw `.apk` directly under **Actions → Artifacts** (no zip extraction needed).
5. Publishes the APK directly to **GitHub Releases** as the latest release using the official `gh` CLI.

### Required One-Time GitHub Repository Setting

For automatic **Releases** publishing under GitHub Actions security policy:

- Go to **Settings → Actions → General → Workflow permissions**
- Select **Read and write permissions**
- Click **Save**

### Optional Release Signing Secrets

To publish signed `release` APKs instead of `debug` APKs, add these repository secrets under **Settings → Secrets and variables → Actions**:

- `RELEASE_KEYSTORE_BASE64`: Base64-encoded upload keystore (`alias`: `upload`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password
