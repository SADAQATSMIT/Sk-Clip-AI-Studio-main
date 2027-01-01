"""SK Clip AI Studio — FastAPI Backend Server.

Endpoints:
  GET  /health                          Honest service capability check
  POST /api/v1/projects/upload          Upload video, probe metadata, generate thumbnail
  POST /api/v1/media/from-url           Legal/supported URL ingestion via yt-dlp
  POST /api/v1/media/{id}/transcode     FFmpeg H.264/AAC browser-compatible MP4
  GET  /api/v1/media/{id}/file          Stream uploaded/transcoded video
  GET  /api/v1/media/{id}/thumbnail     Serve generated JPEG thumbnail
  POST /api/v1/projects/analyze         Transcribe (faster-whisper) & detect candidate clips
  POST /api/v1/clips/render             Cut & render real MP4 clips via FFmpeg
  POST /api/v1/translate                Translate text (GEMINI_API_KEY or deep-translator)
  POST /api/v1/tts                      Generate neural speech audio (edge-tts)
  POST /api/v1/export/zip               Package rendered MP4 clips + SRT/VTT into ZIP
"""

from __future__ import annotations

import ipaddress
import json
import os
import shutil
import tempfile
import uuid
import zipfile
from pathlib import Path
from typing import Any, Dict, List, Optional
from urllib.parse import urlparse

import httpx
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel, Field

from media_engine import (
    FORMAT_SPECS,
    available_encoders,
    compute_target_size,
    cut_clip_export,
    detect_energy_highlights,
    generate_thumbnail,
    normalize_format,
    probe_media,
    run_cmd,
    safe_id,
    tool_available,
    transcode_browser_mp4,
    write_ass_karaoke,
    write_srt_two_line,
)

DATA_DIR = Path(os.getenv("SK_DATA_DIR", "./data")).resolve()
MEDIA_DIR = DATA_DIR / "media"
EXPORT_DIR = DATA_DIR / "exports"
MEDIA_DIR.mkdir(parents=True, exist_ok=True)
EXPORT_DIR.mkdir(parents=True, exist_ok=True)

MAX_UPLOAD_BYTES = int(os.getenv("SK_MAX_UPLOAD_MB", "500")) * 1024 * 1024
RETENTION_HOURS = max(1, int(os.getenv("SK_RETENTION_HOURS", "48")))
ALLOWED_EXTS = {".mp4", ".mov", ".webm", ".m4v", ".mkv", ".ogv", ".ogg", ".avi", ".3gp", ".mp3", ".wav"}

EDGE_TTS_VOICES: Dict[str, Dict[str, str]] = {
    "Urdu": {"male": "ur-PK-AsadNeural", "female": "ur-PK-UzmaNeural"},
    "English": {"male": "en-US-AndrewNeural", "female": "en-US-AvaNeural"},
    "Hindi": {"male": "hi-IN-MadhurNeural", "female": "hi-IN-SwaraNeural"},
    "Arabic": {"male": "ar-SA-HamedNeural", "female": "ar-SA-ZariyahNeural"},
    "Sindhi": {"male": "ur-PK-AsadNeural", "female": "ur-PK-UzmaNeural"},
    "Spanish": {"male": "es-ES-AlvaroNeural", "female": "es-ES-ElviraNeural"},
    "French": {"male": "fr-FR-HenriNeural", "female": "fr-FR-DeniseNeural"},
    "German": {"male": "de-DE-ConradNeural", "female": "de-DE-KatjaNeural"},
    "Russian": {"male": "ru-RU-DmitryNeural", "female": "ru-RU-SvetlanaNeural"},
    "Chinese": {"male": "zh-CN-YunxiNeural", "female": "zh-CN-XiaoxiaoNeural"},
    "Japanese": {"male": "ja-JP-KeitaNeural", "female": "ja-JP-NanamiNeural"},
    "Korean": {"male": "ko-KR-InJoonNeural", "female": "ko-KR-SunHiNeural"},
    "Turkish": {"male": "tr-TR-AhmetNeural", "female": "tr-TR-EmelNeural"},
    "Portuguese": {"male": "pt-BR-AntonioNeural", "female": "pt-BR-FranciscaNeural"},
    "Bengali": {"male": "bn-BD-PradeepNeural", "female": "bn-BD-NabanitaNeural"},
    "Punjabi": {"male": "pa-IN-OjasNeural", "female": "pa-IN-GurpreetNeural"},
}

