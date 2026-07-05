package com.iptv.lowbandwidth.data.repository

import android.util.Log
import com.iptv.lowbandwidth.data.local.EpgDao
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.ChannelWithEpg
import com.iptv.lowbandwidth.data.model.DefaultEpgSources
import com.iptv.lowbandwidth.data.model.EpgCacheInfo
import com.iptv.lowbandwidth.data.model.EpgProgram
import com.iptv.lowbandwidth.data.model.EpgSource
import com.iptv.lowbandwidth.data.model.SyncStatus
import com.iptv.lowbandwidth.data.parser.EpgParseResult
import com.iptv.lowbandwidth.data.parser.EpgParser
import com.iptv.lowbandwidth.network.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.zip.GZIPInputStream

/**
 * Repository for EPG data management.
 * 
 * Features:
 * - GZIP compression support for reduced bandwidth
 * - 24-hour local caching
 * - Smart channel matching (tvg-id primary, fuzzy name fallback)
 * - Multiple free EPG source support
 */
class EpgRepository(
    private val epgDao: EpgDao,
    private val httpClient: OkHttpClient,
    private val networkMonitor: NetworkMonitor
) {
    companion object {
        private const val TAG = "EpgRepository"
        private const val CACHE_DURATION_MS = 24 * 60 * 60 * 1000L // 24 hours
        private const val FUZZY_MATCH_THRESHOLD = 0.8 // 80% similarity for fuzzy matching
    }
    
    /**
     * Initialize default EPG sources.
     */
    suspend fun initializeDefaultSources() {
        val existingSources = epgDao.getEnabledSources()
        if (existingSources.isEmpty()) {
            epgDao.insertSources(DefaultEpgSources.SOURCES)
        }
    }
    
    /**
     * Get all EPG sources.
     */
    fun getAllSources(): Flow<List<EpgSource>> = epgDao.getAllSources()
    
    /**
     * Sync EPG from all enabled sources.
     * Uses GZIP compression when available.
     */
    suspend fun syncAllEpg(): EpgSyncResult = withContext(Dispatchers.IO) {
        if (!networkMonitor.isNetworkAvailable()) {
            return@withContext EpgSyncResult.Offline
        }
        
        val sources = epgDao.getEnabledSources()
        if (sources.isEmpty()) {
            initializeDefaultSources()
            return@withContext syncAllEpg()
        }
        
        var totalPrograms = 0
        var successfulSources = 0
        val errors = mutableListOf<String>()
        
        for (source in sources) {
            // Check if cache is still valid
            if (epgDao.isCacheValid(source.id)) {
                Log.d(TAG, "Cache valid for ${source.name}, skipping sync")
                successfulSources++
                continue
            }
            
            try {
                val result = syncEpgSource(source)
                if (result > 0) {
                    totalPrograms += result
                    successfulSources++
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync ${source.name}: ${e.message}")
                errors.add("${source.name}: ${e.message}")
                epgDao.updateSourceSyncStatus(source.id, status = SyncStatus.FAILED)
            }
        }
        
        // Cleanup old programs
        epgDao.cleanupOldData()
        
        when {
            successfulSources == sources.size -> EpgSyncResult.Success(totalPrograms)
            successfulSources > 0 -> EpgSyncResult.PartialSuccess(totalPrograms, errors)
            else -> EpgSyncResult.Failed(errors)
        }
    }
    
    /**
     * Sync a single EPG source.
     */
    private suspend fun syncEpgSource(source: EpgSource): Int {
        Log.d(TAG, "Syncing EPG from ${source.name}")
        
        epgDao.updateSourceSyncStatus(source.id, status = SyncStatus.IN_PROGRESS)
        
        val request = Request.Builder()
            .url(source.url)
            .apply {
                if (source.supportsGzip) {
                    header("Accept-Encoding", "gzip")
                }
            }
            .build()
        
        val response = httpClient.newCall(request).execute()
        
        if (!response.isSuccessful) {
            throw Exception("HTTP ${response.code}")
        }
        
        val body = response.body ?: throw Exception("Empty response")
        val contentEncoding = response.header("Content-Encoding")
        val contentLength = response.header("Content-Length")?.toLongOrNull() ?: 0L
        
        // Handle GZIP compression
        val inputStream = if (contentEncoding?.contains("gzip", ignoreCase = true) == true ||
            source.url.endsWith(".gz")) {
            Log.d(TAG, "Using GZIP decompression for ${source.name}")
            GZIPInputStream(body.byteStream())
        } else {
            body.byteStream()
        }
        
        val parser = EpgParser(chunkSize = 200, sourceId = source.id)
        var programCount = 0
        var isFirstChunk = true
        
        parser.parseStream(inputStream)
            .catch { e ->
                Log.e(TAG, "Parse error: ${e.message}")
                throw e
            }
            .collect { result ->
                when (result) {
                    is EpgParseResult.ProgramChunk -> {
                        if (isFirstChunk) {
                            // Clear old data from this source on first chunk
                            epgDao.deleteProgramsBySource(source.id)
                            isFirstChunk = false
                        }
                        epgDao.insertPrograms(result.programs)
                        programCount = result.count
                    }
                    is EpgParseResult.Complete -> {
                        programCount = result.totalPrograms
                    }
                    is EpgParseResult.Error -> {
                        throw result.exception
                    }
                }
            }
        
        // Update cache info
        epgDao.insertCacheInfo(EpgCacheInfo(
            sourceId = source.id,
            lastUpdated = System.currentTimeMillis(),
            expiresAt = System.currentTimeMillis() + CACHE_DURATION_MS,
            programCount = programCount,
            fileSizeBytes = contentLength
        ))
        
        epgDao.updateSourceSyncStatus(source.id, status = SyncStatus.SUCCESS)
        
        Log.d(TAG, "Synced $programCount programs from ${source.name}")
        return programCount
    }
    
    /**
     * Get current program for a channel.
     * Uses tvg-id for primary matching.
     */
    suspend fun getCurrentProgram(channel: Channel): EpgProgram? {
        // Primary match: tvg-id
        channel.tvgId?.let { tvgId ->
            epgDao.getCurrentProgram(tvgId)?.let { return it }
        }
        
        // Fallback: tvg-name
        channel.tvgName?.let { tvgName ->
            epgDao.getCurrentProgram(tvgName)?.let { return it }
        }
        
        // Last resort: fuzzy name matching (expensive, avoid if possible)
        return null // Fuzzy matching done separately to save processing
    }
    
    /**
     * Get next program for a channel.
     */
    suspend fun getNextProgram(channel: Channel): EpgProgram? {
        channel.tvgId?.let { tvgId ->
            epgDao.getNextProgram(tvgId)?.let { return it }
        }
        channel.tvgName?.let { tvgName ->
            epgDao.getNextProgram(tvgName)?.let { return it }
        }
        return null
    }
    
    /**
     * Get channel with current EPG data.
     */
    suspend fun getChannelWithEpg(channel: Channel): ChannelWithEpg {
        return ChannelWithEpg(
            channel = channel,
            currentProgram = getCurrentProgram(channel),
            nextProgram = getNextProgram(channel)
        )
    }
    
    /**
     * Get programs for a time range.
     */
    suspend fun getProgramsForChannel(
        channel: Channel,
        startTime: Long,
        endTime: Long
    ): List<EpgProgram> {
        val channelId = channel.tvgId ?: channel.tvgName ?: return emptyList()
        return epgDao.getProgramsForChannel(channelId, startTime, endTime)
    }
    
    /**
     * Get programs for multiple channels (EPG grid).
     */
    suspend fun getProgramsForChannels(
        channels: List<Channel>,
        startTime: Long,
        endTime: Long
    ): Map<String, List<EpgProgram>> {
        val channelIds = channels.mapNotNull { it.tvgId ?: it.tvgName }
        val programs = epgDao.getProgramsForChannels(channelIds, startTime, endTime)
        return programs.groupBy { it.channelId }
    }
    
    /**
     * Search programs.
     */
    suspend fun searchPrograms(query: String): List<EpgProgram> {
        return epgDao.searchPrograms(query)
    }
    
    /**
     * Toggle EPG source enabled state.
     */
    suspend fun toggleSource(sourceId: String) {
        epgDao.toggleSourceEnabled(sourceId)
    }
    
    /**
     * Add custom EPG source.
     */
    suspend fun addCustomSource(name: String, url: String) {
        val source = EpgSource(
            id = "custom_${System.currentTimeMillis()}",
            name = name,
            url = url,
            priority = 10
        )
        epgDao.insertSource(source)
    }
    
    /**
     * Force refresh - clear cache and sync.
     */
    suspend fun forceRefresh(): EpgSyncResult {
        val sources = epgDao.getEnabledSources()
        sources.forEach { source ->
            epgDao.deleteCacheInfo(source.id)
        }
        return syncAllEpg()
    }
}

/**
 * EPG sync result.
 */
sealed class EpgSyncResult {
    data class Success(val programCount: Int) : EpgSyncResult()
    data class PartialSuccess(val programCount: Int, val errors: List<String>) : EpgSyncResult()
    data class Failed(val errors: List<String>) : EpgSyncResult()
    object Offline : EpgSyncResult()
}
