package com.personal.casttvplayer.ui.browser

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
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Refresh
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
import com.personal.casttvplayer.model.UpnpServer
import com.personal.casttvplayer.ui.theme.TvPalette

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ServerListScreen(
    servers: List<UpnpServer>,
    isScanning: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onSelectServer: (UpnpServer) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.Background)
            .padding(horizontal = 48.dp, vertical = 36.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "CastTV Player",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TvPalette.TextPrimary
                )
                Text(
                    text = "Ready for Phone Cast • Or select a UPnP / DLNA server",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvPalette.TextSecondary
                )
            }

            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.colors(
                    containerColor = TvPalette.Surface,
                    focusedContainerColor = TvPalette.Accent,
                    contentColor = TvPalette.TextPrimary,
                    focusedContentColor = TvPalette.Background
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = if (isScanning) "Scanning..." else "Scan LAN")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        when {
            isScanning && servers.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = TvPalette.Accent)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Listening for Phone Cast & scanning UPnP servers...",
                            color = TvPalette.TextSecondary
                        )
                    }
                }
            }
            errorMessage != null && servers.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = errorMessage, color = TvPalette.Error)
                }
            }
            servers.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Ready for Phone Cast. No other UPnP/DLNA servers found on LAN.",
                        color = TvPalette.TextSecondary
                    )
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(servers, key = { it.udn }) { server ->
                        Surface(
                            onClick = { onSelectServer(server) },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = TvPalette.Surface,
                                focusedContainerColor = TvPalette.SurfaceFocused
                            ),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(2.dp, TvPalette.Accent),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = TvPalette.Accent,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.width(20.dp))
                                Column {
                                    Text(
                                        text = server.friendlyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TvPalette.TextPrimary
                                    )
                                    if (server.manufacturer.isNotBlank()) {
                                        Text(
                                            text = server.manufacturer,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TvPalette.TextSecondary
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
}
