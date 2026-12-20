package com.personal.casttvplayer.ui.phone

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.casttvplayer.audio.PhoneAudioProtocol
import com.personal.casttvplayer.audio.PhoneAudioService
import com.personal.casttvplayer.audio.PhoneAudioStatus
import com.personal.casttvplayer.cast.CastProtocol
import com.personal.casttvplayer.cast.DiscoveredCastTv
import com.personal.casttvplayer.cast.PhoneMediaHostService
import com.personal.casttvplayer.cast.PlayHistoryEntry
import com.personal.casttvplayer.cast.PlayHistoryStore
import com.personal.casttvplayer.cast.RemoteControlCommand
import com.personal.casttvplayer.cast.TvRemoteStatus
import com.personal.casttvplayer.model.CastRequest
import com.personal.casttvplayer.player.SubtitleUtils
import com.personal.casttvplayer.ui.theme.TvPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketTimeoutException

private data class PhoneColors(
    val bgTop: Color,
    val bgBottom: Color,
    val cardBg: Color,
    val innerBg: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val error: Color
)

private val DarkPhoneColors = PhoneColors(
    bgTop = Color(0xFF0A0C12),
    bgBottom = Color(0xFF10141E),
    cardBg = Color(0xFF151923),
    innerBg = Color(0xFF1D2330),
    cardBorder = Color.White.copy(alpha = 0.08f),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFF9CA3AF),
    accent = Color(0xFFFF7043),
    onAccent = Color.Black,
    error = Color(0xFFEF4444)
)

private val LightPhoneColors = PhoneColors(
    bgTop = Color(0xFFF6F8FC),
    bgBottom = Color(0xFFEAEEF6),
    cardBg = Color(0xFFFFFFFF),
    innerBg = Color(0xFFF1F4F9),
    cardBorder = Color(0xFF0F172A).copy(alpha = 0.08f),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    accent = Color(0xFFE65100),
    onAccent = Color.White,
    error = Color(0xFFDC2626)
)

private val LocalPhoneColors = compositionLocalOf { DarkPhoneColors }

