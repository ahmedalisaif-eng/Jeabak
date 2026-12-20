package com.example.domain.finance

import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure, stateless, presentation-independent Financial Domain Engine for JEEBAK.
 *
 * Enforces:
 * - Integer minor units (Long) + BigDecimal ONLY (Float/Double strictly prohibited)
 * - Strict currency isolation (no silent cross-currency arithmetic)
 * - Separate Receivable / Payable calculations per person and across ledgers
 * - Complete payment validation (negative, unjustified zero, overpayment split, duplicates, currency, date)
 * - Chronological historical activity including exact peak outstanding balance
 * - Immutable reversal/correction audit trail descriptors
 */
object FinancialDomainEngine {

    private val KNOWN_CURRENCY_CODES: Set<String> = CurrencyMath.defaultCurrencies().map { it.code }.toSet()

    fun validateCurrencyCode(
        currencyCode: String,
        supportedCodes: Set<String> = KNOWN_CURRENCY_CODES
    ): Boolean {
        val clean = currencyCode.trim().uppercase()
        return clean.length in 3..5 && clean in supportedCodes
    }

    fun validateOccurredDate(
        occurredAtMillis: Long,
        nowMillis: Long,
        debtCreatedAtMillis: Long? = null,
        maxFutureSkewMillis: Long = 86_400_000L,
        strictChronology: Boolean = false
    ): PaymentValidationError? {
        if (occurredAtMillis <= 0L) return PaymentValidationError.INVALID_DATE
        if (occurredAtMillis > nowMillis + maxFutureSkewMillis) {
            return PaymentValidationError.FUTURE_DATE_OUT_OF_RANGE
        }
        if (strictChronology && debtCreatedAtMillis != null && occurredAtMillis < debtCreatedAtMillis) {
            return PaymentValidationError.PREDATES_DEBT_CREATION
        }
        return null
    }

