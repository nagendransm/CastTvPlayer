package com.personal.casttvplayer.cast

import android.os.Build
import android.util.Log
import com.personal.casttvplayer.model.CastRequest
import com.personal.casttvplayer.model.MediaTrack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean

data class DiscoveredCastTv(
    val host: String,
    val name: String,
    val port: Int
)

sealed interface RemoteControlCommand {
    data object TogglePlayPause : RemoteControlCommand
    data class SeekBy(val deltaMs: Long) : RemoteControlCommand
    data class SeekTo(val positionMs: Long) : RemoteControlCommand
    data class SelectAudioTrack(val trackId: Int) : RemoteControlCommand
    data object TogglePhoneAudio : RemoteControlCommand
    data class SetPhoneAudio(val enabled: Boolean) : RemoteControlCommand
    data class AdjustVolume(val delta: Int) : RemoteControlCommand
    data object ToggleMute : RemoteControlCommand
    data class SetNightMode(val enabled: Boolean) : RemoteControlCommand
}

data class TvRemoteStatus(
    val isPlaying: Boolean = false,
    val currentTimeMs: Long = 0L,
    val durationMs: Long = 0L,
    val title: String = "",
    val phoneAudioEnabled: Boolean = false,
    val audioTracks: List<MediaTrack> = emptyList(),
    val volume: Int = 100,
    val isMuted: Boolean = false,
    val nightModeEnabled: Boolean = false
)

object CastProtocol {
    const val CAST_DISCOVERY_PORT = 8992
    const val CAST_CONTROL_PORT = 8991
    const val MEDIA_HTTP_PORT = 8090
    const val BEACON_PREFIX = "CAST_TV"

    fun formatBeacon(name: String, port: Int = CAST_CONTROL_PORT): String {
        val safe = name.replace("|", " ").trim().ifBlank { "Android TV" }
        return "$BEACON_PREFIX|$safe|$port"
    }

    fun parseBeacon(raw: String, senderHost: String): DiscoveredCastTv? {
        val parts = raw.trim().split('|')
        if (parts.size < 3 || parts[0] != BEACON_PREFIX) return null
        val port = parts[2].toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return DiscoveredCastTv(
            host = senderHost,
            name = parts[1].ifBlank { senderHost },
            port = port
        )
    }

    fun formatCastJson(request: CastRequest): String {
        val sb = StringBuilder("{")
        sb.append("\"title\":\"").append(escapeJson(request.title)).append("\",")
        sb.append("\"videoUrl\":\"").append(escapeJson(request.videoUrl)).append("\",")
        if (!request.subtitleUrl.isNullOrBlank()) {
            sb.append("\"subtitleUrl\":\"").append(escapeJson(request.subtitleUrl)).append("\",")
        }
        sb.append("\"phoneAudio\":").append(request.phoneAudio).append(",")
        sb.append("\"startPositionMs\":").append(request.startPositionMs)
        sb.append("}")
        return sb.toString()
    }

