"""
1. Extracts audio from source video
2. Generates Hindi TTS (MadhurNeural) overlay
3. Adds logo watermark (top corner) to video
4. Combines: muted video + Hindi TTS audio
"""
import asyncio, edge_tts, subprocess, os, sys
from PIL import Image

TMPDIR = os.environ.get("TMPDIR", "/data/user/0/ai.antigem/files/usr/tmp")
WKSP   = os.path.join(os.path.dirname(os.path.abspath(__file__)))

SRC_VID = os.path.join(WKSP, "vid_x", "vidssave.com Fable 5.2, Opus 5.5 & GPT-6.2 FREE_ This AI Coding App#shorts  #claude #claudecode #claudeai #freeai 720P.mp4")
SRC_IMG = os.path.join(WKSP, "img_x", "Gemini_Generated_Image_30943f0913621b78.png")
OUT_MP4 = os.path.join(WKSP, "out", "hindi_logo_output.mp4")
WAV_TTS = os.path.join(WKSP, "out", "hindi_tts.wav")
AUDIO   = os.path.join(WKSP, "out", "orig_audio.wav")
LOGO    = os.path.join(WKSP, "out", "logo_overlay.png")
VID_NOAUDIO = os.path.join(WKSP, "out", "vid_noaudio.mp4")
VID_LOGO    = os.path.join(WKSP, "out", "vid_logo.mp4")
VID_FINAL   = os.path.join(WKSP, "out", "vid_with_tts.mp4")

# ─── HINDI TTS TEXT ───────────────────────────────────────────────────────────
HINDI_SCRIPT = """
नमस्ते! मैं Claude हूँ — Anthropic का AI मॉडल।
आज मैं आपको बताऊंगा कि Claude Code कैसे काम करता है।
Claude Code एक powerful AI coding assistant है जो आपकी coding workflow को बदल देता है।
इसमें Latest Claude models — Fable 5.2, Opus 5.5 और GPT-6.2 FREE में available है।
चलिए शुरू करते हैं!
"""

# ─── 1. Prepare logo (resize + round-corner) ──────────────────────────────────
def prepare_logo():
    img = Image.open(SRC_IMG).convert("RGBA")
    # Resize to ~240px wide, keep aspect ratio
    w, h = img.size
    new_w = 240
    new_h = int(h * new_w / w)
    img = img.resize((new_w, new_h), Image.LANCZOS)

    # Save as PNG with alpha
    os.makedirs(os.path.dirname(LOGO), exist_ok=True)
    img.save(LOGO, "PNG")
    print(f"✓ Logo prepared: {new_w}x{new_h}")
    return new_w, new_h

# ─── 2. Extract original audio ───────────────────────────────────────────────
def extract_audio():
    result = subprocess.run([
        "ffmpeg", "-y", "-i", SRC_VID,
        "-vn", "-acodec", "pcm_s16le", "-ar", "44100", "-ac", "2", AUDIO
    ], capture_output=True, text=True)
    if result.returncode != 0:
        print("Audio extract error:", result.stderr[-300:])
        return False
    print(f"✓ Audio extracted: {AUDIO}")
    return True

# ─── 3. Get video duration ───────────────────────────────────────────────────
def get_duration(path):
    r = subprocess.run([
        "ffprobe", "-v", "error",
        "-show_entries", "format=duration",
        "-of", "default=noprint_wrappers=1:nokey=1", path
    ], capture_output=True, text=True)
    return float(r.stdout.strip())

# ─── 4. Generate Hindi TTS via edge-tts ─────────────────────────────────────
async def generate_tts():
    print("⏳ Generating Hindi TTS (MadhurNeural)...")
    try:
        await edge_tts.Communicate(
            HINDI_SCRIPT.strip(),
            voice="hi-IN-MadhurNeural",
        ).save(WAV_TTS)
        print(f"✓ Hindi TTS saved: {WAV_TTS}")
    except Exception as e:
        print(f"TTS error: {e}")
        raise

# ─── 5. Remove original audio from video ─────────────────────────────────────
def mute_video():
    result = subprocess.run([
        "ffmpeg", "-y", "-i", SRC_VID,
        "-c:v", "copy", "-an", VID_NOAUDIO
    ], capture_output=True, text=True)
    if result.returncode != 0:
        print("Mute error:", result.stderr[-300:])
        return False
    print("✓ Video muted (no audio)")
    return True

