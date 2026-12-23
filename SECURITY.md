# Security Policy

## Supported Versions

| Version / Branch | Supported |
| ---------------- | --------- |
| `v6.0-liquid-glass` (v6.x) | Yes |
| Older releases (< 6.0) | No |

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities, credential exposure, or bypasses.

Instead, report privately via **GitHub Private Vulnerability Reporting** under this repository's **Security → Advisories → Report a vulnerability** tab. Include:

- Affected version / commit hash and platform (Android, Android TV, Android Auto, or Desktop)
- Clear reproduction steps or proof of concept
- Impact assessment (if known)

We aim to acknowledge reports within 48 hours and coordinate a fix before public disclosure.

## Repository & Contributor Hygiene

- **No secrets in git**: Never commit signing keystores (`*.jks`, `*.keystore`, `*.p12`, `*.pfx`), `.env` files, `local.properties`, `secrets.properties`, `google-services.json`, or API tokens.
- **On-device storage**: Sensitive credentials (such as Desktop LAN keys and OAuth tokens) must stay encrypted on-device using Android Keystore / AES-256-GCM.
- **Branch protection & PRs**: Prefer feature branches and Pull Request reviews for changes to Gradle scripts, permissions, network code, and release workflows.
