# QUANTORIX feature status — 0.9.0

| Feature | Status |
|---|---|
| Runtime device compatibility | Implemented detection for hardware features, selected sensors, Android API and selected permission states |
| Offline phishing text review | Implemented local heuristic; not an AI model or URL reputation service |
| Encrypted local vault | Initial implementation; AES-256-GCM with Android Keystore |
| Device security report | Implemented using Android-exposed information |
| Network diagnostics | Implemented; connectivity metadata only |
| Sensor inventory/readings | Implemented for selected sensors while Radar screen is open |
| Wi-Fi / Bluetooth Classic / BLE discovery | Manual foreground scans; Android permissions and throttling apply |
| Local DNS filtering VPN | Initial opt-in VPNService; IPv4 UDP DNS only, static starter list |
| ML-KEM-768 local self-test | Implemented using Bouncy Castle 1.85 ML-KEM (FIPS 203); on-device key generation, encapsulation and decapsulation comparison |
| Post-quantum app-wide protection | Not implemented; ML-KEM lab is not integrated into vault, network, or messaging |
| End-to-end messenger | Not implemented; requires authenticated protocol, secure key lifecycle, relay and abuse/safety controls |
| Remote anti-theft | Not implemented; requires secure backend, authenticated device enrollment, recovery and privacy controls |
| On-device AI model | Not implemented; current phishing analysis is a transparent local heuristic, not machine learning |
| Full VPN / IP masking | Not implemented |
| General packet firewall | Not implemented |
| Physical-device validation | Required; CI does not replace testing on phones |

## ML-KEM test scope
The app performs a local ML-KEM-768 key generation and KEM encapsulation/decapsulation round-trip using Bouncy Castle. It checks that both sides derive the same 32-byte shared secret, then clears the temporary secret arrays. The generated keypair is not persisted or transmitted. This is a cryptographic primitive test only, not an audited secure messaging protocol or a claim that all app traffic is post-quantum protected.

## Compatibility semantics
- **سازگار:** relevant hardware or system API detected.
- **نیازمند مجوز:** runtime permission or user consent missing.
- **ناسازگار:** required feature/API absent.
- **قابل استفاده با محدودیت:** Android/device restrictions apply.
- **نیازمند زیرساخت:** backend, reviewed protocol, or model not yet present.

## Privacy notes
- DNS requests passing through the DNS filter are forwarded to Cloudflare public DNS (1.1.1.1).
- The app does not store DNS query logs.
- Radio scans are manual foreground operations.
- The ML-KEM self-test is local and does not send data.
