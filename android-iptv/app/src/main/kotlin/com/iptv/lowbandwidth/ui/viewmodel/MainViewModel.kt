package com.iptv.lowbandwidth.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iptv.lowbandwidth.data.local.AppDatabase
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.Playlist
import com.iptv.lowbandwidth.data.repository.PlaylistRepository
import com.iptv.lowbandwidth.data.repository.SyncProgress
import com.iptv.lowbandwidth.data.repository.SyncResult
import com.iptv.lowbandwidth.network.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Main ViewModel for app-wide state management.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    
    private val database = AppDatabase.getInstance(application)
    private val networkMonitor = NetworkMonitor(application, httpClient)
    
    private val playlistRepository = PlaylistRepository(
        playlistDao = database.playlistDao(),
        channelDao = database.channelDao(),
        httpClient = httpClient,
        networkMonitor = networkMonitor
    )
    
    // Playlists
    val playlists: StateFlow<List<Playlist>> = playlistRepository.getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    // Current playlist being viewed
    private val _currentPlaylist = MutableStateFlow<Playlist?>(null)
    val currentPlaylist: StateFlow<Playlist?> = _currentPlaylist.asStateFlow()
    
    // Selected channel for playback
    private val _selectedChannel = MutableStateFlow<Channel?>(null)
    val selectedChannel: StateFlow<Channel?> = _selectedChannel.asStateFlow()
    
    // Sync progress
    val syncProgress: StateFlow<SyncProgress> = playlistRepository.syncProgress
    
    // UI state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    
    /**
     * Add a new playlist.
     */
    fun addPlaylist(name: String, url: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            
            try {
                val playlist = playlistRepository.addPlaylist(name, url)
                
                // Start syncing immediately
                when (val result = playlistRepository.syncPlaylist(playlist.id)) {
                    is SyncResult.Success -> {
                        // Success - playlist is ready
                    }
                    is SyncResult.CachedData -> {
                        _error.value = "Using cached data: ${result.reason}"
                    }
                    is SyncResult.Error -> {
                        _error.value = result.message
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    /**
     * Sync a playlist.
     */
    fun syncPlaylist(playlistId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            
            when (val result = playlistRepository.syncPlaylist(playlistId)) {
                is SyncResult.Success -> {
                    _error.value = null
                }
                is SyncResult.CachedData -> {
                    _error.value = "Using cached data: ${result.reason}"
                }
                is SyncResult.Error -> {
                    _error.value = result.message
                }
            }
            
            _isLoading.value = false
        }
    }
    
    /**
     * Load a channel for playback.
     */
    fun loadChannel(channelId: Long) {
        viewModelScope.launch {
            val channel = database.channelDao().getChannelById(channelId)
            _selectedChannel.value = channel
        }
    }
    
    /**
     * Delete a playlist.
     */
    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(playlistId)
        }
    }
    
    /**
     * Clear error.
     */
    fun clearError() {
        _error.value = null
    }
}
