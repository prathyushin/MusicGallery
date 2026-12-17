# Music Gallery Support Service

A small, private report inbox for the Android app. Users submit reports from inside Music Gallery without Gmail, GitHub, or an account. Reports are stored in Cloudflare D1; the developer reviews them in a password-protected dashboard.

## Components

- Cloudflare Worker: public report API and private admin API.
- Cloudflare D1: report storage.
- Cloudflare Workers Static Assets: dashboard.
- Worker Rate Limiting bindings: basic abuse protection.

The service deliberately does not store submitter IP addresses, require user accounts, or expose report data publicly. Optional contact email is only stored when the user supplies it.

## Deploy

Requirements: a free Cloudflare account and Node.js/npm.

1. From this directory, install Wrangler: `npm install --save-dev wrangler`.
2. Authenticate: `npx wrangler login`.
3. Create the database: `npx wrangler d1 create music-gallery-reports`.
4. Copy the returned database ID into `wrangler.toml`, replacing `REPLACE_WITH_D1_DATABASE_ID`.
5. Create the schema: `npx wrangler d1 migrations apply music-gallery-reports --remote`.
6. Set the admin password and a long random session secret:
   `npx wrangler secret put ADMIN_PASSWORD`
   `npx wrangler secret put SESSION_SECRET`
7. Optionally configure private Telegram alerts with `npx wrangler secret put TELEGRAM_BOT_TOKEN` and `npx wrangler secret put TELEGRAM_CHAT_ID`. The alert contains only report ID, category, app version, and a short message excerpt; it never forwards contact details or crash diagnostics.\n8. Deploy: `npx wrangler deploy`.

Cloudflare will provide a `workers.dev` URL. Use that HTTPS URL as the app's feedback endpoint. Do not put the admin password or session secret in the Android app or repository.

## API

### Submit a report

`POST /api/reports` with JSON:

```json
{
  "category": "BUG_CRASH",
  "message": "Playback stops after returning from the library screen.",
  "contact": "",
  "appVersion": "6.1.0",
  "buildNumber": "62",
  "androidVersion": "16",
  "androidApi": 36,
  "deviceModel": "Manufacturer Model",
  "diagnostics": {
    "theme": "Dark",
    "experienceMode": "Pure Player",
    "crashTrace": "Optional locally captured crash summary"
  },
  "website": ""
}
```

Categories: `BUG_CRASH`, `FEATURE_IDEA`, `UI_UX`, `GENERAL`.

Successful submissions return a report ID such as `MG-2026-AB12CD34`.

### Admin dashboard

Open the Worker URL in a browser. Sign in with the `ADMIN_PASSWORD` secret. The dashboard supports search, category/status filters, report details, and status changes.

## App integration

Set the Gradle project property `feedbackApiUrl` to the deployed Worker origin (for example, `-PfeedbackApiUrl=https://music-gallery-support.example.workers.dev`) when building the APK. CI can set the `FEEDBACK_API_URL` environment variable instead. If no URL is configured, the app should clearly report that online feedback is not configured rather than silently losing a report.

## Operational notes

- Free-tier quotas and product terms can change; monitor Cloudflare usage.
- Rate limits are per source IP and are enforced at the Worker edge. IPs are not written to D1.
- Keep the dashboard URL private and use a unique password. Consider Cloudflare Access for an additional identity gate once a custom domain is configured.
- Configure an appropriate retention/deletion policy before public release.
- Never log report bodies or optional contact details in Worker logs.
- Test submissions, rate limiting, admin login, logout, session expiry, and status updates before shipping.
