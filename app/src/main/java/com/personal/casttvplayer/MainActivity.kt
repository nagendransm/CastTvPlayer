package com.personal.casttvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.personal.casttvplayer.cast.TvCastReceiver
import com.personal.casttvplayer.cast.TvRemoteStatus
import com.personal.casttvplayer.model.SubtitleResource
import com.personal.casttvplayer.model.UpnpItem
import com.personal.casttvplayer.model.UpnpServer
import com.personal.casttvplayer.player.Media3PlayerController
import com.personal.casttvplayer.ui.browser.FolderBrowserScreen
import com.personal.casttvplayer.ui.browser.ServerListScreen
import com.personal.casttvplayer.ui.phone.PhoneCastScreen
import com.personal.casttvplayer.ui.player.PlayerScreen
import com.personal.casttvplayer.ui.theme.CastTvTheme
import com.personal.casttvplayer.upnp.ContentDirectoryClient
import com.personal.casttvplayer.upnp.SsdpClient
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private data class FolderCrumb(
    val objectId: String,
    val title: String
)

private data class ActivePlayback(
    val video: UpnpItem.VideoItem,
    val startWithPhoneAudio: Boolean,
    val startPositionMs: Long = 0L
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val httpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        val ssdpClient = SsdpClient(applicationContext, httpClient)
        val contentClient = ContentDirectoryClient(httpClient)
        val uiModeManager = getSystemService(UiModeManager::class.java)
        val isTv = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION

        setContent {
            CastTvTheme {
                if (!isTv) {
                    PhoneCastScreen(httpClient = httpClient)
                } else {
                    CastTvApp(
                        isTv = true,
                        ssdpClient = ssdpClient,
                        contentClient = contentClient
                    )
                }
            }
        }
    }
}

@Composable
private fun CastTvApp(
    isTv: Boolean,
    ssdpClient: SsdpClient,
    contentClient: ContentDirectoryClient
) {
    val scope = rememberCoroutineScope()

    var servers by remember { mutableStateOf<List<UpnpServer>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }

    var selectedServer by remember { mutableStateOf<UpnpServer?>(null) }
    val folderStack = remember { mutableStateListOf<FolderCrumb>() }
    var folderItems by remember { mutableStateOf<List<UpnpItem>>(emptyList()) }
    var isBrowsing by remember { mutableStateOf(false) }
    var browseError by remember { mutableStateOf<String?>(null) }

    var activePlayback by remember { mutableStateOf<ActivePlayback?>(null) }
    var activeController by remember { mutableStateOf<Media3PlayerController?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    if (isTv) {
        val castReceiver = remember {
            TvCastReceiver(
                statusProvider = {
                    val ctrl = activeController ?: return@TvCastReceiver TvRemoteStatus()
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        ctrl.snapshotRemoteStatus()
                    } else {
                        var result = TvRemoteStatus()
                        val latch = java.util.concurrent.CountDownLatch(1)
                        mainHandler.post {
                            result = ctrl.snapshotRemoteStatus()
                            latch.countDown()
                        }
                        latch.await(500, TimeUnit.MILLISECONDS)
                        result
                    }
                },
                onRemoteCommand = { cmd ->
                    mainHandler.post {
                        activeController?.handleRemoteCommand(cmd)
                    }
                }
            )
        }
        DisposableEffect(Unit) {
            castReceiver.start()
            onDispose { castReceiver.stop() }
        }
        LaunchedEffect(castReceiver) {
            castReceiver.castRequests.collect { req ->
                val subs = req.subtitleUrl?.let {
                    listOf(SubtitleResource(url = it, label = "Phone Subtitle"))
                }.orEmpty()
                activePlayback = ActivePlayback(
                    video = UpnpItem.VideoItem(
                        id = "cast-${System.currentTimeMillis()}",
                        parentId = "0",
                        title = req.title,
                        streamUrl = req.videoUrl,
                        subtitleUrls = subs
                    ),
                    startWithPhoneAudio = req.phoneAudio,
                    startPositionMs = req.startPositionMs
                )
            }
        }
    }

    fun scanLan() {
        scope.launch {
            isScanning = true
            scanError = null
            runCatching { ssdpClient.discoverServers() }
                .onSuccess { servers = it }
                .onFailure { scanError = it.message ?: "LAN discovery failed" }
            isScanning = false
        }
    }

    fun loadFolder(server: UpnpServer, objectId: String) {
        scope.launch {
            isBrowsing = true
            browseError = null
            contentClient.browseChildren(server, objectId)
                .onSuccess { folderItems = it }
                .onFailure { browseError = it.message ?: "Failed to browse folder" }
            isBrowsing = false
        }
    }

    LaunchedEffect(Unit) {
        scanLan()
    }

    when {
        activePlayback != null -> {
            val current = activePlayback!!
            key(current.video.id) {
                PlayerScreen(
                    videoItem = current.video,
                    startWithPhoneAudio = current.startWithPhoneAudio,
                    startPositionMs = current.startPositionMs,
                    onControllerReady = { activeController = it },
                    onExit = { activePlayback = null }
                )
            }
        }

        selectedServer != null -> {
            val server = selectedServer!!
            val currentFolder = folderStack.lastOrNull() ?: FolderCrumb("0", "Root")
            FolderBrowserScreen(
                serverName = server.friendlyName,
                folderTitle = currentFolder.title,
                items = folderItems,
                isLoading = isBrowsing,
                errorMessage = browseError,
                onBack = {
                    if (folderStack.size > 1) {
                        folderStack.removeAt(folderStack.lastIndex)
                        loadFolder(server, folderStack.last().objectId)
                    } else {
                        folderStack.clear()
                        selectedServer = null
                    }
                },
                onOpenContainer = { container ->
                    folderStack.add(FolderCrumb(container.id, container.title))
                    loadFolder(server, container.id)
                },
                onPlayVideo = { video ->
                    activePlayback = ActivePlayback(video = video, startWithPhoneAudio = false)
                }
            )
        }

        else -> {
            ServerListScreen(
                servers = servers,
                isScanning = isScanning,
                errorMessage = scanError,
                onRefresh = ::scanLan,
                onSelectServer = { server ->
                    selectedServer = server
                    folderStack.clear()
                    folderStack.add(FolderCrumb("0", "Root"))
                    loadFolder(server, "0")
                }
            )
        }
    }
}