LANG_ISO: Dict[str, str] = {
    "English": "en", "Urdu": "ur", "Hindi": "hi", "Arabic": "ar", "Sindhi": "sd",
    "Spanish": "es", "French": "fr", "German": "de", "Russian": "ru", "Chinese": "zh-CN",
    "Japanese": "ja", "Korean": "ko", "Turkish": "tr", "Portuguese": "pt",
    "Bengali": "bn", "Punjabi": "pa",
}

app = FastAPI(title="SK Clip AI Studio API", version="2.0.0")

cors_raw = os.getenv("SK_CORS_ORIGINS", "*")
cors_origins = [o.strip() for o in cors_raw.split(",") if o.strip()] or ["*"]
app.add_middleware(
    CORSMiddleware,
    allow_origins=cors_origins,
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
    expose_headers=["Accept-Ranges", "Content-Range", "Content-Length", "Content-Disposition", "Content-Type"],
)


def has_pkg(mod_name: str) -> bool:
    try:
        __import__(mod_name)
        return True
    except Exception:
        return False


def validate_public_url(url: str) -> str:
    parsed = urlparse((url or "").strip())
    if parsed.scheme not in ("http", "https") or not parsed.hostname:
        raise HTTPException(status_code=400, detail="Only valid http:// or https:// URLs are allowed.")
    host = parsed.hostname.lower()
    if host in ("localhost", "127.0.0.1", "::1") or host.endswith(".local"):
        raise HTTPException(status_code=400, detail="Local/private URLs are not allowed.")
    try:
        ip = ipaddress.ip_address(host)
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved:
            raise HTTPException(status_code=400, detail="Private IP URLs are blocked.")
    except ValueError:
        pass
    return url.strip()


def media_path(media_id: str) -> Path:
    mid = safe_id(media_id, "")
    if not mid:
        raise HTTPException(status_code=400, detail="Invalid media ID.")
    matches = sorted(MEDIA_DIR.glob(f"{mid}.*"))
    for p in matches:
        if p.suffix.lower() not in (".jpg", ".jpeg", ".json", ".srt"):
            return p
    raise HTTPException(status_code=404, detail="Media file not found on server.")


def load_meta(media_id: str) -> Dict[str, Any]:
    meta_file = MEDIA_DIR / f"{safe_id(media_id)}.json"
    if not meta_file.exists():
        return {}
    return json.loads(meta_file.read_text(encoding="utf-8"))


def save_meta(media_id: str, meta: Dict[str, Any]) -> None:
    meta_file = MEDIA_DIR / f"{safe_id(media_id)}.json"
    meta_file.write_text(json.dumps(meta, indent=2), encoding="utf-8")


def cleanup_old_files(max_age_hours: int = RETENTION_HOURS) -> int:
    """Remove expired temporary media & export folders older than max_age_hours."""
    import time
    cutoff = time.time() - max_age_hours * 3600
    removed = 0
    for item in list(MEDIA_DIR.iterdir()):
        try:
            if item.is_file() and item.stat().st_mtime < cutoff:
                item.unlink(missing_ok=True)
                removed += 1
        except Exception:
            pass
    for item in list(EXPORT_DIR.iterdir()):
        try:
            if item.is_dir() and item.stat().st_mtime < cutoff:
                shutil.rmtree(item, ignore_errors=True)
                removed += 1
        except Exception:
            pass
    return removed


@app.on_event("startup")
def _startup_cleanup() -> None:
    cleanup_old_files()


