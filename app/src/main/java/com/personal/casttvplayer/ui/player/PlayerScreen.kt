package com.personal.casttvplayer.ui.player

import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.personal.casttvplayer.model.UpnpItem
import com.personal.casttvplayer.player.Media3PlayerController
import com.personal.casttvplayer.ui.theme.TvPalette
import kotlinx.coroutines.delay

private enum class ActiveDialog {
    NONE,
    AUDIO,
    SUBTITLES
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerScreen(
    videoItem: UpnpItem.VideoItem,
    startWithPhoneAudio: Boolean = false,
    startPositionMs: Long = 0L,
    onControllerReady: (Media3PlayerController?) -> Unit = {},
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val controller = remember { Media3PlayerController(context) }
    val state by controller.uiState.collectAsState()

    DisposableEffect(controller) {
        onControllerReady(controller)
        onDispose {
            onControllerReady(null)
        }
    }

    var showOsd by remember { mutableStateOf(true) }
    var activeDialog by remember { mutableStateOf(ActiveDialog.NONE) }
    var interactionTick by remember { mutableLongStateOf(0L) }
    val rootFocusRequester = remember { FocusRequester() }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            controller.addExternalSubtitleUri(uri)
        }
    }

    DisposableEffect(videoItem.id) {
        onDispose {
            controller.release()
        }
    }

    LaunchedEffect(showOsd, activeDialog, state.isPlaying, interactionTick) {
        if (showOsd && activeDialog == ActiveDialog.NONE && state.isPlaying) {
            delay(5000L)
            showOsd = false
        }
    }

    LaunchedEffect(showOsd, activeDialog) {
        controller.setOsdVisible(showOsd && activeDialog == ActiveDialog.NONE)
        if (!showOsd && activeDialog == ActiveDialog.NONE) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    BackHandler {
        when {
            activeDialog != ActiveDialog.NONE -> activeDialog = ActiveDialog.NONE
            showOsd -> showOsd = false
            else -> onExit()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interactionTick++
                val nativeCode = keyEvent.nativeKeyEvent.keyCode

                if (!showOsd && activeDialog == ActiveDialog.NONE) {
                    when (nativeCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            showOsd = true
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_SPACE -> {
                            controller.togglePlayPause()
                            showOsd = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            controller.seekBy(-10_000L)
                            showOsd = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            controller.seekBy(10_000L)
                            showOsd = true
                            true
                        }
                        else -> false
                    }
                } else {
                    if (nativeCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                        controller.togglePlayPause()
                        true
                    } else {
                        false
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                }.also { view ->
                    controller.attachAndPlay(view, videoItem, startWithPhoneAudio, startPositionMs)
                }
            },
            update = { view ->
                view.keepScreenOn = state.isPlaying
            },
            modifier = Modifier.fillMaxSize()
        )

        if (state.isBuffering && state.errorMessage == null) {
            CircularProgressIndicator(
                color = TvPalette.Accent,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        state.errorMessage?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(TvPalette.Surface, RoundedCornerShape(12.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = err, color = TvPalette.Error)
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OsdButton(label = "Retry", onClick = controller::retryPlayback)
                    OsdButton(label = "Exit", onClick = onExit)
                }
            }
        }

        if (showOsd && activeDialog == ActiveDialog.NONE) {
            PlayerOsd(
                state = state,
                progressFlow = controller.progress,
                onTogglePlayPause = controller::togglePlayPause,
                onSeekBy = controller::seekBy,
                onAdjustVolume = controller::adjustVolume,
                onToggleMute = controller::toggleMute,
                onCycleSpeed = controller::setPlaybackSpeed,
                onOpenAudioTracks = { activeDialog = ActiveDialog.AUDIO },
                onOpenSubtitles = { activeDialog = ActiveDialog.SUBTITLES },
                onCycleAspectRatio = controller::cycleAspectRatio,
                onTogglePhoneAudio = controller::togglePhoneAudio,
                onToggleNightMode = controller::toggleNightMode,
                onUserInteraction = { interactionTick++ }
            )
        }

        when (activeDialog) {
            ActiveDialog.AUDIO -> {
                TrackSelectionDialog(
                    title = "Audio Tracks",
                    tracks = state.audioTracks,
                    onSelectTrack = controller::selectAudioTrack,
                    onDismiss = { activeDialog = ActiveDialog.NONE }
                )
            }
            ActiveDialog.SUBTITLES -> {
                SubtitleDialog(
                    state = state,
                    onSelectTrack = controller::selectSubtitleTrack,
                    onChangeStyle = controller::updateSubtitleStyle,
                    onPickExternalFile = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                    onDismiss = { activeDialog = ActiveDialog.NONE }
                )
            }
            ActiveDialog.NONE -> Unit
        }
    }
}
