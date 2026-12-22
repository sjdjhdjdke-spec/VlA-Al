# VIA AI

VIA AI is an Android AI assistant with a separate API service. The product UI is the Android app; there is no Admin Panel or admin dashboard.

## Android app

- Premium dark/purple assistant home screen and chat UI.
- Text chat, voice dictation and spoken answers.
- Image, document and MP4 attachment picker.
- Android 10+ (API 29+) target baseline.

## Backend API

Node.js 20+ / Express API. Chat requests are sent to the OpenAI Responses API from the server. The OpenAI key is never embedded in the APK.

Endpoints:
- `GET /health` — reports API-key, model and database status.
- `POST /api/chat` — JSON `{"message":"..."}`; chat works without a user account.
- `POST /api/analyze` — multipart form with `file` and optional `prompt`.
- `POST /api/auth/register` and `POST /api/auth/login` — optional normal user accounts (PostgreSQL required).

The database schema is initialized automatically at backend startup when `DATABASE_URL` is set. If the database is not configured, anonymous AI chat still works; account sign-in and account-based usage limits are unavailable.

## Deploy the backend (required before the APK can answer)

1. Open the repository in GitHub and choose **Deploy to Render** / create a new Blueprint using `render.yaml`.
2. In the Render service environment, set `OPENAI_API_KEY` to your own server-side API key. Keep it private.
3. Deploy the service. Render assigns a URL such as `https://via-ai-api.onrender.com`.
4. Open `https://YOUR-SERVICE-URL/health`. Confirm `ok: true`, `ai: "configured"`, and `chatAvailable: true`. If `database` is not connected, anonymous chat still works but user accounts will not.
5. In GitHub repository **Settings → Secrets and variables → Actions → Variables**, create `VIA_API_BASE_URL` with the exact HTTPS service origin, e.g. `https://via-ai-api.onrender.com` (no trailing slash).
6. Run **Build VIA AI Android APK** again in Actions and install the newly built artifact.

The repository cannot deploy a hosted server or create an API key on your behalf. Until steps 1–5 are completed and the APK is rebuilt with the real service URL, the app deliberately shows a clear backend-not-configured message instead of pretending to connect.

## Build APK

GitHub → Actions → **Build VIA AI Android APK** → Run workflow → download artifact `via-ai-debug-apk`.

A successful Android build only confirms compilation. Verify the deployed `/health` endpoint and send a test message from the installed app.

## AI and attachments

- Default chat model: `gpt-4.1-mini`; change `OPENAI_MODEL` to another model available to your API account.
- Image analysis uses `OPENAI_VISION_MODEL`.
- PDF, TXT, CSV, DOCX, PPTX and XLSX use `OPENAI_FILE_MODEL`.
- MP4 video analysis is optional and requires a video-capable model/tool enabled for your API account. Set `OPENAI_VIDEO_MODEL`; it is intentionally unset by default to avoid calling a model the account may not have.
- Upload limit: 25 MB per file. Allowed types are checked by the backend.
- Temporary video files uploaded to the provider are deleted after the analysis attempt. Review provider data-retention terms before uploading sensitive material.

## Environment

See `backend/.env.example`. Required for AI chat:
- `OPENAI_API_KEY`
- `OPENAI_MODEL` (defaults to `gpt-4.1-mini`)

Optional account support:
- `DATABASE_URL`
- `JWT_SECRET`

Never commit API keys, database URLs, passwords, or JWT secrets.
