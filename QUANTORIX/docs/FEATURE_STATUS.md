# QUANTORIX feature status — 0.9.3

| Module | Status |
|---|---|
| ML-KEM-768 self-test | Local FIPS 203 KEM round-trip |
| PQ message exchange prototype | Manual two-device text transfer: receiver creates ML-KEM-768 key pair; sender encapsulates to recipient public key and encrypts payload with AES-GCM; receiver decrypts with in-memory private key |
| Message delivery | No relay/server, automatic transport, identity verification, or persistent identity keys. Public-key authenticity must be verified out of band. Do not use for sensitive communications |
| Local device lock | Optional Android Device Admin force-lock after explicit user consent |
| Remote anti-theft / monitoring | Not implemented: needs authenticated backend, secure enrollment, device recovery, and explicit privacy/location safeguards |
| Post-quantum app-wide protection | Not implemented. ML-KEM is used in the message exchange prototype only; vault and general network traffic are not post-quantum protected |
| Local AI | No trained model bundled; offline text analyzer is deterministic heuristic only |
| Compatibility detection | Runtime hardware/API/permission assessment |
| DNS filtering | Initial IPv4 UDP DNS VPN filter; status now follows actual service startup. Not a full VPN or general firewall |

## Manual message exchange test

1. On the recipient device, open QUANTORIX > Home > Advanced feature lab and tap **ساخت کلید گیرنده**.
2. Copy the public key and transfer it to the sender device using a trusted local method.
3. On the sender device, paste the public key, enter a test message, and tap **رمزگذاری برای کلید عمومی مقصد**.
4. Copy the encrypted envelope to the recipient device.
5. Paste it into the recipient's received-envelope field and tap **رمزگشایی پیام دریافتی**.

The recipient private key remains in process memory only and is lost if Android kills the app or the app is restarted. Recreate the recipient session if that happens. This prototype does not authenticate the public key; a malicious party could substitute it. Verify the public key fingerprint through a separate trusted channel before treating any communication as private.

## Anti-theft boundary

The app can request Android Device Admin permission and force-lock this same phone after the user explicitly enables it. Remote location, remote commands, and cross-device monitoring are not provided by this build. Those require a secure backend and a separately reviewed consent and recovery design.

## Firewall boundary

The DNS filter handles conventional IPv4/UDP DNS requests routed to the local VPN interface. DNS-over-HTTPS, DNS-over-TLS, IPv6, TCP DNS, and traffic not routed to the local DNS endpoint may bypass it. It is not an anonymizing VPN.

Physical-device validation remains required, including VPN consent and network behavior on each target Android/One UI build.


## 0.9.3 message UI changes

The message screen now keeps sender and receiver actions visible together, labels the public-key and received-message fields clearly, and provides paste-from-clipboard buttons. Pasting a QX1 encrypted envelope into the public-key field now produces a plain-language explanation. Text fields use saveable Compose state across ordinary activity recreation. The recipient private key remains in process memory only and is lost if Android kills the app or the app is restarted; recreate the recipient key if that happens. This is a manual-transfer prototype, not a server-based messenger. Verify the recipient public key through a separate trusted channel; do not use for sensitive communications.
