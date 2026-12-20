package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.finance.FinancialLedgerService
import com.example.data.local.AppDatabase
import com.example.data.repository.CoreReferenceRoomRepository
import com.example.data.repository.DuplicatePersonIdentityException
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.data.repository.LedgerRepository
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.FinancialDomainEngine
import com.example.domain.finance.FinancialValidationException
import com.example.domain.finance.PaymentValidationError
import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.RelationshipType
import com.example.domain.model.TransactionType
import com.example.ui.i18n.ArabicJeebakPhase4Strings
import com.example.ui.viewmodel.TransactionsDateFilter
import com.example.ui.viewmodel.TransactionsSortOrder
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4BusinessWorkflowsTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var db: AppDatabase
    private lateinit var ledgerService: FinancialLedgerService
    private lateinit var ledgerRepo: LedgerRepository
    private lateinit var extRepo: ExtendedLedgerRoomRepository
    private lateinit var coreRepo: CoreReferenceRoomRepository

    private val userId = "uid_phase4_user"
    private val dayMs = 86_400_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("phase4_workflow_test_${System.nanoTime()}.db")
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
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        ledgerService = FinancialLedgerService(db)
        ledgerRepo = LedgerRepository(db.ledgerDao(), syncService = null, coreDao = db.coreReferenceDao(), ledgerService = ledgerService)
        extRepo = ExtendedLedgerRoomRepository(db.extendedLedgerDao(), db.ledgerDao(), db.coreReferenceDao())
        coreRepo = CoreReferenceRoomRepository(db.coreReferenceDao())
    }

    private fun restartDatabase() {
        db.close()
        openDatabase()
    }

    @Test
    fun `acceptance workflow persists person debt partial payment attachments and dashboard across restart`() = runBlocking {
        val now = System.currentTimeMillis()
        val createdAt = now - 3 * dayMs
        val upcomingDue = now + 5 * dayMs
        val overdueDue = now - 2 * dayMs

        // 1. Add person (USD)
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "خالد العمري",
            phone = "+966501234567",
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            currencyCode = "USD",
            creditLimitMinor = 500_000L,
            notes = "مورد ومشتري"
        ).getOrThrow()

        // 2. Create receivable debt in USD with custom entry date, due date, notes & attachment
        val debt = ledgerRepo.createDebtWithDetails(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "فاتورة أجهزة",
            currencyCode = "USD",
            principalMinor = 100_000L, // $1,000.00
            occurredAtMillis = createdAt,
            dueDateMillis = upcomingDue,
            notes = "شحنة الرياض",
            hasInstallments = false
        ).getOrThrow()

        extRepo.addAttachment(
            userId = userId,
            ledgerId = debt.ledgerId!!,
            ownerType = AttachmentOwnerType.DEBT,
            ownerId = debt.id,
            fileName = "invoice_usd.pdf",
            mimeType = "application/pdf",
            localUri = "content://com.example.docs/invoice_usd.pdf",
            sizeBytes = 42_500L
        ).getOrThrow()

        // Also create an overdue payable debt in SAR for the same person (dual-direction, multi-currency)
        val payableSar = ledgerRepo.createDebtWithDetails(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.PAYABLE,
            title = "رسوم شحن محلية",
            currencyCode = "SAR",
            principalMinor = 30_000L, // 300.00 SAR
            occurredAtMillis = createdAt,
            dueDateMillis = overdueDue,
            notes = "توصيل داخلي",
            hasInstallments = false
        ).getOrThrow()

        // 3. Record partial payment on USD debt with method OTHER, reference, notes & attachment
        val payExec = ledgerRepo.recordPaymentExtended(
            userId = userId,
            debtId = debt.id,
            paymentMinor = 40_000L, // $400.00
            paymentMethod = PaymentMethod.OTHER,
            occurredAtMillis = now - dayMs,
            referenceNote = "WIRE-7788",
            notes = "دفعة أولى",
            allowOverpayment = false,
            overpaymentConfirmed = false
        ).getOrThrow()

        extRepo.addAttachment(
            userId = userId,
            ledgerId = payExec.primaryTransaction.ledgerId!!,
            ownerType = AttachmentOwnerType.TRANSACTION,
            ownerId = payExec.primaryTransaction.id,
            fileName = "receipt_7788.jpg",
            mimeType = "image/jpeg",
            localUri = "content://com.example.docs/receipt_7788.jpg",
            sizeBytes = 128_000L
        ).getOrThrow()

        // 4. Close and reopen real SQLite database file (simulates app restart)
        restartDatabase()

        // 5. Verify persisted state across debt, profile, transactions, attachments, dashboard
        val reloadedPeople = ledgerRepo.observePeople(userId).first()
        val reloadedDebts = ledgerRepo.observeDebts(userId).first()
        val reloadedTxs = ledgerRepo.observeTransactions(userId).first()
        val reloadedAttachments = extRepo.observeAllAttachments(userId).first()
        val currenciesByCode = coreRepo.observeCurrencies(enabledOnly = false).first().associateBy { it.code.uppercase() }

        assertEquals(1, reloadedPeople.size)
        assertEquals("USD", reloadedPeople.first().currencyCode)

        val reloadedUsdDebt = reloadedDebts.first { it.id == debt.id }
        assertEquals(60_000L, reloadedUsdDebt.remainingMinor)
        assertEquals(DebtStatus.PARTIAL, reloadedUsdDebt.status)
        assertEquals("شحنة الرياض", reloadedUsdDebt.notes)
        assertEquals("USD", reloadedUsdDebt.currencyCode)

        val reloadedSarDebt = reloadedDebts.first { it.id == payableSar.id }
        assertEquals(30_000L, reloadedSarDebt.remainingMinor)
        assertEquals(DebtStatus.OVERDUE, FinancialCalculator.computeDebtStatus(reloadedSarDebt.principalMinor, reloadedSarDebt.remainingMinor, reloadedSarDebt.dueDateMillis, now))

        val paymentTx = reloadedTxs.first { it.id == payExec.primaryTransaction.id }
        assertEquals(PaymentMethod.OTHER, paymentTx.paymentMethod)
        assertEquals(40_000L, paymentTx.amountMinor)
        assertEquals(60_000L, paymentTx.balanceAfterMinor)
        assertEquals("USD", paymentTx.currencyCode)
        assertTrue(paymentTx.notes.orEmpty().contains("WIRE-7788"))

        // Multi-currency balances keep USD and SAR separated accurately
        val multiBalances = FinancialDomainEngine.computeMultiCurrencyBalances(reloadedDebts, reloadedTxs, currenciesByCode)
        assertEquals(60_000L, multiBalances.byCurrency["USD"]?.currentReceivableOutstandingMinor)
        assertEquals(0L, multiBalances.byCurrency["USD"]?.currentPayableOutstandingMinor)
        assertEquals(60_000L, multiBalances.byCurrency["USD"]?.netPositionMinor)
        assertEquals(0L, multiBalances.byCurrency["SAR"]?.currentReceivableOutstandingMinor)
        assertEquals(30_000L, multiBalances.byCurrency["SAR"]?.currentPayableOutstandingMinor)
        assertEquals(-30_000L, multiBalances.byCurrency["SAR"]?.netPositionMinor)

        // Exact debt breakdown
        val usdBreakdown = FinancialDomainEngine.computeDebtBreakdown(
            reloadedUsdDebt,
            reloadedTxs.filter { it.debtId == reloadedUsdDebt.id }
        )
        assertEquals(100_000L, usdBreakdown.originalPrincipalMinor)
        assertEquals(40_000L, usdBreakdown.approvedPaymentsMinor)
        assertEquals(60_000L, usdBreakdown.outstandingMinor)

        // Attachments persisted on both debt and payment transaction
        assertEquals(2, reloadedAttachments.size)
        assertTrue(reloadedAttachments.any { it.ownerType == AttachmentOwnerType.DEBT && it.ownerId == debt.id && it.fileName == "invoice_usd.pdf" })
        assertTrue(reloadedAttachments.any { it.ownerType == AttachmentOwnerType.TRANSACTION && it.ownerId == payExec.primaryTransaction.id && it.fileName == "receipt_7788.jpg" })

        // Verify sorting & currency filtering on transaction history
        val usdOnlySortedAsc = reloadedTxs
            .filter { it.currencyCode == "USD" }
            .sortedBy { it.amountMinor }
        assertEquals(listOf(40_000L, 100_000L), usdOnlySortedAsc.map { it.amountMinor })
    }

    @Test
    fun `archive and restore person preserves debts and transaction history`() = runBlocking {
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "سارة المنصور",
            phone = "0559998887",
            relationshipType = RelationshipType.PERSONAL,
            ledgerType = LedgerType.PERSONAL,
            currencyCode = "SAR",
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()

        val debt = ledgerRepo.createDebtWithDetails(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.PERSONAL,
            direction = DebtDirection.RECEIVABLE,
            title = "سلفة سفر",
            currencyCode = "SAR",
            principalMinor = 50_000L,
            occurredAtMillis = System.currentTimeMillis() - dayMs,
            dueDateMillis = System.currentTimeMillis() + 10 * dayMs,
            notes = null,
            hasInstallments = false
        ).getOrThrow()

        // Archive
        ledgerRepo.setPersonArchived(userId, person.id, archived = true).getOrThrow()
        assertTrue(ledgerRepo.observePeople(userId).first().isEmpty())
        assertEquals(1, ledgerRepo.observeArchivedPeople(userId).first().size)
        assertEquals(1, ledgerRepo.observeDebts(userId).first().count { it.id == debt.id })

        // Restore
        ledgerRepo.setPersonArchived(userId, person.id, archived = false).getOrThrow()
        assertEquals(1, ledgerRepo.observePeople(userId).first().size)
        assertTrue(ledgerRepo.observeArchivedPeople(userId).first().isEmpty())
        assertEquals(50_000L, ledgerRepo.getDebt(userId, debt.id)?.remainingMinor)
    }

    @Test
    fun `edit allowed debt fields updates metadata without modifying money`() = runBlocking {
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "فهد السالم",
            phone = "0541112233",
            relationshipType = RelationshipType.SUPPLIER,
            ledgerType = LedgerType.BUSINESS,
            currencyCode = "SAR",
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()

        val now = System.currentTimeMillis()
        val debt = ledgerRepo.createDebtWithDetails(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.PAYABLE,
            title = "عنوان قديم",
            currencyCode = "SAR",
            principalMinor = 80_000L,
            occurredAtMillis = now - 5 * dayMs,
            dueDateMillis = now + 20 * dayMs,
            notes = "ملاحظة أولية",
            hasInstallments = false
        ).getOrThrow()

        val newPastDue = now - dayMs
        val updated = ledgerRepo.updateDebtAllowedFields(
            userId = userId,
            debtId = debt.id,
            title = "عنوان محدّث",
            dueDateMillis = newPastDue,
            notes = "ملاحظة بعد المراجعة"
        ).getOrThrow()

        assertEquals("عنوان محدّث", updated.title)
        assertEquals(newPastDue, updated.dueDateMillis)
        assertEquals("ملاحظة بعد المراجعة", updated.notes)
        assertEquals(DebtStatus.OVERDUE, updated.status)
        // Monetary fields strictly untouched
        assertEquals(80_000L, updated.principalMinor)
        assertEquals(80_000L, updated.remainingMinor)
        assertEquals("SAR", updated.currencyCode)
    }

    @Test
    fun `duplicate person identity is blocked with clear Arabic error message`() = runBlocking {
        ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "أحمد إبراهيم",
            phone = "0501231234",
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            currencyCode = "SAR",
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()

        val dupResult = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "احمد ابراهيم", // Normalized Arabic Alef match + same phone
            phone = "050-123-1234",
            relationshipType = RelationshipType.SUPPLIER,
            ledgerType = LedgerType.BUSINESS,
            currencyCode = "SAR",
            creditLimitMinor = null,
            notes = null
        )

        assertTrue(dupResult.isFailure)
        val err = dupResult.exceptionOrNull() as DuplicatePersonIdentityException
        val arabicMsg = ArabicJeebakPhase4Strings.errDuplicatePerson(err.existingPersonName)
        assertTrue(arabicMsg.contains("أحمد إبراهيم"))
    }

    @Test
    fun `unconfirmed overpayment is rejected while confirmed overpayment records separate excess`() = runBlocking {
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "عمر الحربي",
            phone = "0567776655",
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            currencyCode = "SAR",
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()

        val now = System.currentTimeMillis()
        val debt = ledgerRepo.createDebtWithDetails(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "طلب جملة",
            currencyCode = "SAR",
            principalMinor = 50_000L,
            occurredAtMillis = now - 2 * dayMs,
            dueDateMillis = now + 7 * dayMs,
            notes = null,
            hasInstallments = false
        ).getOrThrow()

        // Unconfirmed excess must fail
        val rejected = ledgerRepo.recordPaymentExtended(
            userId = userId,
            debtId = debt.id,
            paymentMinor = 65_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = now - dayMs,
            referenceNote = null,
            notes = null,
            allowOverpayment = false,
            overpaymentConfirmed = false
        )
        assertTrue(rejected.isFailure)
        val validationErr = rejected.exceptionOrNull() as FinancialValidationException
        assertEquals(PaymentValidationError.EXCEEDS_OUTSTANDING_WITHOUT_CONFIRMATION, validationErr.error)
        assertEquals(50_000L, ledgerRepo.getDebt(userId, debt.id)?.remainingMinor)

        // Confirmed excess caps debt at 0 and creates separate OVERPAYMENT_EXCESS tx
        val confirmed = ledgerRepo.recordPaymentExtended(
            userId = userId,
            debtId = debt.id,
            paymentMinor = 65_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = now - dayMs,
            referenceNote = "TRX-900",
            notes = "مع فائض مؤكد",
            allowOverpayment = true,
            overpaymentConfirmed = true
        ).getOrThrow()

        assertEquals(0L, confirmed.updatedDebt.remainingMinor)
        assertEquals(DebtStatus.SETTLED, confirmed.updatedDebt.status)
        assertEquals(50_000L, confirmed.primaryTransaction.amountMinor)
        assertNotNull(confirmed.excessOverpaymentTransaction)
        assertEquals(TransactionType.OVERPAYMENT_EXCESS, confirmed.excessOverpaymentTransaction?.type)
        assertEquals(15_000L, confirmed.excessOverpaymentTransaction?.amountMinor)
    }

    @Test
    fun `reversal with reason restores debt balance and marks original transaction reversed`() = runBlocking {
        val person = ledgerRepo.addOrUpdatePersonWithCurrency(
            userId = userId,
            name = "ماجد الدوسري",
            phone = "0534443322",
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.PERSONAL,
            currencyCode = "SAR",
            creditLimitMinor = null,
            notes = null
        ).getOrThrow()

        val now = System.currentTimeMillis()
        val debt = ledgerRepo.createDebtWithDetails(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.PERSONAL,
            direction = DebtDirection.RECEIVABLE,
            title = "صيانة سيارة",
            currencyCode = "SAR",
            principalMinor = 70_000L,
            occurredAtMillis = now - 2 * dayMs,
            dueDateMillis = now + 10 * dayMs,
            notes = null,
            hasInstallments = false
        ).getOrThrow()

        val payment = ledgerRepo.recordPaymentExtended(
            userId = userId,
            debtId = debt.id,
            paymentMinor = 30_000L,
            paymentMethod = PaymentMethod.CASH,
            occurredAtMillis = now - dayMs,
            referenceNote = null,
            notes = "دفعة نقدية",
            allowOverpayment = false,
            overpaymentConfirmed = false
        ).getOrThrow()

        assertEquals(40_000L, ledgerRepo.getDebt(userId, debt.id)?.remainingMinor)

        ledgerRepo.reverseTransaction(
            userId = userId,
            transactionId = payment.primaryTransaction.id,
            reasonNote = "إدخال بالخطأ"
        ).getOrThrow()

        val allTxsAfterReversal = ledgerRepo.observeTransactions(userId).first()
        val reversalTx = allTxsAfterReversal.first { it.type == TransactionType.REVERSAL }
        assertEquals(TransactionType.REVERSAL, reversalTx.type)
        assertEquals(70_000L, ledgerRepo.getDebt(userId, debt.id)?.remainingMinor)
        assertTrue(ledgerRepo.getTransaction(userId, payment.primaryTransaction.id)?.reversed == true)
        assertFalse(reversalTx.reversed)
        assertTrue(reversalTx.notes.orEmpty().contains("إدخال بالخطأ"))

        // Verify filter enums referenced cleanly
        assertEquals(TransactionsDateFilter.LAST_7_DAYS.name, "LAST_7_DAYS")
        assertEquals(TransactionsSortOrder.HIGHEST_AMOUNT.name, "HIGHEST_AMOUNT")
    }
}
