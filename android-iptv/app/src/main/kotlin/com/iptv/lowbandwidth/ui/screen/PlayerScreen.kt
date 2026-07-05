package com.iptv.lowbandwidth.ui.screen

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.PlayerView
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.ui.components.PlayerOverlay
import com.iptv.lowbandwidth.ui.viewmodel.PlayerViewModel

/**
 * Main player screen with video playback and overlay controls.
 */
@Composable
fun PlayerScreen(
    channel: Channel,
    onBack: () -> Unit,
    viewModel: PlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val playerState by viewModel.playerState.collectAsState()
    val channelWithEpg by viewModel.channelWithEpg.collectAsState()
    val connectionQuality by viewModel.connectionQuality.collectAsState()
    
    var showControls by remember { mutableStateOf(true) }
    
    // Start playing when screen appears
    DisposableEffect(channel) {
        viewModel.playChannel(channel)
        onDispose {
            viewModel.stop()
        }
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ExoPlayer View
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    useController = false // We use custom controls
                    player = viewModel.getPlayer()
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { playerView ->
                playerView.player = viewModel.getPlayer()
            }
        )
        
        // Player overlay (buffering, reconnecting, errors)
        PlayerOverlay(
            uiMessageFlow = viewModel.uiMessage,
            playerStateFlow = viewModel.playerState,
            onRetry = { viewModel.retry() }
        )
        
        // Info overlay when controls are visible
        if (showControls) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .background(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.8f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                // Channel name
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                // Group
                channel.groupTitle?.let { group ->
                    Text(
                        text = group,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // Current program
                channelWithEpg?.currentProgram?.let { program ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Red)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "LIVE",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(8.dp))
                        
                        Text(
                            text = program.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                
                // Next program
                channelWithEpg?.nextProgram?.let { program ->
                    Text(
                        text = "Next: ${program.title}",
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                
                // Connection quality indicator
                connectionQuality?.let { quality ->
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val qualityColor = when (quality) {
                            com.iptv.lowbandwidth.data.model.QualityLevel.EXCELLENT,
                            com.iptv.lowbandwidth.data.model.QualityLevel.GOOD -> Color.Green
                            com.iptv.lowbandwidth.data.model.QualityLevel.MODERATE -> Color.Yellow
                            else -> Color.Red
                        }
                        
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(qualityColor)
                        )
                        
                        Spacer(modifier = Modifier.width(8.dp))
                        
                        Text(
                            text = quality.name,
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 10.sp
                        )
                        
                        // Buffer percentage
                        Text(
                            text = " • Buffer: ${playerState.bufferPercentage}%",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}
