export function renderWebCompanionHtml(releasesUrl: string): string {
	return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
<title>PureChord — Unprocessed Studio Audio & HD Video Call for Two</title>
<meta name="description" content="Private two-person studio-grade audio and HD video calling built for singing and acoustic guitar with zero noise suppression." />
<link rel="preconnect" href="https://fonts.googleapis.com" />
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
<link href="https://fonts.googleapis.com/css2?family=Instrument+Serif:ital@0;1&family=Plus+Jakarta+Sans:wght@400;500;600;700&family=JetBrains+Mono:wght@400;500&display=swap" rel="stylesheet" />
<style>
  :root {
    --bg: #12100e;
    --bg-elev: #1a1714;
    --bg-surface: #231f1b;
    --bg-hover: #2d2722;
    --border: rgba(246, 239, 229, 0.09);
    --border-strong: rgba(246, 239, 229, 0.16);
    --text: #f6f1ea;
    --text-muted: #a69b8f;
    --text-dim: #736a61;
    --amber: #e2a04f;
    --amber-soft: rgba(226, 160, 79, 0.14);
    --amber-press: #cf8c3c;
    --green: #4db87a;
    --green-soft: rgba(77, 184, 122, 0.14);
    --danger: #e05252;
    --danger-soft: rgba(224, 82, 82, 0.16);
    --radius-lg: 20px;
    --radius-md: 14px;
    --radius-sm: 10px;
    --font-sans: "Plus Jakarta Sans", -apple-system, BlinkMacSystemFont, sans-serif;
    --font-serif: "Instrument Serif", Georgia, serif;
    --font-mono: "JetBrains Mono", ui-monospace, monospace;
  }

  * { box-sizing: border-box; margin: 0; padding: 0; }
  html, body { height: 100%; background: var(--bg); color: var(--text); font-family: var(--font-sans); -webkit-font-smoothing: antialiased; }

  body {
    background-image:
      radial-gradient(900px 540px at 80% -10%, rgba(226, 160, 79, 0.09), transparent 60%),
      radial-gradient(700px 500px at 10% 110%, rgba(164, 107, 52, 0.07), transparent 60%);
    min-height: 100dvh;
    display: flex;
    flex-direction: column;
  }

  .shell {
    width: 100%;
    max-width: 980px;
    margin: 0 auto;
    padding: 24px 20px 36px;
    flex: 1;
    display: flex;
    flex-direction: column;
    gap: 24px;
  }

  header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    flex-wrap: wrap;
  }

  .brand {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  .brand-mark {
    width: 40px;
    height: 40px;
    border-radius: 12px;
    background: linear-gradient(145deg, #2a231c, #181410);
    border: 1px solid var(--border-strong);
    display: grid;
    place-items: center;
    box-shadow: 0 8px 24px rgba(0,0,0,0.35);
  }

  .brand-title {
    font-family: var(--font-serif);
    font-size: 26px;
    letter-spacing: -0.01em;
    line-height: 1;
  }

  .brand-sub {
    font-size: 12px;
    color: var(--text-muted);
    margin-top: 2px;
  }

  .apk-link {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 10px 16px;
    border-radius: 999px;
    background: var(--bg-surface);
    border: 1px solid var(--border-strong);
    color: var(--text);
    text-decoration: none;
    font-size: 13px;
    font-weight: 600;
    transition: background 150ms ease, transform 150ms ease;
  }
  .apk-link:hover { background: var(--bg-hover); transform: translateY(-1px); }

  main {
    flex: 1;
    display: grid;
    place-items: center;
  }

  .card {
    width: 100%;
    max-width: 520px;
    background: linear-gradient(180deg, rgba(35, 31, 27, 0.92), rgba(24, 21, 18, 0.96));
    border: 1px solid var(--border);
    border-radius: var(--radius-lg);
    padding: 28px;
    box-shadow: 0 24px 64px rgba(0,0,0,0.45);
  }

  h1 {
    font-family: var(--font-serif);
    font-size: clamp(32px, 5vw, 42px);
    font-weight: 400;
    letter-spacing: -0.015em;
    line-height: 1.08;
    margin-bottom: 10px;
  }

  .lead {
    color: var(--text-muted);
    font-size: 14px;
    line-height: 1.6;
    margin-bottom: 24px;
  }

  .field { margin-bottom: 16px; }
  label {
    display: block;
    font-size: 12px;
    font-weight: 600;
    letter-spacing: 0.04em;
    text-transform: uppercase;
    color: var(--text-muted);
    margin-bottom: 8px;
  }

  input, select {
    width: 100%;
    background: var(--bg);
    border: 1px solid var(--border-strong);
    color: var(--text);
    border-radius: var(--radius-sm);
    padding: 12px 14px;
    font-size: 15px;
    font-family: var(--font-sans);
    outline: none;
    transition: border-color 150ms ease;
  }
  input:focus, select:focus { border-color: var(--amber); }

  .row {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 12px;
  }

  .seg {
    display: grid;
    grid-template-columns: 1fr 1fr;
    background: var(--bg);
    border: 1px solid var(--border);
    border-radius: var(--radius-sm);
    padding: 4px;
    gap: 4px;
    margin-bottom: 18px;
  }

  .seg button {
    border: none;
    background: transparent;
    color: var(--text-muted);
    padding: 10px 12px;
    border-radius: 8px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    font-family: var(--font-sans);
    transition: background 150ms ease, color 150ms ease;
  }

  .seg button.active {
    background: var(--bg-surface);
    color: var(--text);
  }

  .btn-primary {
    width: 100%;
    margin-top: 8px;
    padding: 14px 18px;
    border: none;
    border-radius: var(--radius-md);
    background: var(--amber);
    color: #16120e;
    font-size: 15px;
    font-weight: 700;
    cursor: pointer;
    font-family: var(--font-sans);
    transition: background 150ms ease, transform 150ms ease;
  }
  .btn-primary:hover { background: #ebb066; transform: translateY(-1px); }
  .btn-primary:active { background: var(--amber-press); transform: translateY(0); }

  .tip {
    margin-top: 16px;
    padding: 12px 14px;
    border-radius: var(--radius-sm);
    background: var(--amber-soft);
    color: #f3d6af;
    font-size: 12.5px;
    line-height: 1.5;
  }

  /* Call Stage */
  #stage {
    display: none;
    width: 100%;
    flex-direction: column;
    gap: 16px;
  }

  .stage-top {
    display: flex;
    align-items: center;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 12px;
    padding: 14px 18px;
    border-radius: var(--radius-md);
    background: var(--bg-elev);
    border: 1px solid var(--border);
  }

  .status-group {
    display: flex;
    align-items: center;
    gap: 10px;
    font-size: 14px;
    font-weight: 600;
  }

  .dot {
    width: 9px;
    height: 9px;
    border-radius: 50%;
    background: var(--amber);
  }
  .dot.live { background: var(--green); }

  .telemetry {
    font-family: var(--font-mono);
    font-size: 12px;
    color: var(--text-muted);
  }

  .video-canvas {
    position: relative;
    width: 100%;
    aspect-ratio: 16 / 9;
    min-height: 320px;
    border-radius: var(--radius-lg);
    overflow: hidden;
    background: linear-gradient(160deg, #1b1714, #110f0d);
    border: 1px solid var(--border);
    display: grid;
    place-items: center;
  }

  #remoteVideo {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: none;
  }

  #localVideo {
    position: absolute;
    right: 16px;
    bottom: 16px;
    width: 160px;
    aspect-ratio: 16 / 10;
    object-fit: cover;
    border-radius: 12px;
    border: 1px solid var(--border-strong);
    background: #0d0b09;
    display: none;
    transform: scaleX(-1);
    box-shadow: 0 12px 30px rgba(0,0,0,0.5);
  }

  .audio-stage {
    text-align: center;
    padding: 28px;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 18px;
  }

  .meters {
    display: flex;
    gap: 28px;
    align-items: flex-end;
    justify-content: center;
  }

  .meter-col {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 8px;
  }

  .meter-bar {
    width: 16px;
    height: 112px;
    border-radius: 999px;
    background: rgba(246, 241, 234, 0.08);
    overflow: hidden;
    display: flex;
    align-items: flex-end;
  }

  .meter-fill {
    width: 100%;
    height: 4%;
    background: linear-gradient(180deg, var(--amber), #9c6628);
    border-radius: 999px;
    transition: height 60ms linear;
  }

  .meter-label {
    font-size: 12px;
    color: var(--text-muted);
    font-weight: 500;
  }

  .dock {
    display: flex;
    justify-content: center;
    align-items: center;
    flex-wrap: wrap;
    gap: 10px;
    padding: 12px;
    background: var(--bg-elev);
    border: 1px solid var(--border);
    border-radius: var(--radius-md);
  }

  .ctl {
    border: 1px solid var(--border-strong);
    background: var(--bg-surface);
    color: var(--text);
    padding: 11px 16px;
    border-radius: 999px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    font-family: var(--font-sans);
    transition: background 140ms ease;
  }
  .ctl:hover { background: var(--bg-hover); }
  .ctl.muted { background: var(--amber-soft); color: #f6c98e; border-color: rgba(226,160,79,0.35); }
  .ctl.hangup { background: var(--danger); border-color: transparent; color: #fff; }
  .ctl.hangup:hover { background: #c94444; }

  .gain-wrap {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    font-size: 12px;
    color: var(--text-muted);
    padding: 0 8px;
  }
  .gain-wrap input { width: 100px; padding: 0; accent-color: var(--amber); }

  @media (max-width: 600px) {
    .row { grid-template-columns: 1fr; }
    .card { padding: 22px 18px; }
    #localVideo { width: 112px; }
  }
</style>
</head>
<body>
  <div class="shell">
    <header>
      <div class="brand">
        <div class="brand-mark" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none">
            <path d="M4 12h2m3-5v10m4-13v16m4-11v6m3-3h0" stroke="#E2A04F" stroke-width="2" stroke-linecap="round"/>
          </svg>
        </div>
        <div>
          <div class="brand-title">PureChord</div>
          <div class="brand-sub">Raw Studio Audio · 2-Person Private Room</div>
        </div>
      </div>
      <a class="apk-link" id="downloadApkLink" href="${releasesUrl}" target="_blank" rel="noopener">
        Download Android APK
      </a>
    </header>

    <main>
      <section class="card" id="lobby">
        <h1>Hear the guitar, not an algorithm.</h1>
        <p class="lead">
          Direct two-person call built for acoustic instruments and vocals — auto noise reduction, echo gating, and dynamic compression turned off, streaming 48 kHz Opus Music up to 510 kbps.
        </p>

        <div class="seg" role="tablist" aria-label="Call type">
          <button id="modeVoiceBtn" class="active" type="button">Voice Studio (Max Audio)</button>
          <button id="modeVideoBtn" type="button">HD Video + Studio Audio</button>
        </div>

        <div class="field">
          <label for="roomInput">Private Room Passcode</label>
          <input id="roomInput" type="text" placeholder="e.g. midnight-acoustic" autocomplete="off" />
        </div>

        <div class="row">
          <div class="field">
            <label for="nameInput">Your Name</label>
            <input id="nameInput" type="text" placeholder="Guitarist / Listener" value="Web Companion" />
          </div>
          <div class="field">
            <label for="presetSelect">Audio Mode</label>
            <select id="presetSelect">
              <option value="studio_raw" selected>Studio Raw (All DSP Off)</option>
              <option value="acoustic_safe">Acoustic Safe (AEC Only)</option>
              <option value="voice_chat">Voice Chat (Standard)</option>
            </select>
          </div>
        </div>

        <div class="field">
          <label for="bitrateSelect">Opus Audio Bitrate</label>
          <select id="bitrateSelect">
            <option value="510000" selected>510 kbps — Maximum Studio (48 kHz Stereo)</option>
            <option value="320000">320 kbps — Transparent Music (48 kHz Stereo)</option>
            <option value="256000">256 kbps — High Fidelity (48 kHz Stereo)</option>
            <option value="128000">128 kbps — Low Data Music</option>
          </select>
        </div>

        <button class="btn-primary" id="joinBtn" type="button">Join Studio Session</button>

        <div class="tip">
          Wear wired headphones or earbuds in <strong>Studio Raw</strong> mode so the microphone captures pure guitar &amp; vocals with zero feedback. On Android, install the PureChord APK for OS-level <code>UNPROCESSED</code> microphone capture.
        </div>
      </section>

      <section id="stage" aria-live="polite">
        <div class="stage-top">
          <div class="status-group">
            <span class="dot" id="statusDot"></span>
            <span id="statusText">Connecting…</span>
          </div>
          <div class="telemetry" id="telemetryText">Opus 48 kHz · Waiting for peer</div>
        </div>

        <div class="video-canvas">
          <video id="remoteVideo" autoplay playsinline></video>
          <video id="localVideo" autoplay playsinline muted></video>
          <audio id="remoteAudio" autoplay playsinline></audio>
          <div class="audio-stage" id="audioStage">
            <div class="meters">
              <div class="meter-col">
                <div class="meter-bar"><div class="meter-fill" id="localMeter"></div></div>
                <span class="meter-label">Your Mic</span>
              </div>
              <div class="meter-col">
                <div class="meter-bar"><div class="meter-fill" id="remoteMeter"></div></div>
                <span class="meter-label" id="remoteNameLabel">Partner</span>
              </div>
            </div>
            <div class="brand-sub" id="stageHint">Waiting for the second person to enter the same room passcode…</div>
          </div>
        </div>

        <div class="dock">
          <button class="ctl" id="muteBtn" type="button">Mute Mic</button>
          <button class="ctl" id="camBtn" type="button">Enable Video</button>
          <div class="gain-wrap">
            <span>Volume</span>
            <input id="gainSlider" type="range" min="0" max="200" value="100" />
            <span id="gainVal">100%</span>
          </div>
          <button class="ctl hangup" id="leaveBtn" type="button">End Call</button>
        </div>
      </section>
    </main>
  </div>

<script>
(() => {
  const $ = (id) => document.getElementById(id);
  let wantVideo = false;
  let ws = null;
  let pc = null;
  let localStream = null;
  let polite = false;
  let makingOffer = false;
  let ignoreOffer = false;
  let micMuted = false;
  let pingTimer = null;
  let statsTimer = null;
  let audioCtx = null;
  let gainNode = null;
  let meterRaf = null;

  const savedRoom = localStorage.getItem("purechord_room") || "";
  if (savedRoom) $("roomInput").value = savedRoom;

  $("modeVoiceBtn").onclick = () => {
    wantVideo = false;
    $("modeVoiceBtn").classList.add("active");
    $("modeVideoBtn").classList.remove("active");
  };
  $("modeVideoBtn").onclick = () => {
    wantVideo = true;
    $("modeVideoBtn").classList.add("active");
    $("modeVoiceBtn").classList.remove("active");
  };

  async function hashRoom(passcode) {
    const clean = passcode.trim().toLowerCase();
    const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("purechord:v1:" + clean));
    return Array.from(new Uint8Array(buf)).map(b => b.toString(16).padStart(2, "0")).join("").slice(0, 32);
  }

  function tuneOpusSdp(sdp, bitrate, isRaw) {
    const lines = sdp.split("\\r\\n");
    let opusPt = null;
    for (const line of lines) {
      const m = line.match(/^a=rtpmap:(\\d+) opus\\/48000\\/2/i);
      if (m) { opusPt = m[1]; break; }
    }
    if (!opusPt) return sdp;

    const params = {
      minptime: "10",
      ptime: "20",
      stereo: "1",
      "sprop-stereo": "1",
      maxaveragebitrate: String(bitrate),
      maxplaybackrate: "48000",
      "sprop-maxcapturerate": "48000",
      useinbandfec: "1",
      usedtx: isRaw ? "0" : "1",
      cbr: isRaw ? "1" : "0",
    };

    let replaced = false;
    const out = lines.map((line) => {
      if (line.startsWith("a=fmtp:" + opusPt + " ")) {
        replaced = true;
        const fmtp = Object.entries(params).map(([k, v]) => k + "=" + v).join(";");
        return "a=fmtp:" + opusPt + " " + fmtp;
      }
      return line;
    });
    if (!replaced) {
      const idx = out.findIndex((l) => l.startsWith("a=rtpmap:" + opusPt + " "));
      if (idx !== -1) {
        const fmtp = Object.entries(params).map(([k, v]) => k + "=" + v).join(";");
        out.splice(idx + 1, 0, "a=fmtp:" + opusPt + " " + fmtp);
      }
    }
    return out.join("\\r\\n");
  }

  function sendSignal(payload) {
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify({ type: "signal", payload }));
    }
  }

  async function applyAudioPriority() {
    if (!pc) return;
    const bitrate = Number($("bitrateSelect").value);
    for (const sender of pc.getSenders()) {
      if (sender.track && sender.track.kind === "audio") {
        const p = sender.getParameters();
        if (!p.encodings || p.encodings.length === 0) p.encodings = [{}];
        p.encodings[0].maxBitrate = bitrate;
        p.encodings[0].priority = "high";
        try { await sender.setParameters(p); } catch {}
      }
    }
  }

  function setupMeters(stream) {
    try {
      audioCtx = new (window.AudioContext || window.webkitAudioContext)({ sampleRate: 48000 });
      const src = audioCtx.createMediaStreamSource(stream);
      const analyser = audioCtx.createAnalyser();
      analyser.fftSize = 256;
      src.connect(analyser);
      const data = new Uint8Array(analyser.frequencyBinCount);
      const tick = () => {
        analyser.getByteTimeDomainData(data);
        let peak = 0;
        for (let i = 0; i < data.length; i++) {
          const v = Math.abs(data[i] - 128) / 128;
          if (v > peak) peak = v;
        }
        $("localMeter").style.height = Math.max(4, Math.min(100, peak * 180)) + "%";
        meterRaf = requestAnimationFrame(tick);
      };
      tick();
    } catch {}
  }

  async function join() {
    const passcode = $("roomInput").value.trim();
    if (passcode.length < 4) {
      alert("Enter a room passcode (at least 4 characters) shared between the two of you.");
      return;
    }
    localStorage.setItem("purechord_room", passcode);

    const preset = $("presetSelect").value;
    const isRaw = preset !== "voice_chat";
    const bitrate = Number($("bitrateSelect").value);
    const audioConstraints = {
      channelCount: { ideal: 2 },
      sampleRate: { ideal: 48000 },
      sampleSize: { ideal: 16 },
      echoCancellation: preset !== "studio_raw",
      noiseSuppression: preset === "voice_chat",
      autoGainControl: preset === "voice_chat",
    };

    try {
      localStream = await navigator.mediaDevices.getUserMedia({
        audio: audioConstraints,
        video: wantVideo ? { width: { ideal: 1920 }, height: { ideal: 1080 }, frameRate: { ideal: 30 } } : false,
      });
    } catch (err) {
      alert("Could not access microphone/camera: " + err.message);
      return;
    }

    $("lobby").style.display = "none";
    $("stage").style.display = "flex";
    $("camBtn").textContent = wantVideo ? "Disable Video" : "Enable Video";

    if (wantVideo) {
      $("localVideo").srcObject = localStream;
      $("localVideo").style.display = "block";
    }
    setupMeters(localStream);

    const roomHash = await hashRoom(passcode);
    let iceServers = [{ urls: ["stun:stun.cloudflare.com:3478", "stun:stun.cloudflare.com:443", "stun:stun.l.google.com:19302"] }];
    try {
      const iceRes = await fetch("/api/ice-servers", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ roomHash }),
        signal: AbortSignal.timeout ? AbortSignal.timeout(5000) : undefined,
      });
      if (iceRes.ok) {
        const iceData = await iceRes.json();
        if (Array.isArray(iceData.iceServers) && iceData.iceServers.length > 0) {
          iceServers = iceData.iceServers;
        }
      }
    } catch {}

    pc = new RTCPeerConnection({ iceServers });
    for (const track of localStream.getTracks()) {
      pc.addTrack(track, localStream);
    }

    pc.onicecandidate = ({ candidate }) => {
      if (candidate) sendSignal({ kind: "candidate", candidate });
    };

    pc.onnegotiationneeded = async () => {
      try {
        makingOffer = true;
        const offer = await pc.createOffer();
        offer.sdp = tuneOpusSdp(offer.sdp, bitrate, isRaw);
        await pc.setLocalDescription(offer);
        sendSignal({ kind: "description", description: pc.localDescription });
        await applyAudioPriority();
      } catch (e) {
        console.error(e);
      } finally {
        makingOffer = false;
      }
    };

    pc.ontrack = (ev) => {
      const stream = ev.streams[0];
      if (ev.track.kind === "video") {
        $("remoteVideo").srcObject = stream;
        $("remoteVideo").style.display = "block";
        $("audioStage").style.display = "none";
        ev.track.onended = () => {
          $("remoteVideo").style.display = "none";
          $("audioStage").style.display = "flex";
        };
      } else {
        $("remoteAudio").srcObject = stream;
        $("remoteAudio").play().catch(() => {});
        try {
          if (audioCtx) {
            const rSrc = audioCtx.createMediaStreamSource(stream);
            gainNode = audioCtx.createGain();
            gainNode.gain.value = Number($("gainSlider").value) / 100;
            rSrc.connect(gainNode);
            gainNode.connect(audioCtx.destination);
            $("remoteAudio").muted = true;
          }
        } catch {}
      }
    };

    pc.onconnectionstatechange = () => {
      const st = pc.connectionState;
      if (st === "connected") {
        $("statusDot").classList.add("live");
        $("statusText").textContent = "Studio Live";
        $("stageHint").textContent = "Raw audio stream active — play away.";
      } else if (st === "disconnected" || st === "failed") {
        $("statusDot").classList.remove("live");
        $("statusText").textContent = "Reconnecting…";
        pc.restartIce();
      }
    };

    const proto = location.protocol === "https:" ? "wss:" : "ws:";
    const peerId = crypto.randomUUID();
    const name = encodeURIComponent($("nameInput").value.trim() || "Web Companion");
    ws = new WebSocket(proto + "//" + location.host + "/ws/room/" + roomHash + "?peerId=" + peerId + "&name=" + name);

    ws.onopen = () => {
      $("statusText").textContent = "Waiting for partner…";
      pingTimer = setInterval(() => {
        if (ws && ws.readyState === WebSocket.OPEN) ws.send("ping");
      }, 20000);
    };

    ws.onmessage = async (ev) => {
      if (ev.data === "pong") return;
      const msg = JSON.parse(ev.data);
      if (msg.type === "room-full") {
        alert(msg.message);
        leave();
        return;
      }
      if (msg.type === "welcome") {
        polite = msg.polite;
        if (msg.remoteName) $("remoteNameLabel").textContent = msg.remoteName;
      } else if (msg.type === "peer-joined") {
        if (msg.name) $("remoteNameLabel").textContent = msg.name;
        $("statusText").textContent = "Negotiating studio link…";
        if (msg.shouldInitiate) {
          try {
            makingOffer = true;
            const offer = await pc.createOffer();
            offer.sdp = tuneOpusSdp(offer.sdp, bitrate, isRaw);
            await pc.setLocalDescription(offer);
            sendSignal({ kind: "description", description: pc.localDescription });
            await applyAudioPriority();
          } finally {
            makingOffer = false;
          }
        }
      } else if (msg.type === "peer-left") {
        $("statusDot").classList.remove("live");
        $("statusText").textContent = "Partner left · Waiting…";
        $("remoteVideo").style.display = "none";
        $("audioStage").style.display = "flex";
      } else if (msg.type === "signal") {
        const p = msg.payload;
        if (p.kind === "description" && p.description) {
          const desc = p.description;
          const offerCollision = desc.type === "offer" && (makingOffer || pc.signalingState !== "stable");
          ignoreOffer = !polite && offerCollision;
          if (ignoreOffer) return;
          const tuned = { type: desc.type, sdp: tuneOpusSdp(desc.sdp, bitrate, isRaw) };
          await pc.setRemoteDescription(tuned);
          if (desc.type === "offer") {
            const answer = await pc.createAnswer();
            answer.sdp = tuneOpusSdp(answer.sdp, bitrate, isRaw);
            await pc.setLocalDescription(answer);
            sendSignal({ kind: "description", description: pc.localDescription });
            await applyAudioPriority();
          }
        } else if (p.kind === "candidate" && p.candidate) {
          try {
            await pc.addIceCandidate(p.candidate);
          } catch (err) {
            if (!ignoreOffer) console.warn(err);
          }
        } else if (p.kind === "media-state") {
          if (p.videoEnabled === false) {
            $("remoteVideo").style.display = "none";
            $("audioStage").style.display = "flex";
          } else if (p.videoEnabled === true && $("remoteVideo").srcObject) {
            $("remoteVideo").style.display = "block";
            $("audioStage").style.display = "none";
          }
        }
      }
    };

    let lastBytes = 0;
    let lastTs = 0;
    statsTimer = setInterval(async () => {
      if (!pc) return;
      const stats = await pc.getStats();
      let kbps = 0, rtt = null, remoteLevel = 0, path = "P2P";
      stats.forEach((r) => {
        if (r.type === "outbound-rtp" && r.kind === "audio") {
          if (lastTs > 0 && r.timestamp > lastTs) {
            kbps = Math.round(((r.bytesSent - lastBytes) * 8) / (r.timestamp - lastTs));
          }
          lastBytes = r.bytesSent;
          lastTs = r.timestamp;
        }
        if (r.type === "inbound-rtp" && r.kind === "audio" && typeof r.audioLevel === "number") {
          remoteLevel = r.audioLevel;
        }
        if (r.type === "candidate-pair" && r.state === "succeeded" && r.nominated) {
          if (typeof r.currentRoundTripTime === "number") rtt = Math.round(r.currentRoundTripTime * 1000);
          const local = stats.get(r.localCandidateId);
          if (local && local.candidateType === "relay") path = "CF TURN";
        }
      });
      $("remoteMeter").style.height = Math.max(4, Math.min(100, remoteLevel * 180)) + "%";
      $("telemetryText").textContent =
        "Opus 48 kHz · " + (kbps || "—") + " kbps" + (rtt !== null ? " · " + rtt + " ms" : "") + " · " + path;
    }, 1000);
  }

  function leave() {
    clearInterval(pingTimer);
    clearInterval(statsTimer);
    if (meterRaf) cancelAnimationFrame(meterRaf);
    if (ws) { try { ws.close(); } catch {} ws = null; }
    if (pc) { try { pc.close(); } catch {} pc = null; }
    if (localStream) { localStream.getTracks().forEach(t => t.stop()); localStream = null; }
    if (audioCtx) { try { audioCtx.close(); } catch {} audioCtx = null; }
    $("stage").style.display = "none";
    $("lobby").style.display = "block";
    $("remoteVideo").style.display = "none";
    $("localVideo").style.display = "none";
    $("audioStage").style.display = "flex";
    $("statusDot").classList.remove("live");
  }

  $("joinBtn").onclick = join;
  $("leaveBtn").onclick = leave;
  $("muteBtn").onclick = () => {
    if (!localStream) return;
    micMuted = !micMuted;
    localStream.getAudioTracks().forEach(t => { t.enabled = !micMuted; });
    $("muteBtn").textContent = micMuted ? "Unmute Mic" : "Mute Mic";
    $("muteBtn").classList.toggle("muted", micMuted);
    sendSignal({ kind: "media-state", micMuted, videoEnabled: localStream.getVideoTracks().length > 0 });
  };
  $("camBtn").onclick = async () => {
    if (!pc || !localStream) return;
    const existing = localStream.getVideoTracks()[0];
    if (existing) {
      existing.stop();
      localStream.removeTrack(existing);
      const sender = pc.getSenders().find(s => s.track === existing);
      if (sender) pc.removeTrack(sender);
      $("localVideo").style.display = "none";
      $("camBtn").textContent = "Enable Video";
      sendSignal({ kind: "media-state", micMuted, videoEnabled: false });
    } else {
      const vStream = await navigator.mediaDevices.getUserMedia({ video: { width: { ideal: 1920 }, height: { ideal: 1080 }, frameRate: { ideal: 30 } } });
      const vTrack = vStream.getVideoTracks()[0];
      localStream.addTrack(vTrack);
      pc.addTrack(vTrack, localStream);
      $("localVideo").srcObject = localStream;
      $("localVideo").style.display = "block";
      $("camBtn").textContent = "Disable Video";
      sendSignal({ kind: "media-state", micMuted, videoEnabled: true });
    }
  };
  $("gainSlider").oninput = (e) => {
    const val = Number(e.target.value);
    $("gainVal").textContent = val + "%";
    if (gainNode) gainNode.gain.value = val / 100;
  };
})();
</script>
</body>
</html>`;
}
