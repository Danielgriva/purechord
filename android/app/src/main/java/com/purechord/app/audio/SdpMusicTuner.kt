package com.purechord.app.audio

import com.purechord.app.model.StudioSettings

/**
 * Optimizes WebRTC SDP offers and answers for fullband 48 kHz Opus Music transport.
 *
 * Key studio optimizations:
 * - Promotes opus/48000/2 to the first audio payload type.
 * - Sets maxaveragebitrate up to 510 kbps (RFC 6716 peak) and 48 kHz capture/playback.
 * - Disables DTX (usedtx=0) in Studio Raw and Acoustic Safe so quiet guitar decay and
 *   soft vocal phrasing are never gated to silence.
 * - Enables in-band FEC (useinbandfec=1) to protect music frames over mobile Wi-Fi/4G.
 * - Enables stereo + optional Constant Bitrate (cbr=1) for steady acoustic transparency.
 */
object SdpMusicTuner {

    private val opusRtpMapRegex = Regex("^a=rtpmap:(\\d+)\\s+opus/48000/2", RegexOption.IGNORE_CASE)

    fun tuneSdp(sdp: String, settings: StudioSettings): String {
        val rawLines = sdp.replace("\r\n", "\n").split("\n")
        val lines = rawLines.toMutableList()
        // Drop trailing empty line caused by final \r\n so we can re-join cleanly.
        val hadTrailingEmpty = lines.isNotEmpty() && lines.last().isEmpty()
        if (hadTrailingEmpty) {
            lines.removeAt(lines.lastIndex)
        }

        val opusPt = lines.firstNotNullOfOrNull { line ->
            opusRtpMapRegex.find(line)?.groupValues?.get(1)
        } ?: return sdp

        // 1. Move Opus to first codec slot in the m=audio line.
        val audioLineIdx = lines.indexOfFirst { it.startsWith("m=audio ") }
        if (audioLineIdx >= 0) {
            val parts = lines[audioLineIdx].split(" ").toMutableList()
            if (parts.size > 3 && parts.contains(opusPt)) {
                val header = parts.subList(0, 3)
                val codecs = parts.subList(3, parts.size).filter { it != opusPt }
                lines[audioLineIdx] = (header + listOf(opusPt) + codecs).joinToString(" ")
            }
        }

        // 2. Build studio Opus fmtp parameters.
        val stereoFlag = if (settings.stereoEnabled) "1" else "0"
        val dtxFlag = if (settings.audioPreset.disableDtx) "0" else "1"
        val cbrFlag = if (settings.constantBitrate && settings.audioPreset.disableDtx) "1" else "0"

        val desiredParams = linkedMapOf(
            "minptime" to "10",
            "ptime" to "20",
            "stereo" to stereoFlag,
            "sprop-stereo" to stereoFlag,
            "maxaveragebitrate" to settings.audioBitrate.bps.toString(),
            "maxplaybackrate" to "48000",
            "sprop-maxcapturerate" to "48000",
            "useinbandfec" to "1",
            "usedtx" to dtxFlag,
            "cbr" to cbrFlag,
        )

        val fmtpPrefix = "a=fmtp:$opusPt "
        val fmtpIdx = lines.indexOfFirst { it.startsWith(fmtpPrefix) }
        if (fmtpIdx >= 0) {
            val existingRaw = lines[fmtpIdx].removePrefix(fmtpPrefix)
            val merged = linkedMapOf<String, String>()
            existingRaw.split(";").forEach { token ->
                val trimmed = token.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    merged[trimmed.substring(0, eq).trim()] = trimmed.substring(eq + 1).trim()
                }
            }
            merged.putAll(desiredParams)
            lines[fmtpIdx] = fmtpPrefix + merged.entries.joinToString(";") { "${it.key}=${it.value}" }
        } else {
            val rtpMapIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPt ") }
            if (rtpMapIdx >= 0) {
                val fmtpLine = fmtpPrefix + desiredParams.entries.joinToString(";") { "${it.key}=${it.value}" }
                lines.add(rtpMapIdx + 1, fmtpLine)
            }
        }

        // 3. Remove any low SDP audio bandwidth cap if present inside the audio section.
        val audioEndIdx = lines.indexOfFirstIndexed(start = (audioLineIdx + 1).coerceAtLeast(0)) {
            it.startsWith("m=")
        }.let { if (it < 0) lines.size else it }

        if (audioLineIdx >= 0) {
            var i = audioEndIdx - 1
            while (i > audioLineIdx) {
                if (lines[i].startsWith("b=AS:") || lines[i].startsWith("b=TIAS:")) {
                    lines.removeAt(i)
                }
                i--
            }
        }

        val joined = lines.joinToString("\r\n")
        return if (hadTrailingEmpty) "$joined\r\n" else joined
    }

    private inline fun <T> List<T>.indexOfFirstIndexed(start: Int, predicate: (T) -> Boolean): Int {
        for (index in start until size) {
            if (predicate(this[index])) return index
        }
        return -1
    }
}
