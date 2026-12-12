# SkillForge backend

This folder contains:
- the Gemini Interactions API smoke test;
- a FastAPI photo-to-video gateway for Kling AI, Runway and Luma Dream Machine.

## Security

Provider API keys belong only on the server. Never put them in the APK, Android resources, BuildConfig, GitHub commits, or chat. The gateway also requires `SKILLFORGE_BACKEND_TOKEN`. A static bearer token embedded in a distributed APK is extractable, so before public production release replace this simple shared-token check with Firebase App Check token verification and per-user authorization/rate limits. Do not deploy publicly with a weak token.

## Run the video gateway locally

From the repository root:

```bash
python -m venv .venv
# Linux/macOS
source .venv/bin/activate
# Windows PowerShell
# .venv\\Scripts\\Activate.ps1
pip install -r backend/requirements.txt
cp backend/.env.example backend/.env
```

Edit `backend/.env` locally. Add one or more provider API keys and a long random `SKILLFORGE_BACKEND_TOKEN`. Do not commit `backend/.env`.

Start the API:

```bash
uvicorn backend.video_api:app --host 0.0.0.0 --port 8080
```

Health check: `GET /health`.

Authenticated provider check:

```bash
curl http://localhost:8080/api/video/providers \\
  -H "Authorization: Bearer $SKILLFORGE_BACKEND_TOKEN"
```

Generate a video with `POST /api/video/generate` using JSON fields:
- `provider`: `auto`, `kling`, `runway`, or `luma`;
- `prompt`;
- `image_base64`: base64 image bytes (no data URI required);
- `mime_type`: `image/jpeg`, `image/png`, or `image/webp`;
- `aspect_ratio`: `9:16`, `16:9`, or `1:1`;
- `duration_seconds`: 3–15;
- `resolution`: `720p` or `1080p`.

The response includes `provider`, `task_id`, `status`, and `model`. Poll `GET /api/video/tasks/{provider}/{task_id}` until the provider reports success and `video_url` is populated.

Automatic selection follows `SKILLFORGE_VIDEO_PROVIDER_ORDER` (default Kling, then Runway, then Luma) and skips providers without an API key. It may move to the next configured provider only when the upstream explicitly rejects the request before accepting a task (401, 402, 403 or 429). It never retries after a timeout or upstream 5xx, because a paid task may already exist and a retry could double-charge. Configure provider billing and limits before use.

## Deploy on Render

The repository includes a `render.yaml` Blueprint. To deploy:
1. Sign in to Render and choose **New → Blueprint**.
2. Connect this GitHub repository and select the `feature/multimodel-video-backend` branch (or merge it first).
3. Render reads `render.yaml` and creates the `skillforge-video-gateway` service.
4. In the service environment, set `SKILLFORGE_BACKEND_TOKEN` to a long random value and add the API keys for the providers you actually have. Leave unused provider keys empty.
5. Wait for the service health check to pass. Copy the public HTTPS service URL.
6. In SkillForge Android, open **Ajustes → Proveedores Multimodelo**, paste the HTTPS URL and the same gateway token, then save.

The free Render service may sleep when idle; the first request after inactivity can take longer. A real public launch should add Firebase App Check verification, user-specific rate limits, request-size limits at the edge, and monitoring before exposing paid generation endpoints.

## Provider API references

- Kling: https://kling.ai/document-api/apiReference/model/imageToVideo
- Runway: https://docs.dev.runwayml.com/guides/using-the-api/
- Luma: https://docs.agents.lumalabs.ai/api/resources/generations/methods/create/

Provider availability, models, durations, aspect ratios, credit use and billing depend on each account and can change. The gateway defaults are conservative; check provider documentation and your account access before production use.

## Existing Gemini smoke test

The original Gemini smoke test remains available:

```bash
python backend/test_interactions.py
```

Set `GEMINI_API_KEY` and optional `GEMINI_MODEL` in the local `backend/.env`.