@app.get("/health")
def health() -> Dict[str, Any]:
    gemini_key_present = bool(os.getenv("GEMINI_API_KEY", "").strip())
    return {
        "status": "ok",
        "version": "2.0.0",
        "services": {
            "ffmpeg": tool_available("ffmpeg"),
            "ffprobe": tool_available("ffprobe"),
            "yt_dlp": has_pkg("yt_dlp") or tool_available("yt-dlp"),
            "faster_whisper": has_pkg("faster_whisper"),
            "edge_tts": has_pkg("edge_tts"),
            "deep_translator": has_pkg("deep_translator"),
            "gemini_translate": gemini_key_present,
        },
        "encoders": available_encoders(),
    }


@app.post("/api/v1/projects/upload")
async def upload_media(file: UploadFile = File(...)) -> Dict[str, Any]:
    orig_name = Path(file.filename or "upload.mp4").name
    ext = Path(orig_name).suffix.lower()
    if ext not in ALLOWED_EXTS:
        raise HTTPException(status_code=400, detail=f"Unsupported file extension: {ext}")

    mid = f"m_{uuid.uuid4().hex[:12]}"
    dest = MEDIA_DIR / f"{mid}{ext}"
    total = 0
    try:
        with dest.open("wb") as out:
            while True:
                chunk = await file.read(1024 * 1024)
                if not chunk:
                    break
                total += len(chunk)
                if total > MAX_UPLOAD_BYTES:
                    out.close()
                    dest.unlink(missing_ok=True)
                    raise HTTPException(status_code=413, detail=f"File exceeds {MAX_UPLOAD_BYTES // (1024 * 1024)} MB limit.")
                out.write(chunk)
    except HTTPException:
        raise
    except Exception as exc:
        dest.unlink(missing_ok=True)
        raise HTTPException(status_code=500, detail=f"Upload failed: {exc}") from exc

    info = probe_media(dest) if tool_available("ffprobe") else {"size": total, "duration": 0.0, "width": 0, "height": 0, "browserCompatible": True}
    thumb_path = MEDIA_DIR / f"{mid}.jpg"
    has_thumb = generate_thumbnail(dest, thumb_path, at_sec=min(1.0, max(0.0, info.get("duration", 0) * 0.1)))

    meta = {
        "mediaId": mid,
        "originalName": orig_name,
        "extension": ext,
        "hasThumbnail": has_thumb,
        "fileUrl": f"/api/v1/media/{mid}/file",
        "thumbnailUrl": f"/api/v1/media/{mid}/thumbnail" if has_thumb else None,
        **info,
    }
    save_meta(mid, meta)
    return meta


class UrlIngestRequest(BaseModel):
    url: str = Field(..., min_length=8, max_length=2000)


def _build_yt_dlp_base_cmd(cookies_path: Optional[str]) -> List[str]:
    cmd = ["yt-dlp"] if tool_available("yt-dlp") else ["python3", "-m", "yt_dlp"]
    cmd += [
        "--no-playlist",
        "--max-filesize", f"{MAX_UPLOAD_BYTES // (1024 * 1024)}M",
        "-f", "bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b",
        "--merge-output-format", "mp4",
    ]
    if cookies_path:
        cmd += ["--cookies", cookies_path]
    return cmd


