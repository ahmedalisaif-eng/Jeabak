package com.example.data.sync

import com.example.data.local.LedgerDao
import com.example.data.local.LedgerIds
import com.example.data.local.SyncAndSharingDao
import com.example.data.local.SyncQueueItemEntity
import com.example.data.local.toEntity
import com.example.domain.model.DebtItem
import com.example.domain.model.PersonItem
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.sync.CloudPrivacyPolicy
import com.example.domain.sync.ConflictResolutionEngine
import com.example.domain.sync.SyncConflictRecord
import com.example.domain.sync.SyncEntityType
import com.example.domain.sync.SyncOperation
import com.example.domain.sync.SyncQueueItem
import com.example.domain.sync.SyncQueueStatus
import com.example.domain.sync.SyncRetryPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class SyncBatchReport(
    val attempted: Int,
    val succeeded: Int,
    val failed: Int,
    val conflictsDetected: Int,
    val skippedOfflineOrSignedOut: Boolean = false,
    val lastError: String? = null
)

/**
 * Abstraction over remote cloud transport so unit/Robolectric tests can verify
 * retry backoff, deduplication, immutable TX conflict handling, and local-only isolation
 * without hitting live Firestore.
 */
interface CloudSyncTransport {
    fun isSignedInAs(userId: String): Boolean
    suspend fun pushPerson(person: PersonItem): Result<Unit>
    suspend fun pushDebtCreate(debt: DebtItem): Result<Unit>
    suspend fun pushDebtProgressUpdate(debt: DebtItem): Result<Unit>
    suspend fun pushTransactionCreate(tx: TransactionItem): Result<Unit>
    suspend fun pushTransactionReverse(tx: TransactionItem): Result<Unit>
    suspend fun fetchPeople(userId: String): Result<List<PersonItem>> = Result.success(emptyList())
    suspend fun fetchDebts(userId: String): Result<List<DebtItem>> = Result.success(emptyList())
    suspend fun fetchTransactions(userId: String): Result<List<TransactionItem>> = Result.success(emptyList())
}

class FirestoreCloudSyncTransport(
    private val service: FirestoreSyncService
) : CloudSyncTransport {
    override fun isSignedInAs(userId: String): Boolean = service.isSignedInAs(userId)
    override suspend fun pushPerson(person: PersonItem): Result<Unit> = service.pushPerson(person)
    override suspend fun pushDebtCreate(debt: DebtItem): Result<Unit> = service.pushDebtCreate(debt)
    override suspend fun pushDebtProgressUpdate(debt: DebtItem): Result<Unit> = service.pushDebtProgressUpdate(debt)
    override suspend fun pushTransactionCreate(tx: TransactionItem): Result<Unit> = service.pushTransactionCreate(tx)
    override suspend fun pushTransactionReverse(tx: TransactionItem): Result<Unit> = service.pushTransactionReverse(tx)
    override suspend fun fetchPeople(userId: String): Result<List<PersonItem>> = service.fetchPeopleOnce(userId)
    override suspend fun fetchDebts(userId: String): Result<List<DebtItem>> = service.fetchDebtsOnce(userId)
    override suspend fun fetchTransactions(userId: String): Result<List<TransactionItem>> = service.fetchTransactionsOnce(userId)
}

/**
 * Local-first queued Room <-> Firestore sync engine.
 * Guarantees:
 * - Unique dedupeKey prevents duplicate queue entries on double-taps/retries.
 * - Local-only user IDs never touch Firestore.
 * - Private attachments are never enqueued or uploaded automatically.
 * - Bounded batch size (MAX_OPS_PER_SYNC_BATCH) stays within Spark/free-tier quotas.
 * - Deterministic conflict resolution preserves immutable TX fields & creators.
 * - Failed items stay visible with exponential backoff and can be retried cleanly.
 */
