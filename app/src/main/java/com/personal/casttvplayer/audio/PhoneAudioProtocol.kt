package com.personal.casttvplayer.audio

import kotlin.math.roundToInt

data class TvAudioBeacon(
    val host: String,
    val deviceName: String,
    val port: Int
)

object PhoneAudioProtocol {
    const val DISCOVERY_PORT = 8990
    const val STREAM_PORT = 8989
    const val BEACON_PREFIX = "UPNP_AUD"

    fun formatBeacon(deviceName: String, port: Int = STREAM_PORT): String {
        val safeName = deviceName.replace("|", " ").trim().ifBlank { "Android TV" }
        return "$BEACON_PREFIX|$safeName|$port"
    }

    fun parseBeacon(raw: String, senderHost: String): TvAudioBeacon? {
        val parts = raw.trim().split('|')
        if (parts.size < 3 || parts[0] != BEACON_PREFIX) return null
        val port = parts[2].toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return TvAudioBeacon(
            host = senderHost,
            deviceName = parts[1].ifBlank { senderHost },
            port = port
        )
    }

    fun toStereo16BitPcm(pcm: ByteArray, channels: Int): ByteArray {
        if (channels == 2 || channels <= 0) return pcm
        val bytesPerFrame = channels * 2
        if (pcm.size < bytesPerFrame) return ByteArray(0)
        val frameCount = pcm.size / bytesPerFrame
        val out = ByteArray(frameCount * 4)

        for (f in 0 until frameCount) {
            val base = f * bytesPerFrame
            val outBase = f * 4
            val left: Int
            val right: Int

            when (channels) {
                1 -> {
                    val mono = readLeShort(pcm, base)
                    left = mono
                    right = mono
                }
                6 -> {
                    val fl = readLeShort(pcm, base)
                    val fr = readLeShort(pcm, base + 2)
                    val fc = readLeShort(pcm, base + 4)
                    val bl = readLeShort(pcm, base + 8)
                    val br = readLeShort(pcm, base + 10)
                    val centerAndRearL = (0.707f * fc + 0.707f * bl).roundToInt()
                    val centerAndRearR = (0.707f * fc + 0.707f * br).roundToInt()
                    left = (fl + centerAndRearL).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    right = (fr + centerAndRearR).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                }
                else -> {
                    left = readLeShort(pcm, base)
                    right = readLeShort(pcm, base + 2)
                }
            }

            out[outBase] = (left and 0xFF).toByte()
            out[outBase + 1] = ((left ushr 8) and 0xFF).toByte()
            out[outBase + 2] = (right and 0xFF).toByte()
            out[outBase + 3] = ((right ushr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun readLeShort(buf: ByteArray, offset: Int): Int {
        val lo = buf[offset].toInt() and 0xFF
        val hi = buf[offset + 1].toInt()
        return (hi shl 8) or lo
    }
}