@app.post("/api/v1/media/from-url")
def ingest_from_url(req: UrlIngestRequest) -> Dict[str, Any]:
    url = validate_public_url(req.url)
    if not (tool_available("yt-dlp") or has_pkg("yt_dlp")):
        raise HTTPException(
            status_code=503,
            detail="yt-dlp is not installed on this backend server. Install yt-dlp or upload the video file directly (only use links you have rights to download).",
        )
    mid = f"m_{uuid.uuid4().hex[:12]}"
    out_tmpl = str(MEDIA_DIR / f"{mid}.%(ext)s")

    temp_cookies_file: Optional[Path] = None
    cookies_path: Optional[str] = None
    env_cookies_file = os.getenv("SK_YT_DLP_COOKIES_FILE", "").strip()
    env_cookies_b64 = os.getenv("SK_YT_DLP_COOKIES_B64", "").strip()
    if env_cookies_file and Path(env_cookies_file).is_file():
        cookies_path = env_cookies_file
    elif env_cookies_b64:
        import base64
        try:
            raw = base64.b64decode(env_cookies_b64)
            fd, tmp_name = tempfile.mkstemp(prefix="yt_cookies_", suffix=".txt")
            os.close(fd)
            temp_cookies_file = Path(tmp_name)
            temp_cookies_file.write_bytes(raw)
            cookies_path = str(temp_cookies_file)
        except Exception:
            if temp_cookies_file:
                temp_cookies_file.unlink(missing_ok=True)
                temp_cookies_file = None

    try:
        cmd = _build_yt_dlp_base_cmd(cookies_path) + ["-o", out_tmpl, "--print-json", url]
        proc = run_cmd(cmd, timeout=300)
        stderr_tail = (proc.stderr or "").strip()

        # Retry once with mobile client extractor args if YouTube bot-check triggered without cookies
        is_bot_check = "sign in to confirm you" in stderr_tail.lower() or "not a bot" in stderr_tail.lower()
        if proc.returncode != 0 and is_bot_check and not cookies_path:
            retry_cmd = _build_yt_dlp_base_cmd(None) + [
                "--extractor-args", "youtube:player_client=android,tv_embedded",
                "-o", out_tmpl, "--print-json", url,
            ]
            proc = run_cmd(retry_cmd, timeout=300)
            stderr_tail = (proc.stderr or "").strip()
            is_bot_check = "sign in to confirm you" in stderr_tail.lower() or "not a bot" in stderr_tail.lower()

        if proc.returncode != 0:
            if is_bot_check:
                raise HTTPException(
                    status_code=422,
                    detail="YouTube blocked this cloud server IP ('Sign in to confirm you're not a bot'). Either download the video to your phone and upload it directly, or set SK_YT_DLP_COOKIES_B64 on Railway.",
                )
            err = (stderr_tail or "Could not fetch video URL.")[-400:]
            raise HTTPException(status_code=422, detail=f"URL download failed (platform may restrict access or DRM is enabled): {err}")

        try:
            yt_meta = json.loads(proc.stdout.strip().splitlines()[-1])
        except Exception:
            yt_meta = {}
    finally:
        if temp_cookies_file:
            temp_cookies_file.unlink(missing_ok=True)

    actual = media_path(mid)
    info = probe_media(actual) if tool_available("ffprobe") else {"size": actual.stat().st_size, "duration": float(yt_meta.get("duration") or 0)}
    thumb_path = MEDIA_DIR / f"{mid}.jpg"
    has_thumb = generate_thumbnail(actual, thumb_path, at_sec=min(1.0, max(0.0, info.get("duration", 0) * 0.1)))

    meta = {
        "mediaId": mid,
        "originalName": yt_meta.get("title") or actual.name,
        "sourceUrl": url,
        "extension": actual.suffix.lower(),
        "hasThumbnail": has_thumb,
        "fileUrl": f"/api/v1/media/{mid}/file",
        "thumbnailUrl": f"/api/v1/media/{mid}/thumbnail" if has_thumb else None,
        **info,
    }
    save_meta(mid, meta)
    return meta


@app.post("/api/v1/media/{media_id}/transcode")
def transcode_media(media_id: str) -> Dict[str, Any]:
    if not tool_available("ffmpeg"):
        raise HTTPException(status_code=503, detail="FFmpeg is not installed on the server.")
    src = media_path(media_id)
    new_id = f"{safe_id(media_id)}_h264"
    dest = MEDIA_DIR / f"{new_id}.mp4"
    try:
        transcode_browser_mp4(src, dest)
    except Exception as exc:
        dest.unlink(missing_ok=True)
        raise HTTPException(status_code=500, detail=f"FFmpeg H.264 conversion failed: {exc}") from exc
    info = probe_media(dest)
    thumb_path = MEDIA_DIR / f"{new_id}.jpg"
    has_thumb = generate_thumbnail(dest, thumb_path, at_sec=min(1.0, max(0.0, info.get("duration", 0) * 0.1)))
    orig_meta = load_meta(media_id)
    meta = {
        "mediaId": new_id,
        "originalName": f"{Path(orig_meta.get('originalName', src.name)).stem}_h264.mp4",
        "extension": ".mp4",
        "mimeType": "video/mp4",
        "codecHint": f"{info.get('videoCodec', 'h264')} / {info.get('audioCodec') or 'none'}",
        "hasThumbnail": has_thumb,
        "fileUrl": f"/api/v1/media/{new_id}/file",
        "thumbnailUrl": f"/api/v1/media/{new_id}/thumbnail" if has_thumb else None,
        **info,
    }
    save_meta(new_id, meta)
    return meta


