package com.iptv.lowbandwidth.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iptv.lowbandwidth.player.PlayerState
import com.iptv.lowbandwidth.player.UiMessage
import kotlinx.coroutines.flow.StateFlow

/**
 * Player overlay showing buffering, reconnecting, and error states.
 * Provides a friendly user experience during network issues.
 */
@Composable
fun PlayerOverlay(
    uiMessageFlow: StateFlow<UiMessage?>,
    playerStateFlow: StateFlow<PlayerState>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiMessage by uiMessageFlow.collectAsState()
    val playerState by playerStateFlow.collectAsState()
    
    Box(modifier = modifier.fillMaxSize()) {
        // Buffering indicator
        AnimatedVisibility(
            visible = uiMessage is UiMessage.Buffering,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            BufferingOverlay(
                bufferPercentage = playerState.bufferPercentage
            )
        }
        
        // Reconnecting overlay
        AnimatedVisibility(
            visible = uiMessage is UiMessage.Reconnecting,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            (uiMessage as? UiMessage.Reconnecting)?.let {
                ReconnectingOverlay(
                    attempt = it.attempt,
                    maxAttempts = it.maxAttempts,
                    delaySeconds = it.delaySeconds
                )
            }
        }
        
        // Trying backup URL
        AnimatedVisibility(
            visible = uiMessage is UiMessage.TryingBackup,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TryingBackupOverlay()
        }
        
        // Error overlay
        AnimatedVisibility(
            visible = uiMessage is UiMessage.Error,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            (uiMessage as? UiMessage.Error)?.let {
                ErrorOverlay(
                    title = it.title,
                    message = it.message,
                    isRetryable = it.isRetryable,
                    onRetry = onRetry
                )
            }
        }
    }
}

@Composable
private fun BufferingOverlay(
    bufferPercentage: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(64.dp),
                color = Color.White,
                strokeWidth = 4.dp
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "Buffering...",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            
            if (bufferPercentage > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                
                LinearProgressIndicator(
                    progress = { bufferPercentage / 100f },
                    modifier = Modifier
                        .width(200.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f)
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = "$bufferPercentage%",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun ReconnectingOverlay(
    attempt: Int,
    maxAttempts: Int,
    delaySeconds: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF2D2D2D))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Animated reconnecting icon
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = Color(0xFFFFA726),
                strokeWidth = 3.dp
            )
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = "Reconnecting...",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Attempt $attempt of $maxAttempts",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Progress bar showing attempts
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(maxAttempts) { index ->
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (index < attempt) Color(0xFFFFA726)
                                else Color.White.copy(alpha = 0.3f)
                            )
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "Retrying in ${delaySeconds}s",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun TryingBackupOverlay(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF2D2D2D))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = Color(0xFF42A5F5),
                strokeWidth = 3.dp
            )
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = "Trying Alternative Stream",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Primary stream unavailable.\nSwitching to backup...",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ErrorOverlay(
    title: String,
    message: String,
    isRetryable: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF2D2D2D))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Error icon
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFFE53935).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "!",
                    color = Color(0xFFE53935),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Text(
                text = message,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            
            if (isRetryable) {
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF4CAF50)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Try Again",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