    /**
     * Validates a payment request against every accounting safeguard.
     * Overpayments are blocked by default; when explicitly enabled AND confirmed,
     * the payment is split into appliedToDebtMinor and excessOverpaymentMinor so the
     * debt balance never silently goes negative.
     */
    fun validatePayment(
        request: PaymentValidationRequest,
        supportedCurrencyCodes: Set<String> = KNOWN_CURRENCY_CODES
    ): PaymentValidationResult {
        if (request.idempotencyKey.isNotBlank() && request.idempotencyKey in request.existingIdempotencyKeys) {
            return PaymentValidationResult.Invalid(
                PaymentValidationError.DUPLICATE_SUBMISSION,
                "Duplicate submission blocked for key ${request.idempotencyKey}"
            )
        }
        if (!validateCurrencyCode(request.debtCurrencyCode, supportedCurrencyCodes) ||
            !validateCurrencyCode(request.paymentCurrencyCode, supportedCurrencyCodes)
        ) {
            return PaymentValidationResult.Invalid(
                PaymentValidationError.INVALID_CURRENCY,
                "Invalid or unsupported currency code"
            )
        }
        if (!request.debtCurrencyCode.equals(request.paymentCurrencyCode, ignoreCase = true)) {
            return PaymentValidationResult.Invalid(
                PaymentValidationError.CURRENCY_MISMATCH,
                "Payment currency ${request.paymentCurrencyCode} does not match debt currency ${request.debtCurrencyCode}"
            )
        }
        val dateErr = validateOccurredDate(
            occurredAtMillis = request.occurredAtMillis,
            nowMillis = request.nowMillis,
            debtCreatedAtMillis = request.debtCreatedAtMillis,
            maxFutureSkewMillis = request.maxFutureSkewMillis,
            strictChronology = request.strictChronology
        )
        if (dateErr != null) {
            return PaymentValidationResult.Invalid(dateErr, "Payment date rejected: $dateErr")
        }
        if (request.paymentAmountMinor < 0L) {
            return PaymentValidationResult.Invalid(
                PaymentValidationError.NEGATIVE_AMOUNT,
                "Negative payment amount is not allowed"
            )
        }
        if (request.paymentAmountMinor == 0L) {
            val hasJustification = request.allowZeroWithJustification && !request.justificationReason.isNullOrBlank()
            if (!hasJustification) {
                return PaymentValidationResult.Invalid(
                    PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT,
                    "Zero-amount payment requires explicit justification"
                )
            }
            return PaymentValidationResult.Valid(
                appliedToDebtMinor = 0L,
                excessOverpaymentMinor = 0L,
                remainingAfterMinor = request.outstandingMinor,
                isFullSettlement = false,
                overpaymentSplit = null
            )
        }
        if (request.outstandingMinor <= 0L) {
            return PaymentValidationResult.Invalid(
                PaymentValidationError.DEBT_ALREADY_SETTLED,
                "Debt is already settled"
            )
        }
        if (request.paymentAmountMinor > request.outstandingMinor) {
            val explicitlyApproved = request.allowOverpayment && request.overpaymentConfirmed
            if (!explicitlyApproved) {
                return PaymentValidationResult.Invalid(
                    PaymentValidationError.EXCEEDS_OUTSTANDING_WITHOUT_CONFIRMATION,
                    "Payment exceeds outstanding balance and overpayment was not explicitly confirmed"
                )
            }
            val applied = request.outstandingMinor
            val excess = request.paymentAmountMinor - applied
            return PaymentValidationResult.Valid(
                appliedToDebtMinor = applied,
                excessOverpaymentMinor = excess,
                remainingAfterMinor = 0L,
                isFullSettlement = true,
                overpaymentSplit = OverpaymentSplit(
                    appliedToDebtMinor = applied,
                    excessOverpaymentMinor = excess
                )
            )
        }
        val remainingAfter = request.outstandingMinor - request.paymentAmountMinor
        return PaymentValidationResult.Valid(
            appliedToDebtMinor = request.paymentAmountMinor,
            excessOverpaymentMinor = 0L,
            remainingAfterMinor = remainingAfter,
            isFullSettlement = remainingAfter == 0L,
            overpaymentSplit = null
        )
    }

    /**
     * Reconstructs exact debt balance components directly from immutable transaction history.
     * Reversed transactions are ignored from active totals because they were cancelled,
     * while still counted in reversedTransactionCount for audit visibility.
     */
    fun computeDebtBreakdown(
        debt: DebtItem,
        transactions: List<TransactionItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): DebtBalanceBreakdown {
        val debtTxs = transactions
            .filter { it.debtId == debt.id }
            .sortedWith(compareBy({ it.occurredAtMillis }, { it.createdAtMillis }, { it.id }))

        var original = 0L
        var increases = 0L
        var payments = 0L
        var reductions = 0L
        var overpayments = 0L
        var running = 0L
        var peak = 0L
        var reversedCount = 0

        for (tx in debtTxs) {
            CurrencyMath.assertSameCurrency(debt.currencyCode, tx.currencyCode)
            if (tx.reversed) {
                reversedCount++
                continue
            }
            when (tx.type) {
                TransactionType.DEBT_CREATED -> {
                    original += tx.amountMinor
                    running += tx.amountMinor
                }
                TransactionType.DEBT_INCREASE,
                TransactionType.ADJUSTMENT_INCREASE -> {
                    increases += tx.amountMinor
                    running += tx.amountMinor
                }
                TransactionType.PAYMENT_RECEIVED,
                TransactionType.PAYMENT_MADE -> {
                    payments += tx.amountMinor
                    running = (running - tx.amountMinor).coerceAtLeast(0L)
                }
                TransactionType.SETTLEMENT -> {
                    payments += tx.amountMinor
                    running = (running - tx.amountMinor).coerceAtLeast(0L)
                }
                TransactionType.ADJUSTMENT_REDUCTION -> {
                    reductions += tx.amountMinor
                    running = (running - tx.amountMinor).coerceAtLeast(0L)
                }
                TransactionType.OVERPAYMENT_EXCESS -> {
                    overpayments += tx.amountMinor
                }
                TransactionType.REVERSAL,
                TransactionType.INCOME,
                TransactionType.EXPENSE,
                TransactionType.INTERNAL_TRANSFER -> Unit
            }
            if (running > peak) peak = running
        }

        // If no DEBT_CREATED transaction exists yet (e.g. legacy imported debt), fall back to debt principal
        if (original == 0L) {
            original = debt.principalMinor
            if (peak < debt.principalMinor) peak = debt.principalMinor
            running = debt.remainingMinor
        }

        val effectivePrincipal = original + increases
        val outstanding = running.coerceAtLeast(0L)
        val status = FinancialCalculator.computeDebtStatus(
            principalMinor = effectivePrincipal,
            remainingMinor = outstanding,
            dueDateMillis = debt.dueDateMillis,
            nowMillis = nowMillis
        )

        return DebtBalanceBreakdown(
            debtId = debt.id,
            personId = debt.personId,
            direction = debt.direction,
            currencyCode = debt.currencyCode.uppercase(),
            currencyPrecision = debt.currencyPrecision,
            originalPrincipalMinor = original,
            approvedIncreasesMinor = increases,
            approvedPaymentsMinor = payments,
            approvedReductionsMinor = reductions,
            overpaymentExcessMinor = overpayments,
            outstandingMinor = outstanding,
            highestHistoricalOutstandingMinor = peak,
            transactionCount = debtTxs.size,
            reversedTransactionCount = reversedCount,
            status = status
        )
    }

