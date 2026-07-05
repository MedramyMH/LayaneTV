package com.iptv.lowbandwidth.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.iptv.lowbandwidth.data.model.EpgCacheInfo
import com.iptv.lowbandwidth.data.model.EpgProgram
import com.iptv.lowbandwidth.data.model.EpgSource
import com.iptv.lowbandwidth.data.model.SyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for EPG operations.
 * Optimized for efficient program lookups and cache management.
 */
@Dao
interface EpgDao {
    
    // ==================== PROGRAM OPERATIONS ====================
    
    /**
     * Batch insert programs - efficient for large EPG files.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrograms(programs: List<EpgProgram>)
    
    /**
     * Get current program for a channel.
     */
    @Query("""
        SELECT * FROM epg_programs 
        WHERE channelId = :channelId 
        AND startTime <= :currentTime 
        AND endTime > :currentTime 
        LIMIT 1
    """)
    suspend fun getCurrentProgram(channelId: String, currentTime: Long = System.currentTimeMillis()): EpgProgram?
    
    /**
     * Get next program for a channel.
     */
    @Query("""
        SELECT * FROM epg_programs 
        WHERE channelId = :channelId 
        AND startTime > :currentTime 
        ORDER BY startTime ASC 
        LIMIT 1
    """)
    suspend fun getNextProgram(channelId: String, currentTime: Long = System.currentTimeMillis()): EpgProgram?
    
    /**
     * Get programs for a channel within a time range.
     */
    @Query("""
        SELECT * FROM epg_programs 
        WHERE channelId = :channelId 
        AND startTime >= :startTime 
        AND startTime < :endTime 
        ORDER BY startTime ASC
    """)
    suspend fun getProgramsForChannel(
        channelId: String, 
        startTime: Long, 
        endTime: Long
    ): List<EpgProgram>
    
    /**
     * Get programs for multiple channels (batch query for EPG grid).
     */
    @Query("""
        SELECT * FROM epg_programs 
        WHERE channelId IN (:channelIds) 
        AND startTime >= :startTime 
        AND startTime < :endTime 
        ORDER BY channelId, startTime ASC
    """)
    suspend fun getProgramsForChannels(
        channelIds: List<String>, 
        startTime: Long, 
        endTime: Long
    ): List<EpgProgram>
    
    /**
     * Get today's programs for a channel.
     */
    @Query("""
        SELECT * FROM epg_programs 
        WHERE channelId = :channelId 
        AND startTime >= :dayStart 
        AND startTime < :dayEnd 
        ORDER BY startTime ASC
    """)
    fun getTodaysPrograms(
        channelId: String, 
        dayStart: Long, 
        dayEnd: Long
    ): Flow<List<EpgProgram>>
    
    /**
     * Search programs by title.
     */
    @Query("""
        SELECT * FROM epg_programs 
        WHERE title LIKE '%' || :query || '%' 
        AND startTime >= :startTime 
        ORDER BY startTime ASC 
        LIMIT :limit
    """)
    suspend fun searchPrograms(
        query: String, 
        startTime: Long = System.currentTimeMillis(),
        limit: Int = 100
    ): List<EpgProgram>
    
    /**
     * Delete old programs to manage database size.
     */
    @Query("DELETE FROM epg_programs WHERE endTime < :cutoffTime")
    suspend fun deleteOldPrograms(cutoffTime: Long)
    
    /**
     * Delete programs from a specific source.
     */
    @Query("DELETE FROM epg_programs WHERE sourceId = :sourceId")
    suspend fun deleteProgramsBySource(sourceId: String)
    
    /**
     * Get program count by source.
     */
    @Query("SELECT COUNT(*) FROM epg_programs WHERE sourceId = :sourceId")
    suspend fun getProgramCountBySource(sourceId: String): Int
    
    /**
     * Clear all programs.
     */
    @Query("DELETE FROM epg_programs")
    suspend fun clearAllPrograms()
    
    // ==================== SOURCE OPERATIONS ====================
    
    /**
     * Insert or update EPG source.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSource(source: EpgSource)
    
    /**
     * Insert multiple sources.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSources(sources: List<EpgSource>)
    
    /**
     * Get all EPG sources.
     */
    @Query("SELECT * FROM epg_sources ORDER BY priority ASC")
    fun getAllSources(): Flow<List<EpgSource>>
    
    /**
     * Get enabled EPG sources.
     */
    @Query("SELECT * FROM epg_sources WHERE isEnabled = 1 ORDER BY priority ASC")
    suspend fun getEnabledSources(): List<EpgSource>
    
    /**
     * Get source by ID.
     */
    @Query("SELECT * FROM epg_sources WHERE id = :sourceId")
    suspend fun getSourceById(sourceId: String): EpgSource?
    
    /**
     * Update source sync status.
     */
    @Query("""
        UPDATE epg_sources 
        SET lastSyncTime = :syncTime, lastSyncStatus = :status 
        WHERE id = :sourceId
    """)
    suspend fun updateSourceSyncStatus(
        sourceId: String, 
        syncTime: Long = System.currentTimeMillis(),
        status: SyncStatus
    )
    
    /**
     * Toggle source enabled state.
     */
    @Query("UPDATE epg_sources SET isEnabled = NOT isEnabled WHERE id = :sourceId")
    suspend fun toggleSourceEnabled(sourceId: String)
    
    // ==================== CACHE INFO OPERATIONS ====================
    
    /**
     * Insert or update cache info.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCacheInfo(cacheInfo: EpgCacheInfo)
    
    /**
     * Get cache info for a source.
     */
    @Query("SELECT * FROM epg_cache_info WHERE sourceId = :sourceId")
    suspend fun getCacheInfo(sourceId: String): EpgCacheInfo?
    
    /**
     * Check if cache is valid (not expired).
     */
    @Query("""
        SELECT CASE 
            WHEN expiresAt > :currentTime THEN 1 
            ELSE 0 
        END 
        FROM epg_cache_info 
        WHERE sourceId = :sourceId
    """)
    suspend fun isCacheValid(sourceId: String, currentTime: Long = System.currentTimeMillis()): Boolean
    
    /**
     * Delete cache info.
     */
    @Query("DELETE FROM epg_cache_info WHERE sourceId = :sourceId")
    suspend fun deleteCacheInfo(sourceId: String)
    
    // ==================== TRANSACTION OPERATIONS ====================
    
    /**
     * Atomically replace all programs for a source.
     */
    @Transaction
    suspend fun replaceSourcePrograms(sourceId: String, programs: List<EpgProgram>) {
        deleteProgramsBySource(sourceId)
        insertPrograms(programs)
    }
    
    /**
     * Clean up old data and optimize database.
     */
    @Transaction
    suspend fun cleanupOldData(
        programCutoff: Long = System.currentTimeMillis() - 24 * 60 * 60 * 1000 // 24 hours ago
    ) {
        deleteOldPrograms(programCutoff)
    }
}
