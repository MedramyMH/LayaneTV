package com.iptv.lowbandwidth.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.iptv.lowbandwidth.data.model.Playlist
import com.iptv.lowbandwidth.data.model.SyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Playlist operations.
 */
@Dao
interface PlaylistDao {
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist)
    
    @Update
    suspend fun updatePlaylist(playlist: Playlist)
    
    @Query("SELECT * FROM playlists ORDER BY name")
    fun getAllPlaylists(): Flow<List<Playlist>>
    
    @Query("SELECT * FROM playlists WHERE isActive = 1 ORDER BY name")
    fun getActivePlaylists(): Flow<List<Playlist>>
    
    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: String): Playlist?
    
    @Query("""
        UPDATE playlists 
        SET lastSyncTime = :syncTime, 
            lastSyncStatus = :status, 
            channelCount = :channelCount 
        WHERE id = :playlistId
    """)
    suspend fun updateSyncStatus(
        playlistId: String,
        syncTime: Long,
        status: SyncStatus,
        channelCount: Int
    )
    
    @Query("UPDATE playlists SET isActive = :isActive WHERE id = :playlistId")
    suspend fun setPlaylistActive(playlistId: String, isActive: Boolean)
    
    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)
    
    @Query("SELECT COUNT(*) FROM playlists")
    suspend fun getPlaylistCount(): Int
}
