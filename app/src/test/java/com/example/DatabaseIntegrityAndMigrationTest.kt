package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DatabaseMigrations
import com.example.data.local.LedgerIds
import com.example.data.repository.CoreReferenceRoomRepository
import com.example.data.repository.DemoDataManager
import com.example.data.repository.DuplicatePersonIdentityException
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PlanningRoomRepository
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.CurrencyMismatchException
import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.AuditAction
import com.example.domain.model.BudgetPeriodType
import com.example.domain.model.DebtDirection
import com.example.domain.model.ExchangeRateSource
import com.example.domain.model.FinancialPlanStatus
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlanItemCategory
import com.example.domain.model.PromiseStatus
import com.example.domain.model.RelationshipType
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SavingsGoalStatus
import com.example.domain.model.SettlementKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseIntegrityAndMigrationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var coreRepo: CoreReferenceRoomRepository
    private lateinit var ledgerRepo: LedgerRepository
    private lateinit var extRepo: ExtendedLedgerRoomRepository
    private lateinit var planningRepo: PlanningRoomRepository
    private lateinit var demoManager: DemoDataManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        coreRepo = CoreReferenceRoomRepository(db.coreReferenceDao())
        ledgerRepo = LedgerRepository(db.ledgerDao(), syncService = null, coreDao = db.coreReferenceDao())
        extRepo = ExtendedLedgerRoomRepository(db.extendedLedgerDao(), db.ledgerDao(), db.coreReferenceDao())
        planningRepo = PlanningRoomRepository(db.planningDao(), db.coreReferenceDao())
        demoManager = DemoDataManager(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `all 22 normalized tables exist in Room v2 schema`() {
        val expectedTables = setOf(
            "currencies",
            "user_profiles",
            "ledgers",
            "people",
            "debts",
            "transactions",
            "payments",
            "settlements",
            "installment_schedules",
            "installments",
            "credit_limits",
            "payment_promises",
            "reminders",
            "attachments",
            "income_records",
            "expense_records",
            "budgets",
            "financial_plans",
            "financial_plan_items",
            "savings_goals",
            "exchange_rates",
            "audit_logs"
        )
        val actualTables = mutableSetOf<String>()
        db.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' AND name NOT LIKE 'room_%'"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                actualTables.add(cursor.getString(0))
            }
        }
        assertTrue("Missing tables: ${expectedTables - actualTables}", actualTables.containsAll(expectedTables))
        assertEquals(22, expectedTables.size)
    }

    @Test
    fun `non-destructive MIGRATION_1_2 preserves legacy rows and backfills normalized tables`() = runBlocking {
        val dbName = "jeebak_mig_test.db"
        val dbFile: File = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()
        dbFile.parentFile?.mkdirs()

        // Create authentic v1 schema and seed legacy records (including duplicate person name & colliding TX ref)
        val legacy = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacy.execSQL(
                """
                CREATE TABLE `people` (
                    `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `ledgerType` TEXT NOT NULL,
                    `name` TEXT NOT NULL, `phone` TEXT, `relationshipType` TEXT NOT NULL,
                    `creditLimitMinor` INTEGER, `notes` TEXT, `archived` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            legacy.execSQL(
                """
                CREATE TABLE `debts` (
                    `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `ledgerType` TEXT NOT NULL,
                    `personId` TEXT NOT NULL, `direction` TEXT NOT NULL, `title` TEXT NOT NULL,
                    `principalMinor` INTEGER NOT NULL, `remainingMinor` INTEGER NOT NULL,
                    `status` TEXT NOT NULL, `dueDateMillis` INTEGER, `notes` TEXT,
                    `hasInstallments` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            legacy.execSQL(
                """
                CREATE TABLE `transactions` (
                    `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `ledgerType` TEXT NOT NULL,
                    `personId` TEXT NOT NULL, `debtId` TEXT NOT NULL, `type` TEXT NOT NULL,
                    `amountMinor` INTEGER NOT NULL, `paymentMethod` TEXT NOT NULL,
                    `balanceAfterMinor` INTEGER NOT NULL, `referenceCode` TEXT NOT NULL,
                    `notes` TEXT, `occurredAtMillis` INTEGER NOT NULL, `reversed` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            legacy.execSQL(
                "INSERT INTO `people` VALUES ('p1', 'u1', 'BUSINESS', 'أحمد علي', NULL, 'CLIENT', 500000, 'VIP', 0, 1000, 1000, 'SYNCED')"
            )
            legacy.execSQL(
                "INSERT INTO `people` VALUES ('p2', 'u1', 'BUSINESS', 'احمد علي', NULL, 'SUPPLIER', NULL, NULL, 0, 1001, 1001, 'SYNCED')"
            )
            legacy.execSQL(
                "INSERT INTO `debts` VALUES ('d1', 'u1', 'BUSINESS', 'p1', 'RECEIVABLE', 'Invoice 1', 300000, 0, 'SETTLED', NULL, NULL, 0, 1100, 1200, 'SYNCED')"
            )
            legacy.execSQL(
                "INSERT INTO `transactions` VALUES ('t1', 'u1', 'BUSINESS', 'p1', 'd1', 'DEBT_CREATED', 300000, 'OTHER', 300000, 'TX-1001', NULL, 1100, 0, 1100, 1100, 'SYNCED')"
            )
            legacy.execSQL(
                "INSERT INTO `transactions` VALUES ('t2', 'u1', 'BUSINESS', 'p1', 'd1', 'SETTLEMENT', 300000, 'BANK_TRANSFER', 0, 'TX-1001', 'Paid full', 1200, 0, 1200, 1200, 'SYNCED')"
            )
            legacy.version = 1
        } finally {
            legacy.close()
        }

        // Open with Room v2 using MIGRATION_1_2 (NO destructive migration!)
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4
            )
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        try {
            val migratedPeople = migratedDb.ledgerDao().getAllPeopleOnce("u1")
            assertEquals(2, migratedPeople.size)
            val businessLedgerId = LedgerIds.defaultLedgerId("u1", LedgerType.BUSINESS)
            assertTrue(migratedPeople.all { it.ledgerId == businessLedgerId && it.currencyCode == "SAR" && !it.demoData })

            val migratedDebts = migratedDb.ledgerDao().getAllDebtsOnce("u1")
            assertEquals(1, migratedDebts.size)
            assertEquals(300_000L, migratedDebts.first().principalMinor)
            assertEquals(0L, migratedDebts.first().remainingMinor)

            val migratedTxs = migratedDb.ledgerDao().getAllTransactionsOnce("u1")
            assertEquals(2, migratedTxs.size)
            // Colliding TX-1001 codes safely deduplicated
            assertEquals(2, migratedTxs.map { it.referenceCode }.toSet().size)

            // Normalized payments, settlements, credit_limits, and audit log backfilled
            val payments = migratedDb.ledgerDao().observePaymentsInLedger("u1", businessLedgerId).first()
            assertEquals(1, payments.size)
            assertEquals(300_000L, payments.first().amountMinor)

            val settlements = migratedDb.ledgerDao().observeSettlementsInLedger("u1", businessLedgerId).first()
            assertEquals(1, settlements.size)
            assertEquals(300_000L, settlements.first().settledAmountMinor)

            val creditLimit = migratedDb.extendedLedgerDao().getCreditLimit("u1", businessLedgerId, "p1", "SAR")
            assertNotNull(creditLimit)
            assertEquals(500_000L, creditLimit!!.limitMinor)

            val auditLogs = migratedDb.coreReferenceDao().observeAuditLogs("u1", 10).first()
            assertTrue(auditLogs.any { it.action == AuditAction.MIGRATE.name })
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `foreign key RESTRICT blocks deleting referenced person or currency`() = runBlocking {
        val userId = "u_fk"
        val person = ledgerRepo.addOrUpdatePerson(
            userId = userId,
            name = "FK Protected Client",
            phone = "0559998888",
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()

        ledgerRepo.createDebt(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "Protected Invoice",
            principalMinor = 100_000L,
            dueDateMillis = null,
            notes = null,
            hasInstallments = false
        ).getOrThrow()

        try {
            db.openHelper.writableDatabase.execSQL("DELETE FROM `people` WHERE `id` = ?", arrayOf(person.id))
            fail("Expected SQLiteConstraintException due to ON DELETE RESTRICT on debts.personId")
        } catch (_: SQLiteConstraintException) {
            // Expected FK protection
        }

        try {
            db.openHelper.writableDatabase.execSQL("DELETE FROM `currencies` WHERE `code` = 'SAR'")
            fail("Expected SQLiteConstraintException due to ON DELETE RESTRICT on currencies.code")
        } catch (_: SQLiteConstraintException) {
            // Expected FK protection
        }
    }

    @Test
    fun `duplicate or split person identity across directions is prevented inside a ledger`() = runBlocking {
        val userId = "u_dup"
        val first = ledgerRepo.addOrUpdatePerson(
            userId = userId,
            name = "أحمد السعيد",
            phone = null,
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            creditLimitMinor = null,
            notes = null
        )
        assertTrue(first.isSuccess)

        val duplicateResult = ledgerRepo.addOrUpdatePerson(
            userId = userId,
            name = "احمد السعيد",
            phone = null,
            relationshipType = RelationshipType.SUPPLIER,
            ledgerType = LedgerType.BUSINESS,
            creditLimitMinor = null,
            notes = null
        )
        assertTrue(duplicateResult.isFailure)
        assertTrue(duplicateResult.exceptionOrNull() is DuplicatePersonIdentityException)
    }

    @Test
    fun `exchange rates preserve exact BigDecimal precision and prevent silent conversion`() = runBlocking {
        val userId = "u_fx"
        val exactRate = BigDecimal("3.750125")
        val stored = coreRepo.addExchangeRate(
            userId = userId,
            ledgerId = null,
            baseCurrencyCode = "USD",
            quoteCurrencyCode = "SAR",
            rate = exactRate,
            roundingMode = RoundingMode.HALF_UP,
            source = ExchangeRateSource.MANUAL,
            effectiveAtMillis = 1_700_000_000_000L,
            notes = "Exact bank quote"
        ).getOrThrow()

        val readBack = coreRepo.getLatestExchangeRate(userId, "USD", "SAR")!!
        assertEquals(0, exactRate.compareTo(readBack.rate))
        assertEquals(RoundingMode.HALF_UP, readBack.roundingMode)

        val usd = coreRepo.getCurrency("USD")!!
        val sar = coreRepo.getCurrency("SAR")!!
        val kwd = coreRepo.getCurrency("KWD")!!
        val jpy = coreRepo.getCurrency("JPY")!!

        // 100.00 USD -> 375.01 SAR (37501 halalas)
        val converted = CurrencyMath.convertExplicitly(10_000L, usd, sar, stored).getOrThrow()
        assertEquals(37_501L, converted.targetMinor)

        // Wrong pair must fail explicitly
        val wrongPair = CurrencyMath.convertExplicitly(10_000L, kwd, sar, stored)
        assertTrue(wrongPair.isFailure)

        // Mixing currencies directly must throw CurrencyMismatchException
        try {
            CurrencyMath.assertSameCurrency("SAR", "USD")
            fail("Expected CurrencyMismatchException")
        } catch (_: CurrencyMismatchException) {
            // Expected safeguard
        }

        // Verify 3-decimal (KWD) and 0-decimal (JPY) exact minor-unit parsing/formatting
        assertEquals(1_250L, CurrencyMath.parseDecimalToMinorUnits("1.25", kwd.minorUnitDigits))
        assertEquals("1.250 KWD", CurrencyMath.formatMinorUnits(1_250L, kwd, arabicLocaleLabel = false))
        assertEquals(500L, CurrencyMath.parseDecimalToMinorUnits("500", jpy.minorUnitDigits))
        assertEquals("500 JPY", CurrencyMath.formatMinorUnits(500L, jpy, arabicLocaleLabel = false))
    }

    @Test
    fun `settlements, installments, promises, reminders, attachments, and planning persist cleanly`() = runBlocking {
        val userId = "u_all"
        val person = ledgerRepo.addOrUpdatePerson(
            userId = userId,
            name = "مؤسسة المستقبل",
            phone = "0541112222",
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            creditLimitMinor = 2_000_000L,
            notes = null
        ).getOrThrow()
        val ledgerId = person.ledgerId!!

        val debt = ledgerRepo.createDebt(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "Annual Contract",
            principalMinor = 100_000L, // 1,000.00 SAR
            dueDateMillis = System.currentTimeMillis() + 60L * 86_400_000L,
            notes = null,
            hasInstallments = false
        ).getOrThrow()

        // Create 3-installment schedule with exact remainder distribution
        val (schedule, installments) = extRepo.createScheduleWithInstallments(
            userId = userId,
            debtId = debt.id,
            installmentCount = 3,
            frequency = InstallmentFrequency.MONTHLY,
            startDateMillis = System.currentTimeMillis() + 30L * 86_400_000L
        ).getOrThrow()
        assertEquals(3, installments.size)
        assertEquals(100_000L, installments.sumOf { it.dueAmountMinor })
        assertEquals(schedule.id, extRepo.observeScheduleForDebt(userId, debt.id).first()?.id)

        // Promise + Reminder + Attachment
        val promise = extRepo.createPromise(
            userId = userId,
            ledgerId = ledgerId,
            personId = person.id,
            debtId = debt.id,
            currencyCode = "SAR",
            promisedAmountMinor = 33_334L,
            promisedDateMillis = System.currentTimeMillis() + 7L * 86_400_000L,
            notes = "First installment promise"
        ).getOrThrow()
        assertEquals(PromiseStatus.PENDING, promise.status)

        val reminder = extRepo.scheduleReminder(
            userId = userId,
            ledgerId = ledgerId,
            targetType = ReminderTargetType.PAYMENT_PROMISE,
            targetId = promise.id,
            title = "Follow up promise",
            message = "Check bank transfer",
            scheduledAtMillis = System.currentTimeMillis() + 6L * 86_400_000L
        ).getOrThrow()
        assertEquals(ReminderStatus.SCHEDULED, reminder.status)

        extRepo.addAttachment(
            userId = userId,
            ledgerId = ledgerId,
            ownerType = AttachmentOwnerType.DEBT,
            ownerId = debt.id,
            fileName = "invoice.pdf",
            mimeType = "application/pdf",
            localUri = "content://jeebak/docs/invoice.pdf",
            sizeBytes = 4096L
        ).getOrThrow()
        assertEquals(1, extRepo.observeAttachmentsForOwner(userId, AttachmentOwnerType.DEBT, debt.id).first().size)

        // Negotiated settlement (paid 900.00 + waived 100.00 = 1,000.00)
        val settlement = ledgerRepo.recordSettlement(
            userId = userId,
            debtId = debt.id,
            kind = SettlementKind.NEGOTIATED_SETTLEMENT,
            settledAmountMinor = 90_000L,
            waivedAmountMinor = 10_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            settledAtMillis = System.currentTimeMillis(),
            notes = "Early settlement discount"
        ).getOrThrow()
        assertEquals(90_000L, settlement.settledAmountMinor)
        assertEquals(10_000L, settlement.waivedAmountMinor)
        assertEquals(0L, ledgerRepo.getDebt(userId, debt.id)!!.remainingMinor)

        // Income, Expense, Budget, FinancialPlan, PlanItem, SavingsGoal
        val now = System.currentTimeMillis()
        planningRepo.addIncome(userId, ledgerId, "Salary", "WORK", "SAR", 1_000_000L, now, true, null).getOrThrow()
        planningRepo.addExpense(userId, ledgerId, "Rent", "HOUSING", "SAR", 300_000L, PaymentMethod.BANK_TRANSFER, now, true, null).getOrThrow()
        planningRepo.upsertBudget(userId, ledgerId, "HOUSING", BudgetPeriodType.MONTHLY, "2026-12", "SAR", 350_000L).getOrThrow()
        val plan = planningRepo.createPlan(userId, ledgerId, "Q1 Plan", "SAR", now, now + 90L * 86_400_000L, 3_000_000L, 500_000L, FinancialPlanStatus.ACTIVE).getOrThrow()
        planningRepo.upsertPlanItem(userId, ledgerId, plan.id, "Reserve", PlanItemCategory.EMERGENCY_RESERVE, "SAR", 500_000L, 200_000L, 1).getOrThrow()
        planningRepo.upsertSavingsGoal(userId, null, ledgerId, "Reserve Fund", "SAR", 1_000_000L, 250_000L, now + 180L * 86_400_000L, SavingsGoalStatus.ACTIVE).getOrThrow()

        assertEquals(1, planningRepo.observeIncomeRecords(userId, ledgerId).first().size)
        assertEquals(1, planningRepo.observeExpenseRecords(userId, ledgerId).first().size)
        assertEquals(1, planningRepo.observeBudgets(userId, ledgerId).first().size)
        assertEquals(1, planningRepo.observePlanItems(userId, plan.id).first().size)
        assertEquals(1, planningRepo.observeSavingsGoals(userId, ledgerId).first().size)
    }

    @Test
    fun `demo data is strictly isolated and safe reset never touches real user data`() = runBlocking {
        val userId = "u_iso"
        val realPerson = ledgerRepo.addOrUpdatePerson(
            userId = userId,
            name = "Real Counterparty",
            phone = "0501231234",
            relationshipType = RelationshipType.PERSONAL,
            ledgerType = LedgerType.PERSONAL,
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()
        val realDebt = ledgerRepo.createDebt(
            userId = userId,
            personId = realPerson.id,
            ledgerType = LedgerType.PERSONAL,
            direction = DebtDirection.RECEIVABLE,
            title = "Real Personal Loan",
            principalMinor = 50_000L,
            dueDateMillis = null,
            notes = null,
            hasInstallments = false
        ).getOrThrow()

        // Seed isolated demo sandbox ledger
        val demoLedger = demoManager.seedIsolatedDemoLedger(userId).getOrThrow()
        assertTrue(demoLedger.demoLedger)
        assertTrue(demoManager.hasDemoLedger(userId))

        // Production queries MUST exclude all demo rows
        val prodPeople = ledgerRepo.observePeople(userId).first()
        val prodDebts = ledgerRepo.observeDebts(userId).first()
        val prodTxs = ledgerRepo.observeTransactions(userId).first()
        assertEquals(1, prodPeople.size)
        assertEquals(realPerson.id, prodPeople.first().id)
        assertEquals(1, prodDebts.size)
        assertEquals(realDebt.id, prodDebts.first().id)
        assertEquals(1, prodTxs.size)

        // Safe demo reset removes all demo records while keeping real data 100% intact
        val deletedCount = demoManager.resetDemoDataSafely(userId).getOrThrow()
        assertTrue(deletedCount > 10)
        assertFalse(demoManager.hasDemoLedger(userId))

        assertEquals(1, ledgerRepo.observePeople(userId).first().size)
        assertEquals(1, ledgerRepo.observeDebts(userId).first().size)
        assertEquals(1, ledgerRepo.observeTransactions(userId).first().size)
        assertEquals(50_000L, ledgerRepo.getDebt(userId, realDebt.id)!!.remainingMinor)

        val logs = coreRepo.observeAuditLogs(userId, null, 20).first()
        assertTrue(logs.any { it.action == AuditAction.DEMO_RESET && !it.demoData })
    }
}