class QueuedSyncEngine(
    private val ledgerDao: LedgerDao,
    private val syncDao: SyncAndSharingDao,
    private val transport: CloudSyncTransport?,
    private val deviceId: String = "android_device"
) {
    fun observePendingCount(userId: String): Flow<Int> = syncDao.observePendingCount(userId)
    fun observeFailedCount(userId: String): Flow<Int> = syncDao.observeFailedCount(userId)
    fun observeActiveQueue(userId: String): Flow<List<SyncQueueItem>> =
        syncDao.observeActiveQueue(userId).map { list -> list.map { it.toDomain() } }

    fun observeConflicts(userId: String): Flow<List<SyncConflictRecord>> =
        syncDao.observeConflicts(userId).map { list -> list.map { it.toDomain() } }

    suspend fun enqueueOperation(
        userId: String,
        ledgerId: String?,
        entityType: SyncEntityType,
        entityId: String,
        operation: SyncOperation,
        versionToken: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        // Never queue local-only placeholder sessions for cloud upload.
        if (userId == CloudPrivacyPolicy.LOCAL_ONLY_USER_ID || userId.isBlank()) return false

        val dedupeKey = SyncRetryPolicy.stableDedupeKey(userId, entityType, entityId, operation, versionToken)
        val item = SyncQueueItemEntity(
            id = "sq_${UUID.randomUUID().toString().take(12)}",
            userId = userId,
            ledgerId = ledgerId,
            entityType = entityType.name,
            entityId = entityId,
            operation = operation.name,
            dedupeKey = dedupeKey,
            status = SyncQueueStatus.PENDING.name,
            attempts = 0,
            maxAttempts = SyncRetryPolicy.MAX_ATTEMPTS,
            nextRetryAtMillis = 0L,
            lastError = null,
            originDeviceId = deviceId,
            createdByUserId = userId,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        return syncDao.enqueueIgnoreDuplicate(item) != -1L
    }

    /**
     * Enqueues any unsynced real (non-demo) local Room records for a signed-in user.
     * Private attachments are intentionally excluded per privacy rules.
     */
    suspend fun enqueueAllPendingRecords(userId: String, nowMillis: Long = System.currentTimeMillis()): Int {
        if (userId == CloudPrivacyPolicy.LOCAL_ONLY_USER_ID || userId.isBlank()) return 0
        var count = 0
        for (p in ledgerDao.getAllPeopleOnce(userId).filter { !it.demoData && it.syncStatus != SyncStatus.SYNCED.name }) {
            if (enqueueOperation(userId, p.ledgerId, SyncEntityType.PERSON, p.id, SyncOperation.UPDATE, p.updatedAtMillis, nowMillis)) {
                count++
            }
        }
        for (d in ledgerDao.getAllDebtsOnce(userId).filter { !it.demoData && it.syncStatus != SyncStatus.SYNCED.name }) {
            val op = if (d.remainingMinor == d.principalMinor) SyncOperation.CREATE else SyncOperation.UPDATE
            if (enqueueOperation(userId, d.ledgerId, SyncEntityType.DEBT, d.id, op, d.updatedAtMillis, nowMillis)) {
                count++
            }
        }
        for (t in ledgerDao.getAllTransactionsOnce(userId).filter { !it.demoData && it.syncStatus != SyncStatus.SYNCED.name }) {
            val op = if (t.reversed) SyncOperation.REVERSE else SyncOperation.CREATE
            if (enqueueOperation(userId, t.ledgerId, SyncEntityType.TRANSACTION, t.id, op, t.updatedAtMillis, nowMillis)) {
                count++
            }
        }
        return count
    }

    suspend fun retryFailedItems(userId: String, nowMillis: Long = System.currentTimeMillis()): Int {
        if (userId == CloudPrivacyPolicy.LOCAL_ONLY_USER_ID || userId.isBlank()) return 0
        return syncDao.resetAllFailed(userId, nowMillis)
    }

    suspend fun processQueueAndPull(
        userId: String,
        cloudSyncEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): SyncBatchReport {
        val remote = transport
        if (!cloudSyncEnabled ||
            remote == null ||
            userId == CloudPrivacyPolicy.LOCAL_ONLY_USER_ID ||
            !remote.isSignedInAs(userId)
        ) {
            return SyncBatchReport(
                attempted = 0,
                succeeded = 0,
                failed = 0,
                conflictsDetected = 0,
                skippedOfflineOrSignedOut = true
            )
        }

        enqueueAllPendingRecords(userId, nowMillis)

        // Push bounded FIFO batch sorted in FK dependency order (PERSON -> DEBT -> TRANSACTION)
        val batch = syncDao.getRunnableBatch(
            userId = userId,
            nowMillis = nowMillis,
            limit = CloudPrivacyPolicy.MAX_OPS_PER_SYNC_BATCH
        ).sortedBy { entry ->
            when (SyncEntityType.fromRaw(entry.entityType)) {
                SyncEntityType.USER_PROFILE -> 0
                SyncEntityType.PERSON -> 1
                SyncEntityType.DEBT -> 2
                SyncEntityType.TRANSACTION -> 3
            }
        }
        var succeeded = 0
        var failed = 0
        var lastError: String? = null

        for (entry in batch) {
            syncDao.updateQueueStatus(entry.id, SyncQueueStatus.IN_FLIGHT.name, nowMillis)
            val result = try {
                executeQueueEntry(remote, entry)
            } catch (e: CancellationException) {
                syncDao.updateQueueStatus(entry.id, SyncQueueStatus.PENDING.name, nowMillis)
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            if (result.isSuccess) {
                succeeded++
                syncDao.updateQueueStatus(entry.id, SyncQueueStatus.SYNCED.name, nowMillis)
                markEntitySynced(entry)
            } else {
                failed++
                val errMsg = result.exceptionOrNull()?.localizedMessage ?: "Sync error"
                lastError = errMsg
                val nextAttempts = entry.attempts + 1
                val delay = SyncRetryPolicy.nextRetryDelayMillis(nextAttempts)
                val nextStatus = if (SyncRetryPolicy.shouldGiveUp(nextAttempts)) {
                    SyncQueueStatus.FAILED.name
                } else {
                    SyncQueueStatus.FAILED.name
                }
                syncDao.recordQueueFailure(
                    id = entry.id,
                    status = nextStatus,
                    attempts = nextAttempts,
                    nextRetryAtMillis = nowMillis + delay,
                    lastError = errMsg.take(240),
                    updatedAtMillis = nowMillis
                )
            }
        }

        // Pull remote state and reconcile deterministically without corrupting immutable TX history.
        val conflicts = pullAndReconcile(remote, userId, nowMillis)
        syncDao.pruneSyncedBefore(userId, nowMillis - 7L * 24L * 60L * 60L * 1000L)

        return SyncBatchReport(
            attempted = batch.size,
            succeeded = succeeded,
            failed = failed,
            conflictsDetected = conflicts,
            skippedOfflineOrSignedOut = false,
            lastError = lastError
        )
    }

    private suspend fun executeQueueEntry(
        remote: CloudSyncTransport,
        entry: SyncQueueItemEntity
    ): Result<Unit> {
        return when (SyncEntityType.fromRaw(entry.entityType)) {
            SyncEntityType.PERSON -> {
                val p = ledgerDao.getPersonById(entry.userId, entry.entityId)?.toDomain()
                    ?: return Result.success(Unit)
                if (p.demoData) return Result.success(Unit)
                remote.pushPerson(p)
            }
            SyncEntityType.DEBT -> {
                val d = ledgerDao.getDebtById(entry.userId, entry.entityId)?.toDomain()
                    ?: return Result.success(Unit)
                if (d.demoData) return Result.success(Unit)
                if (SyncOperation.fromRaw(entry.operation) == SyncOperation.CREATE) {
                    remote.pushDebtCreate(d)
                } else {
                    remote.pushDebtProgressUpdate(d)
                }
            }
            SyncEntityType.TRANSACTION -> {
                val t = ledgerDao.getTransactionById(entry.userId, entry.entityId)?.toDomain()
                    ?: return Result.success(Unit)
                if (t.demoData) return Result.success(Unit)
                if (t.reversed || SyncOperation.fromRaw(entry.operation) == SyncOperation.REVERSE) {
                    remote.pushTransactionReverse(t)
                } else {
                    remote.pushTransactionCreate(t)
                }
            }
            SyncEntityType.USER_PROFILE -> Result.success(Unit)
        }
    }

    private suspend fun markEntitySynced(entry: SyncQueueItemEntity) {
        when (SyncEntityType.fromRaw(entry.entityType)) {
            SyncEntityType.PERSON -> ledgerDao.updatePersonSyncStatus(entry.entityId, SyncStatus.SYNCED.name)
            SyncEntityType.DEBT -> ledgerDao.updateDebtSyncStatus(entry.entityId, SyncStatus.SYNCED.name)
            SyncEntityType.TRANSACTION -> ledgerDao.updateTransactionSyncStatus(entry.entityId, SyncStatus.SYNCED.name)
            SyncEntityType.USER_PROFILE -> Unit
        }
    }

    private suspend fun pullAndReconcile(
        remote: CloudSyncTransport,
        userId: String,
        nowMillis: Long
    ): Int {
        var conflicts = 0

        val remotePeople = remote.fetchPeople(userId).getOrNull() ?: return 0
        for (rp in remotePeople) {
            val local = ledgerDao.getPersonById(userId, rp.id)?.toDomain()
            if (local == null) {
                val ledgerId = LedgerIds.defaultLedgerId(userId, rp.ledgerType)
                ledgerDao.upsertPerson(rp.copy(syncStatus = SyncStatus.SYNCED, ledgerId = ledgerId).toEntity())
            } else {
                val outcome = ConflictResolutionEngine.resolvePerson(local, rp, nowMillis)
                ledgerDao.upsertPerson(outcome.winner.toEntity())
                outcome.conflictRecord?.let {
                    syncDao.insertConflict(it.toEntity())
                    conflicts++
                }
                if (outcome.shouldPushWinnerToCloud) {
                    remote.pushPerson(outcome.winner)
                }
            }
        }

        val remoteDebts = remote.fetchDebts(userId).getOrNull() ?: return conflicts
        for (rd in remoteDebts) {
            val local = ledgerDao.getDebtById(userId, rd.id)?.toDomain()
            if (local == null) {
                val ledgerId = LedgerIds.defaultLedgerId(userId, rd.ledgerType)
                ledgerDao.upsertDebt(rd.copy(syncStatus = SyncStatus.SYNCED, ledgerId = ledgerId).toEntity())
            } else {
                val outcome = ConflictResolutionEngine.resolveDebt(local, rd, nowMillis)
                ledgerDao.upsertDebt(outcome.winner.toEntity())
                outcome.conflictRecord?.let {
                    syncDao.insertConflict(it.toEntity())
                    conflicts++
                }
                if (outcome.shouldPushWinnerToCloud) {
                    remote.pushDebtProgressUpdate(outcome.winner)
                }
            }
        }

        val remoteTxs = remote.fetchTransactions(userId).getOrNull() ?: return conflicts
        for (rt in remoteTxs) {
            val local = ledgerDao.getTransactionById(userId, rt.id)?.toDomain()
            if (local == null) {
                val ledgerId = LedgerIds.defaultLedgerId(userId, rt.ledgerType)
                ledgerDao.upsertTransaction(rt.copy(syncStatus = SyncStatus.SYNCED, ledgerId = ledgerId).toEntity())
            } else {
                val outcome = ConflictResolutionEngine.resolveTransaction(local, rt, nowMillis)
                ledgerDao.upsertTransaction(outcome.winner.toEntity())
                outcome.conflictRecord?.let {
                    syncDao.insertConflict(it.toEntity())
                    conflicts++
                }
                if (outcome.shouldPushWinnerToCloud) {
                    remote.pushTransactionReverse(outcome.winner)
                }
            }
        }

        return conflicts
    }
}
