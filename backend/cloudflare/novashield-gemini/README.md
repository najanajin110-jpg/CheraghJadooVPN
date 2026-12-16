# NovaShield Gemini proxy

This Worker is an optional server-side proxy for text-only security analysis. It keeps the Google API key out of the Android APK and repository.

## Deploy

Deploy `worker.js` as a Cloudflare Worker named `novashield-gemini-api`. Enable its `workers.dev` subdomain. No API key is included in this repository.

In the Cloudflare dashboard, open the Worker, then **Settings → Variables and Secrets → Add** a secret named `GEMINI_API_KEY`. The value must be a Google Gemini Developer API key. Never paste the key into ChatGPT, GitHub, the app, or a public issue.

Optional non-secret variable:
- `GEMINI_MODEL`: defaults to `gemini-3.8-flash`.

The app calls:
- `GET /health` — reports whether the secret is configured.
- `POST /analyze` — accepts `{ "kind": "security_review", "text": "..." }`, with a 5,000-character limit.

## Safety and privacy

- The key is read only from the Worker secret binding.
- The Worker does not persist prompts or model responses.
- Only text deliberately pasted by the user is sent to Google Gemini; APKs, installed-app data, private files and background telemetry are not uploaded.
- Do not submit passwords, one-time codes, payment details, personal identifiers or confidential content.
- The in-memory per-IP limiter (5 requests/minute per isolate) is best-effort, not a substitute for account-level rate limiting. Configure Cloudflare rate limiting before broad public distribution.
- Gemini free-tier eligibility and quotas depend on Google's current account/model rules; a free tier is not guaranteed. Do not enable billing automatically.
- If the key is absent or the model quota is exhausted, the Android app keeps its local analysis available and reports the AI service as unavailable.

## Endpoints

The Android app is configured for `https://novashield-gemini-api.shieldguard-app.workers.dev`. If the Worker is deployed under another subdomain, update `NOVASHIELD_GEMINI_ENDPOINT` in `app/src/main/assets/index.html`.
