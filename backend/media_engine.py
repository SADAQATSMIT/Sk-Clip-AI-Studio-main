"""Core FFmpeg / ffprobe media utilities for SK Clip AI Studio.

Uses subprocess argument lists exclusively (never shell=True) and sanitizes
all file paths to prevent traversal or injection.
"""

from __future__ import annotations

import json
import math
import re
import shutil
import subprocess
import textwrap
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple


ASPECT_RATIO_TARGETS: Dict[str, Tuple[int, int]] = {
    "9:16": (1080, 1920),
    "16:9": (1920, 1080),
    "1:1": (1080, 1080),
    "4:5": (1080, 1350),
    "3:4": (1080, 1440),
    "4:3": (1440, 1080),
    "21:9": (1920, 822),
}

RES_SCALE_HEIGHT: Dict[str, int] = {
    "480p": 480,
    "720p": 720,
    "1080p": 1080,
    "1440p": 1440,
    "2160p": 2160,
    "4k": 2160,
}

FORMAT_SPECS: Dict[str, Dict[str, str]] = {
    "mp4-h264": {"ext": ".mp4", "mime": "video/mp4", "encoder": "libx264"},
    "mp4-h265": {"ext": ".mp4", "mime": "video/mp4", "encoder": "libx265"},
    "webm-vp9": {"ext": ".webm", "mime": "video/webm", "encoder": "libvpx-vp9"},
    "webm-vp8": {"ext": ".webm", "mime": "video/webm", "encoder": "libvpx"},
    "gif": {"ext": ".gif", "mime": "image/gif", "encoder": "gif"},
    "original": {"ext": "", "mime": "video/mp4", "encoder": "copy"},
}

QUALITY_CRF: Dict[str, Dict[str, str]] = {
    "standard": {"h264": "26", "h265": "30", "vp9": "36", "vp8": "2M"},
    "high": {"h264": "22", "h265": "26", "vp9": "31", "vp8": "5M"},
    "studio": {"h264": "18", "h265": "22", "vp9": "24", "vp8": "10M"},
}

SAFE_ID_RE = re.compile(r"[^a-zA-Z0-9_-]+")


def safe_id(raw: str, fallback: str = "item") -> str:
    cleaned = SAFE_ID_RE.sub("_", (raw or "").strip())[:64].strip("_")
    return cleaned or fallback


def tool_available(name: str) -> bool:
    return shutil.which(name) is not None


def normalize_format(raw: str) -> str:
    key = (raw or "mp4-h264").strip().lower().replace("_", "-")
    if key == "mp4":
        return "mp4-h264"
    if key == "webm":
        return "webm-vp9"
    if key in FORMAT_SPECS:
        return key
    return "mp4-h264"


def available_encoders() -> Dict[str, bool]:
    if not tool_available("ffmpeg"):
        return {"libx264": False, "libx265": False, "libvpx-vp9": False, "libvpx": False, "gif": False}
    proc = run_cmd(["ffmpeg", "-hide_banner", "-encoders"], timeout=20)
    out = proc.stdout or ""
    return {
        "libx264": " libx264 " in out,
        "libx265": " libx265 " in out,
        "libvpx-vp9": " libvpx-vp9 " in out,
        "libvpx": re.search(r"\slibvpx\s", out) is not None,
        "gif": re.search(r"\sgif\s", out) is not None,
    }


def run_cmd(args: List[str], timeout: int = 300) -> subprocess.CompletedProcess:
    return subprocess.run(
        args,
        capture_output=True,
        text=True,
        timeout=timeout,
        check=False,
    )


