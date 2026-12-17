# QUANTORIX
**NEXT-GENERATION CYBER SECURITY**

A Persian-first Android security diagnostics prototype.

## Current implementation (0.6.0)
- Offline heuristic scam/phishing text review (including bare domains without a URL scheme) and Android Share intake
- Local single-note AES-256-GCM vault backed by Android Keystore
- Device security summary and active network diagnostics
- Sensor inventory and foreground readings for accelerometer, gyroscope, magnetic field, light, proximity and pressure sensors when available
- Wi-Fi and Bluetooth radio on/off status
- Manual foreground Bluetooth Classic discovery with Android runtime permissions; names/RSSI only, no address storage or transmission
- Direct shortcut to this app's Android permission settings
- Nearby Wi-Fi scan results on explicit user action, gated by Android location permission and system scan throttling
- Device compatibility center: runtime hardware-feature and sensor detection across Android devices, with explicit unsupported states
- Persian RTL Jetpack Compose interface

## Build
Open the `QUANTORIX` directory in Android Studio and allow Gradle sync. Build with the Android Gradle plugin configured in `app/build.gradle.kts`.

## Important limitations
This is not a complete antivirus or whole-device firewall. Sensor readings are local and only active while the Radar screen is open. The app cannot reliably inspect other apps' private sensor usage. Wi-Fi/Bluetooth radio status is not a nearby-device scan or RF spectrum analyzer. Nearby Bluetooth device discovery, URL reputation, VPN tunneling, firewall packet processing, end-to-end messaging, post-quantum cryptography, remote anti-theft, and full anti-spyware are not implemented. The compatibility center detects hardware presence; it does not activate unsupported hardware or grant permissions automatically. A real VPN requires user consent and a tunnel/backend design. Test on a physical Android device before relying on any feature.


### BLE scanner (0.7.0)

QUANTORIX now includes a manual foreground BLE advertisement scanner. It requests the platform permission only when the user starts scanning, can be stopped manually, and stops when the screen leaves composition. It displays only an advertised name and RSSI in transient UI state; it does not persist or transmit device identifiers. This is not continuous monitoring or RF spectrum analysis.
