# Build and test

## Requirements
- JDK 17
- Gradle 8.9 or newer (Android Gradle Plugin 8.7.3)
- Android SDK Platform 35 and Android Build Tools installed

## Commands
Run from the `QUANTORIX` directory:

```bash
gradle --version
bash scripts/build.sh
```

The script runs JVM unit tests and assembles a debug APK. Expected output:
`app/build/outputs/apk/debug/app-debug.apk`.

## Android Studio
Open the `QUANTORIX` directory itself as the project root. Allow Gradle sync, install SDK Platform 35 if prompted, then run the `app` configuration on an emulator or Android device.

## Test scope
The current unit tests cover blank input, urgency/credential signals, multiple warning indicators, low-signal wording, and Persian-language indicators. They do not establish real-world scam-detection accuracy.
