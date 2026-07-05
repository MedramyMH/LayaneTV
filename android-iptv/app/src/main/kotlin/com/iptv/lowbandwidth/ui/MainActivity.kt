package com.iptv.lowbandwidth.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.iptv.lowbandwidth.ui.screen.ChannelListScreen
import com.iptv.lowbandwidth.ui.screen.HomeScreen
import com.iptv.lowbandwidth.ui.screen.PlayerScreen
import com.iptv.lowbandwidth.ui.screen.PlaylistScreen
import com.iptv.lowbandwidth.ui.screen.SettingsScreen
import com.iptv.lowbandwidth.ui.theme.IPTVPlayerTheme
import com.iptv.lowbandwidth.ui.viewmodel.MainViewModel
import com.iptv.lowbandwidth.worker.EpgSyncWorker

/**
 * Main Activity for IPTV Player.
 * Uses Jetpack Compose for modern UI with TV remote support.
 */
class MainActivity : ComponentActivity() {
    
    companion object {
        private const val TAG = "MainActivity"
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        Log.d(TAG, "MainActivity created")
        
        // Schedule EPG sync
        EpgSyncWorker.schedule(this)
        
        setContent {
            IPTVPlayerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    IPTVApp()
                }
            }
        }
        
        // Handle intent (M3U file opened)
        handleIntent(intent)
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }
    
    private fun handleIntent(intent: Intent?) {
        intent?.data?.let { uri ->
            Log.d(TAG, "Received URI: $uri")
            // Handle M3U file import
            // This would trigger playlist import in ViewModel
        }
    }
}

/**
 * Main navigation composable for the app.
 */
@Composable
fun IPTVApp(
    viewModel: MainViewModel = viewModel()
) {
    val navController = rememberNavController()
    val currentPlaylist by viewModel.currentPlaylist.collectAsState()
    
    NavHost(
        navController = navController,
        startDestination = "home"
    ) {
        // Home screen with playlist list
        composable("home") {
            HomeScreen(
                onPlaylistClick = { playlistId ->
                    navController.navigate("channels/$playlistId")
                },
                onAddPlaylist = {
                    navController.navigate("add_playlist")
                },
                onSettings = {
                    navController.navigate("settings")
                }
            )
        }
        
        // Add/Edit playlist
        composable("add_playlist") {
            PlaylistScreen(
                onSaved = {
                    navController.popBackStack()
                },
                onCancel = {
                    navController.popBackStack()
                }
            )
        }
        
        // Channel list for a playlist
        composable(
            route = "channels/{playlistId}",
            arguments = listOf(
                navArgument("playlistId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString("playlistId") ?: return@composable
            
            ChannelListScreen(
                playlistId = playlistId,
                onChannelClick = { channelId ->
                    navController.navigate("player/$channelId")
                },
                onBack = {
                    navController.popBackStack()
                }
            )
        }
        
        // Player screen
        composable(
            route = "player/{channelId}",
            arguments = listOf(
                navArgument("channelId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val channelId = backStackEntry.arguments?.getLong("channelId") ?: return@composable
            
            // Get channel from ViewModel
            LaunchedEffect(channelId) {
                viewModel.loadChannel(channelId)
            }
            
            val channel by viewModel.selectedChannel.collectAsState()
            
            channel?.let { ch ->
                PlayerScreen(
                    channel = ch,
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }
        }
        
        // Settings screen
        composable("settings") {
            SettingsScreen(
                onBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
