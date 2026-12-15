# Quantum Caller community backend

Dedicated Supabase project: `llbrsozccasfifmbnobt` (Frankfurt region).
Android calls `https://llbrsozccasfifmbnobt.supabase.co/functions/v1/community-caller`.

## Deployed features

- Public E.164 number lookup and community report submission through the Edge Function.
- Shared spam, scam, telemarketing, and safe reports; aggregate counts cover 90 days.
- A risk label is withheld until at least three reports exist.
- Phone numbers are HMACed server-side before storage; raw phone numbers and address books are not stored.
- RLS is enabled on all data tables, including the private secret table. Direct client table access is revoked.
- Server-side IP/device rate limits are abuse controls, not guarantees against device farms or VPN rotation.
- The function validates the project's public API key; owner claims additionally require a valid Supabase Auth session.

## Owner-verified public names

The backend supports `claim` and `remove_claim` only after Supabase Auth confirms that the signed-in user's verified phone exactly matches the claimed number. Android includes the opt-in owner registration/OTP screen. An external SMS provider still needs configuration and delivery testing.

To enable claims, configure Authentication → Providers → Phone with an SMS provider, credentials, and delivery settings. Test delivery to intended countries before launch. This can incur provider charges. Do not display a public verified name until OTP verification completes.

## Manual setup still required

1. In Supabase Dashboard → Authentication → Providers → Phone, choose and configure an SMS provider that can deliver to the countries you intend to support.
2. Test OTP delivery and verification on real target-country numbers.
3. Implement the owner registration and OTP screens in Android before enabling public name claims.

No SMS provider credentials or billing settings were supplied, so OTP delivery is not active yet.

## Privacy and accuracy

- A phone number alone does not reveal a private subscriber's legal name or live location.
- Public names are opt-in profiles, not inferred identities.
- Community reports are user submissions and are not proof of identity or fraudulent behavior.
- Numbering metadata describes allocation area, not the caller's current location.
- A correction/removal process is required before public launch.

## Deployment

The `community-caller` Edge Function is deployed with JWT gateway verification disabled because it validates the public API key itself for lookup/report actions. Owner claim actions separately validate the user's Supabase Auth bearer token and verified phone number.

## Health and validation

The Edge Function accepts an `action: "health"` request to verify the HTTPS endpoint, API key, private HMAC secret lookup, and rate-limit RPC. This is a service-health check only; it is not a VPN tunnel or proof that every carrier/number is identifiable.
