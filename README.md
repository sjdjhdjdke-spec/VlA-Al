# VIA AI

**Your Intelligent World** — an Android AI assistant with a separate web admin console.

## Included in this repository

- Android Java app (Android 10+, dark chat UI, voice dictation and spoken answers).
- Node.js API using the OpenAI Responses API. The provider key stays on the server.
- PostgreSQL schema for users, roles, plans and usage events.
- Admin web console at `/admin`: overview, user list, block/unblock and Free/Pro/Premium plan assignment.
- GitHub Actions workflow to compile a debug APK.

## Current implementation status

This is an early working scaffold, not a finished ChatGPT clone. Chat requests can work after backend configuration. The Android screen-share button is intentionally a placeholder: live MediaProjection capture, frame streaming and visual analysis are **not implemented yet**. Image/document uploads, chat history, multilingual UI, subscription checkout, and full account screens are also pending. Do not advertise these as working.

## Build the Android APK

1. Open the repository's **Actions** tab.
2. Run **Build VIA AI Android APK** (or push a commit).
3. Download the `via-ai-debug-apk` artifact after the workflow succeeds.
4. The default APK has a placeholder API URL. Configure the workflow/repository environment variable `VIA_API_BASE_URL` to your deployed backend URL before building a connected app.

A successful build confirms compilation only. Install and test on a real Android device before release.

## Configure the backend

Use Node.js 20+ and PostgreSQL.

1. Create a PostgreSQL database and execute `backend/schema.sql`.
2. Copy `backend/.env.example` to `.env` in the backend deployment directory.
3. Set `DATABASE_URL`, `JWT_SECRET` (long random secret), `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `OPENAI_API_KEY`, and a model available to your API account in `OPENAI_MODEL`.
4. Install dependencies with `npm install` and start with `npm start` from the `backend` directory.
5. Visit `/admin` and sign in using the bootstrap admin credentials.

The bootstrap admin is created once if the email does not already exist. Keep the admin password and API key private. Never commit `.env`, credentials, database URLs, or API keys.

## Important security and product notes

- ChatGPT subscriptions and OpenAI API billing are separate. The operator must configure and pay for API usage.
- The admin panel is protected by a server-issued JWT and an admin role.
- The current plan limits are server-side request-count limits; they are not payment verification.
- Real paid plans require Google Play Billing (or another payment provider) plus server-side receipt/entitlement verification.
- Do not add secrets to the Android APK or public repository.
- Screen sharing must use Android's system consent flow, display a persistent indicator, and stop immediately when the user stops sharing. Secure/DRM surfaces may be unavailable.