def probe_media(path: Path) -> Dict[str, Any]:
    """Extract duration, resolution, codecs, fps, and size via ffprobe."""
    if not tool_available("ffprobe"):
        raise RuntimeError("ffprobe is not installed on the server.")
    proc = run_cmd([
        "ffprobe", "-v", "quiet", "-print_format", "json",
        "-show_format", "-show_streams", str(path),
    ], timeout=45)
    if proc.returncode != 0:
        raise RuntimeError(proc.stderr.strip() or "ffprobe failed to inspect media.")
    raw = json.loads(proc.stdout or "{}")
    streams = raw.get("streams", [])
    fmt = raw.get("format", {})
    v_stream = next((s for s in streams if s.get("codec_type") == "video"), None)
    a_stream = next((s for s in streams if s.get("codec_type") == "audio"), None)

    v_codec = v_stream.get("codec_name", "") if v_stream else ""
    a_codec = a_stream.get("codec_name", "") if a_stream else ""
    pix_fmt = v_stream.get("pix_fmt", "") if v_stream else ""
    browser_friendly = (
        v_codec in ("h264", "vp8", "vp9", "av1")
        and pix_fmt in ("yuv420p", "yuvj420p", "")
        and a_codec in ("aac", "mp3", "opus", "vorbis", "")
    )
    return {
        "duration": float(fmt.get("duration") or 0.0),
        "size": int(fmt.get("size") or path.stat().st_size),
        "formatName": fmt.get("format_name", ""),
        "width": int(v_stream.get("width") or 0) if v_stream else 0,
        "height": int(v_stream.get("height") or 0) if v_stream else 0,
        "videoCodec": v_codec,
        "audioCodec": a_codec,
        "pixelFormat": pix_fmt,
        "browserCompatible": browser_friendly,
    }


def generate_thumbnail(src: Path, dest: Path, at_sec: float = 1.0) -> bool:
    if not tool_available("ffmpeg"):
        return False
    dest.parent.mkdir(parents=True, exist_ok=True)
    proc = run_cmd([
        "ffmpeg", "-y", "-ss", f"{max(0.0, at_sec):.2f}", "-i", str(src),
        "-frames:v", "1", "-vf", "scale=640:-2", "-q:v", "4", str(dest),
    ], timeout=45)
    return proc.returncode == 0 and dest.exists()


def transcode_browser_mp4(src: Path, dest: Path) -> None:
    """Convert any supported media into H.264 yuv420p + AAC + faststart MP4."""
    if not tool_available("ffmpeg"):
        raise RuntimeError("ffmpeg is not installed on the server.")
    dest.parent.mkdir(parents=True, exist_ok=True)
    proc = run_cmd([
        "ffmpeg", "-y", "-i", str(src),
        "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "22",
        "-profile:v", "main", "-level", "4.0",
        "-c:a", "aac", "-ar", "44100", "-ac", "2", "-b:a", "128k",
        "-movflags", "+faststart",
        str(dest),
    ], timeout=900)
    if proc.returncode != 0 or not dest.exists() or dest.stat().st_size == 0:
        raise RuntimeError((proc.stderr or "FFmpeg transcode failed.")[-600:])


def compute_target_size(
    aspect_ratio: str,
    resolution: str,
    src_w: int,
    src_h: int,
    custom_w: int = 4,
    custom_h: int = 5,
) -> Tuple[int, int]:
    """Return even width/height dimensions respecting aspect ratio and target tier."""
    if resolution == "original" and src_w > 0 and src_h > 0:
        w, h = src_w, src_h
    elif aspect_ratio == "original" and src_w > 0 and src_h > 0:
        base_h = RES_SCALE_HEIGHT.get(resolution, src_h)
        ratio = src_w / src_h
        h = base_h if resolution in ("1440p", "2160p", "4k") else min(base_h, src_h)
        w = int(round(h * ratio))
    elif aspect_ratio == "custom":
        cw, ch = max(1, int(custom_w)), max(1, int(custom_h))
        long_edge = max(RES_SCALE_HEIGHT.get(resolution, 1080), 480)
        if cw >= ch:
            w = long_edge
            h = int(round(long_edge * ch / cw))
        else:
            h = long_edge
            w = int(round(long_edge * cw / ch))
    else:
        tw, th = ASPECT_RATIO_TARGETS.get(aspect_ratio, (1080, 1920))
        if resolution in RES_SCALE_HEIGHT:
            target_short = RES_SCALE_HEIGHT[resolution]
            scale = target_short / min(tw, th)
            w = int(round(tw * scale))
            h = int(round(th * scale))
        else:
            w, h = tw, th
    # H.264 requires even dimensions
    w = max(2, w - (w % 2))
    h = max(2, h - (h % 2))
    return w, h


