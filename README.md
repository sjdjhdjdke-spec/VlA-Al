# VIA AI

VIA AI is an Android assistant app with a small Node.js backend. The app has no admin dashboard.

## Backend: Gemini API

The backend uses Google's Gemini REST API. It does not use OpenAI or require PostgreSQL for anonymous chat.

- `GET /health` reports whether the Gemini key is configured.
- `POST /api/chat` accepts JSON `{"message":"your question"}`.
- `POST /api/analyze` accepts multipart `file` and optional `prompt` for images and supported documents.
- Default model: `gemini-3.5-flash-lite`; change `GEMINI_MODEL` to a model currently available to your AI Studio key.

## Deploy backend

1. Open https://dashboard.render.com/ and sign in.
2. Choose **New → Blueprint** and select this GitHub repository.
3. Render reads `render.yaml` and creates the free web service.
4. When asked for `GEMINI_API_KEY`, create a key at https://aistudio.google.com/app/apikey and enter it directly into Render's environment prompt. Never commit it to GitHub or put it in the APK.
5. Deploy. Render gives the service a URL such as `https://via-ai-api.onrender.com`.
6. Visit `https://YOUR-SERVICE-URL/health`. It should show `"ai":"configured"` and `"chatAvailable":true`. A free instance may sleep when idle and take time to wake.
7. In GitHub repository **Settings → Secrets and variables → Actions → Variables**, create `VIA_API_BASE_URL` with the exact HTTPS origin (no trailing slash).
8. Run **Build VIA AI Android APK** in Actions again. Install the new APK and test a chat.

## API key and free usage

Google AI Studio requires an API key even for eligible free-tier usage. Free availability, supported models and rate limits depend on Google's current account/project eligibility and can change. This repository cannot create an API key or accept provider terms on your behalf. Do not paste keys into chat, source code, GitHub commits, or the APK.

## Build APK

GitHub → Actions → **Build VIA AI Android APK** → Run workflow → download artifact `via-ai-debug-apk`.

A successful APK build confirms compilation only. Verify the live `/health` endpoint and send a real test message from the installed app.

## Supported attachments

Backend upload limit is 20 MB. Supported types: JPG, PNG, WEBP, PDF, TXT and CSV. MP4 video analysis is not implemented in this free Gemini backend yet.
