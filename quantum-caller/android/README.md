# Quantum Caller — Android app

Native Android project isolated under this folder and built independently from NovaShield.

- Local caller directory and local spam reports
- Android Call Screening role integration on Android 10+; user approval required
- Incoming-call notification with locally saved label and unverified local report count
- Calls are always allowed; automatic blocking is not enabled
- No carrier lookup, private subscriber lookup, SMS reading, or cross-device report sync

GitHub Actions builds a debug APK on pushes to branch quantum-caller. Download the quantum-caller-debug-apk artifact from the workflow run. Debug APK is for testing, not Play Store release.


## Build status

The Android debug APK is built by the `Quantum Caller Android APK` GitHub Actions workflow. Download `quantum-caller-debug-apk` from a successful workflow run. Call history and contacts require explicit Android permissions. Call screening and SMS inbox access require the user to grant the corresponding Android roles. The app does not identify private owners from phone numbers or query a global carrier database.
