package com.iptv.lowbandwidth.service

import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.iptv.lowbandwidth.network.NetworkMonitor
import com.iptv.lowbandwidth.player.PlayerConfig
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Background media playback service.
 * Allows playback to continue when app is in background.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    
    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    
    override fun onCreate() {
        super.onCreate()
        
        // Initialize player
        val httpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        
        val networkMonitor = NetworkMonitor(this, httpClient)
        val playerConfig = PlayerConfig(this, networkMonitor)
        
        player = playerConfig.buildPlayer().apply {
            // Configure audio attributes for media playback
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true // Handle audio focus
            )
        }
        
        // Create media session
        mediaSession = MediaSession.Builder(this, player!!)
            .build()
    }
    
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }
    
    override fun onTaskRemoved(rootIntent: Intent?) {
        // Stop playback if app is removed from recents
        val player = mediaSession?.player
        if (player != null && !player.playWhenReady) {
            stopSelf()
        }
    }
    
    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        player = null
        super.onDestroy()
    }
}
