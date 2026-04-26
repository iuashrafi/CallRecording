package com.example.myfirstapp.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(recording: RecordingEntity)

    @Query("SELECT * FROM recordings ORDER BY recordedAt DESC")
    fun getAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE status = :status ORDER BY recordedAt DESC")
    fun getByStatus(status: RecordingStatus): Flow<List<RecordingEntity>>

    @Query("UPDATE recordings SET status = :status, lastError = :error WHERE mediaStoreId = :id")
    suspend fun updateStatus(id: Long, status: RecordingStatus, error: String? = null)

    @Query("SELECT * FROM recordings WHERE mediaStoreId = :id LIMIT 1")
    suspend fun getByMediaStoreId(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE sha256 = :sha256 LIMIT 1")
    suspend fun getBySha256(sha256: String): RecordingEntity?

    @Query("SELECT COUNT(*) FROM recordings")
    fun countAll(): Flow<Int>

    @Query("SELECT COUNT(*) FROM recordings WHERE status = :status")
    fun countByStatus(status: RecordingStatus): Flow<Int>

    @Query("UPDATE recordings SET status = 'UPLOADED', s3Key = :s3Key, backendRecordingId = :backendRecordingId, lastError = NULL WHERE mediaStoreId = :id")
    suspend fun markUploaded(id: Long, s3Key: String, backendRecordingId: String)
}
