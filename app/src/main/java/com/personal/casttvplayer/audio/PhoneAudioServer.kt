package com.personal.casttvplayer.audio

import android.os.Build
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class PhoneAudioServer {
    private val running = AtomicBoolean(false)
    private val sampleRateHz = AtomicInteger(48_000)
    private val channelCount = AtomicInteger(2)

    private val frameQueue = LinkedBlockingQueue<ByteArray>(16)
    private var serverSocket: ServerSocket? = null
    private var activeClient: Socket? = null
    private var serverThread: Thread? = null
    private var beaconThread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        frameQueue.clear()

        serverThread = Thread(::runServerLoop, "PhoneAudioServer").apply {
            isDaemon = true
            start()
        }
        beaconThread = Thread(::runBeaconLoop, "PhoneAudioBeacon").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { activeClient?.close() }
        activeClient = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        frameQueue.clear()
        serverThread?.interrupt()
        beaconThread?.interrupt()
        serverThread = null
        beaconThread = null
    }

    fun onAudioFormat(sampleRate: Int, channels: Int) {
        if (sampleRate > 0) sampleRateHz.set(sampleRate)
        if (channels > 0) channelCount.set(channels)
    }

    fun offerPcm(buffer: ByteBuffer) {
        if (!running.get() || activeClient == null) return
        val remaining = buffer.remaining()
        if (remaining <= 0) return

        val copy = ByteArray(remaining)
        val pos = buffer.position()
        buffer.get(copy)
        buffer.position(pos)

        val stereo = PhoneAudioProtocol.toStereo16BitPcm(copy, channelCount.get())
        if (stereo.isEmpty()) return

        while (!frameQueue.offer(stereo)) {
            frameQueue.poll()
        }
    }

    private fun runServerLoop() {
        try {
            val server = ServerSocket(PhoneAudioProtocol.STREAM_PORT).apply {
                reuseAddress = true
            }
            serverSocket = server

            while (running.get()) {
                val client = server.accept()
                client.tcpNoDelay = true
                activeClient = client
                frameQueue.clear()

                try {
                    val out = DataOutputStream(client.getOutputStream())
                    out.writeInt(sampleRateHz.get())
                    out.writeInt(2)
                    out.flush()

                    while (running.get() && !client.isClosed) {
                        val chunk = frameQueue.poll(250, TimeUnit.MILLISECONDS) ?: continue
                        out.writeInt(chunk.size)
                        out.write(chunk)
                        out.flush()
                    }
                } catch (_: Exception) {
                    // Client disconnected
                } finally {
                    runCatching { client.close() }
                    if (activeClient === client) activeClient = null
                }
            }
        } catch (_: Exception) {
            // Stopped
        }
    }

    private fun runBeaconLoop() {
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val broadcastAddr = InetAddress.getByName("255.255.255.255")
                val payload = PhoneAudioProtocol.formatBeacon(Build.MODEL).toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(
                    payload,
                    payload.size,
                    broadcastAddr,
                    PhoneAudioProtocol.DISCOVERY_PORT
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
