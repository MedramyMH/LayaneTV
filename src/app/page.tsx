import { db } from "@/db";
import { sql } from "drizzle-orm";
import Link from "next/link";

export const dynamic = "force-dynamic";

export default async function HomePage() {
  await db.execute(sql`select 1`);

  return (
    <main className="min-h-screen bg-gradient-to-br from-slate-900 via-slate-800 to-slate-900">
      {/* Hero Section */}
      <div className="mx-auto max-w-7xl px-6 py-16">
        <div className="text-center">
          <div className="inline-flex items-center gap-2 rounded-full bg-emerald-500/10 px-4 py-2 text-sm text-emerald-400">
            <span className="h-2 w-2 rounded-full bg-emerald-400 animate-pulse"></span>
            Open Source • Free • Lightweight
          </div>
          
          <h1 className="mt-8 text-5xl font-bold tracking-tight text-white sm:text-6xl">
            Android IPTV Player
            <span className="block text-emerald-400">Low-Bandwidth Optimized</span>
          </h1>
          
          <p className="mx-auto mt-6 max-w-2xl text-lg text-slate-400">
            A complete Android IPTV application optimized for users with slow or unstable internet connections. 
            Features lazy-loading M3U parsing, GZIP-compressed EPG sync, and drip-feeding buffer strategy.
          </p>
          
          <div className="mt-10 flex flex-wrap justify-center gap-4">
            <Link
              href="/docs"
              className="rounded-lg bg-emerald-500 px-6 py-3 text-base font-semibold text-white shadow-lg shadow-emerald-500/25 transition hover:bg-emerald-400"
            >
              View Documentation
            </Link>
            <Link
              href="/architecture"
              className="rounded-lg border border-slate-700 bg-slate-800 px-6 py-3 text-base font-semibold text-white transition hover:bg-slate-700"
            >
              Architecture Overview
            </Link>
          </div>
        </div>

        {/* Feature Cards */}
        <div className="mt-24 grid gap-8 md:grid-cols-2 lg:grid-cols-3">
          <FeatureCard
            icon="📡"
            title="Lazy M3U Parsing"
            description="Parse 40,000+ channels without freezing. Kotlin Flow-based chunked processing with compiled regex patterns."
            highlights={["50 channels per chunk", "Memory efficient", "Background processing"]}
          />
          
          <FeatureCard
            icon="📺"
            title="Free EPG Sources"
            description="Integrated with reliable 2026 EPG providers. GZIP compression reduces 50MB files to ~5MB."
            highlights={["epg.best", "iptv-org/epg", "24-hour caching"]}
          />
          
          <FeatureCard
            icon="🔄"
            title="Drip-Feed Buffering"
            description="Custom ExoPlayer configuration that continuously tops up the buffer for seamless playback."
            highlights={["15s min buffer", "60s max buffer", "Auto quality adapt"]}
          />
          
          <FeatureCard
            icon="🔁"
            title="Smart Retry Logic"
            description="Exponential backoff with automatic failover to backup URLs when primary stream fails."
            highlights={["3 retry attempts", "Backup URL support", "Friendly UI"]}
          />
          
          <FeatureCard
            icon="💾"
            title="Offline Caching"
            description="Room Database caching ensures immediate playback even when network fails."
            highlights={["Cache-first strategy", "Playlist persistence", "EPG storage"]}
          />
          
          <FeatureCard
            icon="📶"
            title="Connection Awareness"
            description="Auto-detects network quality and adapts parsing/streaming behavior accordingly."
            highlights={["Speed detection", "Metadata filtering", "Quality adaptation"]}
          />
        </div>

        {/* Technical Specs */}
        <div className="mt-24">
          <h2 className="text-center text-3xl font-bold text-white">Technical Specifications</h2>
          <p className="mt-4 text-center text-slate-400">Built for older Android TV boxes and low-end devices</p>
          
          <div className="mt-12 grid gap-6 md:grid-cols-2 lg:grid-cols-4">
            <SpecCard label="Min API Level" value="21" sublabel="Android 5.0+" />
            <SpecCard label="Target API" value="34" sublabel="Android 14" />
            <SpecCard label="Initial Bandwidth" value="500 Kbps" sublabel="Conservative start" />
            <SpecCard label="Max Buffer" value="60 sec" sublabel="RAM optimized" />
          </div>
        </div>

        {/* Code Preview */}
        <div className="mt-24">
          <h2 className="text-center text-3xl font-bold text-white">Drip-Feeding Buffer Strategy</h2>
          <p className="mt-4 text-center text-slate-400 max-w-2xl mx-auto">
            Unlike traditional buffering that fills once and stops, drip-feeding continuously maintains 
            a safety cushion against network fluctuations.
          </p>
          
          <div className="mt-8 rounded-xl bg-slate-800/50 p-6 border border-slate-700">
            <pre className="overflow-x-auto text-sm text-slate-300">
              <code>{`// Traditional buffering - prone to stuttering
[████████░░░░] → plays → [░░░░░░░░░░░░] → rebuffer!

// Drip-feeding - continuous safety net
[██████████░░] → plays + refills → [████████░░░░] → keeps playing

val loadControl = DefaultLoadControl.Builder()
    .setBufferDurationsMs(
        minBufferMs = 15000,        // Start refilling at 15s
        maxBufferMs = 60000,        // Max 60s (saves RAM)
        bufferForPlaybackMs = 2500, // Start after 2.5s
        bufferForPlaybackAfterRebufferMs = 5000
    )
    .build()`}</code>
            </pre>
          </div>
        </div>

        {/* File Structure */}
        <div className="mt-24">
          <h2 className="text-center text-3xl font-bold text-white">Project Structure</h2>
          
          <div className="mt-8 rounded-xl bg-slate-800/50 p-6 border border-slate-700 font-mono text-sm text-slate-300">
            <pre>{`android-iptv/
├── app/
│   ├── build.gradle.kts              # Dependencies (Media3, Room, WorkManager)
│   └── src/main/kotlin/com/iptv/lowbandwidth/
│       ├── data/
│       │   ├── model/
│       │   │   ├── Channel.kt        # Channel entity with backup URLs
│       │   │   ├── EpgModels.kt      # EPG entities & default sources
│       │   │   └── Playlist.kt       # Playlist & connection quality
│       │   ├── parser/
│       │   │   ├── M3UParser.kt      # Lazy Flow-based M3U parser
│       │   │   └── EpgParser.kt      # Streaming XMLTV parser
│       │   ├── local/
│       │   │   ├── AppDatabase.kt    # Room database config
│       │   │   ├── ChannelDao.kt     # Channel queries (paginated)
│       │   │   ├── EpgDao.kt         # EPG queries with indexes
│       │   │   └── PlaylistDao.kt    # Playlist management
│       │   └── repository/
│       │       ├── PlaylistRepository.kt  # Cache-first sync
│       │       └── EpgRepository.kt       # GZIP EPG sync
│       ├── network/
│       │   └── NetworkMonitor.kt     # Connection quality detection
│       ├── player/
│       │   ├── PlayerConfig.kt       # ExoPlayer drip-feed config
│       │   └── StreamPlayer.kt       # Retry logic & failover
│       ├── worker/
│       │   └── EpgSyncWorker.kt      # Background EPG sync
│       └── ui/
│           ├── components/
│           │   └── PlayerOverlay.kt  # Reconnecting UI
│           └── viewmodel/
│               └── PlayerViewModel.kt`}</pre>
          </div>
        </div>

        {/* Footer */}
        <footer className="mt-24 border-t border-slate-800 pt-12 text-center">
          <p className="text-slate-500">
            100% Free • Open Source • API 21+ Compatible
          </p>
          <p className="mt-2 text-slate-600 text-sm">
            Built for users with slow/unstable internet connections
          </p>
        </footer>
      </div>
    </main>
  );
}

