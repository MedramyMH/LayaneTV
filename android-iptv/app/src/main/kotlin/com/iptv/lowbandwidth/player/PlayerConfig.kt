package com.iptv.lowbandwidth.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.QualityLevel
import com.iptv.lowbandwidth.network.NetworkMonitor
import java.io.File

/**
 * ExoPlayer/Media3 configuration optimized for low-bandwidth environments.
 * 
 * ## Drip-Feeding Buffer Strategy
 * 
 * Traditional buffering fills the buffer once, then stops until it drains.
 * This causes stuttering when network conditions fluctuate:
 * 
 * ```
 * Traditional: [████████░░░░] -> plays -> [░░░░░░░░░░░░] -> rebuffer!
 * ```
 * 
 * Drip-feeding continuously tops up the buffer, maintaining a safety cushion:
 * 
 * ```
 * Drip-feed:   [██████████░░] -> plays + refills -> [████████░░░░] -> keeps playing
 * ```
 * 
 * This is achieved by:
 * 1. Setting minBufferMs (15s) close to bufferForPlaybackMs (2.5s)
 * 2. Using a moderate maxBufferMs (60s) to limit RAM usage
 * 3. Higher bufferForPlaybackAfterRebufferMs (5s) to recover from stutters
 * 
 * The player continuously tries to reach maxBufferMs, providing a 60-second
 * safety net against momentary network dips common on 3G/slow WiFi.
 */
