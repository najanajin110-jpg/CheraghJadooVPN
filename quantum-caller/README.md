# Quantum Caller — Nexus AI

Standalone responsive web prototype, isolated from the NovaShield Android application.

## Run locally
Open `index.html` in a modern browser. The prototype performs basic heuristic text/link checks locally. It does not connect to carrier systems, read SIM call logs, monitor SMS in the background, or provide AI-backed verdicts.

## Privacy and platform limits
- Location is requested only after the user presses the location button and grants browser permission.
- Text analysis runs locally in the browser; entered text is not sent to a server.
- Real call/SMS integration requires a native Android application, explicit runtime permissions, and compliance with Android role and background-execution restrictions.
- A phone number alone cannot reveal another person's live location.

## Hosting
This folder can be published free with GitHub Pages after enabling Pages for this repository/branch. The `main` branch and existing NovaShield files are not changed by this prototype.

## Caller identity behavior
- The online service currently returns community reports and risk summaries; it does not have a licensed reverse-lookup provider or a comprehensive directory of private subscribers.
- Owner SMS/OTP registration has been removed from the caller-identification flow and from the public edge-function actions.
- A displayed community label or report is not proof of a person's legal identity.
- The app does not enumerate another person's accounts on messaging platforms. Any future account-link feature must be based on the account holder's own consent and official platform APIs.