    /**
     * Dual-direction summary for a single person within one explicit currency.
     * Receivable (owed to user) and Payable (owed by user) are ALWAYS calculated separately.
     */
    fun computeCounterpartySummary(
        person: PersonItem,
        debts: List<DebtItem>,
        transactions: List<TransactionItem>,
        currencyCode: String,
        currencyPrecision: Int = 2,
        nowMillis: Long = System.currentTimeMillis()
    ): CounterpartyBalanceBreakdown {
        val targetCurrency = currencyCode.uppercase()
        val scopedDebts = debts.filter {
            it.personId == person.id && it.currencyCode.equals(targetCurrency, ignoreCase = true)
        }
        val breakdowns = scopedDebts.map { computeDebtBreakdown(it, transactions, nowMillis) }

        var recPrincipal = 0L
        var recOutstanding = 0L
        var payPrincipal = 0L
        var payOutstanding = 0L
        var totalExcess = 0L
        var activeRec = 0
        var activePay = 0

        for (bd in breakdowns) {
            totalExcess += bd.overpaymentExcessMinor
            when (bd.direction) {
                DebtDirection.RECEIVABLE -> {
                    recPrincipal += bd.originalPrincipalMinor + bd.approvedIncreasesMinor
                    recOutstanding += bd.outstandingMinor
                    if (bd.outstandingMinor > 0L) activeRec++
                }
                DebtDirection.PAYABLE -> {
                    payPrincipal += bd.originalPrincipalMinor + bd.approvedIncreasesMinor
                    payOutstanding += bd.outstandingMinor
                    if (bd.outstandingMinor > 0L) activePay++
                }
            }
        }

        return CounterpartyBalanceBreakdown(
            personId = person.id,
            currencyCode = targetCurrency,
            currencyPrecision = currencyPrecision,
            receivablePrincipalMinor = recPrincipal,
            receivableOutstandingMinor = recOutstanding,
            payablePrincipalMinor = payPrincipal,
            payableOutstandingMinor = payOutstanding,
            netBalanceMinor = recOutstanding - payOutstanding,
            totalOverpaymentExcessMinor = totalExcess,
            activeReceivableCount = activeRec,
            activePayableCount = activePay,
            debtBreakdowns = breakdowns
        )
    }

