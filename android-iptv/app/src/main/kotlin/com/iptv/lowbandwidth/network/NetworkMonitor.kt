package com.iptv.lowbandwidth.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.iptv.lowbandwidth.data.model.ConnectionQuality
import com.iptv.lowbandwidth.data.model.QualityLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.math.min

/**
 * Network monitoring utility for connection quality assessment.
 * Used to optimize streaming and parsing behavior based on network conditions.
 */
class NetworkMonitor(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val TAG = "NetworkMonitor"
        
        // Speed test URL - small file for quick test
        private const val SPEED_TEST_URL = "https://www.google.com/generate_204"
        
        // Speed thresholds in bits per second
        private const val EXCELLENT_THRESHOLD = 10_000_000L // 10 Mbps
        private const val GOOD_THRESHOLD = 5_000_000L      // 5 Mbps
        private const val MODERATE_THRESHOLD = 2_000_000L  // 2 Mbps
        private const val SLOW_THRESHOLD = 500_000L        // 0.5 Mbps
    }
    
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) 
            as ConnectivityManager
    
    private val _isConnected = MutableStateFlow(checkNetworkAvailable())
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    
    private val _connectionQuality = MutableStateFlow<ConnectionQuality?>(null)
    val connectionQuality: StateFlow<ConnectionQuality?> = _connectionQuality.asStateFlow()
    
    /**
     * Start monitoring network changes.
     */
    fun startMonitoring(): Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Log.d(TAG, "Network available")
                _isConnected.value = true
                trySend(true)
            }
            
            override fun onLost(network: Network) {
                Log.d(TAG, "Network lost")
                _isConnected.value = false
                trySend(false)
            }
            
            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities
            ) {
                val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                _isConnected.value = hasInternet && isValidated
                trySend(hasInternet && isValidated)
            }
        }
        
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        
        connectivityManager.registerNetworkCallback(request, callback)
        
        awaitClose {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }
    
    /**
     * Check if network is available.
     */
    fun isNetworkAvailable(): Boolean {
        return checkNetworkAvailable()
    }
    
    private fun checkNetworkAvailable(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    
    /**
     * Get estimated bandwidth from system (if available).
     * Returns -1 if not available.
     */
    fun getEstimatedBandwidth(): Long {
        val network = connectivityManager.activeNetwork ?: return -1
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return -1
        
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            capabilities.linkDownstreamBandwidthKbps.toLong() * 1000 // Convert to bps
        } else {
            -1
        }
    }
    
    /**
     * Measure actual connection quality.
     * Performs a quick network test to assess speed and latency.
     */
    suspend fun measureConnectionQuality(): ConnectionQuality = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext ConnectionQuality(
                speedBps = 0,
                latencyMs = -1,
                isStable = false,
                qualityLevel = QualityLevel.VERY_SLOW
            )
        }
        
        try {
            // Measure latency with a simple request
            val startTime = System.currentTimeMillis()
            
            val request = Request.Builder()
                .url(SPEED_TEST_URL)
                .head() // HEAD request for minimal data
                .build()
            
            val response = httpClient.newCall(request).execute()
            val latencyMs = (System.currentTimeMillis() - startTime).toInt()
            response.close()
            
            // Estimate speed based on system info and latency
            val systemBandwidth = getEstimatedBandwidth()
            val estimatedSpeed = if (systemBandwidth > 0) {
                systemBandwidth
            } else {
                // Estimate based on latency (rough approximation)
                when {
                    latencyMs < 100 -> EXCELLENT_THRESHOLD
                    latencyMs < 300 -> GOOD_THRESHOLD
                    latencyMs < 1000 -> MODERATE_THRESHOLD
                    latencyMs < 3000 -> SLOW_THRESHOLD
                    else -> SLOW_THRESHOLD / 2
                }
            }
            
            val qualityLevel = when {
                estimatedSpeed >= EXCELLENT_THRESHOLD -> QualityLevel.EXCELLENT
                estimatedSpeed >= GOOD_THRESHOLD -> QualityLevel.GOOD
                estimatedSpeed >= MODERATE_THRESHOLD -> QualityLevel.MODERATE
                estimatedSpeed >= SLOW_THRESHOLD -> QualityLevel.SLOW
                else -> QualityLevel.VERY_SLOW
            }
            
            val quality = ConnectionQuality(
                speedBps = estimatedSpeed,
                latencyMs = latencyMs,
                isStable = latencyMs < 500,
                qualityLevel = qualityLevel
            )
            
            _connectionQuality.value = quality
            Log.d(TAG, "Connection quality: ${quality.qualityLevel}, ${quality.speedMbps} Mbps, ${quality.latencyMs}ms")
            
            quality
            
        } catch (e: IOException) {
            Log.e(TAG, "Failed to measure connection: ${e.message}")
            ConnectionQuality(
                speedBps = SLOW_THRESHOLD,
                latencyMs = -1,
                isStable = false,
                qualityLevel = QualityLevel.SLOW
            )
        }
    }
    
    /**
     * Get network type (WiFi, Mobile, etc.)
     */
    fun getNetworkType(): NetworkType {
        val network = connectivityManager.activeNetwork ?: return NetworkType.NONE
        val capabilities = connectivityManager.getNetworkCapabilities(network) 
            ?: return NetworkType.NONE
        
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            else -> NetworkType.OTHER
        }
    }
    
    /**
     * Check if current connection is metered (mobile data).
     */
    fun isMeteredConnection(): Boolean {
        return connectivityManager.isActiveNetworkMetered
    }
}

enum class NetworkType {
    WIFI,
    CELLULAR,
    ETHERNET,
    OTHER,
    NONE
}
