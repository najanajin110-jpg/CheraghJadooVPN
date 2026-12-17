# QUANTORIX
**NEXT-GENERATION CYBER SECURITY**

Persian-first Android security diagnostics and privacy prototype.

## Version 0.9.0
- Runtime device capability and permission assessment
- Offline heuristic phishing text review
- Local AES-256-GCM vault using Android Keystore
- Network and device diagnostics
- Manual foreground Wi-Fi, Bluetooth Classic and BLE scans
- Initial opt-in local DNS filtering VPN (IPv4 UDP DNS only)
- ML-KEM-768 (NIST FIPS 203) local key encapsulation/decapsulation self-test using Bouncy Castle 1.85

## Post-quantum test limitations
The ML-KEM lab generates a temporary keypair, encapsulates to the generated public key, decapsulates with the private key and compares the shared secrets. Keys are not saved or transmitted. This is not app-wide post-quantum protection and is not integrated into the vault or messaging.

## Not implemented
- End-to-end messenger: requires authenticated key exchange, reviewed protocol, key lifecycle, message relay and security review.
- Remote anti-theft: requires secure backend, device enrollment, authentication, recovery and privacy design.
- On-device AI model: current phishing detection is a local heuristic, not a trained ML model.
- Full VPN/IP masking, general packet firewall, URL reputation service, and comprehensive anti-spyware.

## Build
Open this directory in Android Studio and allow Gradle sync. CI runs unit tests and assembles a debug APK. Physical-device testing is required.