    /**
     * Computes exact historical totals for a single currency, including the chronological
     * peak combined outstanding balance across all debts in that currency.
     * Throws CurrencyMismatchException if mixed currencies are passed directly.
     */
    fun computeHistoricalActivity(
        debts: List<DebtItem>,
        transactions: List<TransactionItem>,
        currencyCode: String,
        currencyPrecision: Int = 2
    ): HistoricalActivityMetrics {
        val targetCurrency = currencyCode.uppercase()
        for (debt in debts) {
            CurrencyMath.assertSameCurrency(targetCurrency, debt.currencyCode)
        }
        for (tx in transactions) {
            CurrencyMath.assertSameCurrency(targetCurrency, tx.currencyCode)
        }

        val debtById = debts.associateBy { it.id }
        val sortedTxs = transactions.sortedWith(
            compareBy({ it.occurredAtMillis }, { it.createdAtMillis }, { it.id })
        )

        var additions = 0L
        var payments = 0L
        var settlements = 0L
        var adjIncrease = 0L
        var adjReduction = 0L
        var overpayments = 0L
        var reversedCount = 0

        var runningRec = 0L
        var runningPay = 0L
        var peakCombined = 0L

        for (tx in sortedTxs) {
            if (tx.reversed) {
                reversedCount++
                continue
            }
            val direction = debtById[tx.debtId]?.direction
            when (tx.type) {
                TransactionType.DEBT_CREATED,
                TransactionType.DEBT_INCREASE -> {
                    additions += tx.amountMinor
                    if (direction == DebtDirection.PAYABLE) runningPay += tx.amountMinor else runningRec += tx.amountMinor
                }
                TransactionType.ADJUSTMENT_INCREASE -> {
                    additions += tx.amountMinor
                    adjIncrease += tx.amountMinor
                    if (direction == DebtDirection.PAYABLE) runningPay += tx.amountMinor else runningRec += tx.amountMinor
                }
                TransactionType.PAYMENT_RECEIVED -> {
                    payments += tx.amountMinor
                    runningRec = (runningRec - tx.amountMinor).coerceAtLeast(0L)
                }
                TransactionType.PAYMENT_MADE -> {
                    payments += tx.amountMinor
                    runningPay = (runningPay - tx.amountMinor).coerceAtLeast(0L)
                }
                TransactionType.SETTLEMENT -> {
                    settlements += tx.amountMinor
                    if (direction == DebtDirection.PAYABLE) {
                        runningPay = (runningPay - tx.amountMinor).coerceAtLeast(0L)
                    } else {
                        runningRec = (runningRec - tx.amountMinor).coerceAtLeast(0L)
                    }
                }
                TransactionType.ADJUSTMENT_REDUCTION -> {
                    adjReduction += tx.amountMinor
                    if (direction == DebtDirection.PAYABLE) {
                        runningPay = (runningPay - tx.amountMinor).coerceAtLeast(0L)
                    } else {
                        runningRec = (runningRec - tx.amountMinor).coerceAtLeast(0L)
                    }
                }
                TransactionType.OVERPAYMENT_EXCESS -> {
                    overpayments += tx.amountMinor
                }
                TransactionType.REVERSAL,
                TransactionType.INCOME,
                TransactionType.EXPENSE,
                TransactionType.INTERNAL_TRANSFER -> Unit
            }
            val combined = runningRec + runningPay
            if (combined > peakCombined) peakCombined = combined
        }

        // Fall back cleanly if debts exist without DEBT_CREATED ledger rows
        if (sortedTxs.isEmpty() && debts.isNotEmpty()) {
            runningRec = debts.filter { it.direction == DebtDirection.RECEIVABLE }.sumOf { it.remainingMinor }
            runningPay = debts.filter { it.direction == DebtDirection.PAYABLE }.sumOf { it.remainingMinor }
            additions = debts.sumOf { it.principalMinor }
            peakCombined = runningRec + runningPay
        }

        return HistoricalActivityMetrics(
            currencyCode = targetCurrency,
            currencyPrecision = currencyPrecision,
            historicalAdditionsMinor = additions,
            historicalPaymentsMinor = payments,
            historicalSettlementsMinor = settlements,
            historicalAdjustmentsIncreaseMinor = adjIncrease,
            historicalAdjustmentsReductionMinor = adjReduction,
            historicalOverpaymentExcessMinor = overpayments,
            currentReceivableOutstandingMinor = runningRec,
            currentPayableOutstandingMinor = runningPay,
            netPositionMinor = runningRec - runningPay,
            transactionCount = sortedTxs.size,
            reversedTransactionCount = reversedCount,
            highestHistoricalOutstandingMinor = peakCombined
        )
    }

