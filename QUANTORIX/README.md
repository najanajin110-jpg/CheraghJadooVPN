# QUANTORIX
**NEXT-GENERATION CYBER SECURITY**

A Persian-first Android security diagnostics prototype.

## Current implementation (0.8.0)
- Offline heuristic scam/phishing text review and Android Share intake
- Local single-note AES-256-GCM vault backed by Android Keystore
- Device security summary and active network diagnostics
- Foreground sensor inventory/readings, Wi-Fi and Bluetooth radio status
- Manual foreground Wi-Fi, Bluetooth Classic and BLE discovery
- Hardware compatibility center and Android security settings shortcuts
- **Opt-in local DNS filtering VPN:** routes the app's configured IPv4 DNS endpoint through a local TUN interface, blocks a bundled domain list with NXDOMAIN responses, and forwards other supported UDP DNS questions to Cloudflare DNS (1.1.1.1). No browsing payloads are inspected.

## DNS firewall scope and limitations
This is a DNS filter, not an anonymity VPN or full packet firewall. It handles IPv4 UDP DNS questions only. DNS-over-HTTPS, DNS-over-TLS, DNS-over-TCP, IPv6 DNS, hard-coded resolver traffic, and app-specific encrypted DNS can bypass it. It does not hide the public IP address. The bundled blocklist is a small static starter list, not a continuously updated threat-intelligence feed. When active, supported DNS requests are sent to Cloudflare's public resolver; review that provider's privacy policy before use. Android VPN consent is required. Stop the service in the Network tab to disable filtering.

## Build
Open this directory in Android Studio and allow Gradle sync. CI runs unit tests and assembles a debug APK.

## Important limitations
This is not a complete antivirus or whole-device firewall. It cannot inspect other apps' private data or reliably monitor all system activity. Sensor readings are local and foreground-only. Wi-Fi/Bluetooth status is not RF spectrum analysis. End-to-end messaging, post-quantum key exchange, remote anti-theft, URL reputation, and full anti-spyware remain unimplemented. Test the DNS filter on a physical Android device; CI cannot validate every device's VPN/DNS behavior.
