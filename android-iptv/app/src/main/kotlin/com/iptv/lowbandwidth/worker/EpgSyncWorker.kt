package com.iptv.lowbandwidth.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.iptv.lowbandwidth.data.local.AppDatabase
import com.iptv.lowbandwidth.data.repository.EpgRepository
import com.iptv.lowbandwidth.data.repository.EpgSyncResult
import com.iptv.lowbandwidth.network.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Background worker for EPG data synchronization.
 * 
 * Runs every 24 hours to refresh EPG data, with constraints to:
 * - Only run when network is available
 * - Prefer unmetered (WiFi) connections
 * - Use exponential backoff on failures
 */
class EpgSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    
    companion object {
        private const val TAG = "EpgSyncWorker"
        private const val WORK_NAME = "epg_sync"
        
        // Output data keys
        const val KEY_PROGRAM_COUNT = "program_count"
        const val KEY_ERROR_MESSAGE = "error_message"
        
        /**
         * Schedule periodic EPG sync.
         */
        fun schedule(context: Context, intervalHours: Long = 24) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            
            val request = PeriodicWorkRequestBuilder<EpgSyncWorker>(
                intervalHours, TimeUnit.HOURS,
                15, TimeUnit.MINUTES // Flex interval
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    1, TimeUnit.HOURS
                )
                .build()
            
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            
            Log.d(TAG, "Scheduled periodic EPG sync every $intervalHours hours")
        }
        
        /**
         * Trigger immediate EPG sync.
         */
        fun syncNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            
            val request = OneTimeWorkRequestBuilder<EpgSyncWorker>()
                .setConstraints(constraints)
                .build()
            
            WorkManager.getInstance(context)
                .enqueue(request)
            
            Log.d(TAG, "Triggered immediate EPG sync")
        }
        
        /**
         * Cancel scheduled EPG sync.
         */
        fun cancel(context: Context) {
            WorkManager.getInstance(context)
                .cancelUniqueWork(WORK_NAME)
        }
        
        /**
         * Get work status.
         */
        fun getWorkInfo(context: Context) = 
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkLiveData(WORK_NAME)
    }
    
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Log.d(TAG, "Starting EPG sync worker")
        
        try {
            // Initialize dependencies
            val database = AppDatabase.getInstance(applicationContext)
            val httpClient = OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
            val networkMonitor = NetworkMonitor(applicationContext, httpClient)
            
            val epgRepository = EpgRepository(
                epgDao = database.epgDao(),
                httpClient = httpClient,
                networkMonitor = networkMonitor
            )
            
            // Sync EPG
            when (val result = epgRepository.syncAllEpg()) {
                is EpgSyncResult.Success -> {
                    Log.d(TAG, "EPG sync successful: ${result.programCount} programs")
                    Result.success(workDataOf(
                        KEY_PROGRAM_COUNT to result.programCount
                    ))
                }
                
                is EpgSyncResult.PartialSuccess -> {
                    Log.w(TAG, "EPG sync partial: ${result.programCount} programs, errors: ${result.errors}")
                    Result.success(workDataOf(
                        KEY_PROGRAM_COUNT to result.programCount,
                        KEY_ERROR_MESSAGE to result.errors.joinToString("; ")
                    ))
                }
                
                is EpgSyncResult.Failed -> {
                    Log.e(TAG, "EPG sync failed: ${result.errors}")
                    Result.retry()
                }
                
                is EpgSyncResult.Offline -> {
                    Log.w(TAG, "EPG sync skipped: offline")
                    Result.retry()
                }
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "EPG sync error", e)
            
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure(workDataOf(
                    KEY_ERROR_MESSAGE to (e.message ?: "Unknown error")
                ))
            }
        }
    }
}

/**
 * Worker for playlist sync.
 */
class PlaylistSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    
    companion object {
        private const val TAG = "PlaylistSyncWorker"
        const val KEY_PLAYLIST_ID = "playlist_id"
        const val KEY_CHANNEL_COUNT = "channel_count"
        
        fun syncPlaylist(context: Context, playlistId: String) {
            val request = OneTimeWorkRequestBuilder<PlaylistSyncWorker>()
                .setInputData(workDataOf(KEY_PLAYLIST_ID to playlistId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            
            WorkManager.getInstance(context).enqueue(request)
        }
    }
    
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val playlistId = inputData.getString(KEY_PLAYLIST_ID)
            ?: return@withContext Result.failure()
        
        Log.d(TAG, "Syncing playlist: $playlistId")
        
        try {
            // Initialize repository and sync
            // This would be injected in production code
            val database = AppDatabase.getInstance(applicationContext)
            val httpClient = OkHttpClient.Builder().build()
            val networkMonitor = NetworkMonitor(applicationContext, httpClient)
            
            val repository = com.iptv.lowbandwidth.data.repository.PlaylistRepository(
                playlistDao = database.playlistDao(),
                channelDao = database.channelDao(),
                httpClient = httpClient,
                networkMonitor = networkMonitor
            )
            
            when (val result = repository.syncPlaylist(playlistId)) {
                is com.iptv.lowbandwidth.data.repository.SyncResult.Success -> {
                    Result.success(workDataOf(KEY_CHANNEL_COUNT to result.channelCount))
                }
                is com.iptv.lowbandwidth.data.repository.SyncResult.CachedData -> {
                    Result.success(workDataOf(KEY_CHANNEL_COUNT to result.channelCount))
                }
                is com.iptv.lowbandwidth.data.repository.SyncResult.Error -> {
                    if (runAttemptCount < 3) Result.retry() else Result.failure()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Playlist sync error", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