@app.get("/api/v1/media/{media_id}/probe")
def get_media_probe(media_id: str) -> Dict[str, Any]:
    p = media_path(media_id)
    info = probe_media(p) if tool_available("ffprobe") else {"size": p.stat().st_size}
    return {"mediaId": safe_id(media_id), "filename": p.name, "mimeType": guess_export_mime(p), **info}


@app.get("/api/v1/media/{media_id}/file")
def get_media_file(media_id: str) -> FileResponse:
    p = media_path(media_id)
    return FileResponse(
        p,
        media_type=guess_export_mime(p),
        filename=p.name,
        content_disposition_type="inline",
    )


@app.get("/api/v1/media/{media_id}/thumbnail")
def get_media_thumbnail(media_id: str) -> FileResponse:
    p = MEDIA_DIR / f"{safe_id(media_id)}.jpg"
    if not p.exists():
        raise HTTPException(status_code=404, detail="Thumbnail not found.")
    return FileResponse(p, media_type="image/jpeg", content_disposition_type="inline")


@app.delete("/api/v1/media/{media_id}")
def delete_media(media_id: str) -> Dict[str, Any]:
    mid = safe_id(media_id, "")
    if not mid:
        raise HTTPException(status_code=400, detail="Invalid media ID.")
    removed = 0
    for p in list(MEDIA_DIR.glob(f"{mid}.*")):
        p.unlink(missing_ok=True)
        removed += 1
    if removed == 0:
        raise HTTPException(status_code=404, detail="Media file not found.")
    return {"deleted": mid, "filesRemoved": removed}


class AnalyzeRequest(BaseModel):
    mediaId: str
    clipCount: int = Field(default=5, ge=1, le=50)
    targetDurationSec: float = Field(default=30.0, ge=5.0, le=600.0)
    sourceLanguage: str = "Auto"


@app.post("/api/v1/projects/analyze")
def analyze_project(req: AnalyzeRequest) -> Dict[str, Any]:
    src = media_path(req.mediaId)
    info = probe_media(src) if tool_available("ffprobe") else {}
    cues: List[Dict[str, Any]] = []
    detected_lang: Optional[str] = None
    transcript_engine = "none"

    if has_pkg("faster_whisper"):
        try:
            from faster_whisper import WhisperModel  # type: ignore
            model_name = os.getenv("SK_WHISPER_MODEL", "base")
            model = WhisperModel(model_name, compute_type="int8")
            lang_code = None if req.sourceLanguage in ("Auto", "", None) else LANG_ISO.get(req.sourceLanguage)
            segments, w_info = model.transcribe(str(src), language=lang_code, word_timestamps=True)
            detected_lang = getattr(w_info, "language", None)
            transcript_engine = f"faster-whisper ({model_name})"
            for seg in segments:
                words = [
                    {"word": w.word.strip(), "text": w.word.strip(), "start": round(w.start, 2), "end": round(w.end, 2)}
                    for w in (getattr(seg, "words", None) or [])
                    if w.word and w.word.strip()
                ]
                cues.append({
                    "id": f"cue_{uuid.uuid4().hex[:8]}",
                    "start": round(float(seg.start), 2),
                    "end": round(float(seg.end), 2),
                    "text": seg.text.strip(),
                    "words": words,
                })
        except Exception as exc:
            transcript_engine = f"error: {type(exc).__name__}"
            whisper_err = str(exc)[:300]
        else:
            whisper_err = ""
    else:
        whisper_err = ""

    clips = detect_energy_highlights(src, req.clipCount, req.targetDurationSec) if tool_available("ffprobe") else []
    note_msg = (
        "Real transcription complete."
        if transcript_engine.startswith("faster-whisper")
        else (
            f"Whisper transcription failed ({whisper_err}); returned duration/energy segments only."
            if whisper_err
            else "faster-whisper is not installed; returned duration-based segments with no fake AI scores."
        )
    )
    return {
        "mediaId": req.mediaId,
        "mediaInfo": info,
        "detectedLanguage": detected_lang,
        "transcriptEngine": transcript_engine,
        "cues": cues,
        "clips": clips,
        "note": note_msg,
    }


