package com.personal.casttvplayer.model

data class UpnpServer(
    val udn: String,
    val friendlyName: String,
    val locationUrl: String,
    val controlUrl: String,
    val manufacturer: String = ""
)

data class SubtitleResource(
    val url: String,
    val mimeType: String = "",
    val language: String = "",
    val label: String = ""
)

sealed interface UpnpItem {
    val id: String
    val parentId: String
    val title: String

    data class Container(
        override val id: String,
        override val parentId: String,
        override val title: String,
        val childCount: Int = 0
    ) : UpnpItem

    data class VideoItem(
        override val id: String,
        override val parentId: String,
        override val title: String,
        val streamUrl: String,
        val mimeType: String = "",
        val durationMs: Long = 0L,
        val resolution: String = "",
        val sizeBytes: Long = 0L,
        val subtitleUrls: List<SubtitleResource> = emptyList()
    ) : UpnpItem
}

data class MediaTrack(
    val id: Int,
    val name: String,
    val isSelected: Boolean
)

enum class SubtitleSize(val label: String, val fraction: Float) {
    SMALL("Small", 0.042f),
    NORMAL("Normal", 0.0533f),
    LARGE("Large", 0.068f),
    EXTRA_LARGE("Extra Large", 0.085f)
}

enum class SubtitleBackground(val label: String, val alpha: Int) {
    OFF("Off", 0),
    SEMI("Semi", 150),
    SOLID("Solid", 255)
}

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom")
}

data class PlaybackProgress(
    val currentTimeMs: Long = 0L,
    val durationMs: Long = 0L
)

data class PlayerUiState(
    val title: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val volume: Int = 100,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val aspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val audioTracks: List<MediaTrack> = emptyList(),
    val subtitleTracks: List<MediaTrack> = emptyList(),
    val subtitleDelayMs: Long = 0L,
    val subtitleSize: SubtitleSize = SubtitleSize.NORMAL,
    val subtitleBackground: SubtitleBackground = SubtitleBackground.SEMI,
    val phoneAudioEnabled: Boolean = false,
    val nightModeEnabled: Boolean = false,
    val errorMessage: String? = null
)

data class CastRequest(
    val title: String,
    val videoUrl: String,
    val subtitleUrl: String? = null,
    val phoneAudio: Boolean = true,
    val startPositionMs: Long = 0L
)
