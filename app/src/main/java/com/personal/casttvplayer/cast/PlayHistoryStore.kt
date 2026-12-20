package com.personal.casttvplayer.cast

import android.content.Context
import java.util.Base64

data class PlayHistoryEntry(
    val title: String,
    val videoUri: String,
    val subtitleUri: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

object PlayHistoryCodec {
    private const val FIELD_SEP = "|"
    private const val ROW_SEP = "\n"

    private fun b64Encode(value: String): String {
        return Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
    }

    private fun b64Decode(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
    }

    fun encodeList(entries: List<PlayHistoryEntry>): String {
        return entries.joinToString(ROW_SEP) { e ->
            listOf(
                b64Encode(e.title),
                b64Encode(e.videoUri),
                b64Encode(e.subtitleUri.orEmpty()),
                e.positionMs.toString(),
                e.durationMs.toString(),
                e.updatedAtMs.toString()
            ).joinToString(FIELD_SEP)
        }
    }

    fun decodeList(raw: String): List<PlayHistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return raw.split(ROW_SEP).mapNotNull { row ->
            val parts = row.split(FIELD_SEP)
            if (parts.size < 6) return@mapNotNull null
            val title = runCatching { b64Decode(parts[0]) }.getOrNull().orEmpty()
            val videoUri = runCatching { b64Decode(parts[1]) }.getOrNull().orEmpty()
            if (title.isBlank() || videoUri.isBlank()) return@mapNotNull null
            val sub = runCatching { b64Decode(parts[2]) }.getOrNull()?.ifBlank { null }
            PlayHistoryEntry(
                title = title,
                videoUri = videoUri,
                subtitleUri = sub,
                positionMs = parts[3].toLongOrNull() ?: 0L,
                durationMs = parts[4].toLongOrNull() ?: 0L,
                updatedAtMs = parts[5].toLongOrNull() ?: 0L
            )
        }.sortedByDescending { it.updatedAtMs }
    }
}

class PlayHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("cast_history_prefs", Context.MODE_PRIVATE)

    fun loadAll(): List<PlayHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, "").orEmpty()
        return PlayHistoryCodec.decodeList(raw)
    }

    fun upsert(entry: PlayHistoryEntry): List<PlayHistoryEntry> {
        val current = loadAll().filterNot { it.title == entry.title }.toMutableList()
        current.add(0, entry)
        val trimmed = current.take(25)
        saveAll(trimmed)
        return trimmed
    }

    fun updateProgress(title: String, positionMs: Long, durationMs: Long): List<PlayHistoryEntry> {
        val current = loadAll().toMutableList()
        val idx = current.indexOfFirst { it.title == title }
        if (idx < 0) return current
        val existing = current[idx]
        if (durationMs > 0L && positionMs >= durationMs - 30_000L) {
            current[idx] = existing.copy(
                positionMs = 0L,
                durationMs = durationMs,
                updatedAtMs = System.currentTimeMillis()
            )
        } else if (positionMs > 1_000L) {
            current[idx] = existing.copy(
                positionMs = positionMs,
                durationMs = durationMs.coerceAtLeast(existing.durationMs),
                updatedAtMs = System.currentTimeMillis()
            )
        }
        val sorted = current.sortedByDescending { it.updatedAtMs }
        saveAll(sorted)
        return sorted
    }

    fun remove(title: String): List<PlayHistoryEntry> {
        val updated = loadAll().filterNot { it.title == title }
        saveAll(updated)
        return updated
    }

    private fun saveAll(entries: List<PlayHistoryEntry>) {
        prefs.edit().putString(KEY_HISTORY, PlayHistoryCodec.encodeList(entries)).apply()
    }

    companion object {
        private const val KEY_HISTORY = "history_entries"
    }
}