    /**
     * Groups debts and transactions strictly by currencyCode so currencies are NEVER silently summed.
     */
    fun computeMultiCurrencyBalances(
        debts: List<DebtItem>,
        transactions: List<TransactionItem>,
        currenciesByCode: Map<String, CurrencyRecord> = CurrencyMath.defaultCurrencies().associateBy { it.code }
    ): MultiCurrencyBalanceSummary {
        val codes = (debts.map { it.currencyCode.uppercase() } + transactions.map { it.currencyCode.uppercase() }).toSet()
        val result = linkedMapOf<String, HistoricalActivityMetrics>()
        for (code in codes.sorted()) {
            val precision = currenciesByCode[code]?.minorUnitDigits ?: 2
            val cDebts = debts.filter { it.currencyCode.equals(code, ignoreCase = true) }
            val cTxs = transactions.filter { it.currencyCode.equals(code, ignoreCase = true) }
            result[code] = computeHistoricalActivity(cDebts, cTxs, code, precision)
        }
        return MultiCurrencyBalanceSummary(result)
    }

    fun buildCorrectionAuditTrail(
        originalTx: TransactionItem,
        correctingTxId: String,
        correctingReferenceCode: String,
        reason: String,
        timestampMillis: Long,
        userId: String
    ): CorrectionAuditTrail {
        val cleanReason = reason.trim()
        require(cleanReason.isNotEmpty()) { "Reversal/correction reason is required for audit trail" }
        return CorrectionAuditTrail(
            originalTransactionId = originalTx.id,
            originalReferenceCode = originalTx.referenceCode,
            correctingTransactionId = correctingTxId,
            correctingReferenceCode = correctingReferenceCode,
            reason = cleanReason,
            timestampMillis = timestampMillis,
            userId = userId
        )
    }

    /**
     * Exact daily spending allowance calculation using integer minor units & BigDecimal.
     */
    fun calculateDailyAllowance(
        monthlyIncomeMinor: Long,
        activePayableMinor: Long,
        emergencyReserveMinor: Long,
        daysRemaining: Int
    ): DailyAllowanceResult {
        val safeDays = daysRemaining.coerceAtLeast(1)
        val disposable = (monthlyIncomeMinor - activePayableMinor - emergencyReserveMinor).coerceAtLeast(0L)
        val daily = BigDecimal(disposable)
            .divide(BigDecimal(safeDays), 0, RoundingMode.DOWN)
            .longValueExact()
        val ratio = if (monthlyIncomeMinor > 0L) {
            FinancialCalculator.computeUtilizationPercent(emergencyReserveMinor, monthlyIncomeMinor).coerceIn(0, 100)
        } else {
            0
        }
        val exactDaily = BigDecimal(disposable)
            .divide(BigDecimal(safeDays), 4, RoundingMode.HALF_UP)
        return DailyAllowanceResult(
            disposableMinor = disposable,
            dailyAllowanceMinor = daily,
            daysRemaining = safeDays,
            reserveRatioPercent = ratio,
            formulaRate = exactDaily
        )
    }
}
