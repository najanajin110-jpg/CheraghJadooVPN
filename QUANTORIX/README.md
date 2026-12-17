# QUANTORIX
**NEXT-GENERATION CYBER SECURITY**

A Persian-first Android security diagnostics prototype.

## 0.8.1 device compatibility
The compatibility screen evaluates the installed phone at runtime. It distinguishes supported hardware, missing hardware, Android permission requirements, limited support, and features that still require external infrastructure. A capability marked compatible is not silently enabled: sensitive functions still require Android permission or user consent. Results are device-specific and are recalculated on each installation.

Detected items include Wi-Fi and scan permission state, Bluetooth and BLE permission state, NFC, camera and camera permission, flash, GPS, telephony, fingerprint feature, secure screen lock, StrongBox availability, selected sensors, VPNService API, and the implementation status of DNS firewall, post-quantum protection, messaging, remote anti-theft, and local AI.

## Implemented features
- Offline heuristic scam/phishing text review and Android Share intake
- Local single-note AES-256-GCM vault backed by Android Keystore
- Device security summary and active network diagnostics
- Foreground sensor inventory/readings, Wi-Fi and Bluetooth radio status
- Manual foreground Wi-Fi, Bluetooth Classic and BLE discovery
- Device-specific hardware/API/permission compatibility report
- Android security settings shortcuts
- Opt-in local DNS filtering VPN: IPv4 UDP DNS only, bundled static blocklist, NXDOMAIN blocking, Cloudflare 1.1.1.1 forwarding

## DNS firewall limitations
This is a DNS filter, not an anonymity VPN or full packet firewall. It handles IPv4 UDP DNS questions only. DNS-over-HTTPS, DNS-over-TLS, DNS-over-TCP, IPv6 DNS, hard-coded resolver traffic, and app-specific encrypted DNS can bypass it. It does not hide the public IP address. The bundled blocklist is a small static starter list, not continuously updated threat intelligence. Supported DNS queries are forwarded to Cloudflare public DNS; that provider receives those queries. Android VPN consent is required.

## Not implemented
- Full VPN tunnel / IP masking and general packet firewall
- Post-quantum key exchange: requires a vetted standardized library and interoperability/security tests
- End-to-end messenger: requires reviewed protocol, key lifecycle and relay infrastructure
- Remote anti-theft: requires secure backend and account/device recovery design
- On-device AI detection: no local model is currently bundled
- URL reputation service and continuously updated threat intelligence
- Comprehensive anti-spyware: a regular Android app cannot inspect all other apps' private data
- RF spectrum analysis: requires suitable external radio hardware; ordinary phone sensors do not provide it

## Build
Open this directory in Android Studio and allow Gradle sync. CI runs unit tests and assembles a debug APK. Physical-device testing is required for VPN and radio behavior.
