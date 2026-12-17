# QUANTORIX
**NEXT-GENERATION CYBER SECURITY**

An independent Android security-app prototype. This project lives in its own directory and does not modify NovaShield or any existing repository files.

## Current MVP
- Kotlin + Jetpack Compose dashboard
- Offline, user-initiated text review for common scam/phishing indicators
- No network requests, analytics, account system, or background device scanning

## Build
Open the `QUANTORIX` directory in Android Studio and allow Gradle sync. Build with the Android Gradle plugin configured in `app/build.gradle.kts`.

## Important
This is an early prototype, not a complete security product. A LOW result does not prove a message or link is safe. The project has not yet been built or tested on a physical Android device.


## Share-to-scan
From a messaging or browser app, use Android's **Share** action and select QUANTORIX. The shared plain text is placed into the local scam-analysis field. The user must tap Analyze; QUANTORIX does not auto-open links or upload shared text.


## Network diagnostics
The Network tab reads Android's active-network capabilities locally (internet capability and validation, transport type, VPN transport, and metered status). It does not inspect or block other apps' traffic. The Radar tab provides a manual local text-analysis interface. Firewall, VPN tunneling, RF monitoring, and background protection are not implemented.
