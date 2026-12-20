package com.example.domain.finance

import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.FinancialFlowDirection
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import java.math.BigDecimal

/**
 * Pure domain models and typed exceptions for the JEEBAK Financial Domain Engine.
 * Independent of Compose, Activities, ViewModels, or UI frameworks.
 * All monetary amounts are strictly integer minor units (Long) with explicit currencyCode & precision.
 */

enum class AdjustmentKind {
    INCREASE,
    REDUCTION
}

enum class PaymentValidationError {
    NEGATIVE_AMOUNT,
    UNJUSTIFIED_ZERO_AMOUNT,
    EXCEEDS_OUTSTANDING_WITHOUT_CONFIRMATION,
    DEBT_ALREADY_SETTLED,
    DUPLICATE_SUBMISSION,
    INVALID_CURRENCY,
    CURRENCY_MISMATCH,
    INVALID_DATE,
    FUTURE_DATE_OUT_OF_RANGE,
    PREDATES_DEBT_CREATION,
    MISSING_REASON
}

class FinancialValidationException(
    val error: PaymentValidationError,
    override val message: String
) : IllegalArgumentException(message)

class DuplicateTransactionException(
    val idempotencyKey: String,
    val existingTransactionId: String
) : IllegalStateException(
    "Duplicate transaction blocked for idempotencyKey=$idempotencyKey (existing tx=$existingTransactionId)."
)

/**
 * Typed domain transaction record with explicit unique ID and direction metadata.
 */
data class DomainTransactionRecord(
    val id: String,
    val referenceCode: String,
    val idempotencyKey: String,
    val userId: String,
    val ledgerId: String,
    val type: TransactionType,
    val flowDirection: FinancialFlowDirection,
    val debtDirection: DebtDirection?,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val occurredAtMillis: Long,
    val reasonOrNote: String?,
    val originalReferenceCode: String? = null,
    val reversed: Boolean = false
)

data class OverpaymentSplit(
    val appliedToDebtMinor: Long,
    val excessOverpaymentMinor: Long
)

data class PaymentValidationRequest(
    val debtId: String,
    val debtCurrencyCode: String,
    val debtCreatedAtMillis: Long,
    val outstandingMinor: Long,
    val paymentCurrencyCode: String,
    val paymentAmountMinor: Long,
    val occurredAtMillis: Long,
    val nowMillis: Long,
    val idempotencyKey: String,
    val existingIdempotencyKeys: Set<String> = emptySet(),
    val allowOverpayment: Boolean = false,
    val overpaymentConfirmed: Boolean = false,
    val allowZeroWithJustification: Boolean = false,
    val justificationReason: String? = null,
    val maxFutureSkewMillis: Long = 86_400_000L, // +24h tolerance for clock skew
    val strictChronology: Boolean = false
)

sealed interface PaymentValidationResult {
    data class Valid(
        val appliedToDebtMinor: Long,
        val excessOverpaymentMinor: Long,
        val remainingAfterMinor: Long,
        val isFullSettlement: Boolean,
        val overpaymentSplit: OverpaymentSplit?
    ) : PaymentValidationResult

    data class Invalid(
        val error: PaymentValidationError,
        val detail: String
    ) : PaymentValidationResult
}

/**
 * Detailed balance breakdown for a single debt.
 * Formula: outstandingMinor = (originalPrincipal + approvedIncreases) - (approvedPayments + approvedReductions)
 */
data class DebtBalanceBreakdown(
    val debtId: String,
    val personId: String,
    val direction: DebtDirection,
    val currencyCode: String,
    val currencyPrecision: Int,
    val originalPrincipalMinor: Long,
    val approvedIncreasesMinor: Long,
    val approvedPaymentsMinor: Long,
    val approvedReductionsMinor: Long,
    val overpaymentExcessMinor: Long,
    val outstandingMinor: Long,
    val highestHistoricalOutstandingMinor: Long,
    val transactionCount: Int,
    val reversedTransactionCount: Int,
    val status: DebtStatus
)

/**
 * Dual-direction summary for a single person within one currency (receivable & payable calculated separately).
 */
data class CounterpartyBalanceBreakdown(
    val personId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val receivablePrincipalMinor: Long,
    val receivableOutstandingMinor: Long,
    val payablePrincipalMinor: Long,
    val payableOutstandingMinor: Long,
    val netBalanceMinor: Long, // receivableOutstanding - payableOutstanding
    val totalOverpaymentExcessMinor: Long,
    val activeReceivableCount: Int,
    val activePayableCount: Int,
    val debtBreakdowns: List<DebtBalanceBreakdown>
)

/**
 * Historical activity rollup for a ledger/currency scope.
 */
data class HistoricalActivityMetrics(
    val currencyCode: String,
    val currencyPrecision: Int,
    val historicalAdditionsMinor: Long,     // original principals + approved increases
    val historicalPaymentsMinor: Long,      // approved partial/full payments (applied portion)
    val historicalSettlementsMinor: Long,   // settlement transactions (applied + waived)
    val historicalAdjustmentsIncreaseMinor: Long,
    val historicalAdjustmentsReductionMinor: Long,
    val historicalOverpaymentExcessMinor: Long,
    val currentReceivableOutstandingMinor: Long,
    val currentPayableOutstandingMinor: Long,
    val netPositionMinor: Long,             // receivableOutstanding - payableOutstanding
    val transactionCount: Int,
    val reversedTransactionCount: Int,
    val highestHistoricalOutstandingMinor: Long
)

data class MultiCurrencyBalanceSummary(
    val byCurrency: Map<String, HistoricalActivityMetrics>
)

data class CorrectionAuditTrail(
    val originalTransactionId: String,
    val originalReferenceCode: String,
    val correctingTransactionId: String,
    val correctingReferenceCode: String,
    val reason: String,
    val timestampMillis: Long,
    val userId: String
) {
    fun toImmutableSummary(): String =
        "REVERSAL origRef=$originalReferenceCode corrRef=$correctingReferenceCode user=$userId ts=$timestampMillis reason=$reason"
}

data class InternalTransferResult(
    val transferGroupId: String,
    val outflowTx: TransactionItem,
    val inflowTx: TransactionItem
)

data class DailyAllowanceResult(
    val disposableMinor: Long,
    val dailyAllowanceMinor: Long,
    val daysRemaining: Int,
    val reserveRatioPercent: Int,
    val formulaRate: BigDecimal
)
