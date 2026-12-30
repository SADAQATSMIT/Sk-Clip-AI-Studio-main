# SK Clip AI Studio — Backend (FastAPI + FFmpeg)

This backend powers real server-side processing for the GitHub Pages frontend (`index.html`):
- Upload & codec inspection (`ffprobe`), thumbnail generation, H.264/AAC MP4 browser transcoding
- Legal/supported URL ingestion via `yt-dlp` (optional)
- Speech transcription + auto language detection + word timestamps via `faster-whisper` (optional)
- Translation via `GEMINI_API_KEY` (server env only) or `deep-translator` (optional)
- Neural TTS voice-over via `edge-tts` (optional, supports Urdu `ur-PK`, English, Hindi, Arabic, etc.)
- Real FFmpeg clip cutting (per-clip aspect ratio + layout filters), audio dubbing/mixing, 2-line caption burn-in, and server-side ZIP export

## Quick Start (Local)

```bash
cd backend
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
export SK_CORS_ORIGINS="http://localhost:8000,https://<your-user>.github.io"
# Optional server-side translation key (never put in index.html):
# export GEMINI_API_KEY="your-key"
uvicorn main:app --host 0.0.0.0 --port 8000
```

## Deploy (Docker / Render / Railway / Fly.io)
Build from `/backend/Dockerfile`, set `SK_CORS_ORIGINS` to your GitHub Pages origin, and optionally set `GEMINI_API_KEY` as a server secret. Paste the deployed backend URL into **SK Clip AI Studio → Settings → Backend URL** and click **Test Backend & Check Services**.

## Honest Service Status
`GET /health` reports the exact installed state of `ffmpeg`, `ffprobe`, `yt-dlp`, `faster-whisper`, `edge-tts`, `deep-translator`, and `GEMINI_API_KEY`. Unavailable services return HTTP `503` with a clear message instead of fake output.
