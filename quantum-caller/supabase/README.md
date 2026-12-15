# Quantum Caller community backend

The `community-caller` Edge Function is deployed to the linked Supabase project.

## Available now

- Anonymous shared lookup of E.164 numbers
- Shared community reports: spam, scam, telemarketing, and safe
- 90-day aggregate counts; a risk label is withheld until at least three reports exist
- Phone numbers are normalized and HMACed with a private server-side key before storage
- Raw phone numbers and address books are not stored or uploaded
- Direct anonymous/authenticated table access is revoked; the Edge Function uses the service role server-side
- Rate limiting is best-effort abuse control, not a guarantee against device farms or VPN rotation

## Owner-verified public name

The backend supports `claim` and `remove_claim` actions only after Supabase Auth confirms that the signed-in user's verified phone number exactly matches the claimed number.

The Android APK currently includes community lookup and reporting. It does not yet include the owner claim/OTP screens.

To enable owner-verified names, configure an SMS provider in Supabase Dashboard → Authentication → Providers → Phone, supply that provider's credentials, and test delivery/verification in the target countries. SMS delivery is not enabled automatically by the Edge Function and may incur provider charges. Do not publish a name until the owner completes OTP verification.

## Privacy and accuracy

- A phone number alone does not reveal the private subscriber's legal name or live location.
- Public names are opt-in profiles, not inferred identities.
- Community reports are user submissions, can be inaccurate or malicious, and are not proof that a call was fraudulent.
- Numbering metadata describes the number's allocation area, not the caller's current location.
- Provide a clear correction/removal process before public launch.

## Deploy

Migration and Edge Function source are in this folder. The deployed function is named `community-caller`.
