import Link from "next/link";

export default function ArchitecturePage() {
  return (
    <main className="min-h-screen bg-slate-900">
      <div className="mx-auto max-w-6xl px-6 py-16">
        <Link href="/" className="text-emerald-400 hover:text-emerald-300 text-sm">
          ← Back to Home
        </Link>
        
        <h1 className="mt-8 text-4xl font-bold text-white">
          Architecture Overview
        </h1>
        <p className="mt-4 text-slate-400">
          Clean architecture pattern with Repository and ViewModel layers
        </p>
        
        {/* Architecture Diagram */}
        <div className="mt-12 rounded-xl bg-slate-800/50 border border-slate-700 p-8">
          <div className="grid gap-6">
            {/* UI Layer */}
            <div className="rounded-lg bg-blue-500/10 border border-blue-500/30 p-4">
              <h3 className="text-lg font-semibold text-blue-400">UI Layer</h3>
              <div className="mt-4 grid gap-3 md:grid-cols-3">
                <div className="rounded bg-blue-500/20 p-3 text-center text-sm text-blue-300">
                  PlayerOverlay.kt
                  <p className="text-xs text-blue-400/70 mt-1">Compose UI</p>
                </div>
                <div className="rounded bg-blue-500/20 p-3 text-center text-sm text-blue-300">
                  ChannelListScreen.kt
                  <p className="text-xs text-blue-400/70 mt-1">LazyColumn</p>
                </div>
                <div className="rounded bg-blue-500/20 p-3 text-center text-sm text-blue-300">
                  EpgGridScreen.kt
                  <p className="text-xs text-blue-400/70 mt-1">TV Guide</p>
                </div>
              </div>
            </div>
            
            <div className="flex justify-center">
              <div className="text-slate-500 text-2xl">↓</div>
            </div>
            
            {/* ViewModel Layer */}
            <div className="rounded-lg bg-purple-500/10 border border-purple-500/30 p-4">
              <h3 className="text-lg font-semibold text-purple-400">ViewModel Layer</h3>
              <div className="mt-4 grid gap-3 md:grid-cols-2">
                <div className="rounded bg-purple-500/20 p-3 text-center text-sm text-purple-300">
                  PlayerViewModel.kt
                  <p className="text-xs text-purple-400/70 mt-1">StateFlow, LiveData</p>
                </div>
                <div className="rounded bg-purple-500/20 p-3 text-center text-sm text-purple-300">
                  ChannelListViewModel.kt
                  <p className="text-xs text-purple-400/70 mt-1">Pagination</p>
                </div>
              </div>
            </div>
            
            <div className="flex justify-center">
              <div className="text-slate-500 text-2xl">↓</div>
            </div>
            
            {/* Domain/Repository Layer */}
            <div className="rounded-lg bg-emerald-500/10 border border-emerald-500/30 p-4">
              <h3 className="text-lg font-semibold text-emerald-400">Repository Layer</h3>
              <div className="mt-4 grid gap-3 md:grid-cols-3">
                <div className="rounded bg-emerald-500/20 p-3 text-center text-sm text-emerald-300">
                  PlaylistRepository.kt
                  <p className="text-xs text-emerald-400/70 mt-1">Cache-first sync</p>
                </div>
                <div className="rounded bg-emerald-500/20 p-3 text-center text-sm text-emerald-300">
                  EpgRepository.kt
                  <p className="text-xs text-emerald-400/70 mt-1">GZIP + 24h cache</p>
                </div>
                <div className="rounded bg-emerald-500/20 p-3 text-center text-sm text-emerald-300">
                  NetworkMonitor.kt
                  <p className="text-xs text-emerald-400/70 mt-1">Quality detection</p>
                </div>
              </div>
            </div>
            
            <div className="flex justify-center">
              <div className="text-slate-500 text-2xl">↓</div>
            </div>
            
            {/* Data Layer */}
            <div className="grid gap-4 md:grid-cols-2">
              <div className="rounded-lg bg-amber-500/10 border border-amber-500/30 p-4">
                <h3 className="text-lg font-semibold text-amber-400">Local Data</h3>
                <div className="mt-4 space-y-2">
                  <div className="rounded bg-amber-500/20 p-3 text-sm text-amber-300">
                    Room Database
                    <p className="text-xs text-amber-400/70 mt-1">Channels, EPG, Playlists</p>
                  </div>
                  <div className="rounded bg-amber-500/20 p-3 text-sm text-amber-300">
                    DAOs
                    <p className="text-xs text-amber-400/70 mt-1">ChannelDao, EpgDao, PlaylistDao</p>
                  </div>
                </div>
              </div>
              
              <div className="rounded-lg bg-red-500/10 border border-red-500/30 p-4">
                <h3 className="text-lg font-semibold text-red-400">Remote Data</h3>
                <div className="mt-4 space-y-2">
                  <div className="rounded bg-red-500/20 p-3 text-sm text-red-300">
                    M3UParser.kt
                    <p className="text-xs text-red-400/70 mt-1">Lazy Flow parsing</p>
                  </div>
                  <div className="rounded bg-red-500/20 p-3 text-sm text-red-300">
                    EpgParser.kt
                    <p className="text-xs text-red-400/70 mt-1">XmlPullParser streaming</p>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
        
        {/* Data Flow */}
        <h2 className="mt-16 text-2xl font-bold text-white">Data Flow: Playlist Sync</h2>
        
        <div className="mt-8 rounded-xl bg-slate-800/50 border border-slate-700 p-6">
          <div className="space-y-4">
            <FlowStep 
              number={1} 
              title="User adds M3U URL"
              description="PlaylistRepository.addPlaylist() creates entry in Room"
              color="blue"
            />
            <FlowStep 
              number={2} 
              title="Check network quality"
              description="NetworkMonitor.measureConnectionQuality() tests latency & bandwidth"
              color="purple"
            />
            <FlowStep 
              number={3} 
              title="Initialize parser"
              description="M3UParser created with connection-aware chunk size (25 for slow, 50 for fast)"
              color="emerald"
            />
            <FlowStep 
              number={4} 
              title="Stream parsing"
              description="Flow emits channel chunks, inserted to Room immediately"
              color="amber"
            />
            <FlowStep 
              number={5} 
              title="UI updates"
              description="ChannelDao.getChannelsByPlaylist() Flow triggers recomposition"
              color="red"
            />
          </div>
        </div>
        
        {/* Player Flow */}
        <h2 className="mt-16 text-2xl font-bold text-white">Data Flow: Stream Playback</h2>
        
        <div className="mt-8 rounded-xl bg-slate-800/50 border border-slate-700 p-6">
          <div className="space-y-4">
            <FlowStep 
              number={1} 
              title="User selects channel"
              description="PlayerViewModel.playChannel() called with Channel object"
              color="blue"
            />
            <FlowStep 
              number={2} 
              title="Configure ExoPlayer"
              description="PlayerConfig.buildPlayer() with drip-feed LoadControl & conservative bandwidth"
              color="purple"
            />
            <FlowStep 
              number={3} 
              title="Start playback"
              description="StreamPlayer.play() sets MediaItem and prepares"
              color="emerald"
            />
            <FlowStep 
              number={4} 
              title="Buffer fills"
              description="Drip-feed strategy maintains 15-60s buffer continuously"
              color="amber"
            />
            <FlowStep 
              number={5} 
              title="Error handling"
              description="Exponential backoff retry, then backup URL failover"
              color="red"
            />
          </div>
        </div>
        
        {/* Background Sync */}
        <h2 className="mt-16 text-2xl font-bold text-white">Background Processing</h2>
        
        <div className="mt-8 grid gap-6 md:grid-cols-2">
          <div className="rounded-xl bg-slate-800/50 border border-slate-700 p-6">
            <h3 className="text-lg font-semibold text-white">EPG Sync Worker</h3>
            <ul className="mt-4 space-y-2 text-sm text-slate-400">
              <li>• Runs every 24 hours via WorkManager</li>
              <li>• Constraints: Network connected, battery not low</li>
              <li>• Prefers unmetered (WiFi) connections</li>
              <li>• Exponential backoff on failure (1h, 2h, 4h)</li>
              <li>• Cleans up expired programs automatically</li>
            </ul>
          </div>
          
          <div className="rounded-xl bg-slate-800/50 border border-slate-700 p-6">
            <h3 className="text-lg font-semibold text-white">Playlist Sync Worker</h3>
            <ul className="mt-4 space-y-2 text-sm text-slate-400">
              <li>• Triggered on-demand or on app startup</li>
              <li>• Respects auto-refresh settings per playlist</li>
              <li>• Falls back to cached data on failure</li>
              <li>• Reports progress via StateFlow</li>
              <li>• Atomic database updates (transaction)</li>
            </ul>
          </div>
        </div>
        
        {/* Dependencies */}
        <h2 className="mt-16 text-2xl font-bold text-white">Key Dependencies</h2>
        
        <div className="mt-8 overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-700">
                <th className="py-3 px-4 text-slate-400 font-medium">Library</th>
                <th className="py-3 px-4 text-slate-400 font-medium">Version</th>
                <th className="py-3 px-4 text-slate-400 font-medium">Purpose</th>
              </tr>
            </thead>
            <tbody className="text-slate-300">
              <tr className="border-b border-slate-800">
                <td className="py-3 px-4 font-mono text-emerald-400">androidx.media3:media3-exoplayer</td>
                <td className="py-3 px-4">1.2.1</td>
                <td className="py-3 px-4 text-slate-400">Video playback with HLS/DASH support</td>
              </tr>
              <tr className="border-b border-slate-800">
                <td className="py-3 px-4 font-mono text-emerald-400">androidx.room:room-ktx</td>
                <td className="py-3 px-4">2.6.1</td>
                <td className="py-3 px-4 text-slate-400">Local database with Flow support</td>
              </tr>
              <tr className="border-b border-slate-800">
                <td className="py-3 px-4 font-mono text-emerald-400">androidx.work:work-runtime-ktx</td>
                <td className="py-3 px-4">2.9.0</td>
                <td className="py-3 px-4 text-slate-400">Background sync scheduling</td>
              </tr>
              <tr className="border-b border-slate-800">
                <td className="py-3 px-4 font-mono text-emerald-400">kotlinx-coroutines</td>
                <td className="py-3 px-4">1.7.3</td>
                <td className="py-3 px-4 text-slate-400">Async operations with Flow</td>
              </tr>
              <tr className="border-b border-slate-800">
                <td className="py-3 px-4 font-mono text-emerald-400">okhttp3</td>
                <td className="py-3 px-4">4.12.0</td>
                <td className="py-3 px-4 text-slate-400">HTTP client with GZIP support</td>
              </tr>
              <tr className="border-b border-slate-800">
                <td className="py-3 px-4 font-mono text-emerald-400">androidx.leanback</td>
                <td className="py-3 px-4">1.0.0</td>
                <td className="py-3 px-4 text-slate-400">Android TV UI components</td>
              </tr>
            </tbody>
          </table>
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

function FlowStep({ 
  number, 
  title, 
  description, 
  color 
}: { 
  number: number; 
  title: string; 
  description: string; 
  color: string;
}) {
  const colors: Record<string, string> = {
    blue: "bg-blue-500/20 text-blue-400 border-blue-500/30",
    purple: "bg-purple-500/20 text-purple-400 border-purple-500/30",
    emerald: "bg-emerald-500/20 text-emerald-400 border-emerald-500/30",
    amber: "bg-amber-500/20 text-amber-400 border-amber-500/30",
    red: "bg-red-500/20 text-red-400 border-red-500/30",
  };
  
  return (
    <div className={`flex items-start gap-4 rounded-lg border p-4 ${colors[color]}`}>
      <div className="flex-shrink-0 w-8 h-8 rounded-full bg-current/20 flex items-center justify-center font-bold">
        {number}
      </div>
      <div>
        <p className="font-semibold">{title}</p>
        <p className="text-sm opacity-70 mt-1">{description}</p>
      </div>
    </div>
  );
}
