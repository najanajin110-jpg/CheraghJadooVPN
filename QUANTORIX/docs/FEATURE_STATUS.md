# QUANTORIX feature status — 0.8.1

| Feature | Status |
|---|---|
| Runtime device compatibility | Implemented detection for hardware features, selected sensors, Android API and selected permission states |
| Offline message/phishing heuristic | Implemented; local text-only heuristic, not URL reputation |
| Encrypted local vault | Initial implementation; AES-256-GCM with Android Keystore |
| Device security report | Implemented using Android-exposed information |
| Network diagnostics | Implemented; connectivity metadata only |
| Sensor inventory/readings | Implemented for selected sensors while Radar screen is open |
| Wi-Fi scan | Initial manual scan; Android permission and throttling apply |
| Bluetooth Classic / BLE discovery | Initial manual foreground scans; no background monitoring |
| Local DNS filtering VPN | Initial implementation; opt-in Android VPNService, IPv4 UDP DNS only, static blocklist, Cloudflare DNS forwarding |
| Full VPN tunnel / IP masking | Not implemented |
| General packet firewall | Not implemented; DNS-only filtering is not a packet firewall |
| DNS-over-HTTPS/TLS/TCP and IPv6 filtering | Not implemented; these paths may bypass the filter |
| Post-quantum protection | Not implemented; needs vetted standardized implementation and interoperability tests |
| End-to-end messenger | Not implemented; needs reviewed protocol, key lifecycle and relay infrastructure |
| Remote anti-theft | Not implemented; needs secure backend and recovery design |
| On-device AI | Not implemented; no model bundled |
| Comprehensive anti-spyware | Not possible for a regular app to inspect all other apps' private data |
| RF spectrum analysis | Requires suitable external radio hardware; not available through normal phone sensors |
| Physical-device validation | Required; CI does not replace device testing |

## Compatibility semantics
- **سازگار:** the relevant hardware or system API is detected.
- **نیازمند مجوز:** the feature is detected but a runtime permission or user consent is missing.
- **ناسازگار:** the required feature/API is absent.
- **قابل استفاده با محدودیت:** the feature exists but Android/device restrictions apply.
- **نیازمند زیرساخت:** backend, reviewed protocol, external library, or model is not yet present.

Hardware detection does not automatically grant permissions or turn on radios. This compatibility report is diagnostic; each feature's actual UI/action must still request consent and handle runtime failure.

## Privacy notes
- DNS queries handled by the firewall are forwarded to Cloudflare public DNS (1.1.1.1); this provider sees those DNS queries.
- The bundled list can cause false positives and is not a complete threat-intelligence feed.
- The app does not store browsing history or DNS query logs.
- Stopping the firewall removes the local VPN interface.
