package com.personal.casttvplayer.player

import java.util.Locale

object SubtitleUtils {

    private val SUPPORTED_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub", "smi")

    fun isSupportedSubtitlePath(pathOrUrl: String): Boolean {
        val clean = pathOrUrl.substringBefore('?').substringBefore('#')
        val ext = clean.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_EXTENSIONS
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }
}
