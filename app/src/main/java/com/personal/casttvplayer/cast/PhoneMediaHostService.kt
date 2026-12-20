package com.personal.casttvplayer.cast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class PhoneMediaHostService : Service() {

    companion object {
        private const val CHANNEL_ID = "phone_media_host_channel"
        private const val NOTIFICATION_ID = 4042
        private const val ACTION_START = "com.personal.casttvplayer.action.START_HOST"
        private const val ACTION_STOP = "com.personal.casttvplayer.action.STOP_HOST"
        private const val EXTRA_VIDEO_URI = "extra_video_uri"
        private const val EXTRA_SUB_URI = "extra_sub_uri"
        private const val EXTRA_TITLE = "extra_title"

        fun start(context: Context, videoUri: Uri, subtitleUri: Uri?, title: String) {
            val intent = Intent(context, PhoneMediaHostService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_VIDEO_URI, videoUri.toString())
                putExtra(EXTRA_SUB_URI, subtitleUri?.toString())
                putExtra(EXTRA_TITLE, title)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, PhoneMediaHostService::class.java).apply { action = ACTION_STOP }
            )
        }

        fun resolveLocalIpForTarget(targetIp: String): String? {
            return try {
                DatagramSocket().use { s ->
                    s.connect(InetAddress.getByName(targetIp), 8991)
                    s.localAddress?.hostAddress
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val clientPool = Executors.newCachedThreadPool()
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    @Volatile
    private var currentVideoUri: Uri? = null

    @Volatile
    private var currentSubUri: Uri? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServer()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val videoStr = intent.getStringExtra(EXTRA_VIDEO_URI).orEmpty()
                if (videoStr.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentVideoUri = Uri.parse(videoStr)
                currentSubUri = intent.getStringExtra(EXTRA_SUB_URI)?.let { Uri.parse(it) }
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Casting Video" }
                startForegroundNotification("Streaming: $title")
                ensureServerRunning()
            }
        }
        return START_REDELIVER_INTENT
    }

    private fun startForegroundNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Phone Media Host",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PhoneMediaHostService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, com.personal.casttvplayer.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("CastTV Player • Streaming to TV")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openAppIntent)
            .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureServerRunning() {
        acquireLocks()
        if (!running.compareAndSet(false, true)) return
        Thread({
            try {
                val server = ServerSocket(CastProtocol.MEDIA_HTTP_PORT).apply {
                    reuseAddress = true
                }
                serverSocket = server
                while (running.get()) {
                    val client = server.accept()
                    clientPool.execute { handleClient(client) }
                }
            } catch (_: Exception) {
                // Stopped
            }
        }, "PhoneMediaHttpServer").apply {
            isDaemon = true
            start()
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 30_000
            client.sendBufferSize = 256 * 1024
            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore('?')

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }

            val out = client.getOutputStream()
            val targetUri = when {
                path.startsWith("/subtitle") -> currentSubUri
                path.startsWith("/video") -> currentVideoUri
                else -> null
            }

            if (targetUri == null) {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                return
            }

            serveUri(targetUri, method == "HEAD", rangeHeader, out)
        } catch (_: Exception) {
            // Client closed early (normal during ExoPlayer seeking)
        } finally {
            runCatching { client.close() }
        }
    }

    private fun serveUri(uri: Uri, headOnly: Boolean, rangeHeader: String?, out: OutputStream) {
        val afd = contentResolver.openAssetFileDescriptor(uri, "r") ?: run {
            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush()
            return
        }

        afd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { fis ->
                val channelSize = runCatching { fis.channel.size() }.getOrDefault(-1L)
                val totalLength = when {
                    descriptor.length > 0L -> descriptor.length
                    descriptor.parcelFileDescriptor.statSize > 0L -> descriptor.parcelFileDescriptor.statSize
                    channelSize > 0L -> channelSize
                    else -> -1L
                }
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"

                val (start, end, isPartial) = parseRange(rangeHeader, totalLength)
                val contentLength = if (totalLength > 0 && end >= start) end - start + 1 else -1L

                val headers = buildString {
                    if (isPartial && totalLength > 0) {
                        append("HTTP/1.1 206 Partial Content\r\n")
                        append("Content-Range: bytes $start-$end/$totalLength\r\n")
                    } else {
                        append("HTTP/1.1 200 OK\r\n")
                    }
                    append("Content-Type: $mime\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    if (contentLength >= 0) {
                        append("Content-Length: $contentLength\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray(Charsets.UTF_8))
                if (headOnly) {
                    out.flush()
                    return
                }

                if (descriptor.startOffset + start > 0) {
                    fis.channel.position(descriptor.startOffset + start)
                }
                val buf = ByteArray(256 * 1024)
                var remaining = if (contentLength >= 0) contentLength else Long.MAX_VALUE
                while (remaining > 0 && running.get()) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val read = fis.read(buf, 0, toRead)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    remaining -= read
                }
                out.flush()
            }
        }
    }

    private fun parseRange(rangeHeader: String?, totalLength: Long): Triple<Long, Long, Boolean> {
        if (rangeHeader.isNullOrBlank() || totalLength <= 0 || !rangeHeader.startsWith("bytes=")) {
            return Triple(0L, (totalLength - 1).coerceAtLeast(0L), false)
        }
        val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return Triple(0L, totalLength - 1, false)
        val startPart = spec.substring(0, dash).trim()
        val endPart = spec.substring(dash + 1).trim()

        val start = if (startPart.isEmpty()) {
            val suffix = endPart.toLongOrNull() ?: 0L
            (totalLength - suffix).coerceAtLeast(0L)
        } else {
            startPart.toLongOrNull()?.coerceIn(0L, totalLength - 1) ?: 0L
        }
        val end = if (startPart.isEmpty() || endPart.isEmpty()) {
            totalLength - 1
        } else {
            endPart.toLongOrNull()?.coerceIn(start, totalLength - 1) ?: (totalLength - 1)
        }
        return Triple(start, end, true)
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CastTvPlayer::MediaHostWake")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(mode, "CastTvPlayer::MediaHostWifi")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
    }

    private fun stopServer() {
        releaseLocks()
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    override fun onDestroy() {
        stopServer()
        clientPool.shutdownNow()
        super.onDestroy()
    }
}
