# QUANTORIX feature status — 0.9.1

| Module | Status |
|---|---|
| ML-KEM-768 self-test | Local FIPS 203 KEM round-trip |
| PQ message lab | Implemented local single-device demonstration: ML-KEM-768 derives a shared secret; AES-GCM encrypts/decrypts a sample message. No network, identity authentication, or multi-device delivery |
| Device lock | Optional Android Device Admin activation; user can lock this same phone with explicit consent |
| Remote anti-theft | Not implemented: needs a secure authenticated backend, enrollment, recovery and location/privacy safeguards |
| Local AI | Not implemented: bundled detector remains a deterministic heuristic, not a trained model |
| On-device threat heuristic | Available offline as a baseline test; not called AI |
| Compatibility detection | Runtime hardware/API/permission assessment |
| DNS filtering | Initial IPv4 UDP DNS VPN filter; not a full VPN or general firewall |

## PQ message lab security boundary
The lab creates a temporary ML-KEM-768 key pair on the same device, performs encapsulation/decapsulation, and uses the shared secret as an AES-GCM key for a round-trip test. It does not authenticate the recipient public key, persist identities, deliver messages, or protect a real conversation. Do not use it for sensitive communications.

## Anti-theft boundary
The optional Device Admin receiver requests only the force-lock policy. It does not track location, wipe data, intercept communications, or accept remote commands. The user can revoke the admin permission in Android settings.

## AI boundary
No ML model is bundled in this build. The local text analysis is a transparent heuristic and must not be represented as AI or a malware scanner.

Physical-device validation remains required.
