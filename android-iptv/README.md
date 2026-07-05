# Android IPTV Player - Low-Bandwidth Optimized

A lightweight, free, and open-source IPTV player for Android, specifically optimized for users with slow or unstable internet connections.

## 🎯 Key Features

### 1. Lazy M3U Parsing
- **Chunk-based processing**: Parses 50 channels at a time using Kotlin Flow
- **Compiled regex patterns**: Pre-compiled patterns for efficient EXTINF parsing
- **Connection-aware filtering**: Automatically skips logos/catch-up metadata on connections <2 Mbps
- **Memory efficient**: Handles 40,000+ channel playlists without OutOfMemory errors

### 2. Free EPG Integration
Pre-configured with reliable 2026 EPG sources:
- `epg.best` - Global, high reliability
- `iptv-org/epg` - Open-source, community maintained
- `epgshare01.online` - Regional support (EU)

**Optimizations:**
- GZIP compression support (reduces 50MB files to ~5MB)
- 24-hour local caching via Room Database
- Background sync via WorkManager
- Smart matching: tvg-id primary, fuzzy name fallback

### 3. Drip-Feeding Buffer Strategy
Custom ExoPlayer/Media3 configuration that continuously refills the buffer:

```kotlin
val loadControl = DefaultLoadControl.Builder()
    .setBufferDurationsMs(
        minBufferMs = 15000,        // Start refilling at 15s
        maxBufferMs = 60000,        // Max 60s (saves RAM)
        bufferForPlaybackMs = 2500, // Start playing after 2.5s
        bufferForPlaybackAfterRebufferMs = 5000
    )
    .build()
```

**Why it works**: Traditional buffering fills once and stops, causing stuttering when network dips. Drip-feeding maintains a continuous safety net.

### 4. Smart Retry & Failover
- Exponential backoff: 1s → 2s → 4s → 8s
- 3 retry attempts before failover
- Automatic switch to backup URLs from `#EXT-X-MEDIA` tags
- Friendly "Reconnecting..." UI instead of crashes

## 📱 Requirements

| Requirement | Value |
|------------|-------|
| Min API Level | 21 (Android 5.0) |
| Target API | 34 (Android 14) |
| Architecture | ARM, ARM64, x86, x86_64 |
| RAM | 512MB minimum |

## 🏗️ Architecture

```
com.iptv.lowbandwidth/
├── data/
│   ├── model/          # Channel, EpgProgram, Playlist entities
│   ├── parser/         # M3UParser, EpgParser (Flow-based)
│   ├── local/          # Room Database + DAOs
│   └── repository/     # PlaylistRepository, EpgRepository
├── network/
│   └── NetworkMonitor  # Connection quality detection
├── player/
│   ├── PlayerConfig    # ExoPlayer setup with drip-feed buffer
│   └── StreamPlayer    # Retry logic and failover handling
├── worker/
│   └── EpgSyncWorker   # Background EPG sync (24h interval)
└── ui/
    ├── components/     # PlayerOverlay (Compose)
    ├── screen/         # PlayerScreen, ChannelListScreen
    └── viewmodel/      # PlayerViewModel
```

## 📦 Dependencies

```kotlin
// Media3/ExoPlayer
implementation("androidx.media3:media3-exoplayer:1.2.1")
implementation("androidx.media3:media3-exoplayer-hls:1.2.1")
implementation("androidx.media3:media3-ui:1.2.1")

// Room Database
implementation("androidx.room:room-runtime:2.6.1")
implementation("androidx.room:room-ktx:2.6.1")

// WorkManager
implementation("androidx.work:work-runtime-ktx:2.9.0")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

// OkHttp
implementation("com.squareup.okhttp3:okhttp:4.12.0")

// Compose
implementation(platform("androidx.compose:compose-bom:2024.01.00"))
```

## 🚀 Usage

### Adding a Playlist
```kotlin
val repository = PlaylistRepository(...)

// Add playlist
val playlist = repository.addPlaylist(
    name = "My IPTV",
    url = "https://example.com/playlist.m3u"
)

// Sync with progress tracking
repository.syncProgress.collect { progress ->
    when (progress) {
        is SyncProgress.Parsing -> {
            Log.d("Sync", "Parsed ${progress.progress.channelsParsed} channels")
        }
        is SyncProgress.Complete -> {
            Log.d("Sync", "Done! ${progress.channelCount} channels")
        }
    }
}
```

### Playing a Channel
```kotlin
val playerViewModel: PlayerViewModel by viewModels()

// Play channel
playerViewModel.playChannel(channel)

// Observe player state
playerViewModel.playerState.collect { state ->
    when {
        state.isBuffering -> showBufferingUI()
        state.isError -> showErrorUI(state.errorMessage)
        state.isPlaying -> hideOverlays()
    }
}

// Observe UI messages
playerViewModel.uiMessage.collect { message ->
    when (message) {
        is UiMessage.Reconnecting -> {
            showReconnecting(message.attempt, message.maxAttempts)
        }
        is UiMessage.TryingBackup -> {
            showBackupMessage()
        }
    }
}
```

### Syncing EPG
```kotlin
// Schedule background sync (every 24 hours)
EpgSyncWorker.schedule(context)

// Manual sync
val repository = EpgRepository(...)
when (val result = repository.syncAllEpg()) {
    is EpgSyncResult.Success -> {
        Log.d("EPG", "Synced ${result.programCount} programs")
    }
    is EpgSyncResult.PartialSuccess -> {
        Log.w("EPG", "Partial: ${result.errors}")
    }
}
```

## ⚙️ Configuration

### Buffer Settings (PlayerConfig.kt)
```kotlin
// For normal devices
minBufferMs = 15_000      // 15 seconds
maxBufferMs = 60_000      // 60 seconds
bufferForPlaybackMs = 2_500

// For low-memory devices
minBufferMs = 10_000
maxBufferMs = 30_000
```

### Quality Adaptation
```kotlin
// Initial bandwidth estimate (conservative)
val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
    .setInitialBitrateEstimate(500_000L)  // 500 Kbps
    .build()

// Max resolution limits by connection quality
QualityLevel.EXCELLENT -> Int.MAX_VALUE  // No limit
QualityLevel.GOOD -> 1080
QualityLevel.MODERATE -> 720
QualityLevel.SLOW -> 480
QualityLevel.VERY_SLOW -> 360
```

## 📝 License

This project is 100% free and open-source under the MIT License.

## 🤝 Contributing

Contributions welcome! Please focus on:
- Memory optimization for low-end devices
- Additional EPG source support
- UI/UX improvements for TV remotes
- Codec compatibility testing
