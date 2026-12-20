package com.personal.casttvplayer.cast

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayHistoryCodecTest {

    @Test
    fun `encodes and decodes play history sorted by updatedAtMs descending`() {
        val entries = listOf(
            PlayHistoryEntry(
                title = "MovieA.mkv",
                videoUri = "content://media/1",
                subtitleUri = null,
                positionMs = 120_000L,
                durationMs = 3_600_000L,
                updatedAtMs = 1000L
            ),
            PlayHistoryEntry(
                title = "MovieB.mp4",
                videoUri = "content://media/2",
                subtitleUri = "content://media/3",
                positionMs = 450_000L,
                durationMs = 5_400_000L,
                updatedAtMs = 2000L
            )
        )

        val decoded = PlayHistoryCodec.decodeList(PlayHistoryCodec.encodeList(entries))
        assertEquals(2, decoded.size)
        assertEquals("MovieB.mp4", decoded[0].title)
        assertEquals("content://media/3", decoded[0].subtitleUri)
        assertEquals(450_000L, decoded[0].positionMs)
        assertEquals("MovieA.mkv", decoded[1].title)
        assertEquals(null, decoded[1].subtitleUri)
    }
}
