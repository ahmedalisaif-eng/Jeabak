package com.example.data.finance

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.AuditLogEntity
import com.example.data.local.DebtEntity
import com.example.data.local.ExpenseRecordEntity
import com.example.data.local.IncomeRecordEntity
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.PaymentEntity
import com.example.data.local.SettlementEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.toEntity
import com.example.domain.finance.AdjustmentKind
import com.example.domain.finance.CorrectionAuditTrail
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.DuplicateTransactionException
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.FinancialDomainEngine
import com.example.domain.finance.FinancialValidationException
import com.example.domain.finance.InternalTransferResult
import com.example.domain.finance.PaymentValidationError
import com.example.domain.finance.PaymentValidationRequest
import com.example.domain.finance.PaymentValidationResult
import com.example.domain.model.AuditAction
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.ExpenseRecordItem
import com.example.domain.model.IncomeRecordItem
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PaymentRecord
import com.example.domain.model.SettlementKind
import com.example.domain.model.SettlementRecord
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class PaymentExecutionResult(
    val updatedDebt: DebtItem,
    val primaryTransaction: TransactionItem,
    val paymentRecord: PaymentRecord?,
    val settlementRecord: SettlementRecord?,
    val excessOverpaymentTransaction: TransactionItem?
)

data class ReversalExecutionResult(
    val updatedDebt: DebtItem,
    val originalTransaction: TransactionItem,
    val correctingTransaction: TransactionItem,
    val auditTrail: CorrectionAuditTrail
)

/**
 * Transactional Room executor for the JEEBAK Financial Domain Engine.
 * Every mutation executes inside an atomic `db.withTransaction { ... }` block with
 * automatic rollback on failure, duplicate idempotency blocking, strict validation,
 * and an immutable AuditLog trail.
 */
