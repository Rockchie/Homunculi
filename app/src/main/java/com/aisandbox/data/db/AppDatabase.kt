package com.aisandbox.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun threadKindToString(v: ThreadKind): String = v.name
    @TypeConverter fun stringToThreadKind(v: String): ThreadKind = ThreadKind.valueOf(v)
    @TypeConverter fun threadStatusToString(v: ThreadStatus): String = v.name
    @TypeConverter fun stringToThreadStatus(v: String): ThreadStatus = ThreadStatus.valueOf(v)
}

@Database(
    entities = [
        ProjectEntity::class, ThreadEntity::class, MessageEntity::class,
        ProviderConfigEntity::class, AgentEntity::class,
        UserPreferenceEntity::class, ProjectMemoryEntity::class, ToolUsageEventEntity::class,
    ],
    version = 2, exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun threadDao(): ThreadDao
    abstract fun messageDao(): MessageDao
    abstract fun providerConfigDao(): ProviderConfigDao
    abstract fun agentDao(): AgentDao
    abstract fun userPreferenceDao(): UserPreferenceDao
    abstract fun projectMemoryDao(): ProjectMemoryDao
    abstract fun toolUsageDao(): ToolUsageDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "homunculi.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
