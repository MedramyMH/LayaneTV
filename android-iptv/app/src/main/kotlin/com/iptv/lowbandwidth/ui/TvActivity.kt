package com.iptv.lowbandwidth.ui

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import com.iptv.lowbandwidth.worker.EpgSyncWorker

/**
 * TV Activity for Android TV devices.
 * Uses Leanback UI components optimized for D-pad navigation.
 */
class TvActivity : FragmentActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Schedule EPG sync
        EpgSyncWorker.schedule(this)
        
        // For now, redirect to main compose UI
        // In production, this would use Leanback fragments
        startActivity(android.content.Intent(this, MainActivity::class.java))
        finish()
    }
}
