package com.iptv.lowbandwidth.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.ChannelPreview
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Channel operations.
 * Optimized for efficient queries on large channel lists.
 */
@Dao
interface ChannelDao {
    
    // ==================== INSERT OPERATIONS ====================
    
    /**
     * Insert a single channel.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(channel: Channel): Long
    
    /**
     * Batch insert channels - more efficient for large playlists.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<Channel>)
    
    // ==================== QUERY OPERATIONS ====================
    
    /**
     * Get all channels for a playlist.
     * Returns Flow for reactive updates.
     */
    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY sortOrder")
    fun getChannelsByPlaylist(playlistId: String): Flow<List<Channel>>
    
    /**
     * Get lightweight channel previews for list display.
     * Reduces memory usage for large lists.
     */
    @Query("""
        SELECT id, name, groupTitle, tvgLogo, isFavorite 
        FROM channels 
        WHERE playlistId = :playlistId 
        ORDER BY sortOrder
    """)
    fun getChannelPreviews(playlistId: String): Flow<List<ChannelPreview>>
    
    /**
     * Paginated channel loading - prevents loading entire list at once.
     */
    @Query("""
        SELECT * FROM channels 
        WHERE playlistId = :playlistId 
        ORDER BY sortOrder 
        LIMIT :limit OFFSET :offset
    """)
    suspend fun getChannelsPaginated(
        playlistId: String, 
        limit: Int, 
        offset: Int
    ): List<Channel>
    
    /**
     * Get channel by ID.
     */
    @Query("SELECT * FROM channels WHERE id = :channelId")
    suspend fun getChannelById(channelId: Long): Channel?
    
    /**
     * Get channels by group.
     */
    @Query("""
        SELECT * FROM channels 
        WHERE playlistId = :playlistId AND groupTitle = :groupTitle 
        ORDER BY sortOrder
    """)
    fun getChannelsByGroup(playlistId: String, groupTitle: String): Flow<List<Channel>>
    
    /**
     * Get all unique groups in a playlist.
     */
    @Query("""
        SELECT DISTINCT groupTitle FROM channels 
        WHERE playlistId = :playlistId AND groupTitle IS NOT NULL 
        ORDER BY groupTitle
    """)
    suspend fun getGroupsForPlaylist(playlistId: String): List<String>
    
    /**
     * Get favorite channels.
     */
    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name")
    fun getFavoriteChannels(): Flow<List<Channel>>
    
    /**
     * Get recently played channels.
     */
    @Query("SELECT * FROM channels WHERE lastPlayed > 0 ORDER BY lastPlayed DESC LIMIT :limit")
    fun getRecentChannels(limit: Int = 20): Flow<List<Channel>>
    
    /**
     * Search channels by name.
     */
    @Query("""
        SELECT * FROM channels 
        WHERE playlistId = :playlistId 
        AND (name LIKE '%' || :query || '%' OR tvgName LIKE '%' || :query || '%')
        ORDER BY 
            CASE 
                WHEN name LIKE :query || '%' THEN 0
                WHEN name LIKE '%' || :query || '%' THEN 1
                ELSE 2
            END,
            name
        LIMIT :limit
    """)
    suspend fun searchChannels(playlistId: String, query: String, limit: Int = 50): List<Channel>
    
    /**
     * Get channel count for a playlist.
     */
    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId")
    suspend fun getChannelCount(playlistId: String): Int
    
    // ==================== UPDATE OPERATIONS ====================
    
    /**
     * Update channel.
     */
    @Update
    suspend fun updateChannel(channel: Channel)
    
    /**
     * Toggle favorite status.
     */
    @Query("UPDATE channels SET isFavorite = NOT isFavorite WHERE id = :channelId")
    suspend fun toggleFavorite(channelId: Long)
    
    /**
     * Update last played timestamp.
     */
    @Query("UPDATE channels SET lastPlayed = :timestamp WHERE id = :channelId")
    suspend fun updateLastPlayed(channelId: Long, timestamp: Long = System.currentTimeMillis())
    
    // ==================== DELETE OPERATIONS ====================
    
    /**
     * Delete all channels for a playlist.
     */
    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsByPlaylist(playlistId: String)
    
    /**
     * Delete a single channel.
     */
    @Query("DELETE FROM channels WHERE id = :channelId")
    suspend fun deleteChannel(channelId: Long)
    
    /**
     * Clear all channels.
     */
    @Query("DELETE FROM channels")
    suspend fun clearAllChannels()
    
    // ==================== TRANSACTION OPERATIONS ====================
    
    /**
     * Replace all channels for a playlist atomically.
     * Useful when refreshing from network.
     */
    @Transaction
    suspend fun replacePlaylistChannels(playlistId: String, channels: List<Channel>) {
        deleteChannelsByPlaylist(playlistId)
        insertChannels(channels)
    }
}
