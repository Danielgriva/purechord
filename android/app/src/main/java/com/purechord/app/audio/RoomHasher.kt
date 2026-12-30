package com.purechord.app.audio

import java.security.MessageDigest
import java.security.SecureRandom

object RoomHasher {
    private val random = SecureRandom()
    private val wordsA = listOf("amber", "cedar", "maple", "velvet", "acoustic", "warm", "midnight", "golden")
    private val wordsB = listOf("chord", "string", "fret", "melody", "ballad", "strum", "harmony", "note")

    /**
     * Derives the same 32-char SHA-256 room hash used by the Web Companion so
     * Android and browser peers enter the exact same private studio without
     * ever transmitting the raw passcode in URLs or logs.
     */
    fun hashPasscode(passcode: String): String {
        val clean = passcode.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("purechord:v1:$clean".toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (i in 0 until 16) {
            sb.append(String.format("%02x", digest[i].toInt() and 0xFF))
        }
        return sb.toString()
    }

    fun generateFriendlyPasscode(): String {
        val a = wordsA[random.nextInt(wordsA.size)]
        val b = wordsB[random.nextInt(wordsB.size)]
        val num = 10 + random.nextInt(90)
        return "$a-$b-$num"
    }
}
