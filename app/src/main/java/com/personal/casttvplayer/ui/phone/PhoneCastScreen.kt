package com.personal.casttvplayer.ui.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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

@Composable
fun PhoneCastScreen(
    httpClient: OkHttpClient
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioStatus by PhoneAudioService.status.collectAsState()
    val historyStore = remember { PlayHistoryStore(context) }
    var historyEntries by remember { mutableStateOf(historyStore.loadAll()) }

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
                        if (!resp.isSuccessful) {
                            Log.e("CastTvStatus", "HTTP ${resp.code} from $host:$activeTvPort")
                            return@runCatching null
                        }
                        val body = resp.body?.string().orEmpty()
                        CastProtocol.parseStatusJson(body).also {
                            if (it == null) Log.e("CastTvStatus", "parseStatusJson null for: $body")
                        }
                    }
                }.onFailure { err ->
                    Log.e("CastTvStatus", "poll /status failed: ${err.message}", err)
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
                    Log.d("CastTvResume", "Phone sending /cast json=$json")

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
                castMessage = "Playing on $tvHost"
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.Background)
            .safeDrawingPadding()
    ) {
        Text(
            text = "CastTV Player",
            color = TvPalette.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        TabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = TvPalette.Background,
            contentColor = TvPalette.Accent,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[pagerState.currentPage]),
                    color = TvPalette.Accent
                )
            }
        ) {
            Tab(
                selected = pagerState.currentPage == 0,
                onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                text = {
                    Text(
                        "Cast & Remote",
                        color = if (pagerState.currentPage == 0) TvPalette.Accent else TvPalette.TextSecondary
                    )
                }
            )
            Tab(
                selected = pagerState.currentPage == 1,
                onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                text = {
                    Text(
                        "History (${historyEntries.size})",
                        color = if (pagerState.currentPage == 1) TvPalette.Accent else TvPalette.TextSecondary
                    )
                }
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            if (page == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Movie & Subtitle picker card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = TvPalette.Surface),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { videoPicker.launch(arrayOf("video/*", "*/*")) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TvPalette.Accent,
                                            contentColor = Color.Black
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text("Pick Movie", fontSize = 13.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { subPicker.launch(arrayOf("*/*")) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text("Sub (Opt)", color = TvPalette.TextPrimary, fontSize = 13.sp)
                                    }
                                    Box {
                                        val selectedAudio = tvStatus.audioTracks.firstOrNull { it.isSelected }?.name
                                        OutlinedButton(
                                            onClick = { audioMenuExpanded = true },
                                            enabled = tvStatus.audioTracks.isNotEmpty(),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = if (selectedAudio != null) "$selectedAudio ▾" else "Audio ▾",
                                                color = if (tvStatus.audioTracks.isNotEmpty()) TvPalette.TextPrimary else TvPalette.TextSecondary,
                                                fontSize = 13.sp,
                                                maxLines = 1
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = audioMenuExpanded,
                                            onDismissRequest = { audioMenuExpanded = false },
                                            containerColor = TvPalette.Surface
                                        ) {
                                            tvStatus.audioTracks.forEach { track ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = if (track.isSelected) "● ${track.name}" else track.name,
                                                            color = if (track.isSelected) TvPalette.Accent else TvPalette.TextPrimary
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

                                if (selectedVideoName.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Movie: $selectedVideoName", color = TvPalette.TextPrimary, fontSize = 14.sp)
                                }
                                if (selectedSubName.isNotBlank()) {
                                    Text("Sub: $selectedSubName", color = TvPalette.TextSecondary, fontSize = 12.sp)
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (listenOnPhone) "Audio: Listen on Phone" else "Audio: TV Speakers",
                                        color = TvPalette.TextPrimary,
                                        fontSize = 14.sp
                                    )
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
                                        colors = SwitchDefaults.colors(checkedThumbColor = TvPalette.Accent)
                                    )
                                }

                                castMessage?.let { msg ->
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(msg, color = TvPalette.Accent, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // TV Remote Controls
                    if (activeTvHost != null) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = TvPalette.Surface),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${SubtitleUtils.formatDuration(tvStatus.currentTimeMs)} / ${
                                                SubtitleUtils.formatDuration(tvStatus.durationMs)
                                            }",
                                            color = TvPalette.TextSecondary,
                                            fontSize = 13.sp
                                        )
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
                                                thumbColor = TvPalette.Accent,
                                                activeTrackColor = TvPalette.Accent
                                            )
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { sendRemoteCommand(RemoteControlCommand.SeekBy(-30_000L)) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("-30s", color = TvPalette.TextPrimary, fontSize = 12.sp) }
                                        OutlinedButton(
                                            onClick = { sendRemoteCommand(RemoteControlCommand.SeekBy(-10_000L)) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("-10s", color = TvPalette.TextPrimary, fontSize = 12.sp) }
                                        Button(
                                            onClick = { sendRemoteCommand(RemoteControlCommand.TogglePlayPause) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TvPalette.Accent,
                                                contentColor = Color.Black
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1.2f)
                                        ) { Text(if (tvStatus.isPlaying) "Pause" else "Play", fontSize = 12.sp) }
                                        OutlinedButton(
                                            onClick = { sendRemoteCommand(RemoteControlCommand.SeekBy(10_000L)) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("+10s", color = TvPalette.TextPrimary, fontSize = 12.sp) }
                                        OutlinedButton(
                                            onClick = { sendRemoteCommand(RemoteControlCommand.SeekBy(30_000L)) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("+30s", color = TvPalette.TextPrimary, fontSize = 12.sp) }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Compact jump-to-time (HH : MM : SS)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        @Composable
                                        fun CompactTimeBox(
                                            value: String,
                                            placeholder: String,
                                            onValueChange: (String) -> Unit
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .width(48.dp)
                                                    .height(36.dp)
                                                    .border(1.dp, TvPalette.TextSecondary, RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 4.dp)
                                            ) {
                                                if (value.isEmpty()) {
                                                    Text(
                                                        text = placeholder,
                                                        color = TvPalette.TextSecondary,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                                BasicTextField(
                                                    value = value,
                                                    onValueChange = { onValueChange(it.filter(Char::isDigit).take(2)) },
                                                    singleLine = true,
                                                    cursorBrush = SolidColor(TvPalette.Accent),
                                                    textStyle = TextStyle(
                                                        color = TvPalette.TextPrimary,
                                                        fontSize = 13.sp,
                                                        textAlign = TextAlign.Center
                                                    ),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }

                                        CompactTimeBox(jumpHours, "HH") { jumpHours = it }
                                        Text(":", color = TvPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        CompactTimeBox(jumpMinutes, "MM") { jumpMinutes = it }
                                        Text(":", color = TvPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TvPalette.Accent,
                                                contentColor = Color.Black
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                            modifier = Modifier.height(36.dp)
                                        ) { Text("Jump", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }

                    // Live Phone Audio Status Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = TvPalette.Surface),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val statusLabel = when (val s = audioStatus) {
                                    PhoneAudioStatus.Idle -> "Phone Audio: Idle"
                                    is PhoneAudioStatus.Connecting -> "Connecting audio to ${s.host}..."
                                    is PhoneAudioStatus.Playing -> "Listening from ${s.host}"
                                    is PhoneAudioStatus.Error -> "Audio Error: ${s.message}"
                                }
                                Text(
                                    text = statusLabel,
                                    color = if (audioStatus is PhoneAudioStatus.Error) TvPalette.Error else TvPalette.TextPrimary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (audioStatus is PhoneAudioStatus.Connecting || audioStatus is PhoneAudioStatus.Playing) {
                                    Button(
                                        onClick = {
                                            listenOnPhone = false
                                            lastAudioToggleMs = SystemClock.elapsedRealtime()
                                            if (activeTvHost != null && tvStatus.title.isNotBlank()) {
                                                sendRemoteCommand(RemoteControlCommand.SetPhoneAudio(false))
                                            }
                                            PhoneAudioService.stop(context)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TvPalette.Error)
                                    ) { Text("Stop Audio") }
                                }
                            }
                        }
                    }

                    item { Text("TVs on Wi-Fi", color = TvPalette.TextSecondary, fontSize = 13.sp) }

                    if (discoveredTvs.isEmpty()) {
                        item {
                            Text(
                                text = "Open CastTV Player on your TV to auto-discover.",
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        items(discoveredTvs, key = { it.host }) { tv ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = TvPalette.Surface),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tv.name, color = TvPalette.TextPrimary, fontSize = 15.sp)
                                        Text(tv.host, color = TvPalette.TextSecondary, fontSize = 12.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val isAudioConnected = (audioStatus as? PhoneAudioStatus.Playing)?.host == tv.host
                                        val isAudioConnecting = (audioStatus as? PhoneAudioStatus.Connecting)?.host == tv.host
                                        val isPlayingOnThisTv = activeTvHost == tv.host && tvStatus.isPlaying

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
                                            }
                                        ) {
                                            Text(
                                                text = when {
                                                    isAudioConnected -> "Connected"
                                                    isAudioConnecting -> "Connecting"
                                                    else -> "Connect"
                                                },
                                                color = if (isAudioConnected) TvPalette.Accent else TvPalette.TextPrimary
                                            )
                                        }
                                        Button(
                                            onClick = { castCurrentPickToTv(tv.host, tv.port) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isPlayingOnThisTv) TvPalette.SurfaceFocused else TvPalette.Accent,
                                                contentColor = if (isPlayingOnThisTv) TvPalette.Accent else Color.Black
                                            )
                                        ) {
                                            Text(if (isPlayingOnThisTv) "Playing" else "Play on TV")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Page 1: Play History / Resume
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (historyEntries.isEmpty()) {
                        item {
                            Text(
                                text = "No play history yet. Movies you cast from your phone appear here for quick resume.",
                                color = TvPalette.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        items(historyEntries, key = { it.title }) { entry ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = TvPalette.Surface),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = entry.title,
                                        color = TvPalette.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val timeLabel = if (entry.positionMs > 0L) {
                                        "Resume at ${SubtitleUtils.formatDuration(entry.positionMs)}" +
                                            if (entry.durationMs > 0L) " / ${SubtitleUtils.formatDuration(entry.durationMs)}" else ""
                                    } else {
                                        "Played"
                                    }
                                    Text(timeLabel, color = TvPalette.TextSecondary, fontSize = 12.sp)

                                    if (entry.durationMs > 0L && entry.positionMs > 0L) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val frac = (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(Color.White.copy(alpha = 0.2f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(frac)
                                                    .fillMaxHeight()
                                                    .background(TvPalette.Accent)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    val targetHost = activeTvHost
                                        ?: discoveredTvs.firstOrNull()?.host
                                    val targetPort = discoveredTvs.firstOrNull { it.host == targetHost }?.port
                                        ?: activeTvPort

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (targetHost == null) {
                                                    castMessage = "No TV discovered yet — enter TV IP on Cast tab"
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
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TvPalette.Accent,
                                                contentColor = Color.Black
                                            )
                                        ) {
                                            Text(if (entry.positionMs > 1_000L) "Resume" else "Play")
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
                                                }
                                            ) { Text("Start Over", color = TvPalette.TextPrimary) }
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        OutlinedButton(
                                            onClick = { historyEntries = historyStore.remove(entry.title) }
                                        ) { Text("Remove", color = TvPalette.Error) }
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