class ClipSpec(BaseModel):
    id: Optional[str] = None
    title: str = "Clip"
    start: float = Field(..., ge=0)
    end: float = Field(..., gt=0)
    aspectRatio: str = "9:16"
    layoutMode: str = "fullscreen"
    customW: int = 4
    customH: int = 5
    speed: float = 1.0


class RenderClipsRequest(BaseModel):
    mediaId: str
    resolution: str = "720p"
    format: str = "mp4-h264"
    quality: str = "high"
    videoBitrateMbps: Optional[float] = Field(default=None, ge=0.5, le=50.0)
    origVolume: float = Field(default=1.0, ge=0.0, le=2.0)
    dubAudioMediaId: Optional[str] = None
    dubVolume: float = Field(default=1.0, ge=0.0, le=2.0)
    cues: List[Dict[str, Any]] = Field(default_factory=list)
    burnCaptions: bool = False
    captionFontSize: int = Field(default=18, ge=12, le=48)
    captionPosition: str = "bottom"
    captionStyle: Optional[Dict[str, Any]] = None
    clips: List[ClipSpec]


def guess_export_mime(path: Path) -> str:
    ext = path.suffix.lower()
    return {
        ".mp4": "video/mp4",
        ".m4v": "video/mp4",
        ".mov": "video/quicktime",
        ".webm": "video/webm",
        ".mkv": "video/x-matroska",
        ".ogv": "video/ogg",
        ".ogg": "video/ogg",
        ".avi": "video/x-msvideo",
        ".3gp": "video/3gpp",
        ".gif": "image/gif",
        ".mp3": "audio/mpeg",
        ".wav": "audio/wav",
        ".zip": "application/zip",
        ".srt": "application/x-subrip",
        ".vtt": "text/vtt",
        ".ass": "text/x-ssa",
    }.get(ext, "application/octet-stream")


