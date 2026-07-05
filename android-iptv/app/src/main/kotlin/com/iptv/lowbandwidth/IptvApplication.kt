package com.iptv.lowbandwidth

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager
import com.iptv.lowbandwidth.data.local.AppDatabase
import com.iptv.lowbandwidth.worker.EpgSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application class for IPTV Low-Bandwidth.
 * Initializes database and schedules background workers.
 */
class IptvApplication : Application(), Configuration.Provider {
    
    companion object {
        private const val TAG = "IptvApplication"
        
        @Volatile
        private var instance: IptvApplication? = null
        
        fun getInstance(): IptvApplication = instance 
            ?: throw IllegalStateException("Application not initialized")
    }
    
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    
    // Lazy database initialization
    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }
    
    override fun onCreate() {
        super.onCreate()
        instance = this
        
        Log.d(TAG, "IPTV Application starting...")
        
        // Initialize components in background
        applicationScope.launch {
            initializeApp()
        }
    }
    
    private suspend fun initializeApp() {
        try {
            // Pre-warm database
            database.channelDao()
            
            // Schedule EPG sync
            EpgSyncWorker.schedule(this@IptvApplication)
            
            // Initialize default EPG sources
            val epgDao = database.epgDao()
            val existingSources = epgDao.getEnabledSources()
            if (existingSources.isEmpty()) {
                epgDao.insertSources(com.iptv.lowbandwidth.data.model.DefaultEpgSources.SOURCES)
            }
            
            Log.d(TAG, "Application initialized successfully")
            
        } catch (e: Exception) {
            Log.e(TAG, "Initialization error", e)
        }
    }
    
    /**
     * WorkManager configuration for background tasks.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(Log.INFO)
            .build()
}
