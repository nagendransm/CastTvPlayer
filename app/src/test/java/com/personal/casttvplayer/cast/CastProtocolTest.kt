package com.personal.casttvplayer.cast

import com.personal.casttvplayer.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastProtocolTest {

    @Test
    fun `formats and parses cast TV discovery beacon`() {
        val raw = CastProtocol.formatBeacon("SMART TV", 8991)
        val parsed = CastProtocol.parseBeacon(raw, "10.42.24.241")
        assertNotNull(parsed)
        assertEquals("10.42.24.241", parsed!!.host)
        assertEquals("SMART TV", parsed.name)
        assertEquals(8991, parsed.port)
    }

    @Test
    fun `parses valid cast JSON payload`() {
        val json = """
            {
              "title": "Drones.mkv",
              "videoUrl": "http://10.42.24.100:8090/video",
              "subtitleUrl": "http://10.42.24.100:8090/subtitle",
              "phoneAudio": true,
              "startPositionMs": 185000
            }
        """.trimIndent()
        val req = CastProtocol.parseCastJson(json)
        assertNotNull(req)
        assertEquals("Drones.mkv", req!!.title)
        assertEquals("http://10.42.24.100:8090/video", req.videoUrl)
        assertEquals("http://10.42.24.100:8090/subtitle", req.subtitleUrl)
        assertTrue(req.phoneAudio)
        assertEquals(185_000L, req.startPositionMs)
    }

    @Test
    fun `returns null when videoUrl is missing`() {
        assertNull(CastProtocol.parseCastJson("""{"title":"NoVideo"}"""))
        assertNull(CastProtocol.parseCastJson("not-json"))
    }

    @Test
    fun `round-trips remote control commands`() {
        val seekBy = CastProtocol.parseControlJson(
            CastProtocol.formatControlJson(RemoteControlCommand.SeekBy(30_000L))
        ) as RemoteControlCommand.SeekBy
        assertEquals(30_000L, seekBy.deltaMs)

        val seekTo = CastProtocol.parseControlJson(
            CastProtocol.formatControlJson(RemoteControlCommand.SeekTo(2_700_000L))
        ) as RemoteControlCommand.SeekTo
        assertEquals(2_700_000L, seekTo.positionMs)

        val audio = CastProtocol.parseControlJson(
            CastProtocol.formatControlJson(RemoteControlCommand.SelectAudioTrack(2))
        ) as RemoteControlCommand.SelectAudioTrack
        assertEquals(2, audio.trackId)

        val setPhoneAudio = CastProtocol.parseControlJson(
            CastProtocol.formatControlJson(RemoteControlCommand.SetPhoneAudio(true))
        ) as RemoteControlCommand.SetPhoneAudio
        assertTrue(setPhoneAudio.enabled)
    }

    @Test
    fun `round-trips TV remote status with audio tracks`() {
        val original = TvRemoteStatus(
            isPlaying = true,
            currentTimeMs = 120_000L,
            durationMs = 5_400_000L,
            title = "Movie.mkv",
            phoneAudioEnabled = true,
            audioTracks = listOf(
                MediaTrack(1, "Tamil • DD+ 5.1", true),
                MediaTrack(2, "English • AAC", false)
            )
        )
        val parsed = CastProtocol.parseStatusJson(CastProtocol.formatStatusJson(original))
        assertNotNull(parsed)
        assertEquals(true, parsed!!.isPlaying)
        assertEquals(120_000L, parsed.currentTimeMs)
        assertEquals(5_400_000L, parsed.durationMs)
        assertEquals("Movie.mkv", parsed.title)
        assertEquals(2, parsed.audioTracks.size)
        assertEquals("Tamil • DD+ 5.1", parsed.audioTracks[0].name)
        assertTrue(parsed.audioTracks[0].isSelected)
    }

    @Test
    fun `parses jump time inputs in SS, MM_SS, and HH_MM_SS`() {
        assertEquals(90_000L, CastProtocol.parseJumpTimeToMs("90"))
        assertEquals(2_700_000L, CastProtocol.parseJumpTimeToMs("45:00"))
        assertEquals(4_350_000L, CastProtocol.parseJumpTimeToMs("1:12:30"))
        assertNull(CastProtocol.parseJumpTimeToMs("12:99"))
        assertNull(CastProtocol.parseJumpTimeToMs("abc"))
    }
}
