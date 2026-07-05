package com.iptv.lowbandwidth.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.iptv.lowbandwidth.data.model.Channel
import com.iptv.lowbandwidth.data.model.EpgCacheInfo
import com.iptv.lowbandwidth.data.model.EpgProgram
import com.iptv.lowbandwidth.data.model.EpgSource
import com.iptv.lowbandwidth.data.model.Playlist
import com.iptv.lowbandwidth.data.model.StreamType
import com.iptv.lowbandwidth.data.model.SyncStatus
import com.iptv.lowbandwidth.data.model.PlaylistType

/**
 * Room Database for IPTV application.
 * Stores channels, EPG data, and playlists for offline access.
 */
@Database(
    entities = [
        Channel::class,
        EpgProgram::class,
        EpgSource::class,
        EpgCacheInfo::class,
        Playlist::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    
    abstract fun channelDao(): ChannelDao
    abstract fun epgDao(): EpgDao
    abstract fun playlistDao(): PlaylistDao
    
    companion object {
        private const val DATABASE_NAME = "iptv_database"
        
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }
        
        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration() // Simple approach for v1
                .build()
        }
    }
}

/**
 * Type converters for Room.
 */
class Converters {
    @TypeConverter
    fun fromStreamType(value: StreamType): String = value.name
    
    @TypeConverter
    fun toStreamType(value: String): StreamType = StreamType.valueOf(value)
    
    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name
    
    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)
    
    @TypeConverter
    fun fromPlaylistType(value: PlaylistType): String = value.name
    
    @TypeConverter
    fun toPlaylistType(value: String): PlaylistType = PlaylistType.valueOf(value)
}
