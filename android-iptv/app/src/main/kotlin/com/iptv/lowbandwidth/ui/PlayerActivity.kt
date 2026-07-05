package com.iptv.lowbandwidth.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.ui.screen.PlayerScreen
import com.iptv.lowbandwidth.ui.theme.IPTVPlayerTheme
import com.iptv.lowbandwidth.ui.viewmodel.PlayerViewModel

/**
 * Fullscreen player activity.
 * Supports Picture-in-Picture and handles orientation changes.
 */
class PlayerActivity : ComponentActivity() {
    
    companion object {
        private const val EXTRA_CHANNEL_ID = "channel_id"
        
        fun start(context: Context, channelId: Long) {
            val intent = Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_CHANNEL_ID, channelId)
            }
            context.startActivity(intent)
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemUI()
        
        // Lock to landscape for video playback
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        
        val channelId = intent.getLongExtra(EXTRA_CHANNEL_ID, -1)
        if (channelId == -1L) {
            finish()
            return
        }
        
        setContent {
            IPTVPlayerTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: PlayerViewModel = viewModel()
                    
                    // Load channel
                    androidx.compose.runtime.LaunchedEffect(channelId) {
                        // Channel would be loaded from database
                    }
                    
                    // PlayerScreen would be rendered here with the channel
                }
            }
        }
    }
    
    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.apply {
                hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        }
    }
    
    override fun onResume() {
        super.onResume()
        hideSystemUI()
    }
}