    fun parseCastJson(json: String): CastRequest? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val videoUrl = extractJsonString(trimmed, "videoUrl")?.trim().orEmpty()
        if (videoUrl.isEmpty()) return null
        val title = extractJsonString(trimmed, "title")?.ifBlank { null } ?: "Phone Video"
        val sub = extractJsonString(trimmed, "subtitleUrl")?.trim()?.ifBlank { null }
        val phoneAudio = extractJsonBoolean(trimmed, "phoneAudio") ?: true
        val startPositionMs = (extractJsonLong(trimmed, "startPositionMs") ?: 0L).coerceAtLeast(0L)
        return CastRequest(
            title = title,
            videoUrl = videoUrl,
            subtitleUrl = sub,
            phoneAudio = phoneAudio,
            startPositionMs = startPositionMs
        )
    }

    fun formatControlJson(command: RemoteControlCommand): String = when (command) {
        RemoteControlCommand.TogglePlayPause -> """{"action":"togglePlayPause"}"""
        is RemoteControlCommand.SeekBy -> """{"action":"seekBy","valueMs":${command.deltaMs}}"""
        is RemoteControlCommand.SeekTo -> """{"action":"seekTo","valueMs":${command.positionMs}}"""
        is RemoteControlCommand.SelectAudioTrack -> """{"action":"selectAudioTrack","trackId":${command.trackId}}"""
        RemoteControlCommand.TogglePhoneAudio -> """{"action":"togglePhoneAudio"}"""
        is RemoteControlCommand.SetPhoneAudio -> """{"action":"setPhoneAudio","enabled":${command.enabled}}"""
        is RemoteControlCommand.AdjustVolume -> """{"action":"adjustVolume","delta":${command.delta}}"""
        RemoteControlCommand.ToggleMute -> """{"action":"toggleMute"}"""
        is RemoteControlCommand.SetNightMode -> """{"action":"setNightMode","enabled":${command.enabled}}"""
    }

    fun parseControlJson(json: String): RemoteControlCommand? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        return when (extractJsonString(trimmed, "action")) {
            "togglePlayPause" -> RemoteControlCommand.TogglePlayPause
            "seekBy" -> extractJsonLong(trimmed, "valueMs")?.let { RemoteControlCommand.SeekBy(it) }
            "seekTo" -> extractJsonLong(trimmed, "valueMs")?.let { RemoteControlCommand.SeekTo(it) }
            "selectAudioTrack" -> extractJsonLong(trimmed, "trackId")?.toInt()?.let { RemoteControlCommand.SelectAudioTrack(it) }
            "togglePhoneAudio" -> RemoteControlCommand.TogglePhoneAudio
            "setPhoneAudio" -> extractJsonBoolean(trimmed, "enabled")?.let { RemoteControlCommand.SetPhoneAudio(it) }
            "adjustVolume" -> extractJsonLong(trimmed, "delta")?.toInt()?.let { RemoteControlCommand.AdjustVolume(it) }
            "toggleMute" -> RemoteControlCommand.ToggleMute
            "setNightMode" -> extractJsonBoolean(trimmed, "enabled")?.let { RemoteControlCommand.SetNightMode(it) }
            else -> null
        }
    }

    fun formatStatusJson(status: TvRemoteStatus): String {
        val tracksJson = status.audioTracks.joinToString(",") { t ->
            """{"id":${t.id},"name":"${escapeJson(t.name)}","isSelected":${t.isSelected}}"""
        }
        return buildString {
            append("{")
            append("\"isPlaying\":").append(status.isPlaying).append(",")
            append("\"currentTimeMs\":").append(status.currentTimeMs).append(",")
            append("\"durationMs\":").append(status.durationMs).append(",")
            append("\"title\":\"").append(escapeJson(status.title)).append("\",")
            append("\"phoneAudioEnabled\":").append(status.phoneAudioEnabled).append(",")
            append("\"volume\":").append(status.volume).append(",")
            append("\"isMuted\":").append(status.isMuted).append(",")
            append("\"nightModeEnabled\":").append(status.nightModeEnabled).append(",")
            append("\"audioTracks\":[").append(tracksJson).append("]")
            append("}")
        }
    }

    fun parseStatusJson(json: String): TvRemoteStatus? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val isPlaying = extractJsonBoolean(trimmed, "isPlaying") ?: false
        val currentTimeMs = extractJsonLong(trimmed, "currentTimeMs") ?: 0L
        val durationMs = extractJsonLong(trimmed, "durationMs") ?: 0L
        val title = extractJsonString(trimmed, "title").orEmpty()
        val phoneAudioEnabled = extractJsonBoolean(trimmed, "phoneAudioEnabled") ?: false
        val volume = (extractJsonLong(trimmed, "volume")?.toInt() ?: 100).coerceIn(0, 100)
        val isMuted = extractJsonBoolean(trimmed, "isMuted") ?: false
        val nightModeEnabled = extractJsonBoolean(trimmed, "nightModeEnabled") ?: false

        val tracks = mutableListOf<MediaTrack>()
        val tracksBlock = Regex("\"audioTracks\"\\s*:\\s*\\[(.*)\\]").find(trimmed)?.groupValues?.get(1).orEmpty()
        val itemRegex = Regex("\\{([^\\{\\}]*)\\}")
        for (m in itemRegex.findAll(tracksBlock)) {
            val obj = "{${m.groupValues[1]}}"
            val id = extractJsonLong(obj, "id")?.toInt() ?: continue
            val name = extractJsonString(obj, "name") ?: "Audio $id"
            val selected = extractJsonBoolean(obj, "isSelected") ?: false
            tracks.add(MediaTrack(id = id, name = name, isSelected = selected))
        }

        return TvRemoteStatus(
            isPlaying = isPlaying,
            currentTimeMs = currentTimeMs,
            durationMs = durationMs,
            title = title,
            phoneAudioEnabled = phoneAudioEnabled,
            audioTracks = tracks,
            volume = volume,
            isMuted = isMuted,
            nightModeEnabled = nightModeEnabled
        )
    }

    /**
     * Parses "HH:MM:SS", "MM:SS", or seconds ("90") into milliseconds.
     */
    fun parseJumpTimeToMs(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        return try {
            when (parts.size) {
                1 -> {
                    val secs = parts[0].toLong()
                    if (secs < 0) null else secs * 1000L
                }
                2 -> {
                    val mins = parts[0].toLong()
                    val secs = parts[1].toLong()
                    if (mins < 0 || secs !in 0..59) null else (mins * 60L + secs) * 1000L
                }
                3 -> {
                    val hrs = parts[0].toLong()
                    val mins = parts[1].toLong()
                    val secs = parts[2].toLong()
                    if (hrs < 0 || mins !in 0..59 || secs !in 0..59) null
                    else (hrs * 3600L + mins * 60L + secs) * 1000L
                }
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun escapeJson(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
    }

    private fun extractJsonString(json: String, key: String): String? {
        val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        val match = regex.find(json) ?: return null
        return match.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\r", "\r")
    }

    private fun extractJsonBoolean(json: String, key: String): Boolean? {
        val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(true|false)")
        val match = regex.find(json) ?: return null
        return match.groupValues[1].toBooleanStrictOrNull()
    }

    private fun extractJsonLong(json: String, key: String): Long? {
        val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(-?\\d+)")
        val match = regex.find(json) ?: return null
        return match.groupValues[1].toLongOrNull()
    }
}

class TvCastReceiver(
    private val statusProvider: () -> TvRemoteStatus = { TvRemoteStatus() },
    private val onRemoteCommand: (RemoteControlCommand) -> Unit = {}
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var serverThread: Thread? = null
    private var beaconThread: Thread? = null

    private val _castRequests = MutableSharedFlow<CastRequest>(extraBufferCapacity = 4)
    val castRequests: SharedFlow<CastRequest> = _castRequests.asSharedFlow()

    fun start() {
        if (!running.compareAndSet(false, true)) return
        serverThread = Thread(::runServerLoop, "TvCastServer").apply {
            isDaemon = true
            start()
        }
        beaconThread = Thread(::runBeaconLoop, "TvCastBeacon").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverThread?.interrupt()
        beaconThread?.interrupt()
        serverThread = null
        beaconThread = null
    }

    private fun runServerLoop() {
        try {
            val server = ServerSocket(CastProtocol.CAST_CONTROL_PORT).apply {
                reuseAddress = true
            }
            serverSocket = server

            while (running.get()) {
                val client = server.accept()
                try {
                    val input = client.getInputStream()
                    val requestLine = readAsciiLine(input).orEmpty()
                    val parts = requestLine.split(' ')
                    val method = parts.getOrNull(0).orEmpty().uppercase()
                    val path = parts.getOrNull(1).orEmpty().substringBefore('?')

                    var contentLength = 0
                    while (true) {
                        val header = readAsciiLine(input) ?: break
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    val bodyStr = if (contentLength in 1..65536) {
                        val buf = ByteArray(contentLength)
                        var readTotal = 0
                        while (readTotal < contentLength) {
                            val n = input.read(buf, readTotal, contentLength - readTotal)
                            if (n <= 0) break
                            readTotal += n
                        }
                        String(buf, 0, readTotal, Charsets.UTF_8)
                    } else {
                        ""
                    }

                    val out = client.getOutputStream()
                    when {
                        method == "GET" && path == "/status" -> {
                            val json = CastProtocol.formatStatusJson(statusProvider())
                            val bytes = json.toByteArray(Charsets.UTF_8)
                            out.write(
                                ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                                    "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray()
                            )
                            out.write(bytes)
                        }
                        method == "POST" && path == "/control" -> {
                            val cmd = CastProtocol.parseControlJson(bodyStr)
                            if (cmd != null) {
                                onRemoteCommand(cmd)
                                out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".toByteArray())
                            } else {
                                out.write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            }
                        }
                        method == "POST" && path == "/cast" -> {
                            Log.d("CastTvResume", "TV raw /cast body=$bodyStr")
                            val castReq = CastProtocol.parseCastJson(bodyStr)
                            if (castReq != null) {
                                _castRequests.tryEmit(castReq)
                                out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".toByteArray())
                            } else {
                                out.write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            }
                        }
                        else -> {
                            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        }
                    }
                    out.flush()
                } catch (_: Exception) {
                    // Ignore malformed client
                } finally {
                    runCatching { client.close() }
                }
            }
        } catch (_: Exception) {
            // Stopped
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        return baos.toString("UTF-8")
    }

    private fun runBeaconLoop() {
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val addr = InetAddress.getByName("255.255.255.255")
                val payload = CastProtocol.formatBeacon(Build.MODEL).toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(
                    payload,
                    payload.size,
                    addr,
                    CastProtocol.CAST_DISCOVERY_PORT
                )
                while (running.get()) {
                    runCatching { socket.send(packet) }
                    Thread.sleep(1000L)
                }
            }
        } catch (_: Exception) {
            // Stopped
        }
    }
}
