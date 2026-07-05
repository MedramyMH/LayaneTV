package com.iptv.lowbandwidth.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iptv.lowbandwidth.data.local.AppDatabase
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.ChannelWithEpg
import com.iptv.lowbandwidth.data.model.QualityLevel
import com.iptv.lowbandwidth.data.repository.EpgRepository
import com.iptv.lowbandwidth.data.repository.PlaylistRepository
import com.iptv.lowbandwidth.network.NetworkMonitor
import com.iptv.lowbandwidth.player.PlayerConfig
import com.iptv.lowbandwidth.player.PlayerState
import com.iptv.lowbandwidth.player.StreamPlayer
import com.iptv.lowbandwidth.player.UiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * ViewModel for player screen.
 * Manages playback state, EPG info, and network quality.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    
    private val networkMonitor = NetworkMonitor(application, httpClient)
    private val database = AppDatabase.getInstance(application)
    
    private val playlistRepository = PlaylistRepository(
        playlistDao = database.playlistDao(),
        channelDao = database.channelDao(),
        httpClient = httpClient,
        networkMonitor = networkMonitor
    )
    
    private val epgRepository = EpgRepository(
        epgDao = database.epgDao(),
        httpClient = httpClient,
        networkMonitor = networkMonitor
    )
    
    private val playerConfig = PlayerConfig(application, networkMonitor)
    private val streamPlayer = StreamPlayer(playerConfig, viewModelScope)
    
    // State
    private val _currentChannel = MutableStateFlow<Channel?>(null)
    val currentChannel: StateFlow<Channel?> = _currentChannel.asStateFlow()
    
    private val _channelWithEpg = MutableStateFlow<ChannelWithEpg?>(null)
    val channelWithEpg: StateFlow<ChannelWithEpg?> = _channelWithEpg.asStateFlow()
    
    private val _connectionQuality = MutableStateFlow<QualityLevel?>(null)
    val connectionQuality: StateFlow<QualityLevel?> = _connectionQuality.asStateFlow()
    
    // Expose player flows
    val playerState: StateFlow<PlayerState> = streamPlayer.playerState
    val uiMessage: StateFlow<UiMessage?> = streamPlayer.uiMessage
    
    init {
        // Measure connection quality and initialize player
        viewModelScope.launch {
            val quality = networkMonitor.measureConnectionQuality()
            _connectionQuality.value = quality.qualityLevel
            
            val isLowMemory = isLowMemoryDevice()
            streamPlayer.initialize(quality.qualityLevel, isLowMemory)
        }
    }
    
    /**
     * Play a channel.
     */
    fun playChannel(channel: Channel) {
        _currentChannel.value = channel
        streamPlayer.play(channel)
        
        // Update last played
        viewModelScope.launch {
            playlistRepository.updateLastPlayed(channel.id)
            
            // Load EPG info
            val channelWithEpg = epgRepository.getChannelWithEpg(channel)
            _channelWithEpg.value = channelWithEpg
        }
    }
    
    /**
     * Stop playback.
     */
    fun stop() {
        streamPlayer.stop()
        _currentChannel.value = null
        _channelWithEpg.value = null
    }
    
    /**
     * Pause playback.
     */
    fun pause() {
        streamPlayer.pause()
    }
    
    /**
     * Resume playback.
     */
    fun resume() {
        streamPlayer.resume()
    }
    
    /**
     * Retry playback.
     */
    fun retry() {
        streamPlayer.retry()
    }
    
    /**
     * Toggle favorite.
     */
    fun toggleFavorite() {
        _currentChannel.value?.let { channel ->
            viewModelScope.launch {
                playlistRepository.toggleFavorite(channel.id)
            }
        }
    }
    
    /**
     * Get ExoPlayer instance for view binding.
     */
    fun getPlayer() = streamPlayer.getPlayer()
    
    /**
     * Check if device is low memory.
     */
    private fun isLowMemoryDevice(): Boolean {
        val activityManager = getApplication<Application>()
            .getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        return activityManager.isLowRamDevice
    }
    
    override fun onCleared() {
        super.onCleared()
        streamPlayer.release()
        playerConfig.release()
    }
}
