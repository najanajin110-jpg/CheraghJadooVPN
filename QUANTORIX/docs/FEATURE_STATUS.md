# QUANTORIX feature status

| Feature | Status |
|---|---|
| Offline message/phishing heuristic | Implemented; local text-only heuristic, not URL reputation |
| Encrypted local vault | Initial implementation; AES-256-GCM with Android Keystore |
| Device security report | Implemented using Android-exposed information |
| Network diagnostics | Implemented; connectivity metadata only |
| Sensor inventory/readings | Implemented for selected sensors while Radar screen is open |
| Wi-Fi scan | Initial manual scan; Android permission and throttling apply |
| Bluetooth Classic / BLE discovery | Initial manual foreground scans; no background monitoring |
| Hardware compatibility | Implemented detection only; does not activate unsupported hardware |
| Local DNS filtering VPN | **0.8.0 initial implementation**; opt-in Android VPNService, IPv4 UDP DNS only, bundled static blocklist, NXDOMAIN blocking, Cloudflare 1.1.1.1 forwarding |
| Full VPN tunnel / IP masking | Not implemented |
| General packet firewall | Not implemented; DNS-only filtering is not a packet firewall |
| DNS-over-HTTPS/TLS/TCP and IPv6 filtering | Not implemented; these paths may bypass the filter |
| Continuously updated threat intelligence | Not implemented; bundled domain list is static |
| Post-quantum protection | Not implemented; requires vetted standardized implementation and interoperability tests |
| End-to-end messenger | Not implemented; requires reviewed protocol, key lifecycle and relay infrastructure |
| Remote anti-theft | Not implemented; requires secure backend and account/device recovery design |
| Comprehensive anti-spyware | Not possible for a regular app to inspect all other apps' private data |
| Physical-device validation | Required; CI does not replace device testing |

## Privacy notes
- DNS queries handled by the firewall are forwarded to Cloudflare public DNS (1.1.1.1); this provider sees those DNS queries. Do not enable it if that is not acceptable.
- The bundled list blocks selected advertising/tracking domains; false positives are possible.
- The app does not store browsing history or DNS query logs.
- Stopping the firewall removes the local VPN interface.