class FinancialLedgerService(
    private val db: AppDatabase
) {
    private val coreDao = db.coreReferenceDao()
    private val ledgerDao = db.ledgerDao()
    private val planningDao = db.planningDao()

    private suspend fun ensureDefaultLedger(userId: String, type: LedgerType, currencyCode: String): String {
        val code = currencyCode.trim().uppercase()
        if (coreDao.getCurrency(code) == null) {
            coreDao.upsertCurrencies(CurrencyMath.defaultCurrencies().map { it.toEntity() })
        }
        val ledgerId = LedgerIds.defaultLedgerId(userId, type)
        if (coreDao.getLedgerById(userId, ledgerId) == null) {
            val now = System.currentTimeMillis()
            coreDao.upsertLedger(
                LedgerEntity(
                    id = ledgerId,
                    userId = userId,
                    name = if (type == LedgerType.PERSONAL) "Personal Ledger" else "Business Ledger",
                    type = type.name,
                    defaultCurrencyCode = code,
                    demoLedger = false,
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        }
        return ledgerId
    }

    suspend fun createDebt(
        userId: String,
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        currencyCode: String,
        principalMinor: Long,
        occurredAtMillis: Long,
        dueDateMillis: Long?,
        notes: String?,
        idempotencyKey: String = newId("idem_debt"),
        nowMillis: Long = System.currentTimeMillis(),
        beforeCommitHook: (suspend () -> Unit)? = null
    ): Result<Pair<DebtItem, TransactionItem>> = runCatchingEngine {
        val cleanTitle = title.trim()
        val code = currencyCode.trim().uppercase()
        if (cleanTitle.isEmpty()) {
            throw FinancialValidationException(PaymentValidationError.MISSING_REASON, "Debt title is required")
        }
        if (principalMinor <= 0L) {
            throw FinancialValidationException(
                if (principalMinor < 0L) PaymentValidationError.NEGATIVE_AMOUNT else PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT,
                "Debt principal must be strictly positive"
            )
        }
        if (!FinancialDomainEngine.validateCurrencyCode(code)) {
            throw FinancialValidationException(PaymentValidationError.INVALID_CURRENCY, "Unsupported currency: $code")
        }
        FinancialDomainEngine.validateOccurredDate(occurredAtMillis, nowMillis)?.let { err ->
            throw FinancialValidationException(err, "Invalid debt date: $err")
        }

        db.withTransaction {
            val existingByKey = ledgerDao.getTransactionByIdempotencyKey(idempotencyKey)
            if (existingByKey != null) {
                throw DuplicateTransactionException(idempotencyKey, existingByKey.id)
            }
            val person = ledgerDao.getPersonById(userId, personId)
                ?: throw IllegalStateException("Person not found: $personId")
            val currency = coreDao.getCurrency(code)
                ?: throw FinancialValidationException(PaymentValidationError.INVALID_CURRENCY, "Currency missing: $code")
            val ledgerId = person.ledgerId.ifBlank { ensureDefaultLedger(userId, ledgerType, code) }

            val debtId = newId("d")
            val txId = newId("t")
            val status = FinancialCalculator.computeDebtStatus(principalMinor, principalMinor, dueDateMillis, nowMillis)
            val debtEntity = DebtEntity(
                id = debtId,
                userId = userId,
                ledgerId = ledgerId,
                ledgerType = ledgerType.name,
                personId = personId,
                direction = direction.name,
                currencyCode = code,
                currencyPrecision = currency.minorUnitDigits,
                title = cleanTitle.take(140),
                principalMinor = principalMinor,
                remainingMinor = principalMinor,
                status = status.name,
                dueDateMillis = dueDateMillis,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                hasInstallments = false,
                demoData = person.demoData,
                createdAtMillis = occurredAtMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val txEntity = TransactionEntity(
                id = txId,
                userId = userId,
                ledgerId = ledgerId,
                ledgerType = ledgerType.name,
                personId = personId,
                debtId = debtId,
                type = TransactionType.DEBT_CREATED.name,
                currencyCode = code,
                currencyPrecision = currency.minorUnitDigits,
                amountMinor = principalMinor,
                paymentMethod = PaymentMethod.OTHER.name,
                balanceAfterMinor = principalMinor,
                referenceCode = newRefCode(),
                idempotencyKey = idempotencyKey,
                notes = cleanTitle.take(500),
                occurredAtMillis = occurredAtMillis,
                reversed = false,
                demoData = person.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            ledgerDao.createDebtWithTransaction(debtEntity, txEntity)
            insertAudit(
                userId = userId,
                ledgerId = ledgerId,
                entityType = "DEBT",
                entityId = debtId,
                action = AuditAction.CREATE,
                summary = "DEBT_CREATED ref=${txEntity.referenceCode} dir=${direction.name} $code $principalMinor",
                timestampMillis = nowMillis,
                demoData = person.demoData
            )
            beforeCommitHook?.invoke()
            debtEntity.toDomain() to txEntity.toDomain()
        }
    }

    suspend fun increaseDebt(
        userId: String,
        debtId: String,
        increaseMinor: Long,
        currencyCode: String,
        reason: String,
        occurredAtMillis: Long,
        idempotencyKey: String = newId("idem_inc"),
        nowMillis: Long = System.currentTimeMillis(),
        beforeCommitHook: (suspend () -> Unit)? = null
    ): Result<Pair<DebtItem, TransactionItem>> = runCatchingEngine {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            throw FinancialValidationException(PaymentValidationError.MISSING_REASON, "Reason is required for debt increase")
        }
        if (increaseMinor <= 0L) {
            throw FinancialValidationException(
                if (increaseMinor < 0L) PaymentValidationError.NEGATIVE_AMOUNT else PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT,
                "Debt increase must be strictly positive"
            )
        }
        FinancialDomainEngine.validateOccurredDate(occurredAtMillis, nowMillis)?.let { err ->
            throw FinancialValidationException(err, "Invalid increase date: $err")
        }

        db.withTransaction {
            ledgerDao.getTransactionByIdempotencyKey(idempotencyKey)?.let {
                throw DuplicateTransactionException(idempotencyKey, it.id)
            }
            val current = ledgerDao.getDebtById(userId, debtId)
                ?: throw IllegalStateException("Debt not found: $debtId")
            CurrencyMath.assertSameCurrency(current.currencyCode, currencyCode)

            val newPrincipal = current.principalMinor + increaseMinor
            val newRemaining = current.remainingMinor + increaseMinor
            val newStatus = FinancialCalculator.computeDebtStatus(newPrincipal, newRemaining, current.dueDateMillis, nowMillis)
            val updatedDebt = current.copy(
                principalMinor = newPrincipal,
                remainingMinor = newRemaining,
                status = newStatus.name,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val tx = TransactionEntity(
                id = newId("t"),
                userId = userId,
                ledgerId = current.ledgerId,
                ledgerType = current.ledgerType,
                personId = current.personId,
                debtId = current.id,
                type = TransactionType.DEBT_INCREASE.name,
                currencyCode = current.currencyCode,
                currencyPrecision = current.currencyPrecision,
                amountMinor = increaseMinor,
                paymentMethod = PaymentMethod.OTHER.name,
                balanceAfterMinor = newRemaining,
                referenceCode = newRefCode(),
                idempotencyKey = idempotencyKey,
                notes = cleanReason.take(500),
                occurredAtMillis = occurredAtMillis,
                reversed = false,
                demoData = current.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            ledgerDao.updateDebt(updatedDebt)
            ledgerDao.insertTransactionStrict(tx)
            insertAudit(
                userId = userId,
                ledgerId = current.ledgerId,
                entityType = "DEBT",
                entityId = current.id,
                action = AuditAction.UPDATE,
                summary = "DEBT_INCREASE ref=${tx.referenceCode} +${current.currencyCode} $increaseMinor reason=$cleanReason",
                timestampMillis = nowMillis,
                demoData = current.demoData
            )
            beforeCommitHook?.invoke()
            updatedDebt.toDomain() to tx.toDomain()
        }
    }

    suspend fun recordPayment(
        userId: String,
        debtId: String,
        amountMinor: Long,
        currencyCode: String,
        paymentMethod: PaymentMethod,
        occurredAtMillis: Long,
        notes: String?,
        idempotencyKey: String = newId("idem_pay"),
        allowOverpayment: Boolean = false,
        overpaymentConfirmed: Boolean = false,
        allowZeroWithJustification: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
        beforeCommitHook: (suspend () -> Unit)? = null
    ): Result<PaymentExecutionResult> = runCatchingEngine {
        db.withTransaction {
            ledgerDao.getTransactionByIdempotencyKey(idempotencyKey)?.let {
                throw DuplicateTransactionException(idempotencyKey, it.id)
            }
            val current = ledgerDao.getDebtById(userId, debtId)
                ?: throw IllegalStateException("Debt not found: $debtId")

            val validation = FinancialDomainEngine.validatePayment(
                PaymentValidationRequest(
                    debtId = current.id,
                    debtCurrencyCode = current.currencyCode,
                    debtCreatedAtMillis = current.createdAtMillis,
                    outstandingMinor = current.remainingMinor,
                    paymentCurrencyCode = currencyCode,
                    paymentAmountMinor = amountMinor,
                    occurredAtMillis = occurredAtMillis,
                    nowMillis = nowMillis,
                    idempotencyKey = idempotencyKey,
                    allowOverpayment = allowOverpayment,
                    overpaymentConfirmed = overpaymentConfirmed,
                    allowZeroWithJustification = allowZeroWithJustification,
                    justificationReason = notes
                )
            )
            if (validation is PaymentValidationResult.Invalid) {
                throw FinancialValidationException(validation.error, validation.detail)
            }
            val valid = validation as PaymentValidationResult.Valid
            val applied = valid.appliedToDebtMinor
            val excess = valid.excessOverpaymentMinor
            val remainingAfter = valid.remainingAfterMinor

            val newStatus = FinancialCalculator.computeDebtStatus(
                principalMinor = current.principalMinor,
                remainingMinor = remainingAfter,
                dueDateMillis = current.dueDateMillis,
                nowMillis = nowMillis
            )
            val updatedDebt = current.copy(
                remainingMinor = remainingAfter,
                status = newStatus.name,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val txType = when {
                valid.isFullSettlement -> TransactionType.SETTLEMENT
                DebtDirection.fromRaw(current.direction) == DebtDirection.RECEIVABLE -> TransactionType.PAYMENT_RECEIVED
                else -> TransactionType.PAYMENT_MADE
            }
            val txId = newId("t")
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val primaryTx = TransactionEntity(
                id = txId,
                userId = userId,
                ledgerId = current.ledgerId,
                ledgerType = current.ledgerType,
                personId = current.personId,
                debtId = current.id,
                type = txType.name,
                currencyCode = current.currencyCode,
                currencyPrecision = current.currencyPrecision,
                amountMinor = applied,
                paymentMethod = paymentMethod.name,
                balanceAfterMinor = remainingAfter,
                referenceCode = newRefCode(),
                idempotencyKey = idempotencyKey,
                notes = cleanNotes,
                occurredAtMillis = occurredAtMillis,
                reversed = false,
                demoData = current.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val paymentEntity = if (applied > 0L) {
                PaymentEntity(
                    id = newId("pay"),
                    userId = userId,
                    ledgerId = current.ledgerId,
                    debtId = current.id,
                    personId = current.personId,
                    transactionId = txId,
                    currencyCode = current.currencyCode,
                    currencyPrecision = current.currencyPrecision,
                    amountMinor = applied,
                    paymentMethod = paymentMethod.name,
                    paidAtMillis = occurredAtMillis,
                    notes = cleanNotes,
                    reversed = false,
                    demoData = current.demoData,
                    createdAtMillis = nowMillis,
                    updatedAtMillis = nowMillis,
                    syncStatus = SyncStatus.PENDING.name
                )
            } else null
            val settlementEntity = if (valid.isFullSettlement) {
                SettlementEntity(
                    id = newId("stl"),
                    userId = userId,
                    ledgerId = current.ledgerId,
                    debtId = current.id,
                    personId = current.personId,
                    transactionId = txId,
                    currencyCode = current.currencyCode,
                    currencyPrecision = current.currencyPrecision,
                    kind = SettlementKind.FULL_PAYMENT.name,
                    settledAmountMinor = applied,
                    waivedAmountMinor = 0L,
                    settledAtMillis = occurredAtMillis,
                    notes = cleanNotes,
                    demoData = current.demoData,
                    createdAtMillis = nowMillis,
                    updatedAtMillis = nowMillis,
                    syncStatus = SyncStatus.PENDING.name
                )
            } else null

            ledgerDao.applyPaymentAtomically(
                updatedDebt = updatedDebt,
                paymentTx = primaryTx,
                paymentRecord = paymentEntity,
                settlementRecord = settlementEntity
            )

            // Record confirmed overpayment excess as a SEPARATE ledger entry (debt never goes negative!)
            val excessTx = if (excess > 0L) {
                TransactionEntity(
                    id = newId("t"),
                    userId = userId,
                    ledgerId = current.ledgerId,
                    ledgerType = current.ledgerType,
                    personId = current.personId,
                    debtId = current.id,
                    type = TransactionType.OVERPAYMENT_EXCESS.name,
                    currencyCode = current.currencyCode,
                    currencyPrecision = current.currencyPrecision,
                    amountMinor = excess,
                    paymentMethod = paymentMethod.name,
                    balanceAfterMinor = 0L,
                    referenceCode = newRefCode(),
                    idempotencyKey = "${idempotencyKey}_excess",
                    notes = "Confirmed overpayment excess from ref=${primaryTx.referenceCode}" +
                        (cleanNotes?.let { " | $it" } ?: ""),
                    occurredAtMillis = occurredAtMillis,
                    reversed = false,
                    demoData = current.demoData,
                    createdAtMillis = nowMillis,
                    updatedAtMillis = nowMillis,
                    syncStatus = SyncStatus.PENDING.name
                ).also { ledgerDao.insertTransactionStrict(it) }
            } else null

            insertAudit(
                userId = userId,
                ledgerId = current.ledgerId,
                entityType = "PAYMENT",
                entityId = primaryTx.id,
                action = if (valid.isFullSettlement) AuditAction.SETTLE else AuditAction.CREATE,
                summary = "${txType.name} ref=${primaryTx.referenceCode} applied=$applied excess=$excess (${current.currencyCode})",
                timestampMillis = nowMillis,
                demoData = current.demoData
            )

            beforeCommitHook?.invoke()

            PaymentExecutionResult(
                updatedDebt = updatedDebt.toDomain(),
                primaryTransaction = primaryTx.toDomain(),
                paymentRecord = paymentEntity?.toDomain(),
                settlementRecord = settlementEntity?.toDomain(),
                excessOverpaymentTransaction = excessTx?.toDomain()
            )
        }
    }

    suspend fun recordAdjustment(
        userId: String,
        debtId: String,
        kind: AdjustmentKind,
        amountMinor: Long,
        currencyCode: String,
        reason: String,
        occurredAtMillis: Long,
        idempotencyKey: String = newId("idem_adj"),
        nowMillis: Long = System.currentTimeMillis(),
        beforeCommitHook: (suspend () -> Unit)? = null
    ): Result<Pair<DebtItem, TransactionItem>> = runCatchingEngine {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            throw FinancialValidationException(PaymentValidationError.MISSING_REASON, "Adjustment requires an explicit reason")
        }
        if (amountMinor <= 0L) {
            throw FinancialValidationException(
                if (amountMinor < 0L) PaymentValidationError.NEGATIVE_AMOUNT else PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT,
                "Adjustment amount must be strictly positive"
            )
        }
        FinancialDomainEngine.validateOccurredDate(occurredAtMillis, nowMillis)?.let { err ->
            throw FinancialValidationException(err, "Invalid adjustment date: $err")
        }

        db.withTransaction {
            ledgerDao.getTransactionByIdempotencyKey(idempotencyKey)?.let {
                throw DuplicateTransactionException(idempotencyKey, it.id)
            }
            val current = ledgerDao.getDebtById(userId, debtId)
                ?: throw IllegalStateException("Debt not found: $debtId")
            CurrencyMath.assertSameCurrency(current.currencyCode, currencyCode)

            val (newPrincipal, newRemaining, txType) = when (kind) {
                AdjustmentKind.INCREASE -> Triple(
                    current.principalMinor + amountMinor,
                    current.remainingMinor + amountMinor,
                    TransactionType.ADJUSTMENT_INCREASE
                )
                AdjustmentKind.REDUCTION -> {
                    if (amountMinor > current.remainingMinor) {
                        throw FinancialValidationException(
                            PaymentValidationError.EXCEEDS_OUTSTANDING_WITHOUT_CONFIRMATION,
                            "Adjustment reduction cannot exceed remaining balance"
                        )
                    }
                    Triple(
                        current.principalMinor,
                        current.remainingMinor - amountMinor,
                        TransactionType.ADJUSTMENT_REDUCTION
                    )
                }
            }
            val newStatus = FinancialCalculator.computeDebtStatus(newPrincipal, newRemaining, current.dueDateMillis, nowMillis)
            val updatedDebt = current.copy(
                principalMinor = newPrincipal,
                remainingMinor = newRemaining,
                status = newStatus.name,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val tx = TransactionEntity(
                id = newId("t"),
                userId = userId,
                ledgerId = current.ledgerId,
                ledgerType = current.ledgerType,
                personId = current.personId,
                debtId = current.id,
                type = txType.name,
                currencyCode = current.currencyCode,
                currencyPrecision = current.currencyPrecision,
                amountMinor = amountMinor,
                paymentMethod = PaymentMethod.OTHER.name,
                balanceAfterMinor = newRemaining,
                referenceCode = newRefCode(),
                idempotencyKey = idempotencyKey,
                notes = cleanReason.take(500),
                occurredAtMillis = occurredAtMillis,
                reversed = false,
                demoData = current.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            ledgerDao.updateDebt(updatedDebt)
            ledgerDao.insertTransactionStrict(tx)
            insertAudit(
                userId = userId,
                ledgerId = current.ledgerId,
                entityType = "ADJUSTMENT",
                entityId = tx.id,
                action = AuditAction.UPDATE,
                summary = "${txType.name} ref=${tx.referenceCode} amount=$amountMinor (${current.currencyCode}) reason=$cleanReason",
                timestampMillis = nowMillis,
                demoData = current.demoData
            )
            beforeCommitHook?.invoke()
            updatedDebt.toDomain() to tx.toDomain()
        }
    }

    suspend fun reverseTransaction(
        userId: String,
        transactionId: String,
        reason: String,
        nowMillis: Long = System.currentTimeMillis(),
        beforeCommitHook: (suspend () -> Unit)? = null
    ): Result<ReversalExecutionResult> = runCatchingEngine {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            throw FinancialValidationException(PaymentValidationError.MISSING_REASON, "Reversal requires a reason")
        }

        db.withTransaction {
            val original = ledgerDao.getTransactionById(userId, transactionId)
                ?: throw IllegalStateException("Transaction not found: $transactionId")
            val idempotencyKey = "rev_${original.id}"
            ledgerDao.getTransactionByIdempotencyKey(idempotencyKey)?.let {
                throw DuplicateTransactionException(idempotencyKey, it.id)
            }
            if (original.reversed || original.type == TransactionType.REVERSAL.name) {
                throw IllegalStateException("Transaction is already reversed or is itself a reversal entry")
            }
            val debt = ledgerDao.getDebtById(userId, original.debtId)
                ?: throw IllegalStateException("Linked debt not found: ${original.debtId}")

            val origDomain = original.toDomain()
            val debtDomain = debt.toDomain()
            val outcome = FinancialCalculator.computeReversalOutcome(debtDomain, origDomain, nowMillis)
            val correctingTxId = newId("t")
            val correctingRef = newRefCode()
            val trail = FinancialDomainEngine.buildCorrectionAuditTrail(
                originalTx = origDomain,
                correctingTxId = correctingTxId,
                correctingReferenceCode = correctingRef,
                reason = cleanReason,
                timestampMillis = nowMillis,
                userId = userId
            )

            val updatedDebt = debt.copy(
                remainingMinor = outcome.newRemainingMinor,
                status = outcome.newStatus.name,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val markedOriginal = original.copy(
                reversed = true,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val correctingTx = TransactionEntity(
                id = correctingTxId,
                userId = userId,
                ledgerId = original.ledgerId,
                ledgerType = original.ledgerType,
                personId = original.personId,
                debtId = original.debtId,
                type = TransactionType.REVERSAL.name,
                currencyCode = original.currencyCode,
                currencyPrecision = original.currencyPrecision,
                amountMinor = original.amountMinor,
                paymentMethod = original.paymentMethod,
                balanceAfterMinor = outcome.newRemainingMinor,
                referenceCode = correctingRef,
                idempotencyKey = idempotencyKey,
                notes = trail.toImmutableSummary().take(500),
                occurredAtMillis = nowMillis,
                reversed = false,
                demoData = original.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )

            ledgerDao.reverseTransactionAtomically(updatedDebt, markedOriginal, correctingTx)
            insertAudit(
                userId = userId,
                ledgerId = original.ledgerId,
                entityType = "TRANSACTION",
                entityId = original.id,
                action = AuditAction.REVERSE,
                summary = trail.toImmutableSummary(),
                timestampMillis = nowMillis,
                demoData = original.demoData
            )
            beforeCommitHook?.invoke()

            ReversalExecutionResult(
                updatedDebt = updatedDebt.toDomain(),
                originalTransaction = markedOriginal.toDomain(),
                correctingTransaction = correctingTx.toDomain(),
                auditTrail = trail
            )
        }
    }

    suspend fun recordIncome(
        userId: String,
        ledgerId: String,
        sourceName: String,
        category: String,
        currencyCode: String,
        amountMinor: Long,
        receivedAtMillis: Long,
        notes: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<IncomeRecordItem> = runCatchingEngine {
        val code = currencyCode.trim().uppercase()
        if (amountMinor <= 0L) {
            throw FinancialValidationException(PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT, "Income must be positive")
        }
        FinancialDomainEngine.validateOccurredDate(receivedAtMillis, nowMillis)?.let {
            throw FinancialValidationException(it, "Invalid income date")
        }
        db.withTransaction {
            val ledger = coreDao.getLedgerById(userId, ledgerId) ?: throw IllegalStateException("Ledger not found")
            val currency = coreDao.getCurrency(code)
                ?: throw FinancialValidationException(PaymentValidationError.INVALID_CURRENCY, "Unknown currency: $code")
            val entity = IncomeRecordEntity(
                id = newId("inc"),
                userId = userId,
                ledgerId = ledgerId,
                sourceName = sourceName.trim().take(120),
                category = category.trim().ifBlank { "INCOME" }.take(60),
                currencyCode = code,
                currencyPrecision = currency.minorUnitDigits,
                amountMinor = amountMinor,
                receivedAtMillis = receivedAtMillis,
                recurring = false,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                demoData = ledger.demoLedger,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            planningDao.upsertIncome(entity)
            insertAudit(userId, ledgerId, "INCOME", entity.id, AuditAction.CREATE, "INCOME $code $amountMinor", nowMillis, ledger.demoLedger)
            entity.toDomain()
        }
    }

    suspend fun recordExpense(
        userId: String,
        ledgerId: String,
        title: String,
        category: String,
        currencyCode: String,
        amountMinor: Long,
        paymentMethod: PaymentMethod,
        spentAtMillis: Long,
        notes: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<ExpenseRecordItem> = runCatchingEngine {
        val code = currencyCode.trim().uppercase()
        if (amountMinor <= 0L) {
            throw FinancialValidationException(PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT, "Expense must be positive")
        }
        FinancialDomainEngine.validateOccurredDate(spentAtMillis, nowMillis)?.let {
            throw FinancialValidationException(it, "Invalid expense date")
        }
        db.withTransaction {
            val ledger = coreDao.getLedgerById(userId, ledgerId) ?: throw IllegalStateException("Ledger not found")
            val currency = coreDao.getCurrency(code)
                ?: throw FinancialValidationException(PaymentValidationError.INVALID_CURRENCY, "Unknown currency: $code")
            val entity = ExpenseRecordEntity(
                id = newId("exp"),
                userId = userId,
                ledgerId = ledgerId,
                title = title.trim().take(120),
                category = category.trim().ifBlank { "EXPENSE" }.take(60),
                currencyCode = code,
                currencyPrecision = currency.minorUnitDigits,
                amountMinor = amountMinor,
                paymentMethod = paymentMethod.name,
                spentAtMillis = spentAtMillis,
                recurring = false,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                demoData = ledger.demoLedger,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            planningDao.upsertExpense(entity)
            insertAudit(userId, ledgerId, "EXPENSE", entity.id, AuditAction.CREATE, "EXPENSE $code $amountMinor", nowMillis, ledger.demoLedger)
            entity.toDomain()
        }
    }

    suspend fun recordInternalTransfer(
        userId: String,
        sourceDebtId: String,
        targetDebtId: String,
        amountMinor: Long,
        currencyCode: String,
        occurredAtMillis: Long,
        notes: String?,
        idempotencyKey: String = newId("idem_xfer"),
        nowMillis: Long = System.currentTimeMillis()
    ): Result<InternalTransferResult> = runCatchingEngine {
        if (amountMinor <= 0L) {
            throw FinancialValidationException(PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT, "Transfer amount must be positive")
        }
        if (sourceDebtId == targetDebtId) {
            throw IllegalArgumentException("Source and destination accounts/debts must differ")
        }
        db.withTransaction {
            val src = ledgerDao.getDebtById(userId, sourceDebtId) ?: throw IllegalStateException("Source debt not found")
            val dst = ledgerDao.getDebtById(userId, targetDebtId) ?: throw IllegalStateException("Target debt not found")
            CurrencyMath.assertSameCurrency(src.currencyCode, currencyCode)
            CurrencyMath.assertSameCurrency(dst.currencyCode, currencyCode)
            val groupId = newId("xfer")
            val cleanNote = notes?.trim()?.takeIf { it.isNotEmpty() }?.let { "[$groupId] $it" } ?: "[$groupId] Internal transfer"
            val outTx = TransactionEntity(
                id = newId("t"),
                userId = userId,
                ledgerId = src.ledgerId,
                ledgerType = src.ledgerType,
                personId = src.personId,
                debtId = src.id,
                type = TransactionType.INTERNAL_TRANSFER.name,
                currencyCode = src.currencyCode,
                currencyPrecision = src.currencyPrecision,
                amountMinor = amountMinor,
                paymentMethod = PaymentMethod.OTHER.name,
                balanceAfterMinor = src.remainingMinor,
                referenceCode = newRefCode(),
                idempotencyKey = "${idempotencyKey}_out",
                notes = "OUT $cleanNote".take(500),
                occurredAtMillis = occurredAtMillis,
                reversed = false,
                demoData = src.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            val inTx = TransactionEntity(
                id = newId("t"),
                userId = userId,
                ledgerId = dst.ledgerId,
                ledgerType = dst.ledgerType,
                personId = dst.personId,
                debtId = dst.id,
                type = TransactionType.INTERNAL_TRANSFER.name,
                currencyCode = dst.currencyCode,
                currencyPrecision = dst.currencyPrecision,
                amountMinor = amountMinor,
                paymentMethod = PaymentMethod.OTHER.name,
                balanceAfterMinor = dst.remainingMinor,
                referenceCode = newRefCode(),
                idempotencyKey = "${idempotencyKey}_in",
                notes = "IN $cleanNote".take(500),
                occurredAtMillis = occurredAtMillis,
                reversed = false,
                demoData = dst.demoData,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                syncStatus = SyncStatus.PENDING.name
            )
            ledgerDao.insertTransactionStrict(outTx)
            ledgerDao.insertTransactionStrict(inTx)
            insertAudit(userId, src.ledgerId, "TRANSFER", groupId, AuditAction.CREATE, "INTERNAL_TRANSFER $groupId $currencyCode $amountMinor", nowMillis, src.demoData)
            InternalTransferResult(groupId, outTx.toDomain(), inTx.toDomain())
        }
    }

    private suspend fun insertAudit(
        userId: String,
        ledgerId: String?,
        entityType: String,
        entityId: String,
        action: AuditAction,
        summary: String,
        timestampMillis: Long,
        demoData: Boolean
    ) {
        coreDao.insertAuditLog(
            AuditLogEntity(
                id = newId("aud"),
                userId = userId,
                ledgerId = ledgerId,
                entityType = entityType,
                entityId = entityId,
                action = action.name,
                summary = summary.take(240),
                createdAtMillis = timestampMillis,
                demoData = demoData
            )
        )
    }

    private suspend inline fun <T> runCatchingEngine(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun newRefCode(): String =
        "TX-${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
}
