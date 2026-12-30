package com.purechord.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.purechord.app.model.HardwareCapabilities
import com.purechord.app.model.MicSourceOption
import com.purechord.app.model.StudioSettings

data class ResolvedAudioConfig(
    val audioSource: Int,
    val audioSourceLabel: String,
    val useStereoInput: Boolean,
    val useHardwareAec: Boolean,
    val useHardwareNs: Boolean,
    val audioAttributes: AudioAttributes,
    val useHiFiMediaMode: Boolean,
)

/**
 * Controls Android AudioManager mode, device routing, headphone detection, and
 * hardware mic probing so PureChord bypasses phone-call voice DSP in Studio Raw mode.
 */
class StudioAudioController(
    private val context: Context,
    private val onHardwareChanged: (HardwareCapabilities) -> Unit,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var focusRequest: AudioFocusRequest? = null
    private var deviceCallbackRegistered = false
    private var cachedStereoProbe: Boolean? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            onHardwareChanged(inspectCapabilities())
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            onHardwareChanged(inspectCapabilities())
        }
    }

    fun startMonitoring() {
        if (!deviceCallbackRegistered) {
            audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
            deviceCallbackRegistered = true
        }
        onHardwareChanged(inspectCapabilities())
    }

    fun stopMonitoring() {
        if (deviceCallbackRegistered) {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
            deviceCallbackRegistered = false
        }
    }

    fun isUnprocessedSupported(): Boolean {
        return audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    }

    fun inspectCapabilities(): HardwareCapabilities {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val preferredHeadphone = outputs.firstOrNull { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                -> true
                else -> false
            }
        }

        val outputName = when (preferredHeadphone?.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            -> "Wired Headphones"
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            -> "USB Audio Interface"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            -> "Bluetooth Hi-Fi (A2DP)"
            else -> "Phone Speaker"
        }

        return HardwareCapabilities(
            unprocessedSupported = isUnprocessedSupported(),
            stereoMicSupported = cachedStereoProbe ?: probeStereoMicSupport(),
            headphonesConnected = preferredHeadphone != null,
            connectedOutputName = outputName,
        )
    }

    fun resolveAudioConfig(settings: StudioSettings): ResolvedAudioConfig {
        val preset = settings.audioPreset
        val useHiFiMediaMode = preset.preferHiFiMediaPath && settings.hiFiMediaPlayback
        val unprocessedOk = isUnprocessedSupported()

        val (source, label) = when {
            preset == com.purechord.app.model.AudioPreset.VOICE_CHAT &&
                settings.micSource == MicSourceOption.AUTO_RAW ->
                MediaRecorder.AudioSource.VOICE_COMMUNICATION to "Voice Comm"
            settings.micSource == MicSourceOption.AUTO_RAW -> {
                if (unprocessedOk) {
                    MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED (Raw ADC)"
                } else {
                    MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER (Wide Music)"
                }
            }
            settings.micSource == MicSourceOption.UNPROCESSED -> {
                if (unprocessedOk) {
                    MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED (Raw ADC)"
                } else {
                    MediaRecorder.AudioSource.MIC to "MIC (Fallback)"
                }
            }
            else -> (settings.micSource.androidSource ?: MediaRecorder.AudioSource.MIC) to settings.micSource.label
        }

        val stereoOk = settings.stereoEnabled &&
            source != MediaRecorder.AudioSource.VOICE_COMMUNICATION &&
            probeStereoMicSupport(source)

        val attributes = if (useHiFiMediaMode) {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        } else {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }

        return ResolvedAudioConfig(
            audioSource = source,
            audioSourceLabel = label,
            useStereoInput = stereoOk,
            useHardwareAec = preset.useEchoCancellation,
            useHardwareNs = preset.useNoiseSuppression,
            audioAttributes = attributes,
            useHiFiMediaMode = useHiFiMediaMode,
        )
    }

    fun activateAudioSession(config: ResolvedAudioConfig, speakerInCommMode: Boolean) {
        previousAudioMode = audioManager.mode

        val focusAttr = config.audioAttributes
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(focusAttr)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = request
        audioManager.requestAudioFocus(request)

        if (config.useHiFiMediaMode) {
            // MODE_NORMAL avoids OEM phone-call voice DSP and keeps Bluetooth in A2DP 48 kHz Hi-Fi.
            audioManager.mode = AudioManager.MODE_NORMAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
        } else {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            applyCommunicationRouting(speakerInCommMode)
        }
        onHardwareChanged(inspectCapabilities())
    }

    fun applyCommunicationRouting(preferSpeaker: Boolean) {
        if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) return
        val caps = inspectCapabilities()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            val target = when {
                caps.headphonesConnected -> devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                preferSpeaker -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                else -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
            }
            if (target != null) {
                audioManager.setCommunicationDevice(target)
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = !caps.headphonesConnected && preferSpeaker
        }
    }

    fun deactivateAudioSession() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        }
        audioManager.mode = previousAudioMode
        onHardwareChanged(inspectCapabilities())
    }

    private fun probeStereoMicSupport(
        source: Int = MediaRecorder.AudioSource.MIC,
    ): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return false

        val minBuf = AudioRecord.getMinBufferSize(
            48_000,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            cachedStereoProbe = false
            return false
        }

        var testRecord: AudioRecord? = null
        return try {
            testRecord = AudioRecord(
                source,
                48_000,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            val ok = testRecord.state == AudioRecord.STATE_INITIALIZED
            cachedStereoProbe = ok
            ok
        } catch (_: Throwable) {
            cachedStereoProbe = false
            false
        } finally {
            try {
                testRecord?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
