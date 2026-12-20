package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncAndSharingDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueIgnoreDuplicate(item: SyncQueueItemEntity): Long

    @Query(
        """
        SELECT * FROM sync_queue
        WHERE userId = :userId
          AND status IN ('PENDING', 'FAILED')
          AND nextRetryAtMillis <= :nowMillis
          AND attempts < maxAttempts
        ORDER BY createdAtMillis ASC
        LIMIT :limit
        """
    )
    suspend fun getRunnableBatch(userId: String, nowMillis: Long, limit: Int): List<SyncQueueItemEntity>

    @Query("SELECT * FROM sync_queue WHERE userId = :userId AND status != 'SYNCED' ORDER BY updatedAtMillis DESC LIMIT 50")
    fun observeActiveQueue(userId: String): Flow<List<SyncQueueItemEntity>>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE userId = :userId AND status IN ('PENDING', 'IN_FLIGHT')")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE userId = :userId AND status = 'FAILED'")
    fun observeFailedCount(userId: String): Flow<Int>

    @Query("UPDATE sync_queue SET status = :status, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateQueueStatus(id: String, status: String, updatedAtMillis: Long)

    @Query(
        """
        UPDATE sync_queue
        SET status = :status,
            attempts = :attempts,
            nextRetryAtMillis = :nextRetryAtMillis,
            lastError = :lastError,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun recordQueueFailure(
        id: String,
        status: String,
        attempts: Int,
        nextRetryAtMillis: Long,
        lastError: String?,
        updatedAtMillis: Long
    )

    @Query(
        """
        UPDATE sync_queue
        SET status = 'PENDING',
            attempts = 0,
            nextRetryAtMillis = 0,
            lastError = NULL,
            updatedAtMillis = :nowMillis
        WHERE userId = :userId AND status = 'FAILED'
        """
    )
    suspend fun resetAllFailed(userId: String, nowMillis: Long): Int

    @Query("DELETE FROM sync_queue WHERE userId = :userId AND status = 'SYNCED' AND updatedAtMillis < :beforeMillis")
    suspend fun pruneSyncedBefore(userId: String, beforeMillis: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConflict(entity: SyncConflictEntity)

    @Query("SELECT * FROM sync_conflicts WHERE userId = :userId ORDER BY detectedAtMillis DESC LIMIT 50")
    fun observeConflicts(userId: String): Flow<List<SyncConflictEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSharedMembers(members: List<SharedLedgerMemberEntity>)

    @Query("SELECT * FROM shared_ledger_members WHERE ledgerId = :ledgerId ORDER BY role ASC, displayName ASC")
    fun observeSharedMembers(ledgerId: String): Flow<List<SharedLedgerMemberEntity>>
}
