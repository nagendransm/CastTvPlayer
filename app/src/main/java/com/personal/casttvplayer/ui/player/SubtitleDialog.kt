package com.personal.casttvplayer.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.personal.casttvplayer.model.MediaTrack
import com.personal.casttvplayer.model.PlayerUiState
import com.personal.casttvplayer.model.SubtitleBackground
import com.personal.casttvplayer.model.SubtitleSize
import com.personal.casttvplayer.ui.theme.TvPalette

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TrackSelectionDialog(
    title: String,
    tracks: List<MediaTrack>,
    onSelectTrack: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.OsdScrim),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 520.dp)
                .background(TvPalette.Surface, RoundedCornerShape(16.dp))
                .padding(24.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TvPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (tracks.isEmpty()) {
                Text(
                    text = "No tracks available",
                    color = TvPalette.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(260.dp)
                ) {
                    items(tracks, key = { it.id }) { track ->
                        TrackRow(
                            label = track.name,
                            isSelected = track.isSelected,
                            onClick = {
                                onSelectTrack(track.id)
                                onDismiss()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            OsdButton(
                label = "Close",
                onClick = onDismiss,
                modifier = Modifier.focusRequester(closeFocus)
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SubtitleDialog(
    state: PlayerUiState,
    onSelectTrack: (Int) -> Unit,
    onChangeStyle: (SubtitleSize, SubtitleBackground) -> Unit,
    onPickExternalFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstTrackFocus = remember { FocusRequester() }
    val doneFocus = remember { FocusRequester() }
    LaunchedEffect(state.subtitleTracks.isNotEmpty()) {
        runCatching {
            if (state.subtitleTracks.isNotEmpty()) {
                firstTrackFocus.requestFocus()
            } else {
                doneFocus.requestFocus()
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.OsdScrim),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 460.dp, max = 640.dp)
                .background(TvPalette.Surface, RoundedCornerShape(16.dp))
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Subtitles",
                    style = MaterialTheme.typography.titleLarge,
                    color = TvPalette.TextPrimary
                )
                OsdButton(label = "Load .srt/.ass/.vtt", onClick = onPickExternalFile)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Tracks",
                style = MaterialTheme.typography.labelLarge,
                color = TvPalette.TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.height(150.dp)
            ) {
                if (state.subtitleTracks.isEmpty()) {
                    item {
                        Text(
                            text = "No subtitle tracks detected",
                            color = TvPalette.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    items(state.subtitleTracks.size, key = { state.subtitleTracks[it].id }) { index ->
                        val track = state.subtitleTracks[index]
                        TrackRow(
                            label = track.name,
                            isSelected = track.isSelected,
                            onClick = { onSelectTrack(track.id) },
                            modifier = if (index == 0) Modifier.focusRequester(firstTrackFocus) else Modifier
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Style",
                style = MaterialTheme.typography.labelLarge,
                color = TvPalette.TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val nextSize = SubtitleSize.entries[
                    (state.subtitleSize.ordinal + 1) % SubtitleSize.entries.size
                ]
                val nextBg = SubtitleBackground.entries[
                    (state.subtitleBackground.ordinal + 1) % SubtitleBackground.entries.size
                ]
                OsdButton(
                    label = "Size: ${state.subtitleSize.label}",
                    onClick = { onChangeStyle(nextSize, state.subtitleBackground) }
                )
                OsdButton(
                    label = "Bg: ${state.subtitleBackground.label}",
                    onClick = { onChangeStyle(state.subtitleSize, nextBg) }
                )
                Spacer(modifier = Modifier.weight(1f))
                OsdButton(
                    label = "Done",
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(doneFocus)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TrackRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) TvPalette.SurfaceFocused else TvPalette.Background,
            contentColor = if (isSelected) TvPalette.Accent else TvPalette.TextPrimary,
            focusedContainerColor = TvPalette.Accent,
            focusedContentColor = TvPalette.Background
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, TvPalette.TextPrimary),
                shape = RoundedCornerShape(8.dp)
            )
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSelected) "● $label" else label,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun OsdButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = TvPalette.SurfaceFocused,
            focusedContainerColor = TvPalette.Accent,
            contentColor = TvPalette.TextPrimary,
            focusedContentColor = TvPalette.Background
        )
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