@app.post("/api/v1/clips/render")
def render_clips(req: RenderClipsRequest) -> Dict[str, Any]:
    if not tool_available("ffmpeg"):
        raise HTTPException(status_code=503, detail="FFmpeg is not installed on the server.")
    if not req.clips:
        raise HTTPException(status_code=400, detail="Provide at least one clip to render.")
    src = media_path(req.mediaId)
    info = probe_media(src)
    dub_path = media_path(req.dubAudioMediaId) if req.dubAudioMediaId else None
    fmt_key = normalize_format(req.format)
    spec = FORMAT_SPECS[fmt_key]
    ext = src.suffix.lower() if fmt_key == "original" and src.suffix else spec["ext"]
    if fmt_key != "original":
        encs = available_encoders()
        if not encs.get(spec["encoder"], False):
            raise HTTPException(
                status_code=422,
                detail=f"Encoder '{spec['encoder']}' for format '{fmt_key}' is not available on this server. Choose MP4 (H.264) or WebM (VP9).",
            )

    job_id = f"job_{uuid.uuid4().hex[:10]}"
    job_dir = EXPORT_DIR / job_id
    job_dir.mkdir(parents=True, exist_ok=True)
    rendered = []

    for idx, clip in enumerate(req.clips, start=1):
        if clip.end <= clip.start:
            raise HTTPException(status_code=400, detail=f"Clip '{clip.title}' has invalid range ({clip.start}s–{clip.end}s).")
        out_name = f"{idx:02d}_{safe_id(clip.title, 'clip')}{ext}"
        out_path = job_dir / out_name
        srt_path = None
        ass_path = None
        if req.burnCaptions and req.cues:
            shifted = []
            for c in req.cues:
                cs, ce = float(c.get("start", 0)), float(c.get("end", 0))
                if ce > clip.start and cs < clip.end:
                    shifted_words = []
                    for w_item in (c.get("words") or []):
                        ws = float(w_item.get("start", cs))
                        we = float(w_item.get("end", ws + 0.2))
                        if we > clip.start and ws < clip.end:
                            w_tok = str(w_item.get("text") or w_item.get("word") or "").strip()
                            if w_tok:
                                shifted_words.append({
                                    "word": w_tok,
                                    "text": w_tok,
                                    "start": max(0.0, ws - clip.start),
                                    "end": min(clip.end - clip.start, we - clip.start),
                                    "color": w_item.get("color"),
                                })
                    shifted.append({
                        "start": max(0.0, cs - clip.start),
                        "end": min(clip.end - clip.start, ce - clip.start),
                        "text": c.get("text", ""),
                        "words": shifted_words,
                    })
            if shifted:
                srt_path = job_dir / f"{idx:02d}.srt"
                write_srt_two_line(shifted, srt_path)
                if req.captionStyle is not None:
                    tw, th = compute_target_size(
                        clip.aspectRatio, req.resolution,
                        info.get("width", 0), info.get("height", 0),
                        clip.customW, clip.customH,
                    )
                    ass_path = job_dir / f"{idx:02d}.ass"
                    write_ass_karaoke(shifted, ass_path, play_w=tw, play_h=th, style=req.captionStyle)

        try:
            cut_clip_export(
                src=src,
                dest=out_path,
                start_sec=clip.start,
                end_sec=clip.end,
                export_format=fmt_key,
                quality=req.quality,
                aspect_ratio=clip.aspectRatio,
                layout_mode=clip.layoutMode,
                resolution=req.resolution,
                custom_w=clip.customW,
                custom_h=clip.customH,
                src_w=info.get("width", 0),
                src_h=info.get("height", 0),
                speed=clip.speed,
                dub_audio=dub_path,
                orig_volume=req.origVolume,
                dub_volume=req.dubVolume,
                subtitle_srt=srt_path,
                subtitle_ass=ass_path,
                video_bitrate_mbps=req.videoBitrateMbps,
                caption_font_size=req.captionFontSize,
                caption_position=req.captionPosition,
            )
        except Exception as exc:
            raise HTTPException(status_code=500, detail=f"Failed rendering '{clip.title}': {exc}") from exc

        if not out_path.exists() or out_path.stat().st_size == 0:
            raise HTTPException(status_code=500, detail=f"Rendered file for '{clip.title}' was empty.")
        mime_type = guess_export_mime(out_path)
        rendered.append({
            "clipId": clip.id or f"clip_{idx}",
            "title": clip.title,
            "filename": out_name,
            "format": fmt_key,
            "mimeType": mime_type,
            "size": out_path.stat().st_size,
            "downloadUrl": f"/api/v1/exports/{job_id}/{out_name}",
        })

    zip_path = job_dir / "sk-clip-videos.zip"
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_STORED) as zf:
        for item in rendered:
            zf.write(job_dir / item["filename"], arcname=item["filename"])
        if req.cues:
            full_srt = job_dir / "captions.srt"
            write_srt_two_line(req.cues, full_srt)
            zf.write(full_srt, arcname="captions.srt")
    # Verify archive integrity before returning URL
    with zipfile.ZipFile(zip_path, "r") as zf:
        bad = zf.testzip()
        if bad is not None:
            raise HTTPException(status_code=500, detail=f"ZIP verification failed on entry: {bad}")

    return {
        "jobId": job_id,
        "format": fmt_key,
        "clips": rendered,
        "zipUrl": f"/api/v1/exports/{job_id}/sk-clip-videos.zip",
    }


@app.post("/api/v1/export/zip")
def export_zip(req: RenderClipsRequest) -> Dict[str, Any]:
    """Alias that renders the selected clips into real videos and returns a verified ZIP bundle."""
    return render_clips(req)


