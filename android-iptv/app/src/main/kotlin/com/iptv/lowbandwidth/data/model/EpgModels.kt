package com.iptv.lowbandwidth.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * EPG Program entity for storing TV guide data.
 * Indexed for efficient queries by channel and time range.
 */
@Entity(
    tableName = "epg_programs",
    indices = [
        Index(value = ["channelId"]),
        Index(value = ["startTime"]),
        Index(value = ["channelId", "startTime"]),
        Index(value = ["channelId", "startTime", "endTime"])
    ]
)
data class EpgProgram(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    
    val channelId: String, // Maps to tvg-id
    val title: String,
    val startTime: Long, // Unix timestamp
    val endTime: Long,   // Unix timestamp
    
    // Optional fields - may be skipped on slow connections
    val description: String? = null,
    val category: String? = null,
    val iconUrl: String? = null,
    
    // Episode info
    val episodeNum: String? = null,
    val seasonNum: String? = null,
    
    // Cache metadata
    val sourceId: String = "", // Which EPG source this came from
    val cachedAt: Long = System.currentTimeMillis()
)

/**
 * EPG source configuration.
 */
@Entity(tableName = "epg_sources")
data class EpgSource(
    @PrimaryKey
    val id: String,
    val name: String,
    val url: String,
    val isEnabled: Boolean = true,
    val priority: Int = 0,
    val lastSyncTime: Long = 0,
    val lastSyncStatus: SyncStatus = SyncStatus.NEVER_SYNCED,
    val supportsGzip: Boolean = true,
    val regionCode: String? = null
)

enum class SyncStatus {
    NEVER_SYNCED,
    SUCCESS,
    FAILED,
    IN_PROGRESS
}

/**
 * EPG cache metadata for tracking freshness.
 */
@Entity(tableName = "epg_cache_info")
data class EpgCacheInfo(
    @PrimaryKey
    val sourceId: String,
    val lastUpdated: Long,
    val expiresAt: Long,
    val programCount: Int,
    val fileSizeBytes: Long
)

/**
 * Known reliable free EPG sources for 2026.
 */
object DefaultEpgSources {
    val SOURCES = listOf(
        EpgSource(
            id = "epg_best",
            name = "EPG.best (Global)",
            url = "https://epg.best/xmltv.xml.gz",
            priority = 1,
            supportsGzip = true,
            regionCode = "global"
        ),
        EpgSource(
            id = "iptv_org_epg",
            name = "IPTV-Org EPG (Community)",
            url = "https://iptv-org.github.io/epg/guides/en/all.xml.gz",
            priority = 2,
            supportsGzip = true,
            regionCode = "en"
        ),
        EpgSource(
            id = "epgshare01",
            name = "EPGShare01 (Regional)",
            url = "https://epgshare01.online/epg.xml.gz",
            priority = 3,
            supportsGzip = true,
            regionCode = "eu"
        ),
        EpgSource(
            id = "iptv_org_us",
            name = "IPTV-Org US",
            url = "https://iptv-org.github.io/epg/guides/us/all.xml.gz",
            priority = 4,
            supportsGzip = true,
            regionCode = "us"
        ),
        EpgSource(
            id = "iptv_org_uk",
            name = "IPTV-Org UK",
            url = "https://iptv-org.github.io/epg/guides/uk/all.xml.gz",
            priority = 5,
            supportsGzip = true,
            regionCode = "uk"
        )
    )
}
