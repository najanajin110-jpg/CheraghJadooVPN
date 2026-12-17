# Security notes

- The current text analyzer processes only text explicitly pasted by the user.
- No network permission, telemetry, or background monitoring is included.
- The heuristic is not a malware scanner and cannot verify URLs or sender identity.
- Never commit signing keystores, passwords, API keys, or other secrets.
- Store future release-signing material outside the repository in a secure secret store.
