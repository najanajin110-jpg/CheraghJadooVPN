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


## Additional physical-device checks for 0.6.0
- Open Radar and start Bluetooth discovery manually. Grant permissions only when prompted; verify denial leaves scanning disabled.
- Check that nearby discoverable Bluetooth Classic devices may appear with name/RSSI only. BLE advertisements and non-discoverable devices are not guaranteed to appear.
- Leave Radar during discovery and verify scanning stops.
- Open Settings and use the QUANTORIX permission shortcut to review or revoke permissions.


## Version 0.7.0

The BLE advertisement scanner uses Android's BluetoothLeScanner. Run the same CI checks (`testDebugUnitTest` and `assembleDebug`) after pulling this commit. Device-level validation still requires a physical Android phone with BLE enabled and nearby advertising devices.
