package com.personal.casttvplayer.ui.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.personal.casttvplayer.model.UpnpItem
import com.personal.casttvplayer.player.SubtitleUtils
import com.personal.casttvplayer.ui.theme.TvPalette

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FolderBrowserScreen(
    serverName: String,
    folderTitle: String,
    items: List<UpnpItem>,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onOpenContainer: (UpnpItem.Container) -> Unit,
    onPlayVideo: (UpnpItem.VideoItem) -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.Background)
            .padding(horizontal = 48.dp, vertical = 32.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.colors(
                    containerColor = TvPalette.Surface,
                    focusedContainerColor = TvPalette.Accent,
                    contentColor = TvPalette.TextPrimary,
                    focusedContentColor = TvPalette.Background
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = folderTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = TvPalette.TextPrimary
                )
                Text(
                    text = serverName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvPalette.TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TvPalette.Accent)
                }
            }
            errorMessage != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = errorMessage, color = TvPalette.Error)
                }
            }
            items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "This folder is empty.", color = TvPalette.TextSecondary)
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        Surface(
                            onClick = {
                                when (item) {
                                    is UpnpItem.Container -> onOpenContainer(item)
                                    is UpnpItem.VideoItem -> onPlayVideo(item)
                                }
                            },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = TvPalette.Surface,
                                focusedContainerColor = TvPalette.SurfaceFocused
                            ),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(2.dp, TvPalette.Accent),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (item) {
                                        is UpnpItem.Container -> Icons.Default.Folder
                                        is UpnpItem.VideoItem -> Icons.Default.Movie
                                    },
                                    contentDescription = null,
                                    tint = if (item is UpnpItem.Container) TvPalette.Accent else TvPalette.TextPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TvPalette.TextPrimary
                                    )
                                    val subtitleMeta = when (item) {
                                        is UpnpItem.Container -> if (item.childCount > 0) "${item.childCount} items" else "Folder"
                                        is UpnpItem.VideoItem -> buildList {
                                            if (item.durationMs > 0L) add(SubtitleUtils.formatDuration(item.durationMs))
                                            if (item.resolution.isNotBlank()) add(item.resolution)
                                            if (item.subtitleUrls.isNotEmpty()) add("${item.subtitleUrls.size} external sub(s)")
                                        }.joinToString(" • ")
                                    }
                                    if (subtitleMeta.isNotBlank()) {
                                        Text(
                                            text = subtitleMeta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TvPalette.TextSecondary
                                        )
                                    }
                                }
                                if (item is UpnpItem.VideoItem && item.subtitleUrls.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Default.Subtitles,
                                        contentDescription = "Subtitles available",
                                        tint = TvPalette.Accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
