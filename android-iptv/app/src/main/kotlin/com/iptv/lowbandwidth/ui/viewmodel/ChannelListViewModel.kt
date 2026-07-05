package com.iptv.lowbandwidth.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iptv.lowbandwidth.data.local.AppDatabase
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.repository.PlaylistRepository
import com.iptv.lowbandwidth.network.NetworkMonitor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * ViewModel for channel list screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChannelListViewModel(application: Application) : AndroidViewModel(application) {
    
    private val database = AppDatabase.getInstance(application)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val networkMonitor = NetworkMonitor(application, httpClient)
    
    private val playlistRepository = PlaylistRepository(
        playlistDao = database.playlistDao(),
        channelDao = database.channelDao(),
        httpClient = httpClient,
        networkMonitor = networkMonitor
    )
    
    // Current playlist ID
    private val _currentPlaylistId = MutableStateFlow<String?>(null)
    
    // Search query
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    
    // Selected group filter
    private val _selectedGroup = MutableStateFlow<String?>(null)
    val selectedGroup: StateFlow<String?> = _selectedGroup.asStateFlow()
    
    // Channels flow with search and filter
    val channels: StateFlow<List<Channel>> = _currentPlaylistId
        .flatMapLatest { playlistId ->
            if (playlistId != null) {
                playlistRepository.getChannels(playlistId)
            } else {
                flowOf(emptyList())
            }
        }
        .combine(_searchQuery) { channels, query ->
            if (query.isBlank()) {
                channels
            } else {
                channels.filter { channel ->
                    channel.name.contains(query, ignoreCase = true) ||
                    channel.tvgName?.contains(query, ignoreCase = true) == true ||
                    channel.groupTitle?.contains(query, ignoreCase = true) == true
                }
            }
        }
        .combine(_selectedGroup) { channels, group ->
            if (group == null) {
                channels
            } else {
                channels.filter { it.groupTitle == group }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    // Available groups
    private val _groups = MutableStateFlow<List<String>>(emptyList())
    val groups: StateFlow<List<String>> = _groups.asStateFlow()
    
    /**
     * Load playlist channels.
     */
    fun loadPlaylist(playlistId: String) {
        _currentPlaylistId.value = playlistId
        
        viewModelScope.launch {
            val groupList = playlistRepository.getGroups(playlistId)
            _groups.value = groupList
        }
    }
    
    /**
     * Set search query.
     */
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }
    
    /**
     * Set group filter.
     */
    fun setGroupFilter(group: String?) {
        _selectedGroup.value = group
    }
    
    /**
     * Toggle favorite status.
     */
    fun toggleFavorite(channelId: Long) {
        viewModelScope.launch {
            playlistRepository.toggleFavorite(channelId)
        }
    }
}
