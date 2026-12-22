# NovaShield Gemini proxy

This Worker is an optional server-side proxy for text-only security analysis. It keeps the Google API key out of the Android APK and repository.

## Deploy

Deploy `worker.js` as a Cloudflare Worker named `novashield-gemini-api`. Enable its `workers.dev` subdomain. No API key is included in this repository.

In the Cloudflare dashboard, open the Worker, then **Settings → Variables and Secrets → Add** a secret named `GEMINI_API_KEY`. The value must be a Google Gemini Developer API key. Never paste the key into ChatGPT, GitHub, the app, or a public issue.

Optional non-secret variable:

The app calls:
- `GET /health` — reports whether the secret is configured.
- `POST /analyze` — accepts `{ "kind": "security_review", "text": "..." }`, with a 5,000-character limit.

## Safety and privacy

- The key is read only from the Worker secret binding.
- The Worker calls the Gemini Interactions API with store=false and does not persist prompts or model responses.
- Only text deliberately pasted by the user is sent to Google Gemini; APKs, installed-app data, private files and background telemetry are not uploaded.
- Do not submit passwords, one-time codes, payment details, personal identifiers or confidential content.
- The in-memory per-IP limiter (5 requests/minute per isolate) is best-effort and can reset across isolates; it is not a substitute for Cloudflare account-level rate limiting. Configure Cloudflare rate limiting before broad public distribution.
- Gemini free-tier eligibility and quotas depend on Google's current account/model rules; a free tier is not guaranteed. Do not enable billing automatically.
- If the key is absent, the model rejects the request, or quota is exhausted, the Worker returns bounded provider status/code/message fields with the key redacted; the Android app keeps local analysis available. The Worker makes at most two upstream attempts, each with a 14-second deadline and a short 800 ms pause between transient retries. It retries only network interruptions and provider 5xx responses; quota and validation errors are returned without retry. The browser aborts a request after 38 seconds, leaving time for the Worker to return a structured error. The complete upstream response body is read within each attempt deadline.

The upstream request uses POST to the Gemini Interactions API and disables server-side storage for each one-shot request.

## Endpoints

The Android app is configured for `https://novashield-gemini-api.shieldguard-app.workers.dev`. If the Worker is deployed under another subdomain, update `NOVASHIELD_GEMINI_ENDPOINT` in `app/src/main/assets/index.html`.
