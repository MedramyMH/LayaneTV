package com.iptv.lowbandwidth.data.parser

import com.iptv.lowbandwidth.data.model.EpgProgram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.yield
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.regex.Pattern

/**
 * Streaming XMLTV EPG Parser optimized for large files and slow connections.
 * 
 * Key optimizations:
 * 1. Pull-based XML parsing (XmlPullParser) - memory efficient
 * 2. Emits programs in chunks to prevent memory issues
 * 3. Skips unnecessary elements (actors, credits, etc.) for speed
 * 4. Pre-compiled date parsing for efficiency
 */
class EpgParser(
    private val chunkSize: Int = 100,
    private val sourceId: String = ""
) {
    companion object {
        // XMLTV date format: YYYYMMDDHHmmss +ZZZZ
        private val DATE_FORMATS = listOf(
            "yyyyMMddHHmmss Z",
            "yyyyMMddHHmmss",
            "yyyyMMddHHmm Z",
            "yyyyMMddHHmm"
        )
        
        // Pre-compiled pattern for extracting timezone
        private val TIMEZONE_PATTERN: Pattern by lazy {
            Pattern.compile("""([+-]\d{4})$""")
        }
        
        // Elements to skip for performance
        private val SKIP_ELEMENTS = setOf(
            "actor", "director", "writer", "producer", "presenter",
            "composer", "editor", "guest", "credits", "rating",
            "star-rating", "review", "url", "country", "language",
            "orig-language", "length", "premiere", "last-chance",
            "new", "subtitles", "audio", "video", "previously-shown"
        )
    }
    
    private val dateFormatters: List<SimpleDateFormat> by lazy {
        DATE_FORMATS.map { format ->
            SimpleDateFormat(format, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }
    }
    
    /**
     * Parse XMLTV EPG data from input stream.
     * Supports GZIP compressed streams (handled by caller).
     */
    fun parseStream(inputStream: InputStream): Flow<EpgParseResult> = flow {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(inputStream, "UTF-8")
        
        val programChunk = mutableListOf<EpgProgram>()
        var programCount = 0
        var currentProgram: ProgramBuilder? = null
        var currentText = StringBuilder()
        var lastYieldTime = System.currentTimeMillis()
        
        try {
            var eventType = parser.eventType
            
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tagName = parser.name
                        
                        when (tagName) {
                            "programme" -> {
                                currentProgram = ProgramBuilder(
                                    channelId = parser.getAttributeValue(null, "channel") ?: "",
                                    startTime = parseDateTime(parser.getAttributeValue(null, "start")),
                                    endTime = parseDateTime(parser.getAttributeValue(null, "stop"))
                                )
                            }
                            
                            in SKIP_ELEMENTS -> {
                                // Skip this element and all its children
                                skipElement(parser)
                            }
                            
                            else -> {
                                currentText.clear()
                            }
                        }
                    }
                    
                    XmlPullParser.TEXT -> {
                        currentText.append(parser.text)
                    }
                    
                    XmlPullParser.END_TAG -> {
                        val tagName = parser.name
                        
                        when (tagName) {
                            "programme" -> {
                                currentProgram?.build(sourceId)?.let { program ->
                                    programChunk.add(program)
                                    programCount++
                                    
                                    if (programChunk.size >= chunkSize) {
                                        emit(EpgParseResult.ProgramChunk(
                                            programs = programChunk.toList(),
                                            count = programCount
                                        ))
                                        programChunk.clear()
                                    }
                                }
                                currentProgram = null
                            }
                            
                            "title" -> {
                                currentProgram?.title = currentText.toString().trim()
                            }
                            
                            "desc" -> {
                                currentProgram?.description = currentText.toString().trim()
                            }
                            
                            "category" -> {
                                currentProgram?.category = currentText.toString().trim()
                            }
                            
                            "icon" -> {
                                // Icon is usually an attribute, not text
                            }
                            
                            "episode-num" -> {
                                val text = currentText.toString().trim()
                                val system = parser.getAttributeValue(null, "system")
                                if (system == "xmltv_ns" || system == null) {
                                    parseEpisodeNumber(text)?.let { (season, episode) ->
                                        currentProgram?.seasonNum = season
                                        currentProgram?.episodeNum = episode
                                    }
                                } else if (system == "onscreen") {
                                    currentProgram?.episodeNum = text
                                }
                            }
                        }
                    }
                }
                
                // Yield control every 100ms
                val now = System.currentTimeMillis()
                if (now - lastYieldTime > 100) {
                    yield()
                    lastYieldTime = now
                }
                
                eventType = parser.next()
            }
            
            // Emit remaining programs
            if (programChunk.isNotEmpty()) {
                emit(EpgParseResult.ProgramChunk(
                    programs = programChunk.toList(),
                    count = programCount
                ))
            }
            
            emit(EpgParseResult.Complete(totalPrograms = programCount))
            
        } catch (e: Exception) {
            emit(EpgParseResult.Error(
                message = "EPG parse error: ${e.message}",
                exception = e
            ))
        }
    }.flowOn(Dispatchers.IO)
    
    /**
     * Skip an XML element and all its children.
     */
    private fun skipElement(parser: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }
    
    /**
     * Parse XMLTV datetime format.
     */
    private fun parseDateTime(dateStr: String?): Long {
        if (dateStr.isNullOrBlank()) return 0L
        
        // Clean up the string
        val cleaned = dateStr.trim().replace(" ", " ")
        
        for (formatter in dateFormatters) {
            try {
                return formatter.parse(cleaned)?.time ?: continue
            } catch (_: Exception) {
                continue
            }
        }
        
        return 0L
    }
    
    /**
     * Parse XMLTV episode number format (e.g., "1.5." means Season 2, Episode 6)
     * XMLTV uses 0-based indexing.
     */
    private fun parseEpisodeNumber(text: String): Pair<String, String>? {
        val parts = text.split(".")
        if (parts.size < 2) return null
        
        val season = parts[0].trim().toIntOrNull()?.let { (it + 1).toString() }
        val episode = parts[1].trim().split("/")[0].toIntOrNull()?.let { (it + 1).toString() }
        
        return if (season != null || episode != null) {
            Pair(season ?: "", episode ?: "")
        } else null
    }
    
    /**
     * Builder class for constructing EpgProgram.
     */
    private class ProgramBuilder(
        val channelId: String,
        val startTime: Long,
        val endTime: Long
    ) {
        var title: String = ""
        var description: String? = null
        var category: String? = null
        var iconUrl: String? = null
        var seasonNum: String? = null
        var episodeNum: String? = null
        
        fun build(sourceId: String): EpgProgram? {
            if (channelId.isBlank() || title.isBlank() || startTime == 0L) {
                return null
            }
            
            return EpgProgram(
                channelId = channelId,
                title = title,
                startTime = startTime,
                endTime = if (endTime > 0) endTime else startTime + 3600000, // Default 1 hour
                description = description,
                category = category,
                iconUrl = iconUrl,
                seasonNum = seasonNum,
                episodeNum = episodeNum,
                sourceId = sourceId
            )
        }
    }
}

/**
 * Sealed class for EPG parse results.
 */
sealed class EpgParseResult {
    data class ProgramChunk(
        val programs: List<EpgProgram>,
        val count: Int
    ) : EpgParseResult()
    
    data class Complete(
        val totalPrograms: Int
    ) : EpgParseResult()
    
    data class Error(
        val message: String,
        val exception: Exception
    ) : EpgParseResult()
}
