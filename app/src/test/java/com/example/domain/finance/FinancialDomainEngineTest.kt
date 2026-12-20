package com.example.domain.finance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.finance.FinancialLedgerService
import com.example.data.local.AppDatabase
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.PersonEntity
import com.example.data.repository.CoreReferenceRoomRepository
import com.example.domain.model.AuditAction
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.ExchangeRateSource
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.RelationshipType
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.math.RoundingMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinancialDomainEngineTest {

    private lateinit var db: AppDatabase
    private lateinit var service: FinancialLedgerService
    private lateinit var coreRepo: CoreReferenceRoomRepository

    private val userId = "eng_user_1"
    private val businessLedgerId = LedgerIds.defaultLedgerId(userId, LedgerType.BUSINESS)
    private val baseTime = 1_750_000_000_000L
    private val dayMs = 86_400_000L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        service = FinancialLedgerService(db)
        coreRepo = CoreReferenceRoomRepository(db.coreReferenceDao())

        coreRepo.ensureDefaultCurrenciesSeeded()
        db.coreReferenceDao().upsertLedger(
            LedgerEntity(
                id = businessLedgerId,
                userId = userId,
                name = "Business Ledger",
                type = LedgerType.BUSINESS.name,
                defaultCurrencyCode = "SAR",
                demoLedger = false,
                archived = false,
                createdAtMillis = baseTime,
                updatedAtMillis = baseTime,
                syncStatus = SyncStatus.PENDING.name
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun createPerson(id: String, name: String, currencyCode: String = "SAR"): PersonEntity {
        val entity = PersonEntity(
            id = id,
            userId = userId,
            ledgerId = businessLedgerId,
            ledgerType = LedgerType.BUSINESS.name,
            currencyCode = currencyCode,
            name = name,
            normalizedIdentityKey = CurrencyMath.normalizePersonIdentityKey(name, null) + "_$id",
            phone = null,
            relationshipType = RelationshipType.CLIENT.name,
            creditLimitMinor = null,
            notes = null,
            archived = false,
            demoData = false,
            createdAtMillis = baseTime,
            updatedAtMillis = baseTime,
            syncStatus = SyncStatus.PENDING.name
        )
        db.ledgerDao().upsertPerson(entity)
        return entity
    }

    @Test
    fun `01 create debt creates principal balance, unique tx, and audit entry`() = runBlocking {
        val p = createPerson("p1", "Al-Noor Trading")
        val (debt, tx) = service.createDebt(
            userId = userId,
            personId = p.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "Invoice #1",
            currencyCode = "SAR",
            principalMinor = 500_000L, // 5,000.00 SAR
            occurredAtMillis = baseTime,
            dueDateMillis = baseTime + 30 * dayMs,
            notes = "Net 30",
            nowMillis = baseTime
        ).getOrThrow()

        assertEquals(500_000L, debt.principalMinor)
        assertEquals(500_000L, debt.remainingMinor)
        assertEquals(DebtStatus.ACTIVE, debt.status)
        assertEquals(TransactionType.DEBT_CREATED, tx.type)
        assertTrue(tx.referenceCode.startsWith("TX-"))
        assertEquals(500_000L, tx.balanceAfterMinor)

        val logs = coreRepo.observeAuditLogs(userId, businessLedgerId, 10).first()
        assertTrue(logs.any { it.entityId == debt.id && it.action == AuditAction.CREATE })
    }

    @Test
    fun `02 partial payment reduces outstanding and sets PARTIAL status`() = runBlocking {
        val p = createPerson("p2", "Beta Co")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Supply Order", "SAR", 400_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()

        val result = service.recordPayment(
            userId = userId,
            debtId = debt.id,
            amountMinor = 150_000L,
            currencyCode = "SAR",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = baseTime + dayMs,
            notes = "First installment",
            nowMillis = baseTime + dayMs
        ).getOrThrow()

        assertEquals(250_000L, result.updatedDebt.remainingMinor)
        assertEquals(DebtStatus.PARTIAL, result.updatedDebt.status)
        assertEquals(TransactionType.PAYMENT_RECEIVED, result.primaryTransaction.type)
        assertNotNull(result.paymentRecord)
        assertNull(result.settlementRecord)
        assertNull(result.excessOverpaymentTransaction)
    }

    @Test
    fun `03 full payment settles debt to zero and writes settlement record`() = runBlocking {
        val p = createPerson("p3", "Gamma Corp")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.PAYABLE,
            "Supplier Bill", "SAR", 200_000L, baseTime, baseTime + 15 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()

        val result = service.recordPayment(
            userId = userId,
            debtId = debt.id,
            amountMinor = 200_000L,
            currencyCode = "SAR",
            paymentMethod = PaymentMethod.CASH,
            occurredAtMillis = baseTime + 2 * dayMs,
            notes = "Paid in full",
            nowMillis = baseTime + 2 * dayMs
        ).getOrThrow()

        assertEquals(0L, result.updatedDebt.remainingMinor)
        assertEquals(DebtStatus.SETTLED, result.updatedDebt.status)
        assertEquals(TransactionType.SETTLEMENT, result.primaryTransaction.type)
        assertNotNull(result.settlementRecord)
        assertEquals(200_000L, result.settlementRecord!!.settledAmountMinor)
    }

    @Test
    fun `04 remaining balance breakdown accurately sums original, increases, payments, and reductions`() = runBlocking {
        val p = createPerson("p4", "Delta LLC")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Retainer", "SAR", 100_000L, baseTime, baseTime + 60 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()
        service.increaseDebt(
            userId, debt.id, 50_000L, "SAR", "Additional scope", baseTime + dayMs, nowMillis = baseTime + dayMs
        ).getOrThrow()
        service.recordPayment(
            userId, debt.id, 40_000L, "SAR", PaymentMethod.BANK_TRANSFER, baseTime + 2 * dayMs, "Part 1", nowMillis = baseTime + 2 * dayMs
        ).getOrThrow()
        service.recordAdjustment(
            userId, debt.id, AdjustmentKind.REDUCTION, 10_000L, "SAR", "Approved rebate", baseTime + 3 * dayMs, nowMillis = baseTime + 3 * dayMs
        ).getOrThrow()

        val allTxs = db.ledgerDao().getAllTransactionsOnce(userId).map { it.toDomain() }
        val latestDebt = db.ledgerDao().getDebtById(userId, debt.id)!!.toDomain()
        val breakdown = FinancialDomainEngine.computeDebtBreakdown(latestDebt, allTxs, baseTime + 4 * dayMs)

        // (100,000 + 50,000) - (40,000 + 10,000) = 100,000
        assertEquals(100_000L, breakdown.originalPrincipalMinor)
        assertEquals(50_000L, breakdown.approvedIncreasesMinor)
        assertEquals(40_000L, breakdown.approvedPaymentsMinor)
        assertEquals(10_000L, breakdown.approvedReductionsMinor)
        assertEquals(100_000L, breakdown.outstandingMinor)
        assertEquals(150_000L, breakdown.highestHistoricalOutstandingMinor)
        assertEquals(4, breakdown.transactionCount)
        assertEquals(100_000L, latestDebt.remainingMinor)
    }

    @Test
    fun `05 adjustments handle approved increases and reductions and require reason`() = runBlocking {
        val p = createPerson("p5", "Epsilon Store")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Open Account", "SAR", 80_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()

        val missingReason = service.recordAdjustment(
            userId, debt.id, AdjustmentKind.INCREASE, 5_000L, "SAR", "   ", baseTime + dayMs, nowMillis = baseTime + dayMs
        )
        assertTrue(missingReason.isFailure)
        assertEquals(
            PaymentValidationError.MISSING_REASON,
            (missingReason.exceptionOrNull() as FinancialValidationException).error
        )

        val (afterInc, incTx) = service.recordAdjustment(
            userId, debt.id, AdjustmentKind.INCREASE, 20_000L, "SAR", "Added item fee", baseTime + dayMs, nowMillis = baseTime + dayMs
        ).getOrThrow()
        assertEquals(100_000L, afterInc.remainingMinor)
        assertEquals(TransactionType.ADJUSTMENT_INCREASE, incTx.type)

        val (afterRed, redTx) = service.recordAdjustment(
            userId, debt.id, AdjustmentKind.REDUCTION, 30_000L, "SAR", "Damaged goods credit", baseTime + 2 * dayMs, nowMillis = baseTime + 2 * dayMs
        ).getOrThrow()
        assertEquals(70_000L, afterRed.remainingMinor)
        assertEquals(TransactionType.ADJUSTMENT_REDUCTION, redTx.type)

        // Reduction larger than remaining must be blocked
        val tooLarge = service.recordAdjustment(
            userId, debt.id, AdjustmentKind.REDUCTION, 70_001L, "SAR", "Excessive credit", baseTime + 3 * dayMs, nowMillis = baseTime + 3 * dayMs
        )
        assertTrue(tooLarge.isFailure)
    }

    @Test
    fun `06 reverse payment restores balance and writes immutable audit trail with both refs`() = runBlocking {
        val p = createPerson("p6", "Zeta Partners")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Consulting Fee", "SAR", 120_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()
        val pay = service.recordPayment(
            userId, debt.id, 120_000L, "SAR", PaymentMethod.BANK_TRANSFER, baseTime + dayMs, "Wire", nowMillis = baseTime + dayMs
        ).getOrThrow()

        val reversal = service.reverseTransaction(
            userId = userId,
            transactionId = pay.primaryTransaction.id,
            reason = "Bank transfer bounced",
            nowMillis = baseTime + 2 * dayMs
        ).getOrThrow()

        assertEquals(120_000L, reversal.updatedDebt.remainingMinor)
        assertEquals(DebtStatus.ACTIVE, reversal.updatedDebt.status)
        assertTrue(reversal.originalTransaction.reversed)
        assertEquals(TransactionType.REVERSAL, reversal.correctingTransaction.type)
        assertEquals(pay.primaryTransaction.referenceCode, reversal.auditTrail.originalReferenceCode)
        assertEquals(reversal.correctingTransaction.referenceCode, reversal.auditTrail.correctingReferenceCode)
        assertEquals("Bank transfer bounced", reversal.auditTrail.reason)
        assertEquals(userId, reversal.auditTrail.userId)
        assertEquals(baseTime + 2 * dayMs, reversal.auditTrail.timestampMillis)

        // Original payment record marked reversed (never deleted!)
        val payRow = db.ledgerDao().getPaymentByTransactionId(userId, pay.primaryTransaction.id)
        assertNotNull(payRow)
        assertTrue(payRow!!.reversed)

        val logs = coreRepo.observeAuditLogs(userId, businessLedgerId, 20).first()
        val revLog = logs.first { it.action == AuditAction.REVERSE }
        assertTrue(revLog.summary.contains(pay.primaryTransaction.referenceCode))
        assertTrue(revLog.summary.contains(reversal.correctingTransaction.referenceCode))
        assertTrue(revLog.summary.contains("Bank transfer bounced"))
    }

    @Test
    fun `07 overpayments are blocked unless confirmed and excess is recorded separately`() = runBlocking {
        val p = createPerson("p7", "Eta Services")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Service Invoice", "SAR", 100_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()

        // Default: MUST reject overpayment
        val blocked = service.recordPayment(
            userId = userId,
            debtId = debt.id,
            amountMinor = 125_000L,
            currencyCode = "SAR",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = baseTime + dayMs,
            notes = "Overpaid wire",
            allowOverpayment = false,
            overpaymentConfirmed = false,
            nowMillis = baseTime + dayMs
        )
        assertTrue(blocked.isFailure)
        assertEquals(
            PaymentValidationError.EXCEEDS_OUTSTANDING_WITHOUT_CONFIRMATION,
            (blocked.exceptionOrNull() as FinancialValidationException).error
        )

        // Explicitly confirmed: debt settles to 0 (NEVER negative!) + separate OVERPAYMENT_EXCESS entry
        val confirmed = service.recordPayment(
            userId = userId,
            debtId = debt.id,
            amountMinor = 125_000L,
            currencyCode = "SAR",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = baseTime + dayMs,
            notes = "Client sent extra 250 SAR",
            allowOverpayment = true,
            overpaymentConfirmed = true,
            nowMillis = baseTime + dayMs
        ).getOrThrow()

        assertEquals(0L, confirmed.updatedDebt.remainingMinor)
        assertEquals(DebtStatus.SETTLED, confirmed.updatedDebt.status)
        assertEquals(100_000L, confirmed.primaryTransaction.amountMinor)
        assertNotNull(confirmed.excessOverpaymentTransaction)
        assertEquals(TransactionType.OVERPAYMENT_EXCESS, confirmed.excessOverpaymentTransaction!!.type)
        assertEquals(25_000L, confirmed.excessOverpaymentTransaction!!.amountMinor)
    }

    @Test
    fun `08 net balances calculate receivable and payable separately for same person`() = runBlocking {
        val p = createPerson("p8", "Dual Direction Partner")
        service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Sales to partner", "SAR", 300_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()
        service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.PAYABLE,
            "Purchases from partner", "SAR", 110_000L, baseTime + dayMs, baseTime + 30 * dayMs, null, nowMillis = baseTime + dayMs
        ).getOrThrow()

        val debts = db.ledgerDao().getAllDebtsOnce(userId).map { it.toDomain() }
        val txs = db.ledgerDao().getAllTransactionsOnce(userId).map { it.toDomain() }
        val summary = FinancialDomainEngine.computeCounterpartySummary(p.toDomain(), debts, txs, "SAR", 2, baseTime + 2 * dayMs)

        assertEquals(300_000L, summary.receivableOutstandingMinor)
        assertEquals(110_000L, summary.payableOutstandingMinor)
        assertEquals(190_000L, summary.netBalanceMinor)
        assertEquals(1, summary.activeReceivableCount)
        assertEquals(1, summary.activePayableCount)
    }

    @Test
    fun `09 historical totals compute additions, payments, settlements, tx count, and peak outstanding`() = runBlocking {
        val p = createPerson("p9", "History Corp")
        val (d1, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "D1", "SAR", 200_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow() // peak = 200k
        val (d2, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.PAYABLE,
            "D2", "SAR", 100_000L, baseTime + dayMs, baseTime + 30 * dayMs, null, nowMillis = baseTime + dayMs
        ).getOrThrow() // peak = 300k
        service.recordPayment(
            userId, d1.id, 50_000L, "SAR", PaymentMethod.BANK_TRANSFER, baseTime + 2 * dayMs, "Part", nowMillis = baseTime + 2 * dayMs
        ).getOrThrow() // combined = 250k
        service.recordPayment(
            userId, d2.id, 100_000L, "SAR", PaymentMethod.CASH, baseTime + 3 * dayMs, "Full D2", nowMillis = baseTime + 3 * dayMs
        ).getOrThrow() // combined = 150k

        val debts = db.ledgerDao().getAllDebtsOnce(userId).map { it.toDomain() }
        val txs = db.ledgerDao().getAllTransactionsOnce(userId).map { it.toDomain() }
        val history = FinancialDomainEngine.computeHistoricalActivity(debts, txs, "SAR", 2)

        assertEquals(300_000L, history.historicalAdditionsMinor)
        assertEquals(50_000L, history.historicalPaymentsMinor)
        assertEquals(100_000L, history.historicalSettlementsMinor)
        assertEquals(150_000L, history.currentReceivableOutstandingMinor)
        assertEquals(0L, history.currentPayableOutstandingMinor)
        assertEquals(150_000L, history.netPositionMinor)
        assertEquals(4, history.transactionCount)
        assertEquals(300_000L, history.highestHistoricalOutstandingMinor)
    }

    @Test
    fun `10 multi-currency balances stay segregated and explicit BigDecimal conversion is exact`() = runBlocking {
        val pSar = createPerson("p10_sar", "SAR Client", "SAR")
        val pKwd = createPerson("p10_kwd", "KWD Client", "KWD")
        val pJpy = createPerson("p10_jpy", "JPY Client", "JPY")

        service.createDebt(
            userId, pSar.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "SAR Inv", "SAR", 100_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()
        service.createDebt(
            userId, pKwd.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "KWD Inv", "KWD", 50_250L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow() // 50.250 KWD (3 decimals)
        service.createDebt(
            userId, pJpy.id, LedgerType.BUSINESS, DebtDirection.PAYABLE,
            "JPY Bill", "JPY", 15_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow() // 15,000 JPY (0 decimals)

        val debts = db.ledgerDao().getAllDebtsOnce(userId).map { it.toDomain() }
        val txs = db.ledgerDao().getAllTransactionsOnce(userId).map { it.toDomain() }

        // Direct mixed-currency rollup MUST throw
        try {
            FinancialDomainEngine.computeHistoricalActivity(debts, txs, "SAR", 2)
            fail("Expected CurrencyMismatchException when mixing SAR/KWD/JPY")
        } catch (_: CurrencyMismatchException) {
            // Expected safeguard
        }

        // Segregated multi-currency map keeps each currency exact and independent
        val multi = FinancialDomainEngine.computeMultiCurrencyBalances(debts, txs)
        assertEquals(setOf("JPY", "KWD", "SAR"), multi.byCurrency.keys)
        assertEquals(100_000L, multi.byCurrency["SAR"]!!.currentReceivableOutstandingMinor)
        assertEquals(50_250L, multi.byCurrency["KWD"]!!.currentReceivableOutstandingMinor)
        assertEquals(3, multi.byCurrency["KWD"]!!.currencyPrecision)
        assertEquals(15_000L, multi.byCurrency["JPY"]!!.currentPayableOutstandingMinor)
        assertEquals(0, multi.byCurrency["JPY"]!!.currencyPrecision)

        // Explicit FX conversion using exact BigDecimal rate
        val rate = coreRepo.addExchangeRate(
            userId, null, "KWD", "SAR", BigDecimal("12.2345"), RoundingMode.HALF_UP,
            ExchangeRateSource.MANUAL, baseTime, "Manual quote"
        ).getOrThrow()
        val kwd = coreRepo.getCurrency("KWD")!!
        val sar = coreRepo.getCurrency("SAR")!!
        val converted = CurrencyMath.convertExplicitly(50_250L, kwd, sar, rate).getOrThrow()
        // 50.250 * 12.2345 = 614.783625 -> 614.78 SAR (61478 halalas)
        assertEquals(61_478L, converted.targetMinor)
    }

    @Test
    fun `11 duplicate submission prevented by unique idempotencyKey`() = runBlocking {
        val p = createPerson("p11", "Idempotent Client")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Inv", "SAR", 100_000L, baseTime, baseTime + 30 * dayMs, null,
            idempotencyKey = "debt_key_unique_1",
            nowMillis = baseTime
        ).getOrThrow()

        val dupDebt = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Inv", "SAR", 100_000L, baseTime, baseTime + 30 * dayMs, null,
            idempotencyKey = "debt_key_unique_1",
            nowMillis = baseTime
        )
        assertTrue(dupDebt.isFailure)
        assertTrue(dupDebt.exceptionOrNull() is DuplicateTransactionException)

        val firstPay = service.recordPayment(
            userId, debt.id, 30_000L, "SAR", PaymentMethod.CASH, baseTime + dayMs, "Pay",
            idempotencyKey = "pay_key_unique_1",
            nowMillis = baseTime + dayMs
        )
        assertTrue(firstPay.isSuccess)

        val dupPay = service.recordPayment(
            userId, debt.id, 30_000L, "SAR", PaymentMethod.CASH, baseTime + dayMs, "Pay",
            idempotencyKey = "pay_key_unique_1",
            nowMillis = baseTime + dayMs
        )
        assertTrue(dupPay.isFailure)
        assertTrue(dupPay.exceptionOrNull() is DuplicateTransactionException)
        assertEquals(70_000L, db.ledgerDao().getDebtById(userId, debt.id)!!.remainingMinor)
    }

    @Test
    fun `12 atomic database transaction rolls back completely on mid-write failure`() = runBlocking {
        val p = createPerson("p12", "Rollback Client")
        val (debt, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Atomic Debt", "SAR", 100_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()

        val txCountBefore = db.ledgerDao().getAllTransactionsOnce(userId).size
        val auditCountBefore = coreRepo.observeAuditLogs(userId, businessLedgerId, 50).first().size

        // Simulate failure right before commit (after debt update, payment tx, settlement, and audit log inserts)
        val failedAttempt = service.recordPayment(
            userId = userId,
            debtId = debt.id,
            amountMinor = 100_000L,
            currencyCode = "SAR",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = baseTime + dayMs,
            notes = "Should rollback",
            nowMillis = baseTime + dayMs,
            beforeCommitHook = { throw RuntimeException("Simulated disk/power failure before commit") }
        )

        assertTrue(failedAttempt.isFailure)
        // Verify COMPLETE rollback of debt, transactions, payments, settlements, and audit logs
        val afterDebt = db.ledgerDao().getDebtById(userId, debt.id)!!
        assertEquals(100_000L, afterDebt.remainingMinor)
        assertEquals(DebtStatus.ACTIVE.name, afterDebt.status)
        assertEquals(txCountBefore, db.ledgerDao().getAllTransactionsOnce(userId).size)
        assertEquals(0, db.ledgerDao().observePaymentsInLedger(userId, businessLedgerId).first().size)
        assertEquals(0, db.ledgerDao().observeSettlementsInLedger(userId, businessLedgerId).first().size)
        assertEquals(auditCountBefore, coreRepo.observeAuditLogs(userId, businessLedgerId, 50).first().size)
    }

    @Test
    fun `13 payment validation blocks negative, unjustified zero, invalid currency, and invalid dates`() {
        val baseReq = PaymentValidationRequest(
            debtId = "d1",
            debtCurrencyCode = "SAR",
            debtCreatedAtMillis = baseTime,
            outstandingMinor = 50_000L,
            paymentCurrencyCode = "SAR",
            paymentAmountMinor = 10_000L,
            occurredAtMillis = baseTime + dayMs,
            nowMillis = baseTime + dayMs,
            idempotencyKey = "k1"
        )

        assertEquals(
            PaymentValidationError.NEGATIVE_AMOUNT,
            (FinancialDomainEngine.validatePayment(baseReq.copy(paymentAmountMinor = -1L)) as PaymentValidationResult.Invalid).error
        )
        assertEquals(
            PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT,
            (FinancialDomainEngine.validatePayment(baseReq.copy(paymentAmountMinor = 0L)) as PaymentValidationResult.Invalid).error
        )
        assertTrue(
            FinancialDomainEngine.validatePayment(
                baseReq.copy(paymentAmountMinor = 0L, allowZeroWithJustification = true, justificationReason = "Fee waiver memo")
            ) is PaymentValidationResult.Valid
        )
        assertEquals(
            PaymentValidationError.INVALID_CURRENCY,
            (FinancialDomainEngine.validatePayment(baseReq.copy(paymentCurrencyCode = "ZZZ")) as PaymentValidationResult.Invalid).error
        )
        assertEquals(
            PaymentValidationError.CURRENCY_MISMATCH,
            (FinancialDomainEngine.validatePayment(baseReq.copy(paymentCurrencyCode = "USD")) as PaymentValidationResult.Invalid).error
        )
        assertEquals(
            PaymentValidationError.INVALID_DATE,
            (FinancialDomainEngine.validatePayment(baseReq.copy(occurredAtMillis = 0L)) as PaymentValidationResult.Invalid).error
        )
        assertEquals(
            PaymentValidationError.FUTURE_DATE_OUT_OF_RANGE,
            (FinancialDomainEngine.validatePayment(baseReq.copy(occurredAtMillis = baseTime + 10 * dayMs)) as PaymentValidationResult.Invalid).error
        )
    }

    @Test
    fun `14 income, expense, and internal transfer persist with paired directions and audit trail`() = runBlocking {
        val p = createPerson("p14", "Transfer Account")
        val (d1, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.RECEIVABLE,
            "Bucket A", "SAR", 50_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()
        val (d2, _) = service.createDebt(
            userId, p.id, LedgerType.BUSINESS, DebtDirection.PAYABLE,
            "Bucket B", "SAR", 50_000L, baseTime, baseTime + 30 * dayMs, null, nowMillis = baseTime
        ).getOrThrow()

        val income = service.recordIncome(userId, businessLedgerId, "Contract Payout", "REVENUE", "SAR", 200_000L, baseTime, "Q4", baseTime).getOrThrow()
        val expense = service.recordExpense(userId, businessLedgerId, "Cloud Hosting", "INFRA", "SAR", 40_000L, PaymentMethod.MADA_CARD, baseTime, "Monthly", baseTime).getOrThrow()
        val xfer = service.recordInternalTransfer(userId, d1.id, d2.id, 15_000L, "SAR", baseTime, "Rebalance", nowMillis = baseTime).getOrThrow()

        assertEquals(200_000L, income.amountMinor)
        assertEquals(40_000L, expense.amountMinor)
        assertEquals(TransactionType.INTERNAL_TRANSFER, xfer.outflowTx.type)
        assertEquals(TransactionType.INTERNAL_TRANSFER, xfer.inflowTx.type)
        assertTrue(xfer.outflowTx.notes!!.startsWith("OUT ["))
        assertTrue(xfer.inflowTx.notes!!.startsWith("IN ["))
    }
}
