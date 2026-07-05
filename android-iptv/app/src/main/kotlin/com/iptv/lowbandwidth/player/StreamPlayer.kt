package com.iptv.lowbandwidth.player

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.QualityLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Stream player with automatic retry logic and error handling.
 * 
 * Features:
 * - Exponential backoff retry on segment failures
 * - Automatic fallback to backup URLs
 * - Friendly reconnecting UI states
 * - Quality adaptation based on network conditions
 */
@OptIn(UnstableApi::class)
class StreamPlayer(
    private val playerConfig: PlayerConfig,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "StreamPlayer"
        
        // Retry configuration
        private const val MAX_RETRIES = 3
        private const val INITIAL_RETRY_DELAY_MS = 1000L
        private const val MAX_RETRY_DELAY_MS = 8000L
        
        // State update interval
        private const val STATE_UPDATE_INTERVAL_MS = 500L
    }
    
    private var exoPlayer: ExoPlayer? = null
    private var currentChannel: Channel? = null
    private var retryCount = 0
    private var retryJob: Job? = null
    private var stateUpdateJob: Job? = null
    
    // Player state
    private val _playerState = MutableStateFlow(PlayerState(
        isPlaying = false,
        isBuffering = false,
        isError = false
    ))
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()
    
    // UI messages
    private val _uiMessage = MutableStateFlow<UiMessage?>(null)
    val uiMessage: StateFlow<UiMessage?> = _uiMessage.asStateFlow()
    
    /**
     * Initialize player with quality settings.
     */
    fun initialize(qualityLevel: QualityLevel? = null, isLowMemory: Boolean = false) {
        release()
        exoPlayer = playerConfig.buildPlayer(qualityLevel, isLowMemory).apply {
            addListener(playerListener)
        }
        startStateUpdates()
    }
    
    /**
     * Play a channel.
     */
    fun play(channel: Channel) {
        currentChannel = channel
        retryCount = 0
        _uiMessage.value = null
        
        val mediaItem = playerConfig.createMediaItem(channel)
        
        exoPlayer?.apply {
            setMediaItem(mediaItem)
            prepare()
            playWhenReady = true
        }
        
        Log.d(TAG, "Playing: ${channel.name}")
    }
    
    /**
     * Stop playback.
     */
    fun stop() {
        retryJob?.cancel()
        exoPlayer?.stop()
        _uiMessage.value = null
        updateState()
    }
    
    /**
     * Pause playback.
     */
    fun pause() {
        exoPlayer?.pause()
    }
    
    /**
     * Resume playback.
     */
    fun resume() {
        exoPlayer?.play()
    }
    
    /**
     * Release player resources.
     */
    fun release() {
        stateUpdateJob?.cancel()
        retryJob?.cancel()
        exoPlayer?.apply {
            removeListener(playerListener)
            release()
        }
        exoPlayer = null
    }
    
    /**
     * Get player instance for view binding.
     */
    fun getPlayer(): ExoPlayer? = exoPlayer
    
    /**
     * Handle playback error with retry logic.
     */
    private fun handleError(error: PlaybackException) {
        Log.e(TAG, "Playback error: ${error.message}", error)
        
        val channel = currentChannel ?: return
        
        if (retryCount < MAX_RETRIES) {
            retryCount++
            val delayMs = calculateRetryDelay(retryCount)
            
            _uiMessage.value = UiMessage.Reconnecting(
                attempt = retryCount,
                maxAttempts = MAX_RETRIES,
                delaySeconds = (delayMs / 1000).toInt()
            )
            
            Log.d(TAG, "Retry attempt $retryCount in ${delayMs}ms")
            
            retryJob = scope.launch {
                delay(delayMs)
                if (isActive) {
                    attemptRetry(channel)
                }
            }
        } else {
            // Max retries reached - try backup URL if available
            val backupUrl = parseBackupUrls(channel)
            if (backupUrl != null) {
                Log.d(TAG, "Trying backup URL: $backupUrl")
                _uiMessage.value = UiMessage.TryingBackup
                retryCount = 0
                
                val backupChannel = channel.copy(streamUrl = backupUrl)
                play(backupChannel)
            } else {
                _uiMessage.value = UiMessage.Error(
                    title = "Stream Unavailable",
                    message = getErrorMessage(error),
                    isRetryable = true
                )
                
                _playerState.value = _playerState.value.copy(
                    isError = true,
                    errorMessage = error.message
                )
            }
        }
    }
    
    /**
     * Calculate exponential backoff delay.
     */
    private fun calculateRetryDelay(attempt: Int): Long {
        val delay = INITIAL_RETRY_DELAY_MS * (1 shl (attempt - 1))
        return minOf(delay, MAX_RETRY_DELAY_MS)
    }
    
    /**
     * Attempt to retry playback.
     */
    private fun attemptRetry(channel: Channel) {
        _uiMessage.value = UiMessage.Buffering
        
        exoPlayer?.apply {
            val currentPosition = currentPosition
            setMediaItem(playerConfig.createMediaItem(channel))
            prepare()
            playWhenReady = true
            
            // Try to resume from last position if VOD
            if (currentPosition > 0 && channel.streamType != com.iptv.lowbandwidth.data.model.StreamType.LIVE) {
                seekTo(currentPosition)
            }
        }
    }
    
    /**
     * Parse backup URLs from channel metadata.
     */
    private fun parseBackupUrls(channel: Channel): String? {
        val backupJson = channel.backupUrls ?: return null
        
        return try {
            // Simple JSON array parsing without external library
            backupJson
                .removePrefix("[")
                .removeSuffix("]")
                .split(",")
                .map { it.trim().removeSurrounding("\"") }
                .firstOrNull { it.isNotBlank() && it != channel.streamUrl }
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get human-readable error message.
     */
    private fun getErrorMessage(error: PlaybackException): String {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
                "Network connection failed. Please check your internet connection."
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Connection timed out. The server may be slow or unreachable."
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Stream unavailable (HTTP error). The channel may be offline."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Stream not found. The channel URL may have changed."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                "Unsupported stream format."
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "Codec not supported on this device."
            else ->
                "Playback error: ${error.message ?: "Unknown error"}"
        }
    }
    
    /**
     * Update player state.
     */
    private fun updateState() {
        val player = exoPlayer ?: return
        
        _playerState.value = PlayerState(
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            isError = player.playerError != null,
            errorMessage = player.playerError?.message,
            bufferPercentage = player.bufferedPercentage,
            currentPosition = player.currentPosition,
            duration = player.duration,
            playbackState = player.playbackState
        )
    }
    
    /**
     * Start periodic state updates.
     */
    private fun startStateUpdates() {
        stateUpdateJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                updateState()
                delay(STATE_UPDATE_INTERVAL_MS)
            }
        }
    }
    
    /**
     * Player event listener.
     */
    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (_uiMessage.value !is UiMessage.Reconnecting) {
                        _uiMessage.value = UiMessage.Buffering
                    }
                }
                Player.STATE_READY -> {
                    _uiMessage.value = null
                    retryCount = 0 // Reset on successful playback
                }
                Player.STATE_ENDED -> {
                    _uiMessage.value = null
                }
                Player.STATE_IDLE -> {
                    // Do nothing
                }
            }
            updateState()
        }
        
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                _uiMessage.value = null
            }
            updateState()
        }
        
        override fun onPlayerError(error: PlaybackException) {
            handleError(error)
            updateState()
        }
    }
    
    /**
     * Manual retry.
     */
    fun retry() {
        currentChannel?.let {
            retryCount = 0
            _uiMessage.value = null
            play(it)
        }
    }
}

/**
 * UI messages for player overlay.
 */
sealed class UiMessage {
    object Buffering : UiMessage()
    
    data class Reconnecting(
        val attempt: Int,
        val maxAttempts: Int,
        val delaySeconds: Int
    ) : UiMessage()
    
    object TryingBackup : UiMessage()
    
    data class Error(
        val title: String,
        val message: String,
        val isRetryable: Boolean
    ) : UiMessage()
}
