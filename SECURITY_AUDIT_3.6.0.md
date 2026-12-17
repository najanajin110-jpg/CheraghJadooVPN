# NovaShield 2090 — Security audit notes (3.6.0)

## Scope and method

This is a source-level review of the Android app, Cloudflare Gemini Worker, threat-feed updater, DNS VPN service, CI workflow and regression checks at the 3.5.2 branch head. It is not a penetration test, independent certification, device test or complete review of every dependency.

## Changes applied in 3.6.0

1. Gemini API migration: replaced the legacy generateContent request with Google's documented Gemini Interactions API for gemini-3.8-flash. Requests use store:false; the prompt remains text-only and explicitly treats pasted content as untrusted.
2. Gemini diagnostics: upstream failures now return bounded provider status/code/message fields. The Worker redacts the configured API key before returning diagnostic text. The current upstream request timeout is 55 seconds and remains active until the complete response body is read. Generation uses low thinking effort and a 512-token output cap to limit response size and latency.
3. DNS tunnel safety: DNS forwarding now stops if VpnService.protect(socket) fails, avoiding accidental routing of the upstream DNS socket back through the VPN tunnel.
4. Threat-feed refresh correctness: WorkManager reports success only if both MalwareBazaar and URLhaus refresh successfully. A valid empty MalwareBazaar no_results response replaces the old snapshot instead of retaining stale indicators.
5. Regression coverage: added source-level checks for the API migration, key redaction, request timeout, DNS socket protection and two-feed refresh semantics.
6. Version: 3.6.0 / versionCode 35.

## Existing controls confirmed in source

- HTTPS-only network policy for app traffic; release builds require a configured signing key.
- APK input size, ZIP entry count, uncompressed size, compression ratio, DEX and native-library scan budgets.
- SHA-256 matching against time-bounded local threat-feed snapshots.
- Split-APK handling and bounded installed-app scan scheduling.
- WebView mixed-content blocking, Safe Browsing on supported Android versions, and no remote page navigation inside the privileged WebView.
- User-consented SMS, notification-listener, call-screening, VPN and monitoring features; alert storage is metadata-oriented rather than full message/audio capture.
- CodeQL and Dependabot workflows exist in the repository.

## Important residual risks and product limitations

- Static scanner is heuristic. It does not execute APKs, emulate behavior, unpack every possible container format, or inspect other apps' private data. A low score is not a clean bill of health; false positives and false negatives remain possible.
- No signed feed manifest. Feed transport uses HTTPS and validates indicator formats/age, but local snapshots are not independently authenticated with a pinned publisher signature. A future design should verify signed feed manifests before replacing trusted snapshots.
- Worker rate limiting is not globally authoritative. The in-memory map is per isolate and may reset or differ across isolates. Configure Cloudflare account-level rate limiting before public distribution; consider a durable distributed limiter for higher-risk deployments.
- Gemini availability is external. The Interactions API migration and better diagnostics do not prove the configured key has model entitlement, quota or billing eligibility. The real end-to-end test still needs to pass against the deployed Worker.
- DNS filtering is intentionally narrow. It inspects supported UDP/53 DNS packets routed through the local VPN. It does not inspect TCP DNS, DNS-over-HTTPS, DNS-over-TLS, HTTPS payloads or all device traffic. Unrecognized or unsupported packets may not be analyzed.
- Android permission policy remains a release concern. QUERY_ALL_PACKAGES, SMS reception, microphone access and notification access must remain tied to clearly disclosed user-facing features and current distribution-policy declarations. Do not add more permissions without a demonstrated need.
- VPN foreground-service eligibility: the DNS VPN declares systemExempted; Android documents this for active VPN apps. The user must approve and activate the VPN through Android's VPN consent flow. Device/OEM behavior still requires device testing.
- Dependency and platform review: the CI pipeline should continue updating Gradle, AndroidX, GitHub Actions and SDK tooling. A full dependency CVE review and API-level device matrix remain outstanding.
- No physical-device validation: Galaxy A22 5G and other device testing, battery/thermal behavior, Android 6–15 compatibility, VPN revocation, offline behavior and Gemini end-to-end behavior must be tested on real devices.

## Recommended next security gates before public release

1. Enable account-level Cloudflare rate limiting and set budget/usage alerts for the Gemini project.
2. Add signed threat-feed snapshots (publisher key pinning, timestamp, expiry, monotonic version and rollback protection).
3. Add unit tests for malformed ZIP/DNS/URL inputs and fuzz the DNS parser and APK archive handling.
4. Run Android lint, dependency vulnerability scanning and a supported-API device test matrix.
5. Verify the production release signing certificate fingerprint and maintain secure offline key backup/rotation.
6. Review Play Console declarations for package visibility, SMS, foreground services and VPN use.

## Official platform references

- Android app security guidance: https://developer.android.com/privacy-and-security/security-best-practices
- Android foreground-service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- Gemini Interactions API: https://ai.google.dev/gemini-api/docs/get-started
