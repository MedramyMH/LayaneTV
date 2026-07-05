package com.iptv.lowbandwidth.data.model

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize

/**
 * Channel entity representing a parsed M3U entry.
 * Optimized for minimal memory footprint on low-end devices.
 */
@Parcelize
@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["tvgId"]),
        Index(value = ["groupTitle"]),
        Index(value = ["playlistId"])
    ]
)
data class Channel(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    
    // Essential fields - always parsed
    val name: String,
    val streamUrl: String,
    val playlistId: String, // To track which playlist this belongs to
    
    // TVG metadata - used for EPG matching
    val tvgId: String? = null,
    val tvgName: String? = null,
    
    // Optional metadata - may be filtered on slow connections
    val tvgLogo: String? = null,
    val groupTitle: String? = null,
    
    // Catch-up/timeshift - filtered on <2Mbps connections
    val catchupSource: String? = null,
    val catchupDays: Int? = null,
    
    // Backup URLs for failover
    val backupUrls: String? = null, // JSON array stored as string for simplicity
    
    // Stream info
    val streamType: StreamType = StreamType.LIVE,
    val resolution: String? = null,
    
    // Metadata
    val lastPlayed: Long = 0,
    val isFavorite: Boolean = false,
    val sortOrder: Int = 0
) : Parcelable

enum class StreamType {
    LIVE,
    VOD,
    SERIES,
    RADIO
}

/**
 * Lightweight channel representation for list display.
 * Reduces memory usage when showing large channel lists.
 */
data class ChannelPreview(
    val id: Long,
    val name: String,
    val groupTitle: String?,
    val tvgLogo: String?,
    val isFavorite: Boolean
)

/**
 * Channel with current EPG program info.
 */
data class ChannelWithEpg(
    val channel: Channel,
    val currentProgram: EpgProgram?,
    val nextProgram: EpgProgram?
)
