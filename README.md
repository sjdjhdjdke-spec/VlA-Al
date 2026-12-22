# VIA AI

**Your Intelligent World** — an Android AI assistant with a separate web admin console.

## Included in this repository

- Android Java app (Android 10+, premium dark chat interface, voice dictation and spoken answers).
- Chat composer with attachment picker for images, MP4 videos and supported documents.
- Node.js API using the OpenAI Responses API. The provider key stays on the server.
- PostgreSQL schema for users, roles, plans and usage events.
- Admin web console at `/admin`: overview, user list, block/unblock and Free/Pro/Premium plan assignment.
- GitHub Actions workflow to compile a debug APK.

## Attachment analysis

The app can send JPG, PNG, WEBP images, MP4 videos, PDF, TXT, Markdown, CSV, DOCX, PPTX and XLSX attachments to `POST /api/analyze`. The backend validates file type and enforces a 25 MB upload limit. Images are sent as vision inputs; supported documents are sent as file inputs; MP4 videos use the Responses API video-reading tool. Video analysis requires an API account and model that support video understanding (configured by `OPENAI_VIDEO_MODEL`, default `gpt-6.3-astra`). Image/document analysis uses `OPENAI_VISION_MODEL` and `OPENAI_FILE_MODEL`.

Uploaded files are processed in memory by this backend. Temporary video files uploaded to the OpenAI Files API are deleted after the analysis attempt. Review provider retention and data-processing terms before public release; do not upload sensitive files unless the user understands the processing path.

## Current implementation status

This is an early product build, not a finished ChatGPT clone or Play Store release. Chat and the attachment-analysis routes are implemented, but require a deployed/configured backend and an API account with access to the selected models. The Android screen-share button is not included as a working feature yet: live MediaProjection capture, frame streaming and screen analysis remain pending. Persistent chat history, full multilingual UI, subscription checkout and full account screens also remain pending. Do not advertise these as working until implemented and tested.

## Build the Android APK

1. Open the repository's **Actions** tab.
2. Run **Build VIA AI Android APK** (or push a commit).
3. Download the `via-ai-debug-apk` artifact after the workflow succeeds.
4. Configure `VIA_API_BASE_URL` as a GitHub Actions/repository environment variable with your deployed backend URL before building a connected app. The default APK has a placeholder API URL.

A successful build confirms compilation only. Install and test on a real Android device before release.

## Configure the backend

Use Node.js 20+ and PostgreSQL.

1. Create a PostgreSQL database and execute `backend/schema.sql`.
2. Copy `backend/.env.example` to `.env` in the backend deployment directory.
3. Set `DATABASE_URL`, `JWT_SECRET` (long random secret), `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `OPENAI_API_KEY`, and model names available to your API account.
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
