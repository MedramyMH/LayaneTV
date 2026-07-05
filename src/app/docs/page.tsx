import Link from "next/link";

export default function DocsPage() {
  return (
    <main className="min-h-screen bg-slate-900">
      <div className="mx-auto max-w-5xl px-6 py-16">
        <Link href="/" className="text-emerald-400 hover:text-emerald-300 text-sm">
          ← Back to Home
        </Link>
        
        <h1 className="mt-8 text-4xl font-bold text-white">
          Technical Documentation
        </h1>
        
        <div className="mt-12 space-y-16">
          {/* M3U Parser Section */}
          <section>
            <h2 className="text-2xl font-bold text-white flex items-center gap-3">
              <span className="text-3xl">📡</span>
              Lazy M3U Parser
            </h2>
            
            <div className="mt-6 prose prose-invert max-w-none">
              <p className="text-slate-400">
                The M3U parser uses Kotlin Flow to emit channels in configurable chunks (default: 50), 
                preventing OutOfMemory errors on low-end devices when loading playlists with 40,000+ channels.
              </p>
              
              <h3 className="text-lg font-semibold text-white mt-8">Key Features</h3>
              <ul className="mt-4 space-y-2 text-slate-400">
                <li>• <strong className="text-white">Chunk-based emission:</strong> Channels are emitted in batches to prevent memory spikes</li>
                <li>• <strong className="text-white">Compiled regex patterns:</strong> Pre-compiled patterns for EXTINF parsing, avoiding runtime compilation overhead</li>
                <li>• <strong className="text-white">Connection-aware filtering:</strong> Automatically skips logos and catch-up URLs on connections &lt;2 Mbps</li>
                <li>• <strong className="text-white">Cooperative cancellation:</strong> Yields control every 100ms to keep UI responsive</li>
              </ul>
            </div>
            
            <div className="mt-8 rounded-xl bg-slate-800 p-6 border border-slate-700">
              <h4 className="text-sm font-semibold text-slate-400 uppercase tracking-wider">M3UParser.kt - Core Parsing Logic</h4>
              <pre className="mt-4 overflow-x-auto text-sm text-slate-300">
                <code>{`class M3UParser(
    private val chunkSize: Int = 50,
    private val connectionQuality: ConnectionQuality? = null
) {
    companion object {
        // Pre-compiled regex patterns for efficiency
        private val EXTINF_PATTERN: Pattern by lazy {
            Pattern.compile(
                """#EXTINF:\\s*(-?\\d+)\\s*([^,]*),\\s*(.+)$""",
                Pattern.CASE_INSENSITIVE
            )
        }
        
        private val TVG_ID_PATTERN: Pattern by lazy {
            Pattern.compile("""tvg-id\\s*=\\s*"([^"]*)"")
        }
        // ... more patterns
    }
    
    fun parseStream(
        inputStream: InputStream,
        playlistId: String
    ): Flow<ParseResult> = flow {
        val channelChunk = mutableListOf<Channel>()
        var lastYieldTime = System.currentTimeMillis()
        
        reader.useLines { lines ->
            for (line in lines) {
                // Parse channel...
                
                if (channelChunk.size >= chunkSize) {
                    emit(ParseResult.ChannelChunk(channelChunk.toList()))
                    channelChunk.clear()
                }
                
                // Yield control every 100ms
                if (System.currentTimeMillis() - lastYieldTime > 100) {
                    yield()
                    lastYieldTime = System.currentTimeMillis()
                }
            }
        }
    }.flowOn(Dispatchers.IO)
}`}</code>
              </pre>
            </div>
          </section>

          {/* EPG Section */}
          <section>
            <h2 className="text-2xl font-bold text-white flex items-center gap-3">
              <span className="text-3xl">📺</span>
              EPG Integration
            </h2>
            
            <div className="mt-6 text-slate-400">
              <p>
                Free EPG sources are pre-configured with GZIP compression support. 
                The repository uses WorkManager for background sync every 24 hours.
              </p>
            </div>
            
            <div className="mt-6 grid gap-4 md:grid-cols-3">
              <div className="rounded-lg bg-slate-800 p-4 border border-slate-700">
                <h4 className="font-semibold text-white">epg.best</h4>
                <p className="mt-1 text-sm text-slate-400">Global coverage, high reliability</p>
                <p className="mt-2 text-xs text-emerald-400">✓ GZIP supported</p>
              </div>
              <div className="rounded-lg bg-slate-800 p-4 border border-slate-700">
                <h4 className="font-semibold text-white">iptv-org/epg</h4>
                <p className="mt-1 text-sm text-slate-400">Open-source, community maintained</p>
                <p className="mt-2 text-xs text-emerald-400">✓ GZIP supported</p>
              </div>
              <div className="rounded-lg bg-slate-800 p-4 border border-slate-700">
                <h4 className="font-semibold text-white">epgshare01.online</h4>
                <p className="mt-1 text-sm text-slate-400">Regional support (EU focus)</p>
                <p className="mt-2 text-xs text-emerald-400">✓ GZIP supported</p>
              </div>
            </div>
            
            <div className="mt-8 rounded-xl bg-slate-800 p-6 border border-slate-700">
              <h4 className="text-sm font-semibold text-slate-400 uppercase tracking-wider">EPG Matching Strategy</h4>
              <pre className="mt-4 overflow-x-auto text-sm text-slate-300">
                <code>{`// Primary matching: tvg-id (fast, accurate)
channel.tvgId?.let { tvgId ->
    epgDao.getCurrentProgram(tvgId)?.let { return it }
}

// Fallback: tvg-name
channel.tvgName?.let { tvgName ->
    epgDao.getCurrentProgram(tvgName)?.let { return it }
}

// Last resort: fuzzy name matching (expensive, avoid if possible)
// Only used when tvg-id and tvg-name fail`}</code>
              </pre>
            </div>
          </section>

          {/* Player Section */}
          <section>
            <h2 className="text-2xl font-bold text-white flex items-center gap-3">
              <span className="text-3xl">🎬</span>
              ExoPlayer Configuration
            </h2>
            
            <div className="mt-6 text-slate-400">
              <p>
                Media3 ExoPlayer is configured with a "drip-feeding" buffer strategy that continuously 
                refills the buffer, providing a 60-second safety net against network fluctuations.
              </p>
            </div>
            
            <div className="mt-8 rounded-xl bg-emerald-500/10 border border-emerald-500/20 p-6">
              <h4 className="font-semibold text-emerald-400">Why Drip-Feeding Works</h4>
              <div className="mt-4 grid gap-4 md:grid-cols-2">
                <div>
                  <p className="text-sm font-medium text-white">Traditional Buffering</p>
                  <p className="text-sm text-slate-400 mt-1">
                    Fills buffer once → plays → buffer drains → network dip → REBUFFER
                  </p>
                  <div className="mt-2 h-4 bg-slate-700 rounded overflow-hidden">
                    <div className="h-full w-2/3 bg-red-500/50"></div>
                  </div>
                </div>
                <div>
                  <p className="text-sm font-medium text-white">Drip-Feed Buffering</p>
                  <p className="text-sm text-slate-400 mt-1">
                    Continuously refills → maintains cushion → network dip → KEEPS PLAYING
                  </p>
                  <div className="mt-2 h-4 bg-slate-700 rounded overflow-hidden">
                    <div className="h-full w-full bg-emerald-500/50"></div>
                  </div>
                </div>
              </div>
            </div>
            
            <div className="mt-8 rounded-xl bg-slate-800 p-6 border border-slate-700">
              <h4 className="text-sm font-semibold text-slate-400 uppercase tracking-wider">LoadControl Configuration</h4>
              <pre className="mt-4 overflow-x-auto text-sm text-slate-300">
                <code>{`val loadControl = DefaultLoadControl.Builder()
    .setBufferDurationsMs(
        minBufferMs = 15_000,        // Start refilling at 15s remaining
        maxBufferMs = 60_000,        // Maximum 60s buffer (RAM limit)
        bufferForPlaybackMs = 2_500, // Start playing after 2.5s
        bufferForPlaybackAfterRebufferMs = 5_000  // Wait 5s after stutter
    )
    .setPrioritizeTimeOverSizeThresholds(true)
    .setBackBuffer(10_000, false)    // 10s rewind capability
    .build()

// Conservative bandwidth estimate forces lower initial resolution
val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
    .setInitialBitrateEstimate(500_000L)  // 500 Kbps
    .setResetOnNetworkTypeChange(true)
    .build()

// Quality limits based on connection
val maxVideoHeight = when (qualityLevel) {
    QualityLevel.EXCELLENT -> Int.MAX_VALUE
    QualityLevel.GOOD -> 1080
    QualityLevel.MODERATE -> 720
    QualityLevel.SLOW -> 480
    QualityLevel.VERY_SLOW -> 360
}`}</code>
              </pre>
            </div>
          </section>

          {/* Retry Logic Section */}
          <section>
            <h2 className="text-2xl font-bold text-white flex items-center gap-3">
              <span className="text-3xl">🔁</span>
              Retry & Failover Logic
            </h2>
            
            <div className="mt-6 text-slate-400">
              <p>
                When playback fails, the player implements exponential backoff retry with automatic 
                failover to backup URLs parsed from M3U metadata.
              </p>
            </div>
            
            <div className="mt-8 rounded-xl bg-slate-800 p-6 border border-slate-700">
              <h4 className="text-sm font-semibold text-slate-400 uppercase tracking-wider">Retry Flow</h4>
              <div className="mt-4 flex items-center gap-4 overflow-x-auto pb-4">
                <div className="flex-shrink-0 text-center">
                  <div className="w-12 h-12 rounded-full bg-red-500/20 flex items-center justify-center text-red-400">1</div>
                  <p className="mt-2 text-xs text-slate-400">Error</p>
                </div>
                <div className="flex-shrink-0 text-slate-600">→</div>
                <div className="flex-shrink-0 text-center">
                  <div className="w-12 h-12 rounded-full bg-amber-500/20 flex items-center justify-center text-amber-400">2</div>
                  <p className="mt-2 text-xs text-slate-400">1s delay</p>
                </div>
                <div className="flex-shrink-0 text-slate-600">→</div>
                <div className="flex-shrink-0 text-center">
                  <div className="w-12 h-12 rounded-full bg-amber-500/20 flex items-center justify-center text-amber-400">3</div>
                  <p className="mt-2 text-xs text-slate-400">2s delay</p>
                </div>
                <div className="flex-shrink-0 text-slate-600">→</div>
                <div className="flex-shrink-0 text-center">
                  <div className="w-12 h-12 rounded-full bg-amber-500/20 flex items-center justify-center text-amber-400">4</div>
                  <p className="mt-2 text-xs text-slate-400">4s delay</p>
                </div>
                <div className="flex-shrink-0 text-slate-600">→</div>
                <div className="flex-shrink-0 text-center">
                  <div className="w-12 h-12 rounded-full bg-blue-500/20 flex items-center justify-center text-blue-400">5</div>
                  <p className="mt-2 text-xs text-slate-400">Backup URL</p>
                </div>
                <div className="flex-shrink-0 text-slate-600">→</div>
                <div className="flex-shrink-0 text-center">
                  <div className="w-12 h-12 rounded-full bg-emerald-500/20 flex items-center justify-center text-emerald-400">✓</div>
                  <p className="mt-2 text-xs text-slate-400">Success</p>
                </div>
              </div>
            </div>
            
            <div className="mt-8 rounded-xl bg-slate-800 p-6 border border-slate-700">
              <h4 className="text-sm font-semibold text-slate-400 uppercase tracking-wider">Exponential Backoff Implementation</h4>
              <pre className="mt-4 overflow-x-auto text-sm text-slate-300">
                <code>{`private fun calculateRetryDelay(attempt: Int): Long {
    // Exponential: 1s, 2s, 4s, 8s (max)
    val delay = INITIAL_RETRY_DELAY_MS * (1 shl (attempt - 1))
    return minOf(delay, MAX_RETRY_DELAY_MS)
}

private fun handleError(error: PlaybackException) {
    if (retryCount < MAX_RETRIES) {
        retryCount++
        val delayMs = calculateRetryDelay(retryCount)
        
        _uiMessage.value = UiMessage.Reconnecting(
            attempt = retryCount,
            maxAttempts = MAX_RETRIES,
            delaySeconds = (delayMs / 1000).toInt()
        )
        
        retryJob = scope.launch {
            delay(delayMs)
            attemptRetry(channel)
        }
    } else {
        // Try backup URL from #EXT-X-MEDIA tags
        val backupUrl = parseBackupUrls(channel)
        if (backupUrl != null) {
            _uiMessage.value = UiMessage.TryingBackup
            play(channel.copy(streamUrl = backupUrl))
        } else {
            _uiMessage.value = UiMessage.Error(...)
        }
    }
}`}</code>
              </pre>
            </div>
          </section>

          {/* Caching Section */}
          <section>
            <h2 className="text-2xl font-bold text-white flex items-center gap-3">
              <span className="text-3xl">💾</span>
              Room Database Caching
            </h2>
            
            <div className="mt-6 text-slate-400">
              <p>
                All playlists and EPG data are cached locally. If the network fails, 
                the app immediately loads from cache before attempting a refresh.
              </p>
            </div>
            
            <div className="mt-8 grid gap-4 md:grid-cols-2">
              <div className="rounded-lg bg-slate-800 p-4 border border-slate-700">
                <h4 className="font-semibold text-white">Cache-First Strategy</h4>
                <ol className="mt-4 space-y-2 text-sm text-slate-400">
                  <li>1. Check if data exists in Room DB</li>
                  <li>2. Return cached data immediately</li>
                  <li>3. Start background network refresh</li>
                  <li>4. Update UI when new data arrives</li>
                </ol>
              </div>
              <div className="rounded-lg bg-slate-800 p-4 border border-slate-700">
                <h4 className="font-semibold text-white">Indexed Queries</h4>
                <ul className="mt-4 space-y-2 text-sm text-slate-400">
                  <li>• Channels indexed by tvgId, groupTitle</li>
                  <li>• EPG indexed by channelId + time range</li>
                  <li>• Paginated queries for large lists</li>
                  <li>• Composite indexes for EPG grid</li>
                </ul>
              </div>
            </div>
          </section>
        </div>
        
        <footer className="mt-24 border-t border-slate-800 pt-8 text-center">
          <Link href="/" className="text-emerald-400 hover:text-emerald-300">
            ← Back to Home
          </Link>
        </footer>
      </div>
    </main>
  );
}
