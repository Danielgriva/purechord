# PureChord

**Private 2-person studio-grade audio & HD video calling built for singing and acoustic guitar — zero auto noise reduction, zero echo gating, fullband 48 kHz Opus Music up to 510 kbps.**

## Why Messenger & Discord Ruin Guitar + Singing

Standard call apps run Android's `VOICE_COMMUNICATION` pipeline, which forces hardware/software **Noise Suppression**, **Acoustic Echo Cancellation**, **Automatic Gain Control**, narrowband speech filtering, and low-bitrate voice Opus (~24–64 kbps). Acoustic guitar harmonics, sustained notes, and fingerpicking get treated as "background noise" and muted or compressed into mush.

## How PureChord Solves It

- **Raw OS-Level Mic Capture (`Studio Raw` mode)**:
  - Uses Android `MediaRecorder.AudioSource.UNPROCESSED` (raw mic ADC with zero OEM DSP when supported; falls back cleanly to wide-range `CAMCORDER` / `MIC`).
  - Disables **Hardware AEC**, **Hardware Noise Suppressor**, and all 10 WebRTC software AEC / NS / AGC / High-Pass Filter flags.
  - Uses `AudioManager.MODE_NORMAL` + `AudioAttributes.USAGE_MEDIA / CONTENT_TYPE_MUSIC` so playback runs through the full 48 kHz Hi-Fi media path (keeps Bluetooth headphones in crisp A2DP instead of muffled 8 kHz phone-call mode).
- **Maximum-Quality Opus Music Transport**:
  - Tunes WebRTC SDP & `RtpSender` parameters for **48 kHz Stereo Opus up to 510 kbps (RFC 6716 max)**, `usedtx=0` (quiet guitar decay never cuts out), `useinbandfec=1` (packet-loss protection over Wi-Fi/4G), `cbr=1`, and `bitratePriority = 4.0` so video never steals bandwidth from audio.
- **HD Hardware-Accelerated Video**:
  - Supports **1080p 30 fps** and **720p 60 fps** with hardware H.264 High Profile + VP8/VP9, seamless mid-call camera toggle, and front/back flip.
- **Private 2-Person Rooms + Global Relays**:
  - Powered by a lightweight **Cloudflare Worker + SQLite Durable Object** signaling server (`https://purechord.danielgriva.workers.dev`) enforcing a strict 2-peer room limit.
  - Uses direct P2P WebRTC whenever possible and automatically falls back to **Cloudflare Realtime TURN** (UDP/TCP/TLS 443) across restrictive mobile 4G/5G CGNAT networks.
  - Includes a built-in **Web Companion** at `https://purechord.danielgriva.workers.dev` so a partner on a laptop or iPhone can join the exact same private room.

## Quick Start (2 People)

1. **Direct 1-Tap APK Download (Android 8.0 – 16):**
   - [**Download PureChord-v1.2.0-release.apk**](https://github.com/Danielgriva/purechord/raw/apk/PureChord-v1.2.0-release.apk) (or visit the [Latest Release Page](https://github.com/Danielgriva/purechord/releases/latest)) on both Android phones and install it.
2. Both people enter the exact same **Private Room Passcode** (at least 4 characters).
3. Tap **Enter Voice Studio** or **Enter HD Video Studio**.
4. **Best Sound Tip**:
   - **Wearing wired earphones / earbuds?** Keep **Studio Raw** (default) — 100% unprocessed guitar + vocals.
   - **No earphones (using phone speaker)?** Switch to **Acoustic Safe** — keeps **Noise Reduction OFF** so the guitar still rings naturally while enabling gentle echo cancellation so sound doesn't loop back.
   - **Guitar sounds quiet on `UNPROCESSED`?** Open **Studio Mixer** mid-call to raise **Partner Volume Boost** (up to 300%) or switch mic source to **Camcorder** for higher raw gain.

## Project Layout

- `android/` — Native Kotlin + Jetpack Compose + Material 3 + WebRTC (`stream-webrtc-android`) Android app.
- `worker/` — Cloudflare Worker + SQLite Durable Object (`StudioRoom`) WebSocket Hibernation signaling + Cloudflare Realtime TURN credential endpoint + Web Companion UI.
