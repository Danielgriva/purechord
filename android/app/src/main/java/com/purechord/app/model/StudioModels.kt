package com.purechord.app.model

import android.media.MediaRecorder

enum class AudioPreset(
    val title: String,
    val subtitle: String,
    val shortLabel: String,
    val useEchoCancellation: Boolean,
    val useNoiseSuppression: Boolean,
    val useAutoGainControl: Boolean,
    val useHighpassFilter: Boolean,
    val disableDtx: Boolean,
    val preferHiFiMediaPath: Boolean,
) {
    STUDIO_RAW(
        title = "Studio Raw",
        subtitle = "Zero noise reduction, zero AEC, zero AGC. Pure guitar & voice (wear earphones).",
        shortLabel = "Studio Raw",
        useEchoCancellation = false,
        useNoiseSuppression = false,
        useAutoGainControl = false,
        useHighpassFilter = false,
        disableDtx = true,
        preferHiFiMediaPath = true,
    ),
    ACOUSTIC_SAFE(
        title = "Acoustic Safe",
        subtitle = "Noise reduction OFF so guitar rings naturally; gentle echo cancel ON for speaker use.",
        shortLabel = "Acoustic Safe",
        useEchoCancellation = true,
        useNoiseSuppression = false,
        useAutoGainControl = false,
        useHighpassFilter = false,
        disableDtx = true,
        preferHiFiMediaPath = false,
    ),
    VOICE_CHAT(
        title = "Voice Chat",
        subtitle = "Standard speech cleanup (AEC + NS + AGC) for noisy rooms.",
        shortLabel = "Voice Chat",
        useEchoCancellation = true,
        useNoiseSuppression = true,
        useAutoGainControl = true,
        useHighpassFilter = true,
        disableDtx = false,
        preferHiFiMediaPath = false,
    ),
}

enum class AudioBitrate(
    val bps: Int,
    val kbps: Int,
    val label: String,
    val detail: String,
) {
    KBPS_510(510_000, 510, "510 kbps", "Maximum Studio (RFC 6716 Peak)"),
    KBPS_320(320_000, 320, "320 kbps", "Transparent Studio Music"),
    KBPS_256(256_000, 256, "256 kbps", "High-Fidelity Acoustic"),
    KBPS_128(128_000, 128, "128 kbps", "Low-Data Music Mode"),
}

enum class MicSourceOption(
    val label: String,
    val detail: String,
    val androidSource: Int?,
) {
    AUTO_RAW(
        label = "Auto Raw",
        detail = "UNPROCESSED when supported, else CAMCORDER/MIC",
        androidSource = null,
    ),
    UNPROCESSED(
        label = "Unprocessed",
        detail = "Flat raw ADC straight from mic capsule (best headroom)",
        androidSource = MediaRecorder.AudioSource.UNPROCESSED,
    ),
    CAMCORDER(
        label = "Camcorder",
        detail = "Wide-range music/video mic tuned by device (louder raw gain)",
        androidSource = MediaRecorder.AudioSource.CAMCORDER,
    ),
    MIC(
        label = "Raw Mic",
        detail = "General un-gated microphone input",
        androidSource = MediaRecorder.AudioSource.MIC,
    ),
    VOICE_COMMUNICATION(
        label = "Voice Comm",
        detail = "System voice-call mic path (enables OEM echo cancel)",
        androidSource = MediaRecorder.AudioSource.VOICE_COMMUNICATION,
    ),
}

enum class VideoQuality(
    val label: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val maxBitrateBps: Int,
    val preferSmoothFps: Boolean,
) {
    HD_1080P_30("1080p · 30 fps", 1920, 1080, 30, 3_500_000, false),
    SMOOTH_720P_60("720p · 60 fps", 1280, 720, 60, 3_000_000, true),
    BALANCED_720P_30("720p · 30 fps", 1280, 720, 30, 2_000_000, false),
    LOW_480P_30("480p · 30 fps", 854, 480, 30, 950_000, false),
}

data class StudioSettings(
    val audioPreset: AudioPreset = AudioPreset.STUDIO_RAW,
    val audioBitrate: AudioBitrate = AudioBitrate.KBPS_510,
    val stereoEnabled: Boolean = true,
    val constantBitrate: Boolean = true,
    val micSource: MicSourceOption = MicSourceOption.AUTO_RAW,
    val videoQuality: VideoQuality = VideoQuality.HD_1080P_30,
    val hiFiMediaPlayback: Boolean = true,
    val useSpeakerphoneInCommMode: Boolean = true,
)

enum class CallPhase {
    LOBBY,
    CONNECTING,
    WAITING_FOR_PARTNER,
    NEGOTIATING,
    CONNECTED,
    RECONNECTING,
    ERROR,
}

data class CallTelemetry(
    val audioSendKbps: Int = 0,
    val audioRecvKbps: Int = 0,
    val videoSendKbps: Int = 0,
    val videoRecvKbps: Int = 0,
    val videoResolution: String = "",
    val videoFps: Int = 0,
    val rttMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPct: Float = 0f,
    val audioCodec: String = "Opus 48 kHz",
    val connectionPath: String = "Direct P2P",
    val turnAvailable: Boolean = false,
)

data class HardwareCapabilities(
    val unprocessedSupported: Boolean = false,
    val stereoMicSupported: Boolean = false,
    val headphonesConnected: Boolean = false,
    val connectedOutputName: String = "Phone Speaker",
)

data class StudioCallState(
    val phase: CallPhase = CallPhase.LOBBY,
    val roomPasscode: String = "",
    val displayName: String = "Guitarist",
    val remoteName: String = "Partner",
    val startWithVideo: Boolean = false,
    val micMuted: Boolean = false,
    val videoEnabled: Boolean = false,
    val usingFrontCamera: Boolean = true,
    val remoteVideoActive: Boolean = false,
    val remoteMicMuted: Boolean = false,
    val localAudioLevel: Float = 0f,
    val localClipping: Boolean = false,
    val remoteAudioLevel: Float = 0f,
    val listenerGain: Float = 1.0f,
    val activeMicSourceLabel: String = "Auto Raw",
    val stereoInputActive: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val settings: StudioSettings = StudioSettings(),
    val hardware: HardwareCapabilities = HardwareCapabilities(),
    val telemetry: CallTelemetry = CallTelemetry(),
)
