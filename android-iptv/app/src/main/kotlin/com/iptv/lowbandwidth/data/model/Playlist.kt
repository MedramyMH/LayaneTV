package com.iptv.lowbandwidth.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Playlist entity for managing M3U sources.
 */
@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey
    val id: String,
    val name: String,
    val url: String,
    val type: PlaylistType = PlaylistType.M3U,
    
    // Sync metadata
    val lastSyncTime: Long = 0,
    val lastSyncStatus: SyncStatus = SyncStatus.NEVER_SYNCED,
    val channelCount: Int = 0,
    
    // User preferences
    val isActive: Boolean = true,
    val autoRefresh: Boolean = true,
    val refreshIntervalHours: Int = 24,
    
    // Credentials (for Xtream API)
    val username: String? = null,
    val password: String? = null,
    
    // Optimization settings
    val filterNonEssentialMetadata: Boolean = false, // Auto-enabled on slow connections
    val maxChannelsToLoad: Int = -1 // -1 = unlimited
)

enum class PlaylistType {
    M3U,
    M3U8,
    XTREAM_API
}

/**
 * Parsing progress for UI updates during lazy loading.
 */
data class ParsingProgress(
    val totalLines: Int,
    val processedLines: Int,
    val channelsParsed: Int,
    val currentGroup: String?,
    val estimatedTimeRemaining: Long? // milliseconds
)

/**
 * Connection quality assessment.
 */
data class ConnectionQuality(
    val speedBps: Long, // bits per second
    val latencyMs: Int,
    val isStable: Boolean,
    val qualityLevel: QualityLevel
) {
    val speedMbps: Float get() = speedBps / 1_000_000f
    
    val shouldFilterMetadata: Boolean get() = speedMbps < 2.0f
}

enum class QualityLevel {
    EXCELLENT,  // >10 Mbps
    GOOD,       // 5-10 Mbps
    MODERATE,   // 2-5 Mbps
    SLOW,       // 0.5-2 Mbps
    VERY_SLOW   // <0.5 Mbps
}
