# Quantum Caller — Android app

Native Android project isolated under this folder and built independently from NovaShield.

## Caller ID and community reputation

- Local caller directory and contact matching (only after Android Contacts permission)
- Shared community reputation lookup for E.164 phone numbers: spam, scam, telemarketing and safe reports; incoming calls perform a bounded-time online lookup and show the result in a notification
- Offline country/numbering metadata and line-type detection; fixed-line area hints may be available from the offline geocoder
- Map pins show approximate numbering-area metadata only; they never represent a subscriber's live location
- No live carrier lookup is included; current carrier cannot be reliably inferred after number portability
- Reports are shared across installations; one report per device/number pair, 20 reports per device per day, plus per-IP request throttling
- Reputation uses a rolling 90-day window and requires at least three reports before assigning a broad risk label
- Caller names are **not** guessed from a number and are not crowdsourced from private address books
- A public personal name is returned only for a profile explicitly claimed by its owner after phone verification; the Android app includes an opt-in owner claim/OTP screen, but an external SMS provider must still be configured and delivery tested
- Phone numbers are sent over HTTPS for lookup, but the backend stores only a keyed HMAC of the number, not the raw number
- Device reporting identity is a random installation ID transformed with a server-only HMAC; no contacts or call logs are uploaded

## Android integration

- Android Call Screening role integration on Android 10+; user approval required. If the online lookup fails or times out, the app allows the call and marks the lookup unavailable.
- Incoming-call notification with locally saved label and local report count
- Calls are allowed by default; local auto-block setting applies only to numbers reported on that device
- SMS role and permissions remain subject to Android's default-app requirements. Incoming SMS text is scanned locally for simple warning patterns, and the sender number can be checked against community reputation; message bodies are not uploaded. These heuristics do not guarantee safety.
- Number area is numbering-plan metadata, not a person's live location

## Backend

The dedicated Supabase project is `llbrsozccasfifmbnobt` in Frankfurt. The isolated Supabase objects are prefixed `qc_` and do not modify NovaShield tables:

- Migrations: `supabase/migrations/20261215120000_community_caller_reputation.sql` and `supabase/migrations/20261215130000_secure_private_hmac_secret.sql`
- Edge Function: `supabase/functions/community-caller/index.ts`
- Function name: `community-caller`
- RLS is enabled on the new tables; direct anon/authenticated table access is revoked
- A private server-side HMAC key is stored outside the public schema
- The Edge Function uses the Supabase service role only server-side, validates the public client key, applies rate limits and returns aggregate counts
- The public client key embedded in the Android app is intentionally a publishable/anon key, never a service-role key

## Build

GitHub Actions builds a debug APK and a ZIP of the complete `quantum-caller` source on pushes to branch `quantum-caller`. Download the `quantum-caller-package` artifact from a successful `Quantum Caller Android APK` workflow run. A debug APK is for testing, not Play Store release.

Contacts and call history require explicit Android permissions. Call screening and SMS inbox access require the user to grant the corresponding Android roles.


## Owner-verified caller names

The Android search screen includes opt-in owner name registration: the owner requests an SMS OTP for the searched E.164 number, verifies the code through Supabase Auth, and only then submits a public display name. This requires Authentication → Providers → Phone and a working SMS provider to be configured in the Supabase Dashboard. Until that external provider is configured and delivery is tested, OTP registration cannot complete. No private subscriber identity is inferred from a phone number.


## Message scanning and transport status

- The app checks incoming SMS text locally for suspicious links, urgency/financial-pressure combinations, and requests for one-time codes or credentials.
- The app does not upload SMS message bodies. Only a sender number is sent to the community lookup service when it can be normalized to international format.
- The backend health check confirms the HTTPS API and its server-side HMAC configuration respond. It does not mean the phone is connected through a VPN.
- Community reports are informational, not proof of identity or fraudulent behavior. The app does not automatically block calls based only on remote community reports.
- MMS parsing/storage and full message-reply integration are not implemented.
