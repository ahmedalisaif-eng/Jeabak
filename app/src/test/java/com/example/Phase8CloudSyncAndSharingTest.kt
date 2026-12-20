package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DatabaseMigrations
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.toEntity
import com.example.data.sync.CloudSyncTransport
import com.example.data.sync.QueuedSyncEngine
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import com.example.domain.sync.CloudPrivacyPolicy
import com.example.domain.sync.ConflictResolution
import com.example.domain.sync.ConflictResolutionEngine
import com.example.domain.sync.SharedLedgerRole
import com.example.domain.sync.SyncEntityType
import com.example.domain.sync.SyncOperation
import com.example.domain.sync.SyncQueueStatus
import com.example.domain.sync.SyncRetryPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase8CloudSyncAndSharingTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val uid = "user_cloud_1"
    private val ledgerId = LedgerIds.defaultLedgerId(uid, LedgerType.PERSONAL)

    private class FakeTransport(
        var signedInUid: String? = "user_cloud_1",
        var failNextPushes: Boolean = false,
        var remotePeople: List<PersonItem> = emptyList(),
        var remoteDebts: List<DebtItem> = emptyList(),
        var remoteTxs: List<TransactionItem> = emptyList()
    ) : CloudSyncTransport {
        var pushedPeople = 0
        var pushedDebts = 0
        var pushedTxs = 0
        var pushedReversals = 0

        override fun isSignedInAs(userId: String): Boolean = signedInUid == userId

        override suspend fun pushPerson(person: PersonItem): Result<Unit> {
            if (failNextPushes) return Result.failure(IllegalStateException("Network offline"))
            pushedPeople++
            return Result.success(Unit)
        }

        override suspend fun pushDebtCreate(debt: DebtItem): Result<Unit> {
            if (failNextPushes) return Result.failure(IllegalStateException("Network offline"))
            pushedDebts++
            return Result.success(Unit)
        }

        override suspend fun pushDebtProgressUpdate(debt: DebtItem): Result<Unit> {
            if (failNextPushes) return Result.failure(IllegalStateException("Network offline"))
            pushedDebts++
            return Result.success(Unit)
        }

        override suspend fun pushTransactionCreate(tx: TransactionItem): Result<Unit> {
            if (failNextPushes) return Result.failure(IllegalStateException("Network offline"))
            pushedTxs++
            return Result.success(Unit)
        }

        override suspend fun pushTransactionReverse(tx: TransactionItem): Result<Unit> {
            if (failNextPushes) return Result.failure(IllegalStateException("Network offline"))
            pushedReversals++
            return Result.success(Unit)
        }

        override suspend fun fetchPeople(userId: String): Result<List<PersonItem>> = Result.success(remotePeople)
        override suspend fun fetchDebts(userId: String): Result<List<DebtItem>> = Result.success(remoteDebts)
        override suspend fun fetchTransactions(userId: String): Result<List<TransactionItem>> = Result.success(remoteTxs)
    }

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4
            )
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        val now = 1_700_000_000_000L
        db.coreReferenceDao().upsertLedger(
            LedgerEntity(ledgerId, uid, "Personal Ledger", "PERSONAL", "SAR", false, false, now, now, "PENDING")
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun person(id: String, name: String = "أحمد", phone: String = "0550000000", updatedAt: Long = 1000L, createdAt: Long = 500L) =
        PersonItem(
            id = id, userId = uid, ledgerType = LedgerType.PERSONAL, name = name, phone = phone,
            relationshipType = RelationshipType.PERSONAL, creditLimitMinor = null, notes = null,
            archived = false, createdAtMillis = createdAt, updatedAtMillis = updatedAt,
            syncStatus = SyncStatus.PENDING, ledgerId = ledgerId, currencyCode = "SAR"
        )

    private fun debt(id: String, personId: String, principal: Long, remaining: Long, updatedAt: Long = 1000L, createdAt: Long = 500L) =
        DebtItem(
            id = id, userId = uid, ledgerType = LedgerType.PERSONAL, personId = personId,
            direction = DebtDirection.RECEIVABLE, title = "Invoice $id", principalMinor = principal,
            remainingMinor = remaining, status = if (remaining == 0L) DebtStatus.SETTLED else DebtStatus.PARTIAL,
            dueDateMillis = null, notes = null, hasInstallments = false,
            createdAtMillis = createdAt, updatedAtMillis = updatedAt,
            syncStatus = SyncStatus.PENDING, ledgerId = ledgerId, currencyCode = "SAR", currencyPrecision = 2
        )

    private fun tx(id: String, personId: String, debtId: String, amount: Long, reversed: Boolean = false, updatedAt: Long = 1000L, createdAt: Long = 500L) =
        TransactionItem(
            id = id, userId = uid, ledgerType = LedgerType.PERSONAL, personId = personId, debtId = debtId,
            type = TransactionType.PAYMENT_RECEIVED, amountMinor = amount,
            paymentMethod = PaymentMethod.BANK_TRANSFER, balanceAfterMinor = 0L,
            referenceCode = "TX-$id", notes = null, occurredAtMillis = createdAt,
            reversed = reversed, createdAtMillis = createdAt, updatedAtMillis = updatedAt,
            syncStatus = SyncStatus.PENDING, ledgerId = ledgerId, currencyCode = "SAR", currencyPrecision = 2
        )

    @Test
    fun `local-only mode never enqueues or touches cloud transport`() = runBlocking {
        val transport = FakeTransport(signedInUid = CloudPrivacyPolicy.LOCAL_ONLY_USER_ID)
        val engine = QueuedSyncEngine(db.ledgerDao(), db.syncAndSharingDao(), transport)

        val enqueued = engine.enqueueOperation(
            userId = CloudPrivacyPolicy.LOCAL_ONLY_USER_ID,
            ledgerId = "l_local",
            entityType = SyncEntityType.PERSON,
            entityId = "p1",
            operation = SyncOperation.CREATE,
            versionToken = 100L
        )
        assertFalse(enqueued)

        val report = engine.processQueueAndPull(CloudPrivacyPolicy.LOCAL_ONLY_USER_ID, cloudSyncEnabled = true)
        assertTrue(report.skippedOfflineOrSignedOut)
        assertEquals(0, transport.pushedPeople)
    }

    @Test
    fun `duplicate queue operations are ignored via unique dedupeKey`() = runBlocking {
        val engine = QueuedSyncEngine(db.ledgerDao(), db.syncAndSharingDao(), FakeTransport())
        val first = engine.enqueueOperation(uid, ledgerId, SyncEntityType.TRANSACTION, "tx_1", SyncOperation.CREATE, 1234L)
        val second = engine.enqueueOperation(uid, ledgerId, SyncEntityType.TRANSACTION, "tx_1", SyncOperation.CREATE, 1234L)
        assertTrue(first)
        assertFalse(second)
        assertEquals(1, db.syncAndSharingDao().observePendingCount(uid).first())
    }

    @Test
    fun `failed sync records exponential backoff error and retryFailedItems recovers cleanly`() = runBlocking {
        val p = person("p1")
        db.ledgerDao().upsertPerson(p.toEntity())
        val transport = FakeTransport(failNextPushes = true)
        val engine = QueuedSyncEngine(db.ledgerDao(), db.syncAndSharingDao(), transport)

        val failReport = engine.processQueueAndPull(uid, cloudSyncEnabled = true, nowMillis = 10_000L)
        assertEquals(1, failReport.failed)
        assertNotNull(failReport.lastError)
        val activeAfterFail = db.syncAndSharingDao().observeActiveQueue(uid).first()
        assertEquals(SyncQueueStatus.FAILED.name, activeAfterFail.first().status)
        assertEquals(1, activeAfterFail.first().attempts)
        assertEquals(10_000L + SyncRetryPolicy.nextRetryDelayMillis(1), activeAfterFail.first().nextRetryAtMillis)

        // Retry after recovery
        transport.failNextPushes = false
        val reQueued = engine.retryFailedItems(uid, nowMillis = 11_000L)
        assertEquals(1, reQueued)
        val okReport = engine.processQueueAndPull(uid, cloudSyncEnabled = true, nowMillis = 11_000L)
        assertEquals(0, okReport.failed)
        assertEquals(1, okReport.succeeded)
        assertEquals(SyncStatus.SYNCED.name, db.ledgerDao().getPersonById(uid, "p1")?.syncStatus)
    }

    @Test
    fun `sync enforces Spark free-tier batch cap of 25 ops per run`() = runBlocking {
        val now = 100_000L
        for (i in 1..30) {
            db.ledgerDao().upsertPerson(person("p_$i", name = "Person $i", phone = "05500000${10 + i}", updatedAt = now + i).toEntity())
        }
        val transport = FakeTransport()
        val engine = QueuedSyncEngine(db.ledgerDao(), db.syncAndSharingDao(), transport)

        val report = engine.processQueueAndPull(uid, cloudSyncEnabled = true, nowMillis = now + 100)
        assertEquals(CloudPrivacyPolicy.MAX_OPS_PER_SYNC_BATCH, report.attempted)
        assertEquals(25, transport.pushedPeople)
    }

    @Test
    fun `immutable transaction conflict preserves core fields and keeps reversal monotonic`() {
        val local = tx("t1", "p1", "d1", amount = 50_000L, reversed = true, updatedAt = 2000L, createdAt = 500L)
        val tamperedRemote = tx("t1", "p1", "d1", amount = 99_999L, reversed = false, updatedAt = 5000L, createdAt = 900L)

        val outcome = ConflictResolutionEngine.resolveTransaction(local, tamperedRemote, nowMillis = 6000L)
        assertEquals(50_000L, outcome.winner.amountMinor)
        assertTrue(outcome.winner.reversed)
        assertEquals(500L, outcome.winner.createdAtMillis)
        assertTrue(outcome.shouldPushWinnerToCloud)
        assertNotNull(outcome.conflictRecord)
        assertEquals(ConflictResolution.LOCAL_WON, outcome.resolution)
    }

    @Test
    fun `identical duplicate transaction ID reconciles idempotently without double counting`() {
        val a = tx("t_dup", "p1", "d1", amount = 10_000L, reversed = false, updatedAt = 1000L)
        val outcome = ConflictResolutionEngine.resolveTransaction(a, a.copy(updatedAtMillis = 1200L))
        assertEquals(ConflictResolution.DUPLICATE_IGNORED, outcome.resolution)
        assertFalse(outcome.shouldPushWinnerToCloud)
    }

    @Test
    fun `debt conflict preserves original creator, personId, direction, and valid balance bounds`() {
        val local = debt("d1", "p1", principal = 100_000L, remaining = 60_000L, updatedAt = 1000L, createdAt = 200L)
        val remote = debt("d1", "p_other", principal = 100_000L, remaining = 150_000L, updatedAt = 3000L, createdAt = 400L)
            .copy(userId = "attacker", direction = DebtDirection.PAYABLE)

        val outcome = ConflictResolutionEngine.resolveDebt(local, remote, nowMillis = 4000L)
        assertEquals(uid, outcome.winner.userId)
        assertEquals("p1", outcome.winner.personId)
        assertEquals(DebtDirection.RECEIVABLE, outcome.winner.direction)
        assertEquals(200L, outcome.winner.createdAtMillis)
        assertEquals(100_000L, outcome.winner.remainingMinor) // clamped strictly <= principal
        assertEquals(ConflictResolution.REMOTE_WON, outcome.resolution)
        assertNotNull(outcome.conflictRecord)
    }

    @Test
    fun `shared ledger RBAC enforces least privilege and never allows inviting OWNER`() {
        assertFalse(SharedLedgerRole.invitableRoles.contains(SharedLedgerRole.OWNER))
        assertTrue(SharedLedgerRole.OWNER.canDeleteOrArchiveLedger())
        assertFalse(SharedLedgerRole.MANAGER.canDeleteOrArchiveLedger())
        assertTrue(SharedLedgerRole.MANAGER.canReverseTransaction())
        assertFalse(SharedLedgerRole.EDITOR.canReverseTransaction())
        assertTrue(SharedLedgerRole.EDITOR.canEditRecords())
        assertFalse(SharedLedgerRole.VIEWER.canEditRecords())
        assertTrue(SharedLedgerRole.VIEWER.canRead())
        assertFalse(SharedLedgerRole.MANAGER.canChangeMemberRole(SharedLedgerRole.OWNER))
        assertTrue(SharedLedgerRole.MANAGER.canChangeMemberRole(SharedLedgerRole.EDITOR))
    }

    @Test
    fun `privacy policy defaults keep shared ledgers, AI consent, and attachment auto-upload off`() {
        assertFalse(CloudPrivacyPolicy.DEFAULT_SHARED_LEDGERS_ENABLED)
        assertFalse(CloudPrivacyPolicy.DEFAULT_AI_DATA_CONSENT)
        assertFalse(CloudPrivacyPolicy.AUTO_UPLOAD_ATTACHMENTS_ALLOWED)
    }
}
