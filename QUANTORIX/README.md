# QUANTORIX 0.9.1
Persian-first Android security prototype.

## Added test modules
- **PQ message lab:** on-device ML-KEM-768 + AES-GCM encryption/decryption round trip. Single-device demo only; no identity authentication or network messaging.
- **Device lock:** optional Android Device Admin permission with force-lock only. User must explicitly activate it; lock action applies to this phone.
- **Offline text heuristic:** runs locally, but is not a trained AI model.
- **ML-KEM-768 self-test:** standalone post-quantum primitive test.

## Not yet implemented
- Remote anti-theft, location tracking or remote commands (requires secure backend and explicit enrollment).
- Real multi-device E2E messenger (requires authenticated protocol, verified identity/key distribution and relay service).
- Local AI model (no model bundled yet).
- Full VPN/IP masking, general packet firewall, URL reputation and comprehensive anti-spyware.

The PQ message lab is not suitable for sensitive messages. Do not treat its single-device round trip as an audited messaging protocol.
