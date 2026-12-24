# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in Ghostline, please open a **private security advisory** via GitHub Security Advisories on this repository rather than disclosing exploit details publicly.

## Supported Versions

Only the latest automated release published on the `main` branch and GitHub **Releases** page is supported.

## Privacy & Cryptographic Scope

- Sensitive local state is stored in app-private storage with OS cloud backup disabled (`android:allowBackup="false"` and explicit exclusion rules).
- Ghostline uses Google Sign-In through Android Credential Manager and Firebase Firestore zero-trust security rules (`firestore.rules`).
- No advertising IDs, behavioral trackers, or broad storage/location/contacts permissions are declared.
- Never commit `.env`, `local.properties`, `debug.keystore`, or production upload keystores (`*.jks`) to version control.