@OptIn(UnstableApi::class)
class PlayerConfig(
    private val context: Context,
    private val networkMonitor: NetworkMonitor
) {
    companion object {
        // Buffer durations for drip-feeding strategy
        private const val MIN_BUFFER_MS = 15_000        // 15 seconds - minimum buffer before we need to refill
        private const val MAX_BUFFER_MS = 60_000        // 60 seconds - maximum buffer (limits RAM usage)
        private const val BUFFER_FOR_PLAYBACK_MS = 2_500         // 2.5 seconds - start playing after this
        private const val BUFFER_AFTER_REBUFFER_MS = 5_000       // 5 seconds - wait longer after stutter
        
        // Low-memory device settings
        private const val MIN_BUFFER_LOW_MEM_MS = 10_000
        private const val MAX_BUFFER_LOW_MEM_MS = 30_000
        
        // Conservative initial bandwidth estimate (500 Kbps)
        // Forces player to start at lower resolution, then adapt upward
        private const val INITIAL_BANDWIDTH_ESTIMATE = 500_000L
        
        // Very slow connection settings
        private const val SLOW_INITIAL_BANDWIDTH = 200_000L
        
        // Cache size for segment caching
        private const val CACHE_SIZE_BYTES = 50L * 1024 * 1024 // 50 MB
    }
    
    private var simpleCache: SimpleCache? = null
    
    /**
     * Build optimized LoadControl with drip-feeding strategy.
     */
    fun buildLoadControl(isLowMemoryDevice: Boolean = false): DefaultLoadControl {
        return if (isLowMemoryDevice) {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_LOW_MEM_MS,
                    MAX_BUFFER_LOW_MEM_MS,
                    BUFFER_FOR_PLAYBACK_MS,
                    BUFFER_AFTER_REBUFFER_MS
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .setBackBuffer(5_000, false) // Smaller back buffer
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_MS,
                    MAX_BUFFER_MS,
                    BUFFER_FOR_PLAYBACK_MS,
                    BUFFER_AFTER_REBUFFER_MS
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .setBackBuffer(10_000, false) // 10s back buffer for rewind
                .build()
        }
    }
    
    /**
     * Build bandwidth meter with conservative initial estimate.
     */
    fun buildBandwidthMeter(qualityLevel: QualityLevel? = null): DefaultBandwidthMeter {
        val initialEstimate = when (qualityLevel) {
            QualityLevel.EXCELLENT, QualityLevel.GOOD -> 2_000_000L
            QualityLevel.MODERATE -> 1_000_000L
            QualityLevel.SLOW -> INITIAL_BANDWIDTH_ESTIMATE
            QualityLevel.VERY_SLOW -> SLOW_INITIAL_BANDWIDTH
            null -> INITIAL_BANDWIDTH_ESTIMATE
        }
        
        return DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(initialEstimate)
            .setResetOnNetworkTypeChange(true)
            .build()
    }
    
    /**
     * Build track selector with conservative ABR settings.
     */
    fun buildTrackSelector(qualityLevel: QualityLevel? = null): DefaultTrackSelector {
        val maxVideoHeight = when (qualityLevel) {
            QualityLevel.EXCELLENT -> Int.MAX_VALUE // No limit
            QualityLevel.GOOD -> 1080
            QualityLevel.MODERATE -> 720
            QualityLevel.SLOW -> 480
            QualityLevel.VERY_SLOW -> 360
            null -> 720 // Default to 720p max
        }
        
        val maxVideoBitrate = when (qualityLevel) {
            QualityLevel.EXCELLENT -> Int.MAX_VALUE
            QualityLevel.GOOD -> 5_000_000
            QualityLevel.MODERATE -> 2_500_000
            QualityLevel.SLOW -> 1_000_000
            QualityLevel.VERY_SLOW -> 500_000
            null -> 2_500_000
        }
        
        val trackSelectionFactory = AdaptiveTrackSelection.Factory()
        
        return DefaultTrackSelector(context, trackSelectionFactory).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
                .setMaxVideoBitrate(maxVideoBitrate)
                .setForceHighestSupportedBitrate(false)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(false)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .build()
        }
    }
    
    /**
     * Build data source factory with optional caching.
     */
    fun buildDataSourceFactory(enableCaching: Boolean = true): DefaultDataSource.Factory {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("IPTV-LowBandwidth/1.0")
        
        val baseFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        
        return if (enableCaching) {
            val cache = getOrCreateCache()
            val cacheFactory = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(baseFactory)
                .setCacheWriteDataSinkFactory(null) // Read-only cache for live streams
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            
            DefaultDataSource.Factory(context, cacheFactory)
        } else {
            baseFactory
        }
    }
    
    /**
     * Get or create simple cache for segment caching.
     */
    private fun getOrCreateCache(): SimpleCache {
        if (simpleCache == null) {
            val cacheDir = File(context.cacheDir, "media_cache")
            val evictor = LeastRecentlyUsedCacheEvictor(CACHE_SIZE_BYTES)
            simpleCache = SimpleCache(cacheDir, evictor)
        }
        return simpleCache!!
    }
    
    /**
     * Build complete ExoPlayer with all optimizations.
     */
    fun buildPlayer(
        qualityLevel: QualityLevel? = null,
        isLowMemoryDevice: Boolean = false
    ): ExoPlayer {
        val loadControl = buildLoadControl(isLowMemoryDevice)
        val bandwidthMeter = buildBandwidthMeter(qualityLevel)
        val trackSelector = buildTrackSelector(qualityLevel)
        val dataSourceFactory = buildDataSourceFactory()
        
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        
        return ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setRenderersFactory(renderersFactory)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }
    
    /**
     * Create MediaItem for a channel.
     */
    fun createMediaItem(channel: Channel): MediaItem {
        return MediaItem.Builder()
            .setUri(channel.streamUrl)
            .setMediaId(channel.id.toString())
            .setTag(channel)
            .build()
    }
    
    /**
     * Release resources.
     */
    fun release() {
        simpleCache?.release()
        simpleCache = null
    }
}

/**
 * Player state wrapper with detailed buffering info.
 */
data class PlayerState(
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val isError: Boolean,
    val errorMessage: String? = null,
    val bufferPercentage: Int = 0,
    val currentPosition: Long = 0,
    val duration: Long = 0,
    val playbackState: Int = Player.STATE_IDLE
)