@Composable
fun PhoneCastScreen(
    httpClient: OkHttpClient
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioStatus by PhoneAudioService.status.collectAsState()
    val historyStore = remember { PlayHistoryStore(context) }
    var historyEntries by remember { mutableStateOf(historyStore.loadAll()) }

    val powerManager = remember { context.getSystemService(PowerManager::class.java) }
    var isBatteryUnrestricted by remember {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryUnrestricted =
                    powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    fun requestUnrestrictedBattery() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoName by remember { mutableStateOf("") }
    var savedResumeMs by remember { mutableLongStateOf(0L) }
    var resumeEnabled by remember { mutableStateOf(true) }
    var selectedSubUri by remember { mutableStateOf<Uri?>(null) }
    var selectedSubName by remember { mutableStateOf("") }
    var listenOnPhone by remember { mutableStateOf(false) }

    val discoveredTvs = remember { mutableStateListOf<DiscoveredCastTv>() }
    var activeTvHost by remember { mutableStateOf<String?>(null) }
    var activeTvPort by remember { mutableStateOf(CastProtocol.CAST_CONTROL_PORT) }
    var tvStatus by remember { mutableStateOf(TvRemoteStatus()) }

    var jumpHours by remember { mutableStateOf("") }
    var jumpMinutes by remember { mutableStateOf("") }
    var jumpSeconds by remember { mutableStateOf("") }
    var audioMenuExpanded by remember { mutableStateOf(false) }
    var lastAudioToggleMs by remember { mutableLongStateOf(0L) }
    var nightModeEnabled by remember { mutableStateOf(false) }
    var lastNightModeToggleMs by remember { mutableLongStateOf(0L) }
    var castMessage by remember { mutableStateOf<String?>(null) }

    val pagerState = rememberPagerState(pageCount = { 2 })

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Provider does not support persistable grants
            }
            selectedVideoUri = uri
            val name = resolveDisplayName(context, uri) ?: "Phone Video"
            selectedVideoName = name
            val existing = historyEntries.firstOrNull { it.title == name }
            savedResumeMs = existing?.positionMs ?: 0L
            resumeEnabled = savedResumeMs > 5_000L
            castMessage = null
        }
    }

    val subPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Ignore if unsupported
            }
            selectedSubUri = uri
            selectedSubName = resolveDisplayName(context, uri) ?: "Subtitle"
        }
    }

    DisposableEffect(Unit) {
        var active = true
        val thread = Thread {
            try {
                DatagramSocket(CastProtocol.CAST_DISCOVERY_PORT).use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 1000
                    val buf = ByteArray(1024)
                    while (active) {
                        try {
                            val packet = DatagramPacket(buf, buf.size)
                            socket.receive(packet)
                            val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                            val senderIp = packet.address?.hostAddress ?: continue
                            val tv = CastProtocol.parseBeacon(raw, senderIp) ?: continue
                            if (discoveredTvs.none { it.host == tv.host }) {
                                discoveredTvs.add(tv)
                            }
                            if (activeTvHost == null) {
                                activeTvHost = tv.host
                                activeTvPort = tv.port
                            }
                        } catch (_: SocketTimeoutException) {
                            // Keep listening
                        }
                    }
                }
            } catch (_: Exception) {
                // Socket closed
            }
        }.apply {
            isDaemon = true
            start()
        }
        onDispose {
            active = false
            thread.interrupt()
        }
    }

    LaunchedEffect(activeTvHost, activeTvPort) {
        val host = activeTvHost ?: return@LaunchedEffect
        while (isActive) {
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url("http://$host:$activeTvPort/status")
                        .get()
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching null
                        val body = resp.body?.string().orEmpty()
                        CastProtocol.parseStatusJson(body)
                    }
                }.getOrNull()
            }
            if (fetched != null) {
                tvStatus = fetched
                val withinDebounce = SystemClock.elapsedRealtime() - lastAudioToggleMs < 2_000L
                if (!withinDebounce && fetched.title.isNotBlank()) {
                    if (listenOnPhone != fetched.phoneAudioEnabled) {
                        listenOnPhone = fetched.phoneAudioEnabled
                    }
                    if (fetched.phoneAudioEnabled && audioStatus is PhoneAudioStatus.Idle) {
                        PhoneAudioService.start(context, host, PhoneAudioProtocol.STREAM_PORT)
                    } else if (!fetched.phoneAudioEnabled &&
                        (audioStatus is PhoneAudioStatus.Playing || audioStatus is PhoneAudioStatus.Connecting)
                    ) {
                        PhoneAudioService.stop(context)
                    }
                }
                val withinNightDebounce = SystemClock.elapsedRealtime() - lastNightModeToggleMs < 2_000L
                if (!withinNightDebounce && fetched.title.isNotBlank()) {
                    if (nightModeEnabled != fetched.nightModeEnabled) {
                        nightModeEnabled = fetched.nightModeEnabled
                    }
                }
                if (fetched.title.isNotBlank() && fetched.currentTimeMs > 1_000L) {
                    historyEntries = historyStore.updateProgress(
                        title = fetched.title,
                        positionMs = fetched.currentTimeMs,
                        durationMs = fetched.durationMs
                    )
                    if (fetched.title == selectedVideoName) {
                        val updated = historyEntries.firstOrNull { it.title == selectedVideoName }
                        savedResumeMs = updated?.positionMs ?: 0L
                    }
                }
            }
            delay(1000L)
        }
    }

    fun sendRemoteCommand(cmd: RemoteControlCommand) {
        val host = activeTvHost ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val body = CastProtocol.formatControlJson(cmd)
                        .toRequestBody("application/json".toMediaType())
                    val req = Request.Builder()
                        .url("http://$host:$activeTvPort/control")
                        .post(body)
                        .build()
                    httpClient.newCall(req).execute().close()
                }
            }
        }
    }

    fun castMediaToTv(
        tvHost: String,
        tvPort: Int = CastProtocol.CAST_CONTROL_PORT,
        videoUri: Uri,
        subUri: Uri?,
        title: String,
        startPosMs: Long
    ) {
        activeTvHost = tvHost
        activeTvPort = tvPort
        selectedVideoUri = videoUri
        selectedVideoName = title
        selectedSubUri = subUri
        savedResumeMs = startPosMs

        historyEntries = historyStore.upsert(
            PlayHistoryEntry(
                title = title,
                videoUri = videoUri.toString(),
                subtitleUri = subUri?.toString(),
                positionMs = startPosMs,
                durationMs = tvStatus.durationMs,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        scope.launch {
            castMessage = "Starting stream to $tvHost..."
            PhoneMediaHostService.start(context, videoUri, subUri, title)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val phoneIp = PhoneMediaHostService.resolveLocalIpForTarget(tvHost)
                        ?: error("Cannot resolve phone Wi-Fi IP for $tvHost")
                    val videoUrl = "http://$phoneIp:${CastProtocol.MEDIA_HTTP_PORT}/video"
                    val subUrl = if (subUri != null) {
                        "http://$phoneIp:${CastProtocol.MEDIA_HTTP_PORT}/subtitle"
                    } else {
                        null
                    }
                    val json = CastProtocol.formatCastJson(
                        CastRequest(
                            title = title.ifBlank { "Phone Video" },
                            videoUrl = videoUrl,
                            subtitleUrl = subUrl,
                            phoneAudio = listenOnPhone,
                            startPositionMs = startPosMs
                        )
                    )

                    val req = Request.Builder()
                        .url("http://$tvHost:$tvPort/cast")
                        .post(json.toRequestBody("application/json".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("TV returned HTTP ${resp.code}")
                    }
                }
            }
            result.onSuccess {
                castMessage = "Streaming to TV"
                if (listenOnPhone) {
                    PhoneAudioService.start(context, tvHost, PhoneAudioProtocol.STREAM_PORT)
                } else {
                    PhoneAudioService.stop(context)
                }
            }.onFailure { err ->
                castMessage = "Cast failed: ${err.message}"
            }
        }
    }

    fun castCurrentPickToTv(tvHost: String, tvPort: Int = CastProtocol.CAST_CONTROL_PORT) {
        val videoUri = selectedVideoUri
        if (videoUri == null) {
            activeTvHost = tvHost
            activeTvPort = tvPort
            castMessage = "Pick a movie file first"
            return
        }
        val startPos = if (resumeEnabled && savedResumeMs > 5_000L) savedResumeMs else 0L
        castMediaToTv(
            tvHost = tvHost,
            tvPort = tvPort,
            videoUri = videoUri,
            subUri = selectedSubUri,
            title = selectedVideoName.ifBlank { "Phone Video" },
            startPosMs = startPos
        )
    }

    val isDark = isSystemInDarkTheme()
    val colors = if (isDark) DarkPhoneColors else LightPhoneColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalPhoneColors provides colors) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.bgTop, colors.bgBottom)
                )
            )
            .safeDrawingPadding()
    ) {
        // Sleek App Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "CastTV",
                    color = colors.textPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Live Audio Status Pill
            val isAudioLive = audioStatus is PhoneAudioStatus.Playing
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isAudioLive) colors.accent.copy(alpha = 0.16f) else colors.cardBg,
                border = BorderStroke(1.dp, if (isAudioLive) colors.accent.copy(alpha = 0.4f) else colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isAudioLive) Icons.Rounded.Headphones else Icons.Rounded.Tv,
                        contentDescription = null,
                        tint = if (isAudioLive) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = when (audioStatus) {
                            is PhoneAudioStatus.Playing -> "Phone Audio"
                            is PhoneAudioStatus.Connecting -> "Connecting..."
                            is PhoneAudioStatus.Error -> "Audio Error"
                            PhoneAudioStatus.Idle -> "TV Audio"
                        },
                        color = if (isAudioLive) colors.accent else colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Modern Pill Segmented Tabs
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                SegmentedTab(
                    label = "Cast & Remote",
                    icon = Icons.Rounded.Tv,
                    selected = pagerState.currentPage == 0,
                    onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                    modifier = Modifier.weight(1f)
                )
                SegmentedTab(
                    label = "History (${historyEntries.size})",
                    icon = Icons.Rounded.History,
                    selected = pagerState.currentPage == 1,
                    onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!isBatteryUnrestricted) {
            Surface(
                onClick = { requestUnrestrictedBattery() },
                shape = RoundedCornerShape(12.dp),
                color = colors.accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Keep running in background: Tap to Allow",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Allow",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            if (page == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Media Picker & Audio Card
                    item {
                        SleekCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { videoPicker.launch(arrayOf("video/*", "*/*")) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Movie,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Movie", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }

                                OutlinedButton(
                                    onClick = { subPicker.launch(arrayOf("*/*")) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.cardBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Subtitles,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Sub", color = colors.textPrimary, fontSize = 12.sp)
                                }

                                Box {
                                    val selectedAudio = tvStatus.audioTracks.firstOrNull { it.isSelected }?.name
                                    OutlinedButton(
                                        onClick = { audioMenuExpanded = true },
                                        enabled = tvStatus.audioTracks.isNotEmpty(),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.cardBorder),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Audiotrack,
                                            contentDescription = null,
                                            tint = if (tvStatus.audioTracks.isNotEmpty()) colors.accent else colors.textSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = selectedAudio ?: "Audio",
                                            color = if (tvStatus.audioTracks.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = audioMenuExpanded,
                                        onDismissRequest = { audioMenuExpanded = false },
                                        containerColor = colors.innerBg
                                    ) {
                                        tvStatus.audioTracks.forEach { track ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = if (track.isSelected) "● ${track.name}" else track.name,
                                                        color = if (track.isSelected) colors.accent else colors.textPrimary
                                                    )
                                                },
                                                onClick = {
                                                    audioMenuExpanded = false
                                                    sendRemoteCommand(RemoteControlCommand.SelectAudioTrack(track.id))
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (selectedVideoName.isNotBlank() || selectedSubName.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.innerBg)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    if (selectedVideoName.isNotBlank()) {
                                        Text(
                                            text = selectedVideoName,
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (selectedSubName.isNotBlank()) {
                                        Text(
                                            text = "Subtitle: $selectedSubName",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (listenOnPhone) Icons.Rounded.Headphones else Icons.Rounded.Tv,
                                        contentDescription = null,
                                        tint = if (listenOnPhone) colors.accent else colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (listenOnPhone) "Listen on Phone" else "Play Audio on TV",
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Switch(
                                    checked = listenOnPhone,
                                    onCheckedChange = { enabled ->
                                        listenOnPhone = enabled
                                        lastAudioToggleMs = SystemClock.elapsedRealtime()
                                        val host = activeTvHost
                                        if (host != null && tvStatus.title.isNotBlank()) {
                                            sendRemoteCommand(RemoteControlCommand.SetPhoneAudio(enabled))
                                            if (enabled) {
                                                PhoneAudioService.start(context, host, PhoneAudioProtocol.STREAM_PORT)
                                            } else {
                                                PhoneAudioService.stop(context)
                                            }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.onAccent,
                                        checkedTrackColor = colors.accent,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.innerBg,
                                        uncheckedBorderColor = colors.cardBorder
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Equalizer,
                                        contentDescription = null,
                                        tint = if (nightModeEnabled) colors.accent else colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Night Mode",
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Volume leveling (boosts dialogue, tames peaks)",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Switch(
                                    checked = nightModeEnabled,
                                    onCheckedChange = { enabled ->
                                        nightModeEnabled = enabled
                                        lastNightModeToggleMs = SystemClock.elapsedRealtime()
                                        if (activeTvHost != null && tvStatus.title.isNotBlank()) {
                                            sendRemoteCommand(RemoteControlCommand.SetNightMode(enabled))
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.onAccent,
                                        checkedTrackColor = colors.accent,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.innerBg,
                                        uncheckedBorderColor = colors.cardBorder
                                    )
                                )
                            }

                            castMessage?.let { msg ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(msg, color = colors.accent, fontSize = 12.sp)
                            }
                        }
                    }

                    // Sleek Remote Control Deck
                    if (activeTvHost != null) {
                        item {
                            SleekCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "REMOTE CONTROL",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 1.sp
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colors.innerBg
                                    ) {
                                        Text(
                                            text = "${SubtitleUtils.formatDuration(tvStatus.currentTimeMs)} / ${
                                                SubtitleUtils.formatDuration(tvStatus.durationMs)
                                            }",
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (tvStatus.durationMs > 0L) {
                                    val fraction = (tvStatus.currentTimeMs.toFloat() / tvStatus.durationMs.toFloat())
                                        .coerceIn(0f, 1f)
                                    Slider(
                                        value = fraction,
                                        onValueChange = { newFraction ->
                                            val targetMs = (newFraction * tvStatus.durationMs).toLong()
                                            tvStatus = tvStatus.copy(currentTimeMs = targetMs)
                                            sendRemoteCommand(RemoteControlCommand.SeekTo(targetMs))
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = colors.accent,
                                            activeTrackColor = colors.accent,
                                            inactiveTrackColor = colors.innerBg
                                        )
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                // Transport Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SeekPill("-30s") { sendRemoteCommand(RemoteControlCommand.SeekBy(-30_000L)) }
                                    SeekPill("-10s") { sendRemoteCommand(RemoteControlCommand.SeekBy(-10_000L)) }

                                    Surface(
                                        onClick = { sendRemoteCommand(RemoteControlCommand.TogglePlayPause) },
                                        shape = CircleShape,
                                        color = colors.accent,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (tvStatus.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (tvStatus.isPlaying) "Pause" else "Play",
                                                tint = colors.onAccent,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }

                                    SeekPill("+10s") { sendRemoteCommand(RemoteControlCommand.SeekBy(10_000L)) }
                                    SeekPill("+30s") { sendRemoteCommand(RemoteControlCommand.SeekBy(30_000L)) }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Volume & Mute Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VolumePill(
                                        icon = if (tvStatus.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                        label = if (tvStatus.isMuted) "Muted" else "Mute",
                                        highlighted = tvStatus.isMuted,
                                        onClick = {
                                            tvStatus = tvStatus.copy(isMuted = !tvStatus.isMuted)
                                            sendRemoteCommand(RemoteControlCommand.ToggleMute)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    VolumePill(
                                        icon = Icons.Rounded.VolumeDown,
                                        label = "Vol -",
                                        highlighted = false,
                                        onClick = {
                                            val nextVol = (tvStatus.volume - 10).coerceIn(0, 100)
                                            tvStatus = tvStatus.copy(volume = nextVol, isMuted = nextVol == 0)
                                            sendRemoteCommand(RemoteControlCommand.AdjustVolume(-10))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.innerBg
                                    ) {
                                        Text(
                                            text = if (tvStatus.isMuted) "0%" else "${tvStatus.volume}%",
                                            color = if (tvStatus.isMuted) colors.accent else colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                        )
                                    }
                                    VolumePill(
                                        icon = Icons.Rounded.VolumeUp,
                                        label = "Vol +",
                                        highlighted = false,
                                        onClick = {
                                            val nextVol = (tvStatus.volume + 10).coerceIn(0, 100)
                                            tvStatus = tvStatus.copy(volume = nextVol, isMuted = false)
                                            sendRemoteCommand(RemoteControlCommand.AdjustVolume(10))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Compact Jump to Time Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.innerBg)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    CompactTimeBox(jumpHours, "HH") { jumpHours = it }
                                    Text(":", color = colors.textSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    CompactTimeBox(jumpMinutes, "MM") { jumpMinutes = it }
                                    Text(":", color = colors.textSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    CompactTimeBox(jumpSeconds, "SS") { jumpSeconds = it }

                                    Spacer(modifier = Modifier.weight(1f))
                                    Button(
                                        onClick = {
                                            val h = jumpHours.toLongOrNull() ?: 0L
                                            val m = jumpMinutes.toLongOrNull() ?: 0L
                                            val s = jumpSeconds.toLongOrNull() ?: 0L
                                            if (m > 59L || s > 59L) {
                                                castMessage = "Minutes and seconds must be 0-59"
                                            } else {
                                                val ms = (h * 3600L + m * 60L + s) * 1000L
                                                sendRemoteCommand(RemoteControlCommand.SeekTo(ms))
                                                castMessage = "Jumped to ${SubtitleUtils.formatDuration(ms)}"
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accent,
                                            contentColor = colors.onAccent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("Jump", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // TVs on Wi-Fi Header
                    item {
                        Text(
                            text = "DEVICES ON WI-FI",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    if (discoveredTvs.isEmpty()) {
                        item {
                            SleekCard {
                                Text(
                                    text = "Open CastTV Player on your TV to connect automatically.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        items(discoveredTvs, key = { it.host }) { tv ->
                            val isAudioConnected = (audioStatus as? PhoneAudioStatus.Playing)?.host == tv.host
                            val isAudioConnecting = (audioStatus as? PhoneAudioStatus.Connecting)?.host == tv.host
                            val isPlayingOnThisTv = activeTvHost == tv.host && tvStatus.isPlaying

                            SleekCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.innerBg)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tv,
                                                contentDescription = null,
                                                tint = if (isPlayingOnThisTv) colors.accent else colors.textSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = tv.name,
                                                color = colors.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = tv.host,
                                                color = colors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                activeTvHost = tv.host
                                                activeTvPort = tv.port
                                                val targetEnabled = !(isAudioConnected || isAudioConnecting)
                                                listenOnPhone = targetEnabled
                                                lastAudioToggleMs = SystemClock.elapsedRealtime()
                                                if (tvStatus.title.isNotBlank()) {
                                                    sendRemoteCommand(RemoteControlCommand.SetPhoneAudio(targetEnabled))
                                                }
                                                if (targetEnabled) {
                                                    PhoneAudioService.start(context, tv.host, PhoneAudioProtocol.STREAM_PORT)
                                                } else {
                                                    PhoneAudioService.stop(context)
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isAudioConnected) colors.accent else colors.cardBorder
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    isAudioConnected -> "Connected"
                                                    isAudioConnecting -> "Linking"
                                                    else -> "Connect"
                                                },
                                                color = if (isAudioConnected) colors.accent else colors.textPrimary,
                                                fontSize = 12.sp
                                            )
                                        }

                                        Button(
                                            onClick = { castCurrentPickToTv(tv.host, tv.port) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isPlayingOnThisTv) colors.innerBg else colors.accent,
                                                contentColor = if (isPlayingOnThisTv) colors.accent else colors.onAccent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = if (isPlayingOnThisTv) "Playing" else "Play on TV",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Page 1: Sleek Play History / Resume
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (historyEntries.isEmpty()) {
                        item {
                            SleekCard {
                                Text(
                                    text = "No play history yet. Movies you cast appear here so you can resume anytime.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        items(historyEntries, key = { it.title }) { entry ->
                            SleekCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.accent.copy(alpha = 0.14f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val timeLabel = if (entry.positionMs > 1_000L) {
                                            "Resume at ${SubtitleUtils.formatDuration(entry.positionMs)}" +
                                                if (entry.durationMs > 0L) " / ${SubtitleUtils.formatDuration(entry.durationMs)}" else ""
                                        } else {
                                            "Played"
                                        }
                                        Text(timeLabel, color = colors.textSecondary, fontSize = 12.sp)
                                    }
                                    IconButton(
                                        onClick = { historyEntries = historyStore.remove(entry.title) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove",
                                            tint = colors.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (entry.durationMs > 0L && entry.positionMs > 1_000L) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val frac = (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(colors.innerBg)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac)
                                                .fillMaxHeight()
                                                .background(colors.accent)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                val targetHost = activeTvHost ?: discoveredTvs.firstOrNull()?.host
                                val targetPort = discoveredTvs.firstOrNull { it.host == targetHost }?.port ?: activeTvPort

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            if (targetHost == null) {
                                                castMessage = "No TV discovered yet"
                                                scope.launch { pagerState.animateScrollToPage(0) }
                                            } else {
                                                castMediaToTv(
                                                    tvHost = targetHost,
                                                    tvPort = targetPort,
                                                    videoUri = Uri.parse(entry.videoUri),
                                                    subUri = entry.subtitleUri?.let { Uri.parse(it) },
                                                    title = entry.title,
                                                    startPosMs = entry.positionMs
                                                )
                                                scope.launch { pagerState.animateScrollToPage(0) }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accent,
                                            contentColor = colors.onAccent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (entry.positionMs > 1_000L) "Resume" else "Play",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    if (entry.positionMs > 1_000L) {
                                        OutlinedButton(
                                            onClick = {
                                                if (targetHost != null) {
                                                    castMediaToTv(
                                                        tvHost = targetHost,
                                                        tvPort = targetPort,
                                                        videoUri = Uri.parse(entry.videoUri),
                                                        subUri = entry.subtitleUri?.let { Uri.parse(it) },
                                                        title = entry.title,
                                                        startPosMs = 0L
                                                    )
                                                    scope.launch { pagerState.animateScrollToPage(0) }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, colors.cardBorder),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Replay,
                                                contentDescription = null,
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Start Over", color = colors.textPrimary, fontSize = 12.sp)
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
    }
}

@Composable
private fun SleekCard(
    content: @Composable () -> Unit
) {
    val colors = LocalPhoneColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun SegmentedTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPhoneColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.onAccent else colors.textSecondary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) colors.onAccent else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun SeekPill(
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalPhoneColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = colors.innerBg,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun VolumePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPhoneColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) colors.accent.copy(alpha = 0.16f) else colors.innerBg,
        border = BorderStroke(1.dp, if (highlighted) colors.accent else colors.cardBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) colors.accent else colors.textPrimary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = if (highlighted) colors.accent else colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactTimeBox(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit
) {
    val colors = LocalPhoneColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(42.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 4.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(2)) },
            singleLine = true,
            cursorBrush = SolidColor(colors.accent),
            textStyle = TextStyle(
                color = colors.textPrimary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        uri.lastPathSegment
    }
}
