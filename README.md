# CastTV Player

A standalone, unified **Android TV + Mobile Cast & Remote** application built with **Kotlin**, **Jetpack Compose**, and **AndroidX Media3 (`1.5.1`)** (with `media3-ffmpeg-decoder` for broad codec/audio support).

Install the single APK on both your Android phone and Android TV to browse/cast local videos and subtitles over Wi-Fi, control playback remotely, and route TV audio to your phone for private listening.

---

## Features

### Mobile (Cast & Remote)
- **Local Movie & Subtitle Picker**: Select local video files and external subtitle tracks directly from your phone.
- **TV Wi-Fi Discovery**: Automatic LAN discovery of CastTV Player receivers on Android TV (`UDP 8992` / `HTTP 8991`).
- **HTTP Media Hosting**: Built-in foreground HTTP media server (`HTTP 8090`) with range-request seeking support.
- **Full Remote Control**: Play/pause, seek bar, `HH:MM:SS` exact time jump, `Vol-` / `Vol+` / `Mute`, and audio track selector.
- **Two-Way Phone Audio Sync**: Toggle **Listen on Phone** / **Play Audio on TV** from either the phone or TV, keeping playback in sync.
- **Swipeable Play History**: Persistent playback history with **Resume** and **Start Over** actions.
- **Automatic Light / Dark Theme**: Adapts seamlessly to system theme on mobile.
- **Background Persistence**: Foreground services (`PhoneMediaHostService`, `PhoneAudioService`), `WakeLock`, `WifiLock`, and battery-optimization exemption support to keep casting and audio streaming alive with the screen off.

### Android TV (Receiver & Player)
- **Cast Receiver & Media3 Player**: Receives cast sessions from the phone and plays local/network/UPnP media with hardware + FFmpeg software decoding (`org.jellyfin.media3:media3-ffmpeg-decoder`).
- **On-Screen Display (OSD) & D-Pad Controls**: TV-friendly Compose UI (`androidx.tv:tv-material`, `tv-foundation`) with track selection, subtitle customization, and time jump.
- **Night Mode (DRC)**: Dynamic Range Compression volume leveling for late-night viewing.
- **UPnP / DLNA Browser**: Built-in SSDP discovery and ContentDirectory browser for local media servers.

---

## Download & Install

Grab the latest signed APK from [GitHub Releases](https://github.com/nagendransm/CastTvPlayer/releases/latest):

- **Release Asset:** `app-release-signed.apk` (supports `armeabi-v7a` and `arm64-v8a`, Android 8.0+ / API 26+)

Install the **same APK** on both your Android Phone and your Android TV (via ADB or sideloading):

```bash
adb install -r app-release-signed.apk
```

---

## Network Ports

| Service | Protocol / Port | Purpose |
|---|---|---|
| TV Discovery | `UDP 8992` | Broadcast/discovery of TV receiver on LAN |
| TV Cast Receiver | `HTTP 8991` | Cast commands, remote control, playback & audio state sync |
| Phone Media Host | `HTTP 8090` | Streams selected local video & subtitle files to the TV |

> Both devices must be on the same Wi-Fi / LAN subnet.

---

## Build from Source

### Requirements
- Android Studio / Gradle JDK 17
- Android SDK `compileSdk 35`, `minSdk 26`, `targetSdk 35`

### Build Commands

```bash
# Debug build
./gradlew assembleDebug

# Release build (minified & resource-shrunk)
./gradlew assembleRelease
```

---

## Project Structure

```text
app/src/main/java/com/personal/casttvplayer/
├── MainActivity.kt                  # Unified TV / Mobile entry point
├── audio/                           # Two-way Phone Audio server, protocol & foreground service
├── cast/                            # PhoneMediaHostService (8090), TvCastReceiver (8991/8992), PlayHistoryStore
├── model/                           # Shared cast, media & UPnP data models
├── player/                          # Media3PlayerController (ExoPlayer + FFmpeg + DRC) & SubtitleUtils
├── ui/
│   ├── browser/                     # UPnP/DLNA server list & folder browser
│   ├── phone/                       # Mobile Cast & Remote screen
│   ├── player/                      # TV PlayerScreen, PlayerOsd & SubtitleDialog
│   └── theme/                       # Material 3 Light/Dark & TV theming
└── upnp/                            # SSDP client, device description & DIDL-Lite parsers
```

---

## License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for details.

> GPL-3.0 is used to remain compliant with `org.jellyfin.media3:media3-ffmpeg-decoder`, which is licensed under GPL-3.0.

