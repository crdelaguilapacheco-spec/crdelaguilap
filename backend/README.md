# SkillForge Gemini backend (Python)

This folder provides a server-side smoke test using Google's supported `google-genai` SDK and the Interactions API.

## Why server-side?

SkillForge is an Android/Kotlin app. Do not put `GEMINI_API_KEY` in the APK, `BuildConfig`, Android resources, or client-side code: an APK can be inspected and the key extracted. Keep the Gemini key on a trusted backend.

## Setup

From the repository root:

```bash
python -m venv .venv
# macOS/Linux:
source .venv/bin/activate
# Windows PowerShell:
# .venv\Scripts\Activate.ps1

pip install -r backend/requirements.txt
cp backend/.env.example backend/.env
```

Edit `backend/.env` and set `GEMINI_API_KEY` using a key created at https://aistudio.google.com/apikey. Never commit that file or paste the key into chat. The root `.gitignore` already ignores `.env`; keep the backend secret file untracked.

## Run the one-call test

```bash
python backend/test_interactions.py
```

The test uses `client.interactions.create` with `gemini-4-hydrogen` by default. Set `GEMINI_MODEL=gemini-4-carbon` in `backend/.env` to test the higher-reasoning model instead.

## Android integration security

The existing Android video repository currently reads `BuildConfig.GEMINI_API_KEY` and sends it directly to Google's API. That exposes the key in the distributed app. Before shipping, move Gemini calls behind an authenticated backend and validate Firebase Authentication plus Firebase App Check on every app-to-backend request. The Python smoke test here does not yet constitute a deployed backend or an authenticated production API.


## Install Gemini developer tooling (run from the repository root)

These commands install the official Gemini API developer skill and connect the Gemini documentation MCP server to a supported coding agent:

```bash
npx skills add google-gemini/gemini-skills --skill gemini-api-dev
npx add-mcp https://gemini-api-docs-mcp.dev
```

Restart your coding agent after installation, then verify that the `gemini-api-dev` skill is listed and that the Gemini Docs MCP server is connected. Exact verification steps depend on the agent (for example, inspect its MCP server list/settings).

## Create your API key

I cannot create a key inside your Google account. Open https://aistudio.google.com/apikey, choose **Create API key**, and copy the key directly into your local `backend/.env`. Do not share it in chat or commit it to GitHub.
