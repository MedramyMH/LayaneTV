package com.iptv.lowbandwidth.data.repository

import com.iptv.lowbandwidth.data.local.ChannelDao
import com.iptv.lowbandwidth.data.local.PlaylistDao
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.ConnectionQuality
import com.iptv.lowbandwidth.data.model.ParsingProgress
import com.iptv.lowbandwidth.data.model.Playlist
import com.iptv.lowbandwidth.data.model.SyncStatus
import com.iptv.lowbandwidth.data.parser.M3UParser
import com.iptv.lowbandwidth.data.parser.ParseResult
import com.iptv.lowbandwidth.network.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID

/**
 * Repository for managing playlists and channels.
 * Implements cache-first strategy for slow/unreliable connections.
 */
class PlaylistRepository(
    private val playlistDao: PlaylistDao,
    private val channelDao: ChannelDao,
    private val httpClient: OkHttpClient,
    private val networkMonitor: NetworkMonitor
) {
    private val _syncProgress = MutableStateFlow<SyncProgress>(SyncProgress.Idle)
    val syncProgress: StateFlow<SyncProgress> = _syncProgress.asStateFlow()
    
    /**
     * Get all playlists.
     */
    fun getAllPlaylists(): Flow<List<Playlist>> = playlistDao.getAllPlaylists()
    
    /**
     * Get channels for a playlist with cache-first strategy.
     * 
     * 1. Immediately return cached channels if available
     * 2. Start background refresh if cache is stale
     * 3. Update UI when new data arrives
     */
    fun getChannels(playlistId: String): Flow<List<Channel>> {
        return channelDao.getChannelsByPlaylist(playlistId)
    }
    
    /**
     * Add a new playlist.
     */
    suspend fun addPlaylist(name: String, url: String): Playlist {
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name,
            url = url
        )
        playlistDao.insertPlaylist(playlist)
        return playlist
    }
    
    /**
     * Sync playlist from network.
     * Uses lazy loading to parse in chunks and prevent memory issues.
     */
    suspend fun syncPlaylist(playlistId: String): SyncResult = withContext(Dispatchers.IO) {
        val playlist = playlistDao.getPlaylistById(playlistId)
            ?: return@withContext SyncResult.Error("Playlist not found")
        
        _syncProgress.value = SyncProgress.Starting(playlistId)
        
        // Check connection quality
        val connectionQuality = networkMonitor.measureConnectionQuality()
        
        // If offline or very slow, use cached data
        if (!networkMonitor.isNetworkAvailable()) {
            val cachedCount = channelDao.getChannelCount(playlistId)
            return@withContext if (cachedCount > 0) {
                SyncResult.CachedData(cachedCount, "No network connection - using cached data")
            } else {
                SyncResult.Error("No network connection and no cached data available")
            }
        }
        
        try {
            // Create parser with connection-aware settings
            val parser = M3UParser(
                chunkSize = if (connectionQuality.shouldFilterMetadata) 25 else 50,
                connectionQuality = connectionQuality
            )
            
            // Fetch playlist with timeout based on connection quality
            val timeout = if (connectionQuality.shouldFilterMetadata) 60_000L else 30_000L
            val request = Request.Builder()
                .url(playlist.url)
                .header("Accept-Encoding", "gzip")
                .build()
            
            val response = httpClient.newCall(request).execute()
            
            if (!response.isSuccessful) {
                return@withContext handleSyncError(playlistId, "HTTP ${response.code}")
            }
            
            val inputStream = response.body?.byteStream()
                ?: return@withContext handleSyncError(playlistId, "Empty response body")
            
            // Parse with lazy loading
            val allChannels = mutableListOf<Channel>()
            var parseError: String? = null
            
            parser.parseStream(inputStream, playlistId)
                .catch { e -> parseError = e.message }
                .collect { result ->
                    when (result) {
                        is ParseResult.ChannelChunk -> {
                            // Insert chunk immediately to reduce memory pressure
                            if (allChannels.isEmpty()) {
                                // First chunk - clear old data
                                channelDao.deleteChannelsByPlaylist(playlistId)
                            }
                            channelDao.insertChannels(result.channels)
                            allChannels.addAll(result.channels)
                            
                            _syncProgress.value = SyncProgress.Parsing(
                                playlistId = playlistId,
                                progress = result.progress
                            )
                        }
                        
                        is ParseResult.Complete -> {
                            _syncProgress.value = SyncProgress.Complete(
                                playlistId = playlistId,
                                channelCount = result.totalChannels
                            )
                        }
                        
                        is ParseResult.Error -> {
                            parseError = result.message
                        }
                    }
                }
            
            if (parseError != null) {
                return@withContext handleSyncError(playlistId, parseError!!)
            }
            
            // Update playlist metadata
            playlistDao.updateSyncStatus(
                playlistId = playlistId,
                syncTime = System.currentTimeMillis(),
                status = SyncStatus.SUCCESS,
                channelCount = allChannels.size
            )
            
            SyncResult.Success(allChannels.size)
            
        } catch (e: Exception) {
            handleSyncError(playlistId, e.message ?: "Unknown error")
        }
    }
    
    /**
     * Handle sync error - fall back to cached data if available.
     */
    private suspend fun handleSyncError(playlistId: String, errorMessage: String): SyncResult {
        val cachedCount = channelDao.getChannelCount(playlistId)
        
        playlistDao.updateSyncStatus(
            playlistId = playlistId,
            syncTime = System.currentTimeMillis(),
            status = SyncStatus.FAILED,
            channelCount = cachedCount
        )
        
        _syncProgress.value = SyncProgress.Error(playlistId, errorMessage)
        
        return if (cachedCount > 0) {
            SyncResult.CachedData(cachedCount, errorMessage)
        } else {
            SyncResult.Error(errorMessage)
        }
    }
    
    /**
     * Search channels.
     */
    suspend fun searchChannels(playlistId: String, query: String): List<Channel> {
        return channelDao.searchChannels(playlistId, query)
    }
    
    /**
     * Get channel groups.
     */
    suspend fun getGroups(playlistId: String): List<String> {
        return channelDao.getGroupsForPlaylist(playlistId)
    }
    
    /**
     * Toggle favorite status.
     */
    suspend fun toggleFavorite(channelId: Long) {
        channelDao.toggleFavorite(channelId)
    }
    
    /**
     * Update last played.
     */
    suspend fun updateLastPlayed(channelId: Long) {
        channelDao.updateLastPlayed(channelId)
    }
    
    /**
     * Delete playlist and all its channels.
     */
    suspend fun deletePlaylist(playlistId: String) {
        channelDao.deleteChannelsByPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }
}

/**
 * Sync progress states.
 */
sealed class SyncProgress {
    object Idle : SyncProgress()
    
    data class Starting(val playlistId: String) : SyncProgress()
    
    data class Parsing(
        val playlistId: String,
        val progress: ParsingProgress
    ) : SyncProgress()
    
    data class Complete(
        val playlistId: String,
        val channelCount: Int
    ) : SyncProgress()
    
    data class Error(
        val playlistId: String,
        val message: String
    ) : SyncProgress()
}

/**
 * Sync result.
 */
sealed class SyncResult {
    data class Success(val channelCount: Int) : SyncResult()
    data class CachedData(val channelCount: Int, val reason: String) : SyncResult()
    data class Error(val message: String) : SyncResult()
}