@app.get("/api/v1/exports/{job_id}/{filename}")
def download_export(job_id: str, filename: str) -> FileResponse:
    jdir = (EXPORT_DIR / safe_id(job_id)).resolve()
    target = (jdir / Path(filename).name).resolve()
    if not str(target).startswith(str(jdir)) or not target.exists():
        raise HTTPException(status_code=404, detail="Export file not found.")
    return FileResponse(
        target,
        media_type=guess_export_mime(target),
        filename=target.name,
        content_disposition_type="attachment",
    )


class TranslateRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=25000)
    sourceLanguage: str = "Auto"
    targetLanguage: str = "Urdu"


@app.post("/api/v1/translate")
async def translate_text(req: TranslateRequest) -> Dict[str, Any]:
    gemini_key = os.getenv("GEMINI_API_KEY", "").strip()
    if gemini_key:
        prompt = (
            f"Translate the following text accurately into {req.targetLanguage}. "
            f"Preserve natural spoken tone suitable for video dubbing and subtitles. "
            f"Return only the translated text.\n\n{req.text}"
        )
        async with httpx.AsyncClient(timeout=60) as client:
            res = await client.post(
                f"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key={gemini_key}",
                json={"contents": [{"parts": [{"text": prompt}]}]},
            )
        if res.status_code != 200:
            raise HTTPException(status_code=502, detail=f"Gemini translation error: {res.text[:300]}")
        data = res.json()
        translated = data["candidates"][0]["content"]["parts"][0]["text"].strip()
        return {"translatedText": translated, "provider": "gemini"}

    if has_pkg("deep_translator"):
        try:
            from deep_translator import GoogleTranslator  # type: ignore
            src_iso = "auto" if req.sourceLanguage in ("Auto", "", None) else LANG_ISO.get(req.sourceLanguage, "auto")
            tgt_iso = LANG_ISO.get(req.targetLanguage, "ur")
            translated = GoogleTranslator(source=src_iso, target=tgt_iso).translate(req.text)
            if not translated:
                raise RuntimeError("Empty translation returned by provider.")
            return {"translatedText": translated, "provider": "deep-translator"}
        except Exception as exc:
            raise HTTPException(
                status_code=502,
                detail=f"Translation provider failed ({type(exc).__name__}: {str(exc)[:200]}). Set GEMINI_API_KEY in Railway env for reliable translation.",
            ) from exc

    raise HTTPException(
        status_code=503,
        detail="No translation provider configured on the backend. Set GEMINI_API_KEY in server env or install deep-translator.",
    )


class TtsRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=10000)
    language: str = "Urdu"
    gender: str = "male"
    rate: float = Field(default=1.0, ge=0.5, le=2.0)
    pitch: float = Field(default=1.0, ge=0.5, le=1.5)


@app.post("/api/v1/tts")
async def synthesize_tts(req: TtsRequest) -> Dict[str, Any]:
    if not has_pkg("edge_tts"):
        raise HTTPException(status_code=503, detail="edge-tts is not installed on the server.")
    import edge_tts  # type: ignore

    pair = EDGE_TTS_VOICES.get(req.language, EDGE_TTS_VOICES["English"])
    voice = pair.get("female" if req.gender == "female" else "male", pair["male"])
    pct = int(round((req.rate - 1.0) * 100))
    rate_str = f"+{pct}%" if pct >= 0 else f"{pct}%"
    pitch_hz = int(round((req.pitch - 1.0) * 60))
    pitch_str = f"+{pitch_hz}Hz" if pitch_hz >= 0 else f"{pitch_hz}Hz"

    mid = f"tts_{uuid.uuid4().hex[:10]}"
    out_path = MEDIA_DIR / f"{mid}.mp3"
    comm = edge_tts.Communicate(req.text, voice=voice, rate=rate_str, pitch=pitch_str)
    await comm.save(str(out_path))
    return {
        "mediaId": mid,
        "voice": voice,
        "audioUrl": f"/api/v1/media/{mid}/file",
        "size": out_path.stat().st_size,
    }
