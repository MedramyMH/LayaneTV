package com.iptv.lowbandwidth.data.parser

import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.ConnectionQuality
import com.iptv.lowbandwidth.data.model.ParsingProgress
import com.iptv.lowbandwidth.data.model.StreamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.yield
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.regex.Pattern

/**
 * Optimized M3U Parser for low-bandwidth and low-memory environments.
 * 
 * Key optimizations:
 * 1. Lazy loading with Kotlin Flow - processes in chunks of 50 channels
 * 2. Compiled regex patterns for efficient parsing
 * 3. Conditional metadata filtering based on connection speed
 * 4. Memory-efficient line-by-line streaming
 * 5. Yields control periodically to prevent UI freezing
 */
class M3UParser(
    private val chunkSize: Int = 50,
    private val connectionQuality: ConnectionQuality? = null
) {
    companion object {
        // Pre-compiled regex patterns for efficient parsing
        // Using lazy initialization to avoid startup overhead
        
        // Main EXTINF pattern: #EXTINF:-1 tvg-id="..." tvg-name="..." tvg-logo="..." group-title="...",Channel Name
        private val EXTINF_PATTERN: Pattern by lazy {
            Pattern.compile(
                """#EXTINF:\s*(-?\d+)\s*([^,]*),\s*(.+)$""",
                Pattern.CASE_INSENSITIVE
            )
        }
        
        // Individual attribute patterns - compiled once, reused many times
        private val TVG_ID_PATTERN: Pattern by lazy {
            Pattern.compile("""tvg-id\s*=\s*"([^"]*)"""", Pattern.CASE_INSENSITIVE)
        }
        
        private val TVG_NAME_PATTERN: Pattern by lazy {
            Pattern.compile("""tvg-name\s*=\s*"([^"]*)"""", Pattern.CASE_INSENSITIVE)
        }
        
        private val TVG_LOGO_PATTERN: Pattern by lazy {
            Pattern.compile("""tvg-logo\s*=\s*"([^"]*)"""", Pattern.CASE_INSENSITIVE)
        }
        
        private val GROUP_TITLE_PATTERN: Pattern by lazy {
            Pattern.compile("""group-title\s*=\s*"([^"]*)"""", Pattern.CASE_INSENSITIVE)
        }
        
        // Catch-up patterns (filtered on slow connections)
        private val CATCHUP_PATTERN: Pattern by lazy {
            Pattern.compile("""catchup\s*=\s*"([^"]*)"""", Pattern.CASE_INSENSITIVE)
        }
        
        private val CATCHUP_SOURCE_PATTERN: Pattern by lazy {
            Pattern.compile("""catchup-source\s*=\s*"([^"]*)"""", Pattern.CASE_INSENSITIVE)
        }
        
        private val CATCHUP_DAYS_PATTERN: Pattern by lazy {
            Pattern.compile("""catchup-days\s*=\s*"?(\d+)"?""", Pattern.CASE_INSENSITIVE)
        }
        
        // Stream URL validation
        private val VALID_URL_PATTERN: Pattern by lazy {
            Pattern.compile("""^https?://""", Pattern.CASE_INSENSITIVE)
        }
        
        // Resolution detection from URL or name
        private val RESOLUTION_PATTERN: Pattern by lazy {
            Pattern.compile("""(4K|UHD|2160p|1080p|FHD|720p|HD|480p|SD)""", Pattern.CASE_INSENSITIVE)
        }
    }
    
    // Should we skip non-essential metadata on slow connections?
    private val shouldFilterMetadata: Boolean
        get() = connectionQuality?.shouldFilterMetadata == true
    
    /**
     * Parse M3U content from an InputStream using lazy loading.
     * Emits channels in chunks to prevent memory issues.
     * 
     * @param inputStream Source stream (from network or file)
     * @param playlistId Unique identifier for this playlist
     * @return Flow emitting ParseResult containing channel chunks and progress
     */
    fun parseStream(
        inputStream: InputStream,
        playlistId: String
    ): Flow<ParseResult> = flow {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        val channelChunk = mutableListOf<Channel>()
        var currentExtInf: String? = null
        var lineNumber = 0
        var channelCount = 0
        var currentGroup: String? = null
        var lastYieldTime = System.currentTimeMillis()
        
        try {
            reader.useLines { lines ->
                for (line in lines) {
                    lineNumber++
                    val trimmedLine = line.trim()
                    
                    // Skip empty lines and comments (except EXTINF)
                    if (trimmedLine.isEmpty()) continue
                    if (trimmedLine.startsWith("#") && !trimmedLine.startsWith("#EXTINF")) {
                        // Handle #EXTM3U header and other directives
                        if (trimmedLine.startsWith("#EXTGRP:")) {
                            currentGroup = trimmedLine.substringAfter("#EXTGRP:").trim()
                        }
                        continue
                    }
                    
                    when {
                        trimmedLine.startsWith("#EXTINF") -> {
                            currentExtInf = trimmedLine
                        }
                        
                        isValidStreamUrl(trimmedLine) && currentExtInf != null -> {
                            // Parse channel from EXTINF + URL pair
                            parseChannel(
                                extInfLine = currentExtInf!!,
                                streamUrl = trimmedLine,
                                playlistId = playlistId,
                                sortOrder = channelCount,
                                fallbackGroup = currentGroup
                            )?.let { channel ->
                                channelChunk.add(channel)
                                channelCount++
                                
                                // Emit chunk when full
                                if (channelChunk.size >= chunkSize) {
                                    emit(ParseResult.ChannelChunk(
                                        channels = channelChunk.toList(),
                                        progress = ParsingProgress(
                                            totalLines = -1, // Unknown for streaming
                                            processedLines = lineNumber,
                                            channelsParsed = channelCount,
                                            currentGroup = currentGroup,
                                            estimatedTimeRemaining = null
                                        )
                                    ))
                                    channelChunk.clear()
                                }
                            }
                            currentExtInf = null
                        }
                    }
                    
                    // Yield control every 100ms to prevent UI freezing
                    val now = System.currentTimeMillis()
                    if (now - lastYieldTime > 100) {
                        yield()
                        lastYieldTime = now
                    }
                }
            }
            
            // Emit remaining channels
            if (channelChunk.isNotEmpty()) {
                emit(ParseResult.ChannelChunk(
                    channels = channelChunk.toList(),
                    progress = ParsingProgress(
                        totalLines = lineNumber,
                        processedLines = lineNumber,
                        channelsParsed = channelCount,
                        currentGroup = null,
                        estimatedTimeRemaining = 0
                    )
                ))
            }
            
            // Emit completion
            emit(ParseResult.Complete(totalChannels = channelCount))
            
        } catch (e: Exception) {
            emit(ParseResult.Error(
                message = "Parse error at line $lineNumber: ${e.message}",
                exception = e
            ))
        }
    }.flowOn(Dispatchers.IO)
    
    /**
     * Parse a single channel from EXTINF line and URL.
     */
    private fun parseChannel(
        extInfLine: String,
        streamUrl: String,
        playlistId: String,
        sortOrder: Int,
        fallbackGroup: String?
    ): Channel? {
        val matcher = EXTINF_PATTERN.matcher(extInfLine)
        if (!matcher.find()) return null
        
        val attributes = matcher.group(2) ?: ""
        val channelName = matcher.group(3)?.trim() ?: return null
        
        // Essential attributes - always parsed
        val tvgId = extractAttribute(TVG_ID_PATTERN, attributes)
        val tvgName = extractAttribute(TVG_NAME_PATTERN, attributes)
        val groupTitle = extractAttribute(GROUP_TITLE_PATTERN, attributes) ?: fallbackGroup
        
        // Conditional attributes - filtered on slow connections
        val tvgLogo: String?
        val catchupSource: String?
        val catchupDays: Int?
        
        if (shouldFilterMetadata) {
            // Skip non-essential metadata on slow connections (<2 Mbps)
            tvgLogo = null
            catchupSource = null
            catchupDays = null
        } else {
            tvgLogo = extractAttribute(TVG_LOGO_PATTERN, attributes)
            catchupSource = extractAttribute(CATCHUP_SOURCE_PATTERN, attributes)
                ?: extractAttribute(CATCHUP_PATTERN, attributes)
            catchupDays = extractAttribute(CATCHUP_DAYS_PATTERN, attributes)?.toIntOrNull()
        }
        
        // Detect stream type and resolution
        val streamType = detectStreamType(streamUrl, channelName)
        val resolution = extractResolution(streamUrl, channelName)
        
        return Channel(
            name = channelName,
            streamUrl = streamUrl,
            playlistId = playlistId,
            tvgId = tvgId,
            tvgName = tvgName,
            tvgLogo = tvgLogo,
            groupTitle = groupTitle,
            catchupSource = catchupSource,
            catchupDays = catchupDays,
            streamType = streamType,
            resolution = resolution,
            sortOrder = sortOrder
        )
    }
    
    /**
     * Extract attribute value using pre-compiled regex pattern.
     */
    private fun extractAttribute(pattern: Pattern, input: String): String? {
        val matcher = pattern.matcher(input)
        return if (matcher.find()) matcher.group(1)?.takeIf { it.isNotEmpty() } else null
    }
    
    /**
     * Validate stream URL format.
     */
    private fun isValidStreamUrl(url: String): Boolean {
        return VALID_URL_PATTERN.matcher(url).find()
    }
    
    /**
     * Detect stream type from URL and name patterns.
     */
    private fun detectStreamType(url: String, name: String): StreamType {
        val urlLower = url.lowercase()
        val nameLower = name.lowercase()
        
        return when {
            urlLower.contains("/movie/") || urlLower.contains("/vod/") -> StreamType.VOD
            urlLower.contains("/series/") -> StreamType.SERIES
            nameLower.contains("radio") || urlLower.endsWith(".mp3") || 
            urlLower.endsWith(".aac") -> StreamType.RADIO
            else -> StreamType.LIVE
        }
    }
    
    /**
     * Extract resolution hint from URL or channel name.
     */
    private fun extractResolution(url: String, name: String): String? {
        val combined = "$url $name"
        val matcher = RESOLUTION_PATTERN.matcher(combined)
        return if (matcher.find()) matcher.group(1)?.uppercase() else null
    }
}

/**
 * Sealed class representing parse results.
 */
sealed class ParseResult {
    data class ChannelChunk(
        val channels: List<Channel>,
        val progress: ParsingProgress
    ) : ParseResult()
    
    data class Complete(
        val totalChannels: Int
    ) : ParseResult()
    
    data class Error(
        val message: String,
        val exception: Exception
    ) : ParseResult()
}
