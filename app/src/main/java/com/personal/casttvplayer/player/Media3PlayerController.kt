package com.personal.casttvplayer.player

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.personal.casttvplayer.audio.PhoneAudioServer
import com.personal.casttvplayer.cast.RemoteControlCommand
import com.personal.casttvplayer.cast.TvRemoteStatus
import com.personal.casttvplayer.model.AspectRatioMode
import com.personal.casttvplayer.model.MediaTrack
import com.personal.casttvplayer.model.PlaybackProgress
import com.personal.casttvplayer.model.PlayerUiState
import com.personal.casttvplayer.model.SubtitleBackground
import com.personal.casttvplayer.model.SubtitleSize
import com.personal.casttvplayer.model.UpnpItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp

@OptIn(UnstableApi::class)
class Media3PlayerController(
    private val context: Context
) {
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var positionJob: Job? = null
    private var isOsdVisible = true

    private var exoPlayer: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var currentItem: UpnpItem.VideoItem? = null
    private val customSubtitleUris = mutableListOf<Uri>()
    private var autoRetryCount = 0
    private var pendingStartPositionMs = 0L
    private val phoneAudioServer = PhoneAudioServer()
    private val nightModeAudioProcessor = NightModeAudioProcessor()
    private val teeAudioProcessor = TeeAudioProcessor(
        object : TeeAudioProcessor.AudioBufferSink {
            override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
                phoneAudioServer.onAudioFormat(sampleRateHz, channelCount)
            }

            override fun handleBuffer(buffer: ByteBuffer) {
                phoneAudioServer.offerPcm(buffer)
            }
        }
    )

    private data class TrackRef(
        val id: Int,
        val group: Tracks.Group,
        val trackIndex: Int
    )

    private var audioTrackRefs: List<TrackRef> = emptyList()
    private var subtitleTrackRefs: List<TrackRef> = emptyList()

    fun attachAndPlay(
        view: PlayerView,
        item: UpnpItem.VideoItem,
        startWithPhoneAudio: Boolean = false,
        startPositionMs: Long = 0L
    ) {
        playerView = view
        currentItem = item
        autoRetryCount = 0
        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        Log.d("CastTvResume", "attachAndPlay title=${item.title} startPos=$pendingStartPositionMs")
        _progress.value = PlaybackProgress(
            currentTimeMs = startPositionMs.coerceAtLeast(0L),
            durationMs = item.durationMs
        )

        if (startWithPhoneAudio) {
            phoneAudioServer.start()
        } else {
            phoneAudioServer.stop()
        }

        _uiState.update {
            it.copy(
                title = item.title,
                isBuffering = true,
                phoneAudioEnabled = startWithPhoneAudio,
                errorMessage = null
            )
        }

        val player = exoPlayer ?: createPlayer(item).also { p -> exoPlayer = p }
        player.volume = if (startWithPhoneAudio || _uiState.value.isMuted) {
            0f
        } else {
            _uiState.value.volume / 100f
        }

        view.player = player
        applyResizeMode(view, _uiState.value.aspectRatio)
        applySubtitleStyle(view, _uiState.value.subtitleSize, _uiState.value.subtitleBackground)

        if (startPositionMs > 0L) {
            player.setMediaItem(buildMediaItem(item), startPositionMs)
        } else {
            player.setMediaItem(buildMediaItem(item))
        }
        player.prepare()
        player.playWhenReady = true
        updatePollingState()
    }

    private fun createPlayer(item: UpnpItem.VideoItem): ExoPlayer {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
        val dataSourceFactory = DefaultDataSource.Factory(
            context.applicationContext,
            httpDataSourceFactory
        )
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 35_000, 500, 1_500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context.applicationContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(nightModeAudioProcessor, teeAudioProcessor))
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && pendingStartPositionMs > 0L) {
                            val target = pendingStartPositionMs
                            pendingStartPositionMs = 0L
                            Log.d("CastTvResume", "STATE_READY cur=$currentPosition dur=$duration target=$target")
                            if (currentPosition < target - 2_000L) {
                                seekTo(target)
                            }
                        }
                        val dur = duration.takeIf { d -> d > 0L } ?: _progress.value.durationMs
                        _progress.update { it.copy(durationMs = dur.coerceAtLeast(item.durationMs)) }
                        _uiState.update {
                            it.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) autoRetryCount = 0
                        _uiState.update { it.copy(isPlaying = isPlaying) }
                        updatePollingState()
                    }

                    override fun onTracksChanged(tracks: Tracks) {
                        refreshTracks(tracks)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val resumePos = currentPosition.coerceAtLeast(_progress.value.currentTimeMs)
                        if (autoRetryCount < 2) {
                            autoRetryCount++
                            _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
                            scope.launch {
                                delay(1500L)
                                val p = exoPlayer ?: return@launch
                                val activeItem = currentItem ?: return@launch
                                p.setMediaItem(buildMediaItem(activeItem), resumePos)
                                p.prepare()
                                p.playWhenReady = true
                            }
                            return
                        }
                        _uiState.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = error.message ?: "Unable to play stream"
                            )
                        }
                    }
                })
            }
    }

    fun setOsdVisible(visible: Boolean) {
        if (isOsdVisible == visible) return
        isOsdVisible = visible
        if (visible) syncProgressNow()
        updatePollingState()
    }

    private fun syncProgressNow() {
        exoPlayer?.let { p ->
            val pos = p.currentPosition.coerceAtLeast(0L)
            val dur = p.duration.takeIf { it > 0L } ?: _progress.value.durationMs
            _progress.value = PlaybackProgress(currentTimeMs = pos, durationMs = dur)
        }
    }

    private fun updatePollingState() {
        if (!isOsdVisible) {
            positionJob?.cancel()
            positionJob = null
            return
        }
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive && isOsdVisible) {
                syncProgressNow()
                delay(500L)
            }
        }
    }

    private fun buildMediaItem(item: UpnpItem.VideoItem): MediaItem {
        val subtitleConfigs = buildList {
            item.subtitleUrls.forEachIndexed { index, sub ->
                add(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                        .setMimeType(guessSubtitleMime(sub.url, sub.mimeType))
                        .setLabel(sub.label.ifBlank { "External ${index + 1}" })
                        .setLanguage(sub.language.ifBlank { null })
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            }
            customSubtitleUris.forEachIndexed { index, uri ->
                add(
                    MediaItem.SubtitleConfiguration.Builder(uri)
                        .setMimeType(guessSubtitleMime(uri.toString(), ""))
                        .setLabel("Local Subtitle ${index + 1}")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            }
        }

        return MediaItem.Builder()
            .setUri(item.streamUrl)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()
    }

    private fun guessSubtitleMime(url: String, fallbackMime: String): String {
        val lower = url.substringBefore('?').lowercase()
        return when {
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            fallbackMime.isNotBlank() -> fallbackMime
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    private fun refreshTracks(tracks: Tracks) {
        val audioRefs = mutableListOf<TrackRef>()
        val audioUi = mutableListOf<MediaTrack>()
        val subRefs = mutableListOf<TrackRef>()
        val subUi = mutableListOf<MediaTrack>()

        var anySubSelected = false
        var audioId = 1
        var subId = 1

        for (group in tracks.groups) {
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val label = buildTrackLabel(format.label, format.language, "Audio $audioId")
                        val selected = group.isTrackSelected(i)
                        audioRefs.add(TrackRef(audioId, group, i))
                        audioUi.add(MediaTrack(audioId, label, selected))
                        audioId++
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val label = buildTrackLabel(format.label, format.language, "Subtitle $subId")
                        val selected = group.isTrackSelected(i)
                        if (selected) anySubSelected = true
                        subRefs.add(TrackRef(subId, group, i))
                        subUi.add(MediaTrack(subId, label, selected))
                        subId++
                    }
                }
            }
        }

        val finalSubUi = if (subUi.isNotEmpty()) {
            listOf(MediaTrack(-1, "Disable", !anySubSelected)) + subUi
        } else {
            emptyList()
        }

        audioTrackRefs = audioRefs
        subtitleTrackRefs = subRefs
        _uiState.update { it.copy(audioTracks = audioUi, subtitleTracks = finalSubUi) }
    }

    private fun buildTrackLabel(label: String?, language: String?, fallback: String): String {
        val parts = listOfNotNull(
            label?.takeIf { it.isNotBlank() },
            language?.takeIf { it.isNotBlank() && it != label }
        )
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else fallback
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val duration = player.duration.takeIf { it > 0L } ?: _progress.value.durationMs
        val rawTarget = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        val target = if (duration > 0L) rawTarget.coerceAtMost(duration) else rawTarget
        player.seekTo(target)
        _progress.update { it.copy(currentTimeMs = target, durationMs = duration) }
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val duration = player.duration.takeIf { it > 0L } ?: _progress.value.durationMs
        val rawTarget = positionMs.coerceAtLeast(0L)
        val target = if (duration > 0L) rawTarget.coerceAtMost(duration) else rawTarget
        player.seekTo(target)
        _progress.update { it.copy(currentTimeMs = target, durationMs = duration) }
    }

    fun snapshotRemoteStatus(): TvRemoteStatus {
        val p = exoPlayer
        val ui = _uiState.value
        val pos = p?.currentPosition?.coerceAtLeast(0L) ?: _progress.value.currentTimeMs
        val dur = p?.duration?.takeIf { it > 0L } ?: _progress.value.durationMs
        return TvRemoteStatus(
            isPlaying = ui.isPlaying,
            currentTimeMs = pos,
            durationMs = dur,
            title = ui.title,
            phoneAudioEnabled = ui.phoneAudioEnabled,
            audioTracks = ui.audioTracks,
            volume = ui.volume,
            isMuted = ui.isMuted,
            nightModeEnabled = ui.nightModeEnabled
        )
    }

    fun handleRemoteCommand(command: RemoteControlCommand) {
        when (command) {
            RemoteControlCommand.TogglePlayPause -> togglePlayPause()
            is RemoteControlCommand.SeekBy -> seekBy(command.deltaMs)
            is RemoteControlCommand.SeekTo -> seekTo(command.positionMs)
            is RemoteControlCommand.SelectAudioTrack -> selectAudioTrack(command.trackId)
            RemoteControlCommand.TogglePhoneAudio -> togglePhoneAudio()
            is RemoteControlCommand.SetPhoneAudio -> setPhoneAudioEnabled(command.enabled)
            is RemoteControlCommand.AdjustVolume -> adjustVolume(command.delta)
            RemoteControlCommand.ToggleMute -> toggleMute()
            is RemoteControlCommand.SetNightMode -> setNightModeEnabled(command.enabled)
        }
    }

    fun adjustVolume(delta: Int) {
        val newVol = (_uiState.value.volume + delta).coerceIn(0, 100)
        if (!_uiState.value.phoneAudioEnabled) {
            exoPlayer?.volume = newVol / 100f
        }
        _uiState.update { it.copy(volume = newVol, isMuted = newVol == 0) }
    }

    fun toggleMute() {
        val nextMuted = !_uiState.value.isMuted
        if (!_uiState.value.phoneAudioEnabled) {
            exoPlayer?.volume = if (nextMuted) 0f else _uiState.value.volume / 100f
        }
        _uiState.update { it.copy(isMuted = nextMuted) }
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun cycleAspectRatio() {
        val modes = AspectRatioMode.entries
        val next = modes[(_uiState.value.aspectRatio.ordinal + 1) % modes.size]
        playerView?.let { applyResizeMode(it, next) }
        _uiState.update { it.copy(aspectRatio = next) }
    }

    private fun applyResizeMode(view: PlayerView, mode: AspectRatioMode) {
        view.resizeMode = when (mode) {
            AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
    }

    fun selectAudioTrack(trackId: Int) {
        val player = exoPlayer ?: return
        val ref = audioTrackRefs.firstOrNull { it.id == trackId } ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setOverrideForType(TrackSelectionOverride(ref.group.mediaTrackGroup, ref.trackIndex))
            .build()
        _uiState.update { state ->
            state.copy(audioTracks = state.audioTracks.map { it.copy(isSelected = it.id == trackId) })
        }
    }

    fun selectSubtitleTrack(trackId: Int) {
        val player = exoPlayer ?: return
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (trackId == -1) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val ref = subtitleTrackRefs.firstOrNull { it.id == trackId } ?: return
            builder
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(ref.group.mediaTrackGroup, ref.trackIndex))
        }
        player.trackSelectionParameters = builder.build()
        _uiState.update { state ->
            state.copy(subtitleTracks = state.subtitleTracks.map { it.copy(isSelected = it.id == trackId) })
        }
    }

    fun addExternalSubtitleUri(uri: Uri) {
        if (uri in customSubtitleUris) return
        val player = exoPlayer ?: return
        val item = currentItem ?: return
        customSubtitleUris.add(uri)
        val pos = player.currentPosition
        val wasPlaying = player.isPlaying
        player.setMediaItem(buildMediaItem(item), pos)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    fun updateSubtitleStyle(size: SubtitleSize, background: SubtitleBackground) {
        playerView?.let { applySubtitleStyle(it, size, background) }
        _uiState.update { it.copy(subtitleSize = size, subtitleBackground = background) }
    }

    private fun applySubtitleStyle(
        view: PlayerView,
        size: SubtitleSize,
        background: SubtitleBackground
    ) {
        val subView = view.subtitleView ?: return
        subView.setFractionalTextSize(size.fraction)
        val bgColor = Color.argb(background.alpha, 0, 0, 0)
        subView.setStyle(
            CaptionStyleCompat(
                Color.WHITE,
                bgColor,
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                Color.BLACK,
                null
            )
        )
    }

    fun togglePhoneAudio() {
        setPhoneAudioEnabled(!_uiState.value.phoneAudioEnabled)
    }

    fun toggleNightMode() {
        setNightModeEnabled(!_uiState.value.nightModeEnabled)
    }

    fun setNightModeEnabled(enabled: Boolean) {
        if (_uiState.value.nightModeEnabled == enabled) return
        nightModeAudioProcessor.enabled = enabled
        _uiState.update { it.copy(nightModeEnabled = enabled) }
    }

    fun setPhoneAudioEnabled(enabled: Boolean) {
        if (_uiState.value.phoneAudioEnabled == enabled) return
        if (enabled) {
            phoneAudioServer.start()
            exoPlayer?.volume = 0f
        } else {
            phoneAudioServer.stop()
            exoPlayer?.volume = if (_uiState.value.isMuted) 0f else _uiState.value.volume / 100f
        }
        _uiState.update { it.copy(phoneAudioEnabled = enabled) }
    }

    fun retryPlayback() {
        val p = exoPlayer ?: return
        val item = currentItem ?: return
        autoRetryCount = 0
        val pos = p.currentPosition.coerceAtLeast(_progress.value.currentTimeMs)
        _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
        p.setMediaItem(buildMediaItem(item), pos)
        p.prepare()
        p.playWhenReady = true
    }

    fun release() {
        phoneAudioServer.stop()
        positionJob?.cancel()
        positionJob = null
        playerView?.player = null
        playerView = null
        exoPlayer?.release()
        exoPlayer = null
    }
}

/**
 * Lightweight Night Mode (DRC compressor + soft limiter) for 16-bit PCM.
 * Runs before TeeAudioProcessor so both TV speakers and Listen-on-Phone receive leveled audio.
 */
@OptIn(UnstableApi::class)
private class NightModeAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    private var envelope = 0f
    private var attackCoeff = 0.01f
    private var releaseCoeff = 0.0002f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        attackCoeff = 1f - exp(-1f / (0.003f * sr))
        releaseCoeff = 1f - exp(-1f / (0.180f * sr))
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        if (!enabled) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val frameBytes = channels * 2
        val frameCount = remaining / frameBytes
        if (frameCount <= 0) return

        val inBuf = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val out = replaceOutputBuffer(frameCount * frameBytes).order(ByteOrder.LITTLE_ENDIAN)

        val threshold = 0.14f
        val ratio = 4.5f
        val makeupGain = 2.2f

        for (frame in 0 until frameCount) {
            var peak = 0f
            val basePos = inBuf.position()
            for (ch in 0 until channels) {
                val sample = inBuf.getShort(basePos + ch * 2) / 32768f
                val mag = abs(sample)
                if (mag > peak) peak = mag
            }

            envelope = if (peak > envelope) {
                envelope + attackCoeff * (peak - envelope)
            } else {
                envelope + releaseCoeff * (peak - envelope)
            }

            val compGain = if (envelope > threshold && envelope > 0f) {
                (threshold + (envelope - threshold) / ratio) / envelope
            } else {
                1f
            }
            val totalGain = compGain * makeupGain

            for (ch in 0 until channels) {
                val raw = (inBuf.getShort() / 32768f) * totalGain
                val limited = when {
                    raw > 0.85f -> 0.85f + (raw - 0.85f) / (1f + (raw - 0.85f) * 3f)
                    raw < -0.85f -> -0.85f + (raw + 0.85f) / (1f + (-raw - 0.85f) * 3f)
                    else -> raw
                }.coerceIn(-0.99f, 0.99f)
                out.putShort((limited * 32767f).toInt().toShort())
            }
        }
        out.flip()
    }

    override fun onFlush() {
        envelope = 0f
    }

    override fun onReset() {
        envelope = 0f
    }
}
