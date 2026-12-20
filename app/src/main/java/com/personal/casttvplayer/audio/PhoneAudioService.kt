package com.personal.casttvplayer.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

sealed interface PhoneAudioStatus {
    data object Idle : PhoneAudioStatus
    data class Connecting(val host: String) : PhoneAudioStatus
    data class Playing(val host: String, val sampleRate: Int) : PhoneAudioStatus
    data class Error(val message: String) : PhoneAudioStatus
}

class PhoneAudioService : Service() {

    companion object {
        private const val CHANNEL_ID = "phone_audio_channel"
        private const val NOTIFICATION_ID = 4041
        private const val ACTION_START = "com.personal.casttvplayer.action.START_PHONE_AUDIO"
        private const val ACTION_STOP = "com.personal.casttvplayer.action.STOP_PHONE_AUDIO"
        private const val EXTRA_HOST = "extra_host"
        private const val EXTRA_PORT = "extra_port"

        private val _status = MutableStateFlow<PhoneAudioStatus>(PhoneAudioStatus.Idle)
        val status: StateFlow<PhoneAudioStatus> = _status.asStateFlow()

        fun start(context: Context, host: String, port: Int = PhoneAudioProtocol.STREAM_PORT) {
            val intent = Intent(context, PhoneAudioService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_HOST, host)
                putExtra(EXTRA_PORT, port)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PhoneAudioService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private var activeSocket: Socket? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlayback()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val host = intent.getStringExtra(EXTRA_HOST).orEmpty()
                val port = intent.getIntExtra(EXTRA_PORT, PhoneAudioProtocol.STREAM_PORT)
                if (host.isBlank()) {
                    _status.value = PhoneAudioStatus.Error("Invalid TV address")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundNotification("Connecting to $host...")
                startPlayback(host, port)
            }
        }
        return START_REDELIVER_INTENT
    }

    private fun startForegroundNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TV Private Listening",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, PhoneAudioService::class.java).apply { action = ACTION_STOP },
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
            .setContentTitle("CastTV Player • Phone Audio")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentIntent(openAppIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Disconnect",
                    stopIntent
                ).build()
            )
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

    private fun startPlayback(host: String, port: Int) {
        stopPlayback()
        acquireLocks()
        running.set(true)
        _status.value = PhoneAudioStatus.Connecting(host)

        workerThread = Thread({
            var audioTrack: AudioTrack? = null
            try {
                // Retry briefly while TV opens its audio server after receiving cast
                var connectedSocket: Socket? = null
                var lastErr: Exception? = null
                for (attempt in 1..6) {
                    if (!running.get()) break
                    try {
                        connectedSocket = Socket().apply {
                            tcpNoDelay = true
                            connect(InetSocketAddress(host, port), 2000)
                        }
                        break
                    } catch (e: Exception) {
                        lastErr = e
                        Thread.sleep(400L)
                    }
                }
                val socket = connectedSocket ?: throw (lastErr ?: IllegalStateException("Unable to connect"))
                activeSocket = socket

                val input = DataInputStream(socket.getInputStream())
                val sampleRate = input.readInt().coerceIn(8000, 192000)
                val channels = input.readInt()
                val channelConfig = if (channels == 1) {
                    AudioFormat.CHANNEL_OUT_MONO
                } else {
                    AudioFormat.CHANNEL_OUT_STEREO
                }

                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    channelConfig,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val trackBuilder = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(channelConfig)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 4)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }
                audioTrack = trackBuilder.build().apply { play() }

                _status.value = PhoneAudioStatus.Playing(host, sampleRate)
                startForegroundNotification("Playing audio from $host")

                while (running.get() && !socket.isClosed) {
                    val len = input.readInt()
                    if (len <= 0 || len > 1_048_576) break
                    val buf = ByteArray(len)
                    input.readFully(buf)
                    audioTrack.write(buf, 0, len)
                }
            } catch (e: Exception) {
                if (running.get()) {
                    _status.value = PhoneAudioStatus.Error(e.message ?: "Connection closed")
                }
            } finally {
                running.set(false)
                runCatching { activeSocket?.close() }
                activeSocket = null
                runCatching {
                    audioTrack?.stop()
                    audioTrack?.release()
                }
                if (_status.value !is PhoneAudioStatus.Error) {
                    _status.value = PhoneAudioStatus.Idle
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }, "PhoneAudioClient").apply {
            isDaemon = true
            start()
        }
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CastTvPlayer::PhoneAudioWake")?.apply {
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
            wifiLock = wm?.createWifiLock(mode, "CastTvPlayer::PhoneAudioWifi")?.apply {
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

    private fun stopPlayback() {
        releaseLocks()
        running.set(false)
        runCatching { activeSocket?.close() }
        activeSocket = null
        workerThread?.interrupt()
        workerThread = null
        _status.value = PhoneAudioStatus.Idle
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }
}
