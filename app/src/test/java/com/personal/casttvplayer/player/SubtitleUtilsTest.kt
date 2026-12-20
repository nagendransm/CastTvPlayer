package com.personal.casttvplayer.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleUtilsTest {

    @Test
    fun `detects supported subtitle extensions`() {
        assertTrue(SubtitleUtils.isSupportedSubtitlePath("http://192.168.1.2/movie.srt"))
        assertTrue(SubtitleUtils.isSupportedSubtitlePath("http://192.168.1.2/movie.ASS?token=1"))
        assertFalse(SubtitleUtils.isSupportedSubtitlePath("http://192.168.1.2/movie.mkv"))
    }

    @Test
    fun `formats duration for short and long videos`() {
        assertEquals("00:00", SubtitleUtils.formatDuration(0L))
        assertEquals("05:09", SubtitleUtils.formatDuration(309_000L))
        assertEquals("1:02:03", SubtitleUtils.formatDuration(3_723_000L))
    }
}
