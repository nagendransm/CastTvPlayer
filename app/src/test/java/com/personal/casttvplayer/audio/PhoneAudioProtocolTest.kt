package com.personal.casttvplayer.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PhoneAudioProtocolTest {

    @Test
    fun `formats and parses TV audio discovery beacon`() {
        val raw = PhoneAudioProtocol.formatBeacon("Living Room TV", 8989)
        val parsed = PhoneAudioProtocol.parseBeacon(raw, "192.168.43.10")
        assertNotNull(parsed)
        assertEquals("192.168.43.10", parsed!!.host)
        assertEquals("Living Room TV", parsed.deviceName)
        assertEquals(8989, parsed.port)
    }

    @Test
    fun `rejects malformed beacon`() {
        assertNull(PhoneAudioProtocol.parseBeacon("OTHER|TV|8989", "192.168.1.5"))
        assertNull(PhoneAudioProtocol.parseBeacon("UPNP_AUD|TV|notaport", "192.168.1.5"))
    }

    @Test
    fun `downmixes 5_1 PCM to stereo`() {
        val inBuf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(10000)
            putShort(5000)
            putShort(10000)
            putShort(0)
            putShort(1000)
            putShort(2000)
        }.array()

        val stereo = PhoneAudioProtocol.toStereo16BitPcm(inBuf, 6)
        assertEquals(4, stereo.size)

        val outBuf = ByteBuffer.wrap(stereo).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(17777, outBuf.short.toInt())
        assertEquals(13484, outBuf.short.toInt())
    }
}
