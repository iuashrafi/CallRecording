package com.example.myfirstapp.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

@Database(
    entities = [RecordingEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
}

class Converters {
    @TypeConverter
    fun fromRecordingStatus(status: RecordingStatus): String = status.name

    @TypeConverter
    fun toRecordingStatus(name: String): RecordingStatus = RecordingStatus.valueOf(name)
}
