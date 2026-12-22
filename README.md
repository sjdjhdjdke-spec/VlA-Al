# VIA AI

**Your Intelligent World** — an Android AI assistant with voice conversation, optional live screen sharing, and visual troubleshooting.

## Product goals

- AI chat for general questions, explanations, writing, and research.
- Coding assistant for Android/Java, Kotlin, Python, web development, and debugging.
- Voice input and spoken answers.
- Optional live screen sharing: the user explicitly starts Android's MediaProjection screen-capture consent flow, chooses what to share, then asks questions by voice or text while VIA AI analyses the shared frames.
- Visual troubleshooting: explain visible errors, app screens, settings, and on-screen content; suggest step-by-step fixes.
- Image and document attachments.
- Chat history and user-controlled memory settings.
- English as the default interface language, with a language selector for supported translations.
- Account, plan, usage, and subscription screens (entitlements must be verified by the backend).
- Secure backend: provider API credentials must never be embedded in the APK.

## Screen sharing and privacy

- Screen sharing is opt-in for each Android capture session and must use Android's system permission prompt.
- Show a persistent in-app sharing indicator and a clear Stop Sharing control.
- Do not capture or upload frames before consent or after sharing is stopped.
- Explain what is being sent for AI analysis and provide a privacy notice.
- Never claim continuous/live understanding unless frame capture, upload, and analysis are actually connected and tested.
- Android secure/DRM-protected surfaces may appear blank; some apps may block capture.

## Architecture

- Android app: Java, Android 10+ baseline, dark modern UI, voice controls, chat, attachments, screen-share controls.
- Backend: authenticated API service that calls the selected AI provider; keep secrets server-side.
- Model names and capabilities are configured server-side and must match models enabled for the operator's API account.
- Paid plans require real payment integration and server-side purchase/entitlement verification. A UI label alone is not a working subscription.

## Build

GitHub Actions will build a debug APK. A successful workflow build proves compilation only; device testing is still required for microphone, screen-capture consent, frame streaming, and AI responses.

## Development status

This repository is the VIA AI project. Features are planned until their implementation and tests are committed. Do not describe an unimplemented feature as working.
