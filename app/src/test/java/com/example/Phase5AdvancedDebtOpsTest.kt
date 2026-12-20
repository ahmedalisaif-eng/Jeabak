package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.finance.FinancialLedgerService
import com.example.data.local.AppDatabase
import com.example.data.local.DatabaseMigrations
import com.example.data.repository.CoreReferenceRoomRepository
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.data.repository.LedgerRepository
import com.example.data.storage.SafeAttachmentStorage
import com.example.domain.model.AuditAction
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DebtDirection
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentScheduleStatus
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PromiseStatus
import com.example.domain.model.RelationshipType
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5AdvancedDebtOpsTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var db: AppDatabase
    private lateinit var ledgerService: FinancialLedgerService
    private lateinit var ledgerRepo: LedgerRepository
    private lateinit var extRepo: ExtendedLedgerRoomRepository
    private lateinit var coreRepo: CoreReferenceRoomRepository

    private val userId = "uid_phase5_user"
    private val dayMs = 86_400_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val wmConfig = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, wmConfig)

        dbFile = context.getDatabasePath("phase5_test_${System.nanoTime()}.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()
        openDatabase()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized && db.isOpen) {
            db.close()
        }
        if (::dbFile.isInitialized) {
            dbFile.delete()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
        }
    }

    private fun openDatabase() {
        db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3)
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        ledgerService = FinancialLedgerService(db)
        ledgerRepo = LedgerRepository(db.ledgerDao(), null, db.coreReferenceDao(), ledgerService)
        extRepo = ExtendedLedgerRoomRepository(db.extendedLedgerDao(), db.ledgerDao(), db.coreReferenceDao())
        coreRepo = CoreReferenceRoomRepository(db.coreReferenceDao())
    }

    @Test
    fun migration_2_to_3_preservesExistingDataAndAddsPhase5Columns() {
        val migFile = context.getDatabasePath("mig_2_3_test_${System.nanoTime()}.db")
        migFile.parentFile?.mkdirs()
        if (migFile.exists()) migFile.delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `currencies` (`code` TEXT NOT NULL PRIMARY KEY, `nameAr` TEXT NOT NULL, `nameEn` TEXT NOT NULL, `symbolAr` TEXT NOT NULL, `symbolEn` TEXT NOT NULL, `minorUnitDigits` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE `user_profiles` (`userId` TEXT NOT NULL PRIMARY KEY, `displayName` TEXT NOT NULL, `email` TEXT, `defaultCurrencyCode` TEXT NOT NULL, `usageMode` TEXT NOT NULL, `languageTag` TEXT NOT NULL, `activeLedgerId` TEXT, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE `credit_limits` (`id` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `ledgerId` TEXT NOT NULL, `personId` TEXT NOT NULL, `currencyCode` TEXT NOT NULL, `currencyPrecision` INTEGER NOT NULL, `limitMinor` INTEGER NOT NULL, `warningThresholdPercent` INTEGER NOT NULL, `criticalThresholdPercent` INTEGER NOT NULL, `notes` TEXT, `active` INTEGER NOT NULL, `demoData` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE `reminders` (`id` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `ledgerId` TEXT NOT NULL, `targetType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `title` TEXT NOT NULL, `message` TEXT, `scheduledAtMillis` INTEGER NOT NULL, `snoozedUntilMillis` INTEGER, `status` TEXT NOT NULL, `demoData` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE `audit_logs` (`id` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `ledgerId` TEXT, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `action` TEXT NOT NULL, `summary` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `demoData` INTEGER NOT NULL)")
                db.execSQL("INSERT INTO `user_profiles` VALUES ('$userId', 'Tester', NULL, 'SAR', 'BOTH', 'ar', NULL, 1000, 1000, 'PENDING')")
                db.execSQL("INSERT INTO `credit_limits` VALUES ('cl_1', '$userId', 'led_1', 'p_1', 'SAR', 2, 500000, 75, 90, 'vip', 1, 0, 1000, 1000, 'PENDING')")
                db.execSQL("INSERT INTO `reminders` VALUES ('rem_1', '$userId', 'led_1', 'DEBT', 'd_1', 'Call Ali', NULL, 2000, NULL, 'SCHEDULED', 0, 1000, 1000, 'PENDING')")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(migFile.absolutePath)
                .callback(callback)
                .build()
        )
        val sqlDb = helper.writableDatabase
        DatabaseMigrations.MIGRATION_2_3.migrate(sqlDb)

        sqlDb.query("SELECT `limitMinor`, `blockOnExceed` FROM `credit_limits` WHERE `id` = 'cl_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(500000L, c.getLong(0))
            assertEquals(0, c.getInt(1))
        }
        sqlDb.query("SELECT `title`, `repeatRule`, `workRequestId` FROM `reminders` WHERE `id` = 'rem_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Call Ali", c.getString(0))
            assertEquals("NONE", c.getString(1))
            assertTrue(c.isNull(2))
        }
        sqlDb.query("SELECT COUNT(*) FROM `audit_logs` WHERE `action` = 'MIGRATE'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        sqlDb.close()
        helper.close()
        migFile.delete()
    }

    @Test
    fun fixedAndCustomInstallmentSchedulesPreserveExactMinorUnits() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Khalid", "+966500000011", RelationshipType.CLIENT, LedgerType.BUSINESS, "SAR", null, null
        ).getOrThrow()

        // Remainder case: 10000 / 3 = 3333, 3333, 3334
        val debtFixed = ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Invoice Fixed", "SAR", 10_000L, System.currentTimeMillis(), null, null, true
        ).getOrThrow()
        val (sch, items) = extRepo.createScheduleWithInstallments(
            userId, debtFixed.id, 3, InstallmentFrequency.MONTHLY, System.currentTimeMillis() + 10 * dayMs
        ).getOrThrow()
        assertEquals(3, items.size)
        assertEquals(10_000L, items.sumOf { it.dueAmountMinor })
        assertEquals(sch.id, items.first().scheduleId)

        // Custom schedule: mismatch rejected, exact sum accepted
        val debtCustom = ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Invoice Custom", "SAR", 15_000L, System.currentTimeMillis(), null, null, true
        ).getOrThrow()
        val now = System.currentTimeMillis()
        val badCustom = extRepo.createCustomScheduleWithInstallments(
            userId, debtCustom.id, listOf(5_000L to now + 7 * dayMs, 5_000L to now + 14 * dayMs)
        )
        assertTrue(badCustom.isFailure)

        val goodCustom = extRepo.createCustomScheduleWithInstallments(
            userId, debtCustom.id, listOf(6_000L to now + 7 * dayMs, 9_000L to now + 30 * dayMs)
        ).getOrThrow()
        assertEquals(2, goodCustom.second.size)
        assertEquals(15_000L, goodCustom.second.sumOf { it.dueAmountMinor })
    }

    @Test
    fun pastDueInstallmentShowsOverdueAndIsNeverAutoMarkedPaid() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Omar", "+966500000012", RelationshipType.PERSONAL, LedgerType.PERSONAL, "SAR", null, null
        ).getOrThrow()
        val pastStart = System.currentTimeMillis() - 10 * dayMs
        val debt = ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.PERSONAL, DebtDirection.RECEIVABLE,
            "Personal Loan", "SAR", 20_000L, pastStart - dayMs, null, null, true
        ).getOrThrow()
        val (_, items) = extRepo.createScheduleWithInstallments(
            userId, debt.id, 2, InstallmentFrequency.MONTHLY, pastStart
        ).getOrThrow()

        val first = items.first()
        val effective = ExtendedLedgerRoomRepository.effectiveInstallmentStatus(first, System.currentTimeMillis())
        assertEquals(InstallmentStatus.OVERDUE, effective)
        assertEquals(InstallmentStatus.PENDING, first.status)
        assertEquals(0L, first.paidAmountMinor)
    }

    @Test
    fun partialInstallmentPaymentAndEarlyRepaymentCompleteSchedule() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Sami", "+966500000013", RelationshipType.CLIENT, LedgerType.BUSINESS, "SAR", null, null
        ).getOrThrow()
        val debt = ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Equipment", "SAR", 30_000L, System.currentTimeMillis(), null, null, true
        ).getOrThrow()
        val (sch, items) = extRepo.createScheduleWithInstallments(
            userId, debt.id, 3, InstallmentFrequency.MONTHLY, System.currentTimeMillis() + 5 * dayMs
        ).getOrThrow()

        // Partial payment on installment #1 (4,000 of 10,000)
        val pay1 = ledgerRepo.recordPaymentExtended(
            userId, debt.id, 4_000L, PaymentMethod.CASH, System.currentTimeMillis(), "REF-1", null, false, false
        ).getOrThrow()
        val afterPartial = extRepo.markInstallmentPaid(
            userId, items[0].id, pay1.primaryTransaction.id, 4_000L, System.currentTimeMillis()
        ).getOrThrow()
        assertEquals(InstallmentStatus.PARTIAL, afterPartial.status)
        assertEquals(4_000L, afterPartial.paidAmountMinor)

        // Complete installment #1 with remaining 6,000
        val pay2 = ledgerRepo.recordPaymentExtended(
            userId, debt.id, 6_000L, PaymentMethod.CASH, System.currentTimeMillis(), "REF-2", null, false, false
        ).getOrThrow()
        val afterFullFirst = extRepo.markInstallmentPaid(
            userId, items[0].id, pay2.primaryTransaction.id, 6_000L, System.currentTimeMillis()
        ).getOrThrow()
        assertEquals(InstallmentStatus.PAID, afterFullFirst.status)

        // Early repayment for remaining 2 installments
        val payEarly = ledgerRepo.recordPaymentExtended(
            userId, debt.id, 20_000L, PaymentMethod.BANK_TRANSFER, System.currentTimeMillis(), "EARLY-1", null, false, false
        ).getOrThrow()
        val closedCount = extRepo.recordEarlyRepayment(
            userId, sch.id, System.currentTimeMillis(), payEarly.primaryTransaction.id
        ).getOrThrow()
        assertEquals(2, closedCount)

        val refreshedSchedule = db.extendedLedgerDao().getScheduleById(userId, sch.id)
        assertEquals(InstallmentScheduleStatus.COMPLETED.name, refreshedSchedule?.status)
    }

    @Test
    fun rescheduleRemainingInstallmentsPreservesAlreadyPaidInstallments() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Faisal", "+966500000014", RelationshipType.CLIENT, LedgerType.BUSINESS, "SAR", null, null
        ).getOrThrow()
        val debt = ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Supply Batch", "SAR", 40_000L, System.currentTimeMillis(), null, null, true
        ).getOrThrow()
        val (sch, items) = extRepo.createScheduleWithInstallments(
            userId, debt.id, 4, InstallmentFrequency.MONTHLY, System.currentTimeMillis() + 5 * dayMs
        ).getOrThrow()

        // Mark #1 paid (10,000)
        extRepo.markInstallmentPaid(userId, items[0].id, null, 10_000L, System.currentTimeMillis()).getOrThrow()

        // Reschedule remaining 30,000 into 2 biweekly installments
        val rescheduled = extRepo.rescheduleRemainingInstallments(
            userId = userId,
            scheduleId = sch.id,
            newCount = 2,
            newStartDateMillis = System.currentTimeMillis() + 14 * dayMs,
            newFrequency = InstallmentFrequency.BIWEEKLY
        ).getOrThrow()

        assertEquals(3, rescheduled.size) // 1 paid + 2 new unpaid
        assertEquals(1, rescheduled.count { it.status == InstallmentStatus.PAID })
        assertEquals(30_000L, rescheduled.filter { it.status == InstallmentStatus.PENDING }.sumOf { it.dueAmountMinor })
    }

    @Test
    fun creditLimitIsolatesCurrenciesAndEnforcesBlockWithAuditOverride() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Noura", "+966500000015", RelationshipType.CLIENT, LedgerType.BUSINESS, "SAR", null, null
        ).getOrThrow()

        // Set SAR limit = 100,000 minor (1,000.00 SAR) with blockOnExceed = true
        val limit = extRepo.upsertCreditLimitExtended(
            userId = userId,
            ledgerId = person.ledgerId!!,
            personId = person.id,
            currencyCode = "SAR",
            limitMinor = 100_000L,
            warningThresholdPercent = 70,
            criticalThresholdPercent = 90,
            blockOnExceed = true,
            notes = "Monthly credit cap"
        ).getOrThrow()

        // Add USD debt of 500,000 minor — MUST NOT count against SAR limit
        ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "USD Export", "USD", 500_000L, System.currentTimeMillis(), null, null, false
        ).getOrThrow()
        // Add SAR debt of 80,000 minor (80% utilization -> WARNING)
        ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "SAR Order", "SAR", 80_000L, System.currentTimeMillis(), null, null, false
        ).getOrThrow()

        val allDebts = ledgerRepo.observeDebts(userId).first()
        val evalNow = ExtendedLedgerRoomRepository.evaluateCreditLimit(limit, allDebts, person.id, 0L)
        assertEquals(80_000L, evalNow.usedMinor)
        assertEquals(80, evalNow.usagePercent)
        assertEquals(CreditLimitStatus.WARNING, evalNow.status)
        assertFalse(evalNow.blockedByPolicy)

        // Incoming 30,000 SAR -> 110,000 SAR > 100,000 SAR -> blocked
        val evalNext = ExtendedLedgerRoomRepository.evaluateCreditLimit(limit, allDebts, person.id, 30_000L)
        assertTrue(evalNext.exceedsLimit)
        assertTrue(evalNext.blockedByPolicy)

        // Log explicit override and check immutable history
        extRepo.logCreditLimitOverride(
            userId = userId,
            ledgerId = person.ledgerId!!,
            creditLimitId = limit.id,
            currencyCode = "SAR",
            amountMinor = 30_000L,
            reason = "Approved by manager for rush order"
        )
        val history = extRepo.observeCreditLimitHistory(userId).first()
        assertTrue(history.any { it.action == AuditAction.CREATE && it.entityId == limit.id })
        assertTrue(history.any { it.summary.contains("OVERRIDE") && it.summary.contains("rush order") })
    }

    @Test
    fun paymentPromiseLifecycleNeverReducesDebtBalance() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Zaid", "+966500000016", RelationshipType.CLIENT, LedgerType.BUSINESS, "SAR", null, null
        ).getOrThrow()
        val debt = ledgerRepo.createDebtWithDetails(
            userId, person.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Consultation", "SAR", 50_000L, System.currentTimeMillis(), null, null, false
        ).getOrThrow()

        val promise = extRepo.createPromise(
            userId = userId,
            ledgerId = person.ledgerId!!,
            personId = person.id,
            debtId = debt.id,
            currencyCode = "SAR",
            promisedAmountMinor = 50_000L,
            promisedDateMillis = System.currentTimeMillis() + 5 * dayMs,
            notes = "Will transfer on Sunday"
        ).getOrThrow()

        extRepo.updatePromiseStatus(userId, promise.id, PromiseStatus.SNOOZED, null, System.currentTimeMillis() + 7 * dayMs).getOrThrow()
        extRepo.updatePromiseStatus(userId, promise.id, PromiseStatus.BROKEN, null, null).getOrThrow()
        extRepo.updatePromiseStatus(userId, promise.id, PromiseStatus.KEPT, null, null).getOrThrow()

        val debtAfter = ledgerRepo.getDebt(userId, debt.id)
        assertNotNull(debtAfter)
        assertEquals(50_000L, debtAfter!!.remainingMinor)
    }

    @Test
    fun reminderWorkManagerScheduleSnoozeCancelAndRepeatRule() = runBlocking {
        coreRepo.ensureDefaultCurrenciesSeeded()
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId, null, "Hana", "+966500000017", RelationshipType.PERSONAL, LedgerType.PERSONAL, "SAR", null, null
        ).getOrThrow()
        val scheduler = ReminderScheduler(context)
        val futureTime = System.currentTimeMillis() + 2 * dayMs

        val rem = extRepo.scheduleReminderExtended(
            userId = userId,
            ledgerId = person.ledgerId!!,
            targetType = ReminderTargetType.DEBT,
            targetId = "d_test",
            title = "Weekly follow-up",
            message = "Check transfer",
            scheduledAtMillis = futureTime,
            repeatRule = ReminderRepeatRule.WEEKLY
        ).getOrThrow()

        val workId = scheduler.schedule(rem)
        extRepo.updateReminderWorkRequestId(userId, rem.id, workId).getOrThrow()

        val wm = WorkManager.getInstance(context)
        val enqueued = wm.getWorkInfosForUniqueWork(ReminderScheduler.uniqueWorkName(rem.id)).get()
        assertTrue(enqueued.any { it.state == WorkInfo.State.ENQUEUED })

        // Snooze updates status and replaces work request
        val snoozeTime = System.currentTimeMillis() + 4 * dayMs
        val newWorkId = scheduler.snooze(rem.id, userId, rem.title, rem.message, snoozeTime)
        val snoozed = extRepo.snoozeReminder(userId, rem.id, snoozeTime, newWorkId).getOrThrow()
        assertEquals(ReminderStatus.SNOOZED, snoozed.status)
        assertEquals(snoozeTime, snoozed.snoozedUntilMillis)

        // Repeating next occurrence advances by 7 days
        val nextOccurrence = ReminderScheduler.computeNextOccurrenceMillis(rem.scheduledAtMillis, ReminderRepeatRule.WEEKLY)
        assertNotNull(nextOccurrence)
        val afterTrigger = extRepo.markReminderTriggered(userId, rem.id, nextOccurrence, newWorkId).getOrThrow()
        assertEquals(ReminderStatus.SCHEDULED, afterTrigger.status)
        assertEquals(nextOccurrence, afterTrigger.scheduledAtMillis)

        // Cancel sets DISMISSED and cancels WorkManager request
        scheduler.cancel(rem.id, afterTrigger.workRequestId)
        val cancelled = extRepo.cancelReminder(userId, rem.id).getOrThrow()
        assertEquals(ReminderStatus.DISMISSED, cancelled.status)
        assertNull(cancelled.workRequestId)
        val cancelledInfo = wm.getWorkInfosForUniqueWork(ReminderScheduler.uniqueWorkName(rem.id)).get()
        assertTrue(cancelledInfo.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun safeAttachmentStorageEnforcesMimeAllowlistSanitizesNamesAndRejectsFileUri() {
        assertTrue(SafeAttachmentStorage.isMimeTypeAllowed("image/jpeg"))
        assertTrue(SafeAttachmentStorage.isMimeTypeAllowed("image/png"))
        assertTrue(SafeAttachmentStorage.isMimeTypeAllowed("application/pdf"))
        assertFalse(SafeAttachmentStorage.isMimeTypeAllowed("application/x-dex"))
        assertFalse(SafeAttachmentStorage.isMimeTypeAllowed("text/html"))
        assertFalse(SafeAttachmentStorage.isMimeTypeAllowed("application/octet-stream"))

        val sanitized = SafeAttachmentStorage.sanitizeDisplayName("../../etc/evil<script>.pdf", "application/pdf")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains('/'))
        assertFalse(sanitized.contains('\\'))

        val fileUriRes = SafeAttachmentStorage.copyIntoPrivateStorage(context, Uri.parse("file:///etc/passwd"))
        assertTrue(fileUriRes.isFailure)
        assertFalse(SafeAttachmentStorage.isSafeAttachmentUri(context, "file:///storage/emulated/0/secret.pdf"))
        assertTrue(SafeAttachmentStorage.isSafeAttachmentUri(context, "content://${context.packageName}.fileprovider/attachments/abc.pdf"))
    }
}
