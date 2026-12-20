package com.personal.casttvplayer.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.personal.casttvplayer.model.PlaybackProgress
import com.personal.casttvplayer.model.PlayerUiState
import com.personal.casttvplayer.player.SubtitleUtils
import com.personal.casttvplayer.ui.theme.TvPalette
import kotlinx.coroutines.flow.StateFlow

private val SPEED_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerOsd(
    state: PlayerUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onAdjustVolume: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onCycleSpeed: (Float) -> Unit,
    onOpenAudioTracks: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onTogglePhoneAudio: () -> Unit,
    onToggleNightMode: () -> Unit,
    onUserInteraction: () -> Unit
) {
    val playPauseFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { playPauseFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        TvPalette.OsdScrim,
                        Color.Transparent,
                        Color.Transparent,
                        TvPalette.OsdScrim
                    )
                )
            )
            .padding(horizontal = 40.dp, vertical = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge,
                color = TvPalette.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            PlaybackTimeText(progressFlow = progressFlow)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            PlaybackSeekBar(progressFlow = progressFlow)

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OsdButton(label = "-30s", onClick = { onUserInteraction(); onSeekBy(-30_000L) })
                OsdButton(label = "-10s", onClick = { onUserInteraction(); onSeekBy(-10_000L) })
                OsdButton(
                    label = if (state.isPlaying) "Pause" else "Play",
                    onClick = { onUserInteraction(); onTogglePlayPause() },
                    modifier = Modifier.focusRequester(playPauseFocus)
                )
                OsdButton(label = "+10s", onClick = { onUserInteraction(); onSeekBy(10_000L) })
                OsdButton(label = "+30s", onClick = { onUserInteraction(); onSeekBy(30_000L) })

                Spacer(modifier = Modifier.weight(1f))

                OsdButton(
                    label = if (state.isMuted) "Muted" else "Vol ${state.volume}%",
                    onClick = { onUserInteraction(); onToggleMute() }
                )
                OsdButton(label = "Vol -", onClick = { onUserInteraction(); onAdjustVolume(-10) })
                OsdButton(label = "Vol +", onClick = { onUserInteraction(); onAdjustVolume(10) })
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val nextSpeed = SPEED_STEPS.getOrElse(
                    (SPEED_STEPS.indexOfFirst { it == state.playbackSpeed } + 1) % SPEED_STEPS.size
                ) { 1.0f }

                OsdButton(label = "Speed ${state.playbackSpeed}x", onClick = { onUserInteraction(); onCycleSpeed(nextSpeed) })
                OsdButton(label = "Audio", onClick = { onUserInteraction(); onOpenAudioTracks() })
                OsdButton(label = "Subtitles", onClick = { onUserInteraction(); onOpenSubtitles() })
                OsdButton(label = "Aspect: ${state.aspectRatio.label}", onClick = { onUserInteraction(); onCycleAspectRatio() })
                OsdButton(
                    label = if (state.phoneAudioEnabled) "Phone Audio: ON" else "Phone Audio: OFF",
                    onClick = { onUserInteraction(); onTogglePhoneAudio() }
                )
                OsdButton(
                    label = if (state.nightModeEnabled) "Night Mode: ON" else "Night Mode: OFF",
                    onClick = { onUserInteraction(); onToggleNightMode() }
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PlaybackTimeText(progressFlow: StateFlow<PlaybackProgress>) {
    val progress by progressFlow.collectAsState()
    Text(
        text = "${SubtitleUtils.formatDuration(progress.currentTimeMs)} / ${
            SubtitleUtils.formatDuration(progress.durationMs)
        }",
        style = MaterialTheme.typography.titleMedium,
        color = TvPalette.TextPrimary
    )
}

@Composable
private fun PlaybackSeekBar(progressFlow: StateFlow<PlaybackProgress>) {
    val progress by progressFlow.collectAsState()
    val fraction = if (progress.durationMs > 0L) {
        (progress.currentTimeMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(TvPalette.Accent)
        )
    }
}