# ─── 6. Add logo overlay (top-right corner) ──────────────────────────────────
def add_logo_overlay():
    # Video: 720x1280 — logo top-right with padding
    logo_w, logo_h = prepare_logo()
    pad = 20
    # Position: right side
    x_pos = 720 - logo_w - pad  # right-aligned
    y_pos = pad                   # top padding

    # Scale logo down further (logo at ~20% of video width)
    scale_w = 180
    scale_h = int(logo_h * scale_w / logo_w)
    scaled_logo = os.path.join(WKSP, "out", "logo_scaled.png")
    img = Image.open(LOGO).convert("RGBA")
    img = img.resize((scale_w, scale_h), Image.LANCZOS)
    img.save(scaled_logo, "PNG")
    print(f"✓ Logo scaled to: {scale_w}x{scale_h}")

    result = subprocess.run([
        "ffmpeg", "-y",
        "-i", VID_NOAUDIO,
        "-i", scaled_logo,
        "-filter_complex",
        f"[1:v]format=rgba[logo_rgba];"
        f"[0:v][logo_rgba]overlay={x_pos}:{y_pos}",
        "-c:v", "libx264", "-preset", "fast", "-crf", "23",
        "-c:a", "aac", "-b:a", "128k",
        VID_LOGO
    ], capture_output=True, text=True)
    if result.returncode != 0:
        print("Logo overlay error:", result.stderr[-500:])
        return False
    print(f"✓ Logo overlay added → {VID_LOGO}")
    return True

# ─── 7. Combine: video with logo + Hindi TTS audio ──────────────────────────
def combine_tts_audio():
    dur = get_duration(WAV_TTS)
    result = subprocess.run([
        "ffmpeg", "-y",
        "-i", VID_LOGO,
        "-i", WAV_TTS,
        "-filter_complex",
        # Loop TTS to fill video duration
        f"aloop=loop=-1:size=2k,atrim=0:{dur+0.5},asetpts=0:PTS-STARTPTS,"
        f"volume=1.5[aout]",
        "-map", "0:v",
        "-map", "[aout]",
        "-c:v", "copy",
        "-c:a", "aac", "-b:a", "128k",
        "-shortest",
        VID_FINAL
    ], capture_output=True, text=True)
    if result.returncode != 0:
        print("Combine error:", result.stderr[-500:])
        return False
    print(f"✓ Final video with Hindi voice + logo: {VID_FINAL}")
    return True

# ─── 8. Make it more polished: replace audio properly ───────────────────────
def final_combine():
    """Use original video with logo + Hindi TTS, original audio reduced"""
    dur_vid = get_duration(VID_LOGO)
    dur_tts = get_duration(WAV_TTS)
    print(f"Video: {dur_vid:.1f}s | TTS: {dur_tts:.1f}s")

    # Convert TTS to aac for mixing
    TTS_AAC = os.path.join(WKSP, "out", "tts.aac")
    subprocess.run([
        "ffmpeg", "-y", "-i", WAV_TTS,
        "-acodec", "aac", "-b:a", "128k", "-ar", "44100",
        TTS_AAC
    ], capture_output=True)

    # Mix original audio (reduced) + Hindi TTS
    result = subprocess.run([
        "ffmpeg", "-y",
        "-i", VID_LOGO,
        "-i", TTS_AAC,
        "-filter_complex",
        f"[1:a]aloop=loop=-1:size=2k,atrim=0:{dur_vid},asetpts=0:PTS-STARTPTS,volume=1.5[tts];"
        f"[0:a]volume=0.05[bg];"
        f"[bg][tts]amix=inputs=2:duration=longest[aout]",
        "-map", "0:v",
        "-map", "[aout]",
        "-c:v", "copy",
        "-c:a", "aac", "-b:a", "128k",
        "-t", str(dur_vid),
        OUT_MP4
    ], capture_output=True, text=True)
    if result.returncode != 0:
        print("Final combine error:", result.stderr[-500:])
        return False

    size = os.path.getsize(OUT_MP4)
    print(f"✅ DONE! Output: {OUT_MP4} ({size/1024/1024:.1f} MB)")

# ─── MAIN ─────────────────────────────────────────────────────────────────────
def main():
    os.makedirs(os.path.join(WKSP, "out"), exist_ok=True)
    extract_audio()
    mute_video()
    prepare_logo()
    add_logo_overlay()
    asyncio.run(generate_tts())
    final_combine()

if __name__ == "__main__":
    main()
