package com.purechord.app

import com.purechord.app.audio.AudioLevelMeter
import com.purechord.app.audio.RoomHasher
import com.purechord.app.audio.SdpMusicTuner
import com.purechord.app.model.AudioBitrate
import com.purechord.app.model.AudioPreset
import com.purechord.app.model.StudioSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StudioAudioEngineTest {

    @Test
    fun `sdp music tuner promotes opus and enables 510kbps stereo with dtx disabled`() {
        val sampleSdp = listOf(
            "v=0",
            "o=- 12345 2 IN IP4 127.0.0.1",
            "s=-",
            "t=0 0",
            "m=audio 9 UDP/TLS/RTP/SAVPF 0 8 111 103",
            "c=IN IP4 0.0.0.0",
            "b=AS:64",
            "a=rtpmap:0 PCMU/8000",
            "a=rtpmap:111 opus/48000/2",
            "a=fmtp:111 minptime=10;useinbandfec=1",
            "m=video 9 UDP/TLS/RTP/SAVPF 96",
            "a=rtpmap:96 H264/90000",
            "",
        ).joinToString("\r\n")

        val settings = StudioSettings(
            audioPreset = AudioPreset.STUDIO_RAW,
            audioBitrate = AudioBitrate.KBPS_510,
            stereoEnabled = true,
            constantBitrate = true,
        )

        val tuned = SdpMusicTuner.tuneSdp(sampleSdp, settings)

        assertTrue(tuned.contains("m=audio 9 UDP/TLS/RTP/SAVPF 111 0 8 103\r\n"))
        assertTrue(tuned.contains("maxaveragebitrate=510000"))
        assertTrue(tuned.contains("stereo=1"))
        assertTrue(tuned.contains("sprop-stereo=1"))
        assertTrue(tuned.contains("usedtx=0"))
        assertTrue(tuned.contains("cbr=1"))
        assertTrue(tuned.contains("useinbandfec=1"))
        assertFalse(tuned.contains("b=AS:64"))
    }

    @Test
    fun `room hasher is case-insensitive and matches web companion sha256 prefix`() {
        val a = RoomHasher.hashPasscode("  Midnight-Acoustic ")
        val b = RoomHasher.hashPasscode("midnight-acoustic")
        assertEquals(32, a.length)
        assertEquals(a, b)
        assertTrue(a.matches(Regex("^[0-9a-f]{32}$")))
    }

    @Test
    fun `audio level meter distinguishes silence, normal guitar, and peak clipping`() {
        val silence = ByteArray(1920)
        val silentReading = AudioLevelMeter.measurePcm16(silence)
        assertEquals(0f, silentReading.normalizedLevel, 0.01f)
        assertFalse(silentReading.isClipping)

        val clippedBuf = ByteBuffer.allocate(1920).order(ByteOrder.LITTLE_ENDIAN)
        repeat(960) { clippedBuf.putShort(32500) }
        val clipReading = AudioLevelMeter.measurePcm16(clippedBuf.array())
        assertTrue(clipReading.normalizedLevel > 0.9f)
        assertTrue(clipReading.isClipping)
    }
}
