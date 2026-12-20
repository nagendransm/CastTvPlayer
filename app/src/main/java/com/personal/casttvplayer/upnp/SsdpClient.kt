package com.personal.casttvplayer.upnp

import android.content.Context
import android.net.wifi.WifiManager
import com.personal.casttvplayer.model.UpnpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

data class SsdpDiscoveryResult(
    val location: String,
    val searchTarget: String,
    val usn: String
)

object SsdpParser {
    fun parseResponse(raw: String): SsdpDiscoveryResult? {
        val lines = raw.split("\r\n", "\n")
        if (lines.isEmpty()) return null
        val statusLine = lines.first().trim()
        if (!statusLine.startsWith("HTTP/1.", ignoreCase = true) &&
            !statusLine.startsWith("NOTIFY", ignoreCase = true)
        ) {
            return null
        }

        var location: String? = null
        var st = ""
        var usn = ""

        for (i in 1 until lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty()) continue
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val key = line.substring(0, colonIdx).trim().uppercase()
            val value = line.substring(colonIdx + 1).trim()
            when (key) {
                "LOCATION" -> location = value
                "ST", "NT" -> if (st.isEmpty()) st = value
                "USN" -> usn = value
            }
        }

        val resolvedLocation = location?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: return null

        return SsdpDiscoveryResult(
            location = resolvedLocation,
            searchTarget = st,
            usn = usn
        )
    }
}

class SsdpClient(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val SSDP_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private val SEARCH_TARGETS = listOf(
            "urn:schemas-upnp-org:device:MediaServer:1",
            "urn:schemas-upnp-org:service:ContentDirectory:1"
        )
    }

    suspend fun discoverServers(timeoutMs: Long = 2500L): List<UpnpServer> =
        withContext(Dispatchers.IO) {
            val wifiManager =
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = wifiManager?.createMulticastLock("CastTvPlayerSsdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }

            val locations = linkedSetOf<String>()
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 400
                    val group = InetAddress.getByName(SSDP_ADDRESS)

                    for (st in SEARCH_TARGETS) {
                        val query = buildString {
                            append("M-SEARCH * HTTP/1.1\r\n")
                            append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
                            append("MAN: \"ssdp:discover\"\r\n")
                            append("MX: 2\r\n")
                            append("ST: $st\r\n")
                            append("\r\n")
                        }.toByteArray(Charsets.UTF_8)

                        val packet = DatagramPacket(query, query.size, group, SSDP_PORT)
                        socket.send(packet)
                    }

                    val buffer = ByteArray(4096)
                    val deadline = System.currentTimeMillis() + timeoutMs
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val response = DatagramPacket(buffer, buffer.size)
                            socket.receive(response)
                            val raw = String(response.data, 0, response.length, Charsets.UTF_8)
                            SsdpParser.parseResponse(raw)?.let { result ->
                                locations.add(result.location)
                            }
                        } catch (_: SocketTimeoutException) {
                            // Continue until overall deadline
                        }
                    }
                }
            } finally {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            }

            val servers = mutableListOf<UpnpServer>()
            val seenUdn = hashSetOf<String>()
            for (location in locations) {
                val server = fetchAndParseDevice(location)
                if (server != null && seenUdn.add(server.udn)) {
                    servers.add(server)
                }
            }
            servers.sortedBy { it.friendlyName.lowercase() }
        }

    private fun fetchAndParseDevice(locationUrl: String): UpnpServer? {
        return try {
            val request = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val xml = response.body?.string() ?: return null
                DeviceDescriptionParser.parse(xml, locationUrl)
            }
        } catch (_: Exception) {
            null
        }
    }
}