function FeatureCard({ 
  icon, 
  title, 
  description, 
  highlights 
}: { 
  icon: string; 
  title: string; 
  description: string; 
  highlights: string[];
}) {
  return (
    <div className="rounded-2xl bg-slate-800/50 p-6 border border-slate-700 hover:border-slate-600 transition">
      <div className="text-4xl">{icon}</div>
      <h3 className="mt-4 text-xl font-semibold text-white">{title}</h3>
      <p className="mt-2 text-slate-400 text-sm">{description}</p>
      <ul className="mt-4 space-y-1">
        {highlights.map((item, i) => (
          <li key={i} className="flex items-center gap-2 text-sm text-emerald-400">
            <span className="h-1.5 w-1.5 rounded-full bg-emerald-400"></span>
            {item}
          </li>
        ))}
      </ul>
    </div>
  );
}

function SpecCard({ 
  label, 
  value, 
  sublabel 
}: { 
  label: string; 
  value: string; 
  sublabel: string;
}) {
  return (
    <div className="rounded-xl bg-slate-800/30 p-6 border border-slate-700/50 text-center">
      <p className="text-sm text-slate-500 uppercase tracking-wider">{label}</p>
      <p className="mt-2 text-3xl font-bold text-white">{value}</p>
      <p className="mt-1 text-sm text-slate-400">{sublabel}</p>
    </div>
  );
}