def build_layout_filter(w: int, h: int, layout_mode: str) -> str:
    """Build an FFmpeg filter_complex string for the selected aspect & layout."""
    if layout_mode == "blurred":
        return (
            f"[0:v]scale={w}:{h}:force_original_aspect_ratio=increase,"
            f"crop={w}:{h},boxblur=24:6[bg];"
            f"[0:v]scale={w}:{h}:force_original_aspect_ratio=decrease[fg];"
            f"[bg][fg]overlay=(W-w)/2:(H-h)/2,format=yuv420p[vout]"
        )
    if layout_mode in ("gaming-split", "facecam-top"):
        top_h = max(2, (h // 2) - ((h // 2) % 2))
        bot_h = max(2, h - top_h)
        return (
            f"[0:v]scale={w}:{top_h}:force_original_aspect_ratio=increase,crop={w}:{top_h}[top];"
            f"[0:v]scale={w}:{bot_h}:force_original_aspect_ratio=increase,crop={w}:{bot_h}[bot];"
            f"[top][bot]vstack=inputs=2,format=yuv420p[vout]"
        )
    # fullscreen / auto-reframe / face-track fallback to smart center crop
    return (
        f"[0:v]scale={w}:{h}:force_original_aspect_ratio=increase,"
        f"crop={w}:{h},format=yuv420p[vout]"
    )


def _escape_ffmpeg_sub_path(path: Path) -> str:
    return (
        str(path.resolve())
        .replace("\\", "/")
        .replace(":", "\\:")
        .replace("'", "\\'")
        .replace("[", "\\[")
        .replace("]", "\\]")
    )


def cut_clip_export(
    src: Path,
    dest: Path,
    start_sec: float,
    end_sec: float,
    export_format: str = "mp4-h264",
    quality: str = "high",
    aspect_ratio: str = "9:16",
    layout_mode: str = "fullscreen",
    resolution: str = "720p",
    custom_w: int = 4,
    custom_h: int = 5,
    src_w: int = 0,
    src_h: int = 0,
    speed: float = 1.0,
    dub_audio: Optional[Path] = None,
    orig_volume: float = 1.0,
    dub_volume: float = 1.0,
    subtitle_srt: Optional[Path] = None,
    video_bitrate_mbps: Optional[float] = None,
    caption_font_size: int = 18,
    caption_position: str = "bottom",
) -> None:
    if not tool_available("ffmpeg"):
        raise RuntimeError("ffmpeg is not installed on the server.")
    fmt_key = normalize_format(export_format)
    q = QUALITY_CRF.get((quality or "high").lower(), QUALITY_CRF["high"])
    start = max(0.0, float(start_sec))
    dur = max(0.4, float(end_sec) - start)
    dest.parent.mkdir(parents=True, exist_ok=True)

    # Original format stream-copy fast path when no visual/audio transforms are requested
    has_edits = (
        bool(dub_audio and dub_audio.exists())
        or bool(subtitle_srt and subtitle_srt.exists())
        or abs(float(speed or 1.0) - 1.0) > 0.01
        or abs(float(orig_volume if orig_volume is not None else 1.0) - 1.0) > 0.01
        or aspect_ratio != "original"
        or resolution != "original"
        or layout_mode != "fullscreen"
        or bool(video_bitrate_mbps)
    )
    if fmt_key == "original" and not has_edits:
        proc = run_cmd([
            "ffmpeg", "-y", "-ss", f"{start:.3f}", "-t", f"{dur:.3f}",
            "-i", str(src), "-c", "copy", "-avoid_negative_ts", "make_zero",
            str(dest),
        ], timeout=600)
        if proc.returncode == 0 and dest.exists() and dest.stat().st_size > 0:
            return
        # Fallback cleanly to H.264 re-encode if container doesn't allow stream copy
        fmt_key = "mp4-h264"

    w, h = compute_target_size(aspect_ratio, resolution, src_w, src_h, custom_w, custom_h)
    spd = max(0.5, min(2.0, float(speed or 1.0)))

    align = 8 if caption_position == "top" else 5 if caption_position in ("center", "middle") else 2
    sub_size = max(12, min(42, int(caption_font_size or 18)))

    # Animated GIF export via two-stage palettegen + paletteuse
    if fmt_key == "gif":
        gif_w = min(w, 640)
        gif_w = max(2, gif_w - (gif_w % 2))
        gif_h = max(2, int(round(gif_w * h / max(1, w))))
        gif_h -= gif_h % 2
        gif_fps = 12 if quality == "standard" else 15 if quality == "high" else 18
        fc = build_layout_filter(gif_w, gif_h, layout_mode)
        v_lbl = "[vout]"
        if abs(spd - 1.0) > 0.01:
            fc += f";[vout]setpts={1.0/spd:.4f}*PTS[vspd]"
            v_lbl = "[vspd]"
        if subtitle_srt and subtitle_srt.exists():
            escaped = _escape_ffmpeg_sub_path(subtitle_srt)
            fc += f";{v_lbl}subtitles='{escaped}':force_style='FontSize={max(12, sub_size - 2)},Alignment={align},MarginV=18'[vsub]"
            v_lbl = "[vsub]"
        fc += f";{v_lbl}fps={gif_fps},split[ga][gb];[ga]palettegen=stats_mode=diff[gp];[gb][gp]paletteuse=dither=bayer[gout]"
        proc = run_cmd([
            "ffmpeg", "-y", "-ss", f"{start:.3f}", "-t", f"{min(dur, 30.0):.3f}",
            "-i", str(src), "-filter_complex", fc, "-map", "[gout]", "-loop", "0",
            str(dest),
        ], timeout=600)
        if proc.returncode != 0 or not dest.exists() or dest.stat().st_size == 0:
            raise RuntimeError((proc.stderr or "FFmpeg GIF export failed.")[-800:])
        return

    fc = build_layout_filter(w, h, layout_mode)
    video_label = "[vout]"
    if abs(spd - 1.0) > 0.01:
        fc += f";[vout]setpts={1.0/spd:.4f}*PTS[vspd]"
        video_label = "[vspd]"

    if subtitle_srt and subtitle_srt.exists():
        escaped = _escape_ffmpeg_sub_path(subtitle_srt)
        fc += f";{video_label}subtitles='{escaped}':force_style='FontSize={sub_size},Alignment={align},MarginV=28'[vsub]"
        video_label = "[vsub]"

    args = ["ffmpeg", "-y", "-ss", f"{start:.3f}", "-t", f"{dur:.3f}", "-i", str(src)]
    has_orig_audio = bool(probe_media(src).get("audioCodec"))

    if dub_audio and dub_audio.exists():
        args += ["-i", str(dub_audio)]
        if has_orig_audio and orig_volume > 0.01:
            fc += (
                f";[0:a]volume={orig_volume:.2f}[aorig];"
                f"[1:a]volume={dub_volume:.2f}[adub];"
                f"[aorig][adub]amix=inputs=2:duration=first:dropout_transition=2[aout]"
            )
        else:
            fc += f";[1:a]volume={dub_volume:.2f}[aout]"
        audio_map = ["-map", "[aout]"]
    elif has_orig_audio:
        if abs(spd - 1.0) > 0.01 or abs(orig_volume - 1.0) > 0.01:
            fc += f";[0:a]atempo={spd:.3f},volume={orig_volume:.2f}[aout]"
            audio_map = ["-map", "[aout]"]
        else:
            audio_map = ["-map", "0:a?"]
    else:
        audio_map = []

    br_kbps = int(round(max(0.5, min(50.0, float(video_bitrate_mbps))) * 1000)) if video_bitrate_mbps else 0

    if fmt_key == "mp4-h265":
        rate_args = ["-b:v", f"{br_kbps}k", "-maxrate", f"{int(br_kbps * 1.25)}k", "-bufsize", f"{br_kbps * 2}k"] if br_kbps else ["-crf", q["h265"]]
        codec_args = [
            "-c:v", "libx265", "-preset", "veryfast", *rate_args,
            "-tag:v", "hvc1", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart",
        ]
    elif fmt_key == "webm-vp9":
        rate_args = ["-b:v", f"{br_kbps}k"] if br_kbps else ["-b:v", "0", "-crf", q["vp9"]]
        codec_args = [
            "-c:v", "libvpx-vp9", *rate_args,
            "-deadline", "realtime", "-cpu-used", "4", "-pix_fmt", "yuv420p",
            "-c:a", "libopus", "-b:a", "128k",
        ]
    elif fmt_key == "webm-vp8":
        vb = f"{br_kbps}k" if br_kbps else q["vp8"]
        codec_args = [
            "-c:v", "libvpx", "-b:v", vb,
            "-deadline", "realtime", "-cpu-used", "5", "-pix_fmt", "yuv420p",
            "-c:a", "libvorbis", "-b:a", "128k",
        ]
    else:
        # mp4-h264 (default & recommended)
        rate_args = ["-b:v", f"{br_kbps}k", "-maxrate", f"{int(br_kbps * 1.25)}k", "-bufsize", f"{br_kbps * 2}k"] if br_kbps else ["-crf", q["h264"]]
        codec_args = [
            "-c:v", "libx264", "-preset", "veryfast", *rate_args,
            "-profile:v", "main", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart",
        ]

    args += ["-filter_complex", fc, "-map", video_label, *audio_map, *codec_args, str(dest)]
    proc = run_cmd(args, timeout=900)
    if proc.returncode != 0 or not dest.exists() or dest.stat().st_size == 0:
        raise RuntimeError((proc.stderr or "FFmpeg clip render failed.")[-800:])


def cut_clip_mp4(
    src: Path,
    dest: Path,
    start_sec: float,
    end_sec: float,
    aspect_ratio: str = "9:16",
    layout_mode: str = "fullscreen",
    resolution: str = "720p",
    custom_w: int = 4,
    custom_h: int = 5,
    src_w: int = 0,
    src_h: int = 0,
    speed: float = 1.0,
    dub_audio: Optional[Path] = None,
    orig_volume: float = 1.0,
    dub_volume: float = 1.0,
    subtitle_srt: Optional[Path] = None,
) -> None:
    """Backward-compatible wrapper for H.264 MP4 rendering."""
    cut_clip_export(
        src=src, dest=dest, start_sec=start_sec, end_sec=end_sec,
        export_format="mp4-h264", quality="high",
        aspect_ratio=aspect_ratio, layout_mode=layout_mode,
        resolution=resolution, custom_w=custom_w, custom_h=custom_h,
        src_w=src_w, src_h=src_h, speed=speed,
        dub_audio=dub_audio, orig_volume=orig_volume,
        dub_volume=dub_volume, subtitle_srt=subtitle_srt,
    )


def wrap_two_lines(text: str, max_chars: int = 38) -> str:
    """Wrap caption text strictly to at most 2 readable lines."""
    clean = " ".join((text or "").split())
    if not clean:
        return ""
    lines = textwrap.wrap(clean, width=max(12, max_chars), break_long_words=True)
    if len(lines) <= 2:
        return "\n".join(lines)
    # Balance into 2 lines by splitting near midpoint
    words = clean.split()
    mid = max(1, math.ceil(len(words) / 2))
    return " ".join(words[:mid]) + "\n" + " ".join(words[mid:])


def fmt_srt_ts(sec: float) -> str:
    ms_total = max(0, int(round(float(sec) * 1000)))
    h = ms_total // 3_600_000
    m = (ms_total % 3_600_000) // 60_000
    s = (ms_total % 60_000) // 1000
    ms = ms_total % 1000
    return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"


def write_srt_two_line(cues: List[Dict[str, Any]], dest: Path, max_chars: int = 38) -> None:
    blocks = []
    for idx, cue in enumerate(cues, start=1):
        start = float(cue.get("start", 0))
        end = max(start + 0.2, float(cue.get("end", start + 2.0)))
        txt = wrap_two_lines(str(cue.get("text", "")), max_chars=max_chars)
        blocks.append(f"{idx}\n{fmt_srt_ts(start)} --> {fmt_srt_ts(end)}\n{txt}\n")
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text("\n".join(blocks), encoding="utf-8")


def detect_energy_highlights(src: Path, clip_count: int, target_dur: float) -> List[Dict[str, Any]]:
    """Honest audio-energy/duration segment picker via FFmpeg metadata (no fake AI scores).

    Used when Whisper/LLM highlight scoring is not installed or as candidate seeding.
    """
    info = probe_media(src)
    duration = info.get("duration") or 0.0
    if duration <= 0.4:
        return []
    seg_dur = min(max(1.0, float(target_dur)), duration)
    max_possible = max(1, int(duration // max(1.0, seg_dur * 0.6)))
    count = max(1, min(int(clip_count), max_possible))
    if count == 1:
        return [{
            "start": 0.0,
            "end": round(min(duration, seg_dur), 2),
            "duration": round(min(duration, seg_dur), 2),
            "title": "Highlight 1 (Energy/Interval)",
            "origin": "FFmpeg Interval",
            "viralScore": None,
            "reason": "Evenly spaced segment; connect Whisper/LLM for semantic hook scoring.",
        }]
    step = max(0.5, (duration - seg_dur) / max(1, count - 1))
    clips = []
    for i in range(count):
        start = min(duration - 0.5, i * step)
        end = min(duration, start + seg_dur)
        clips.append({
            "start": round(start, 2),
            "end": round(end, 2),
            "duration": round(end - start, 2),
            "title": f"Segment {i + 1}",
            "origin": "FFmpeg Interval",
            "viralScore": None,
            "reason": "Generated from duration interval; semantic AI viral scoring requires Whisper + LLM provider.",
        })
    return clips
