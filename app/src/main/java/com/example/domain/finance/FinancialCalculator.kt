package com.example.domain.finance

import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DashboardSummary
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.PaymentPreview
import com.example.domain.model.PersonBalanceSummary
import com.example.domain.model.PersonItem
import com.example.domain.model.ReversalOutcome
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact monetary calculations using integer minor units (halalas / cents, 100 = 1.00)
 * and BigDecimal for decimal parsing, formatting, and percentage/installment math.
 * Float and Double are strictly prohibited.
 */
object FinancialCalculator {

    private val HUNDRED = BigDecimal(100)
    private const val MAX_MINOR_UNITS = 100_000_000_000L // 1,000,000,000.00 SAR

    fun normalizeDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫', ',' -> sb.append('.')
                '٬', ' ' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    fun parseDecimalToMinorUnits(rawInput: String): Long? {
        val normalized = normalizeDigits(rawInput)
        if (normalized.isEmpty()) return null
        return try {
            val decimal = BigDecimal(normalized)
            if (decimal.signum() < 0) return null
            val minor = decimal.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP)
            val result = minor.longValueExact()
            if (result > MAX_MINOR_UNITS) null else result
        } catch (_: NumberFormatException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun formatMinorUnits(
        minorUnits: Long,
        currencyLabel: String = "ر.س",
        showExplicitPositiveSign: Boolean = false,
        includeCurrency: Boolean = true
    ): String {
        val absMinor = if (minorUnits < 0) -minorUnits else minorUnits
        val decimal = BigDecimal(absMinor).divide(HUNDRED, 2, RoundingMode.UNNECESSARY)
        val hasFraction = absMinor % 100L != 0L
        val pattern = if (hasFraction) "#,##0.00" else "#,##0"
        val symbols = DecimalFormatSymbols(Locale.US)
        val formatter = DecimalFormat(pattern, symbols)
        val numberStr = formatter.format(decimal)
        val prefix = when {
            minorUnits < 0L -> "- "
            minorUnits > 0L && showExplicitPositiveSign -> "+ "
            else -> ""
        }
        return if (includeCurrency) "$prefix$numberStr $currencyLabel" else "$prefix$numberStr"
    }

    fun formatEditableDecimal(minorUnits: Long): String {
        val absMinor = if (minorUnits < 0) -minorUnits else minorUnits
        val decimal = BigDecimal(absMinor).divide(HUNDRED, 2, RoundingMode.UNNECESSARY)
        return if (absMinor % 100L == 0L) {
            decimal.setScale(0, RoundingMode.UNNECESSARY).toPlainString()
        } else {
            decimal.toPlainString()
        }
    }

    fun computeDebtStatus(
        principalMinor: Long,
        remainingMinor: Long,
        dueDateMillis: Long?,
        nowMillis: Long
    ): DebtStatus {
        return when {
            remainingMinor <= 0L -> DebtStatus.SETTLED
            dueDateMillis != null && dueDateMillis < nowMillis -> DebtStatus.OVERDUE
            remainingMinor < principalMinor -> DebtStatus.PARTIAL
            else -> DebtStatus.ACTIVE
        }
    }

    fun computeUtilizationPercent(usedMinor: Long, limitMinor: Long): Int {
        if (limitMinor <= 0L || usedMinor <= 0L) return 0
        val ratio = BigDecimal(usedMinor)
            .multiply(HUNDRED)
            .divide(BigDecimal(limitMinor), 0, RoundingMode.HALF_UP)
        return ratio.toInt().coerceAtLeast(0)
    }

    fun classifyCreditLimitStatus(usedMinor: Long, limitMinor: Long?): CreditLimitStatus {
        if (limitMinor == null || limitMinor <= 0L) return CreditLimitStatus.NONE
        val pct = computeUtilizationPercent(usedMinor, limitMinor)
        return when {
            pct >= 100 -> CreditLimitStatus.REACHED
            pct >= 90 -> CreditLimitStatus.CRITICAL
            pct >= 75 -> CreditLimitStatus.WARNING
            else -> CreditLimitStatus.SAFE
        }
    }

    fun computePersonBalance(
        person: PersonItem,
        debts: List<DebtItem>,
        nowMillis: Long
    ): PersonBalanceSummary {
        val personDebts = debts.filter { it.personId == person.id }
        var receivable = 0L
        var payable = 0L
        var activeCount = 0
        var overdueCount = 0
        var lastActivity: Long? = null

        for (debt in personDebts) {
            if (lastActivity == null || debt.updatedAtMillis > lastActivity) {
                lastActivity = debt.updatedAtMillis
            }
            if (debt.remainingMinor > 0L) {
                activeCount++
                val effectiveStatus = computeDebtStatus(
                    principalMinor = debt.principalMinor,
                    remainingMinor = debt.remainingMinor,
                    dueDateMillis = debt.dueDateMillis,
                    nowMillis = nowMillis
                )
                if (effectiveStatus == DebtStatus.OVERDUE) {
                    overdueCount++
                }
                when (debt.direction) {
                    DebtDirection.RECEIVABLE -> receivable += debt.remainingMinor
                    DebtDirection.PAYABLE -> payable += debt.remainingMinor
                }
            }
        }

        val net = receivable - payable
        val limit = person.creditLimitMinor
        val utilization = if (limit != null && limit > 0L) {
            computeUtilizationPercent(receivable, limit)
        } else {
            0
        }
        val status = classifyCreditLimitStatus(receivable, limit)
        val remainingCredit = if (limit != null && limit > 0L) {
            (limit - receivable).coerceAtLeast(0L)
        } else {
            null
        }

        return PersonBalanceSummary(
            person = person,
            receivableMinor = receivable,
            payableMinor = payable,
            netBalanceMinor = net,
            creditUtilizationPercent = utilization,
            creditLimitStatus = status,
            remainingCreditMinor = remainingCredit,
            activeDebtCount = activeCount,
            overdueDebtCount = overdueCount,
            lastActivityMillis = lastActivity
        )
    }

    fun computeDashboardSummary(
        people: List<PersonItem>,
        debts: List<DebtItem>,
        transactions: List<TransactionItem>,
        nowMillis: Long
    ): DashboardSummary {
        var totalReceivable = 0L
        var totalPayable = 0L
        var totalPrincipalReceivable = 0L
        var activeCount = 0
        var overdueCount = 0
        val receivablePeopleIds = mutableSetOf<String>()
        val payablePeopleIds = mutableSetOf<String>()

        for (debt in debts) {
            if (debt.direction == DebtDirection.RECEIVABLE) {
                totalPrincipalReceivable += debt.principalMinor
            }
            if (debt.remainingMinor > 0L) {
                activeCount++
                val effectiveStatus = computeDebtStatus(
                    principalMinor = debt.principalMinor,
                    remainingMinor = debt.remainingMinor,
                    dueDateMillis = debt.dueDateMillis,
                    nowMillis = nowMillis
                )
                if (effectiveStatus == DebtStatus.OVERDUE) {
                    overdueCount++
                }
                when (debt.direction) {
                    DebtDirection.RECEIVABLE -> {
                        totalReceivable += debt.remainingMinor
                        receivablePeopleIds.add(debt.personId)
                    }
                    DebtDirection.PAYABLE -> {
                        totalPayable += debt.remainingMinor
                        payablePeopleIds.add(debt.personId)
                    }
                }
            }
        }

        val net = totalReceivable - totalPayable
        val grossVolume = totalReceivable + totalPayable
        val surplusRatio = if (grossVolume > 0L) {
            BigDecimal(net)
                .multiply(HUNDRED)
                .divide(BigDecimal(grossVolume), 0, RoundingMode.HALF_UP)
                .toInt()
        } else {
            0
        }

        val totalCollected = transactions
            .filter {
                !it.reversed &&
                    (it.type == TransactionType.PAYMENT_RECEIVED || it.type == TransactionType.SETTLEMENT)
            }
            .sumOf { it.amountMinor }

        val collectionRate = if (totalPrincipalReceivable > 0L) {
            val collectedAgainstPrincipal = (totalPrincipalReceivable - totalReceivable).coerceAtLeast(0L)
            computeUtilizationPercent(collectedAgainstPrincipal, totalPrincipalReceivable).coerceIn(0, 100)
        } else {
            0
        }

        val personSummaries = people
            .filter { !it.archived }
            .map { computePersonBalance(it, debts, nowMillis) }

        val topWarning = personSummaries
            .filter {
                it.creditLimitStatus == CreditLimitStatus.REACHED ||
                    it.creditLimitStatus == CreditLimitStatus.CRITICAL ||
                    it.creditLimitStatus == CreditLimitStatus.WARNING
            }
            .maxByOrNull { it.creditUtilizationPercent }

        return DashboardSummary(
            totalReceivableMinor = totalReceivable,
            totalPayableMinor = totalPayable,
            netPositionMinor = net,
            surplusRatioPercent = surplusRatio,
            receivableCounterpartyCount = receivablePeopleIds.size,
            payableCounterpartyCount = payablePeopleIds.size,
            activeDebtCount = activeCount,
            overdueDebtCount = overdueCount,
            topCreditWarningPerson = topWarning,
            totalCollectedMinor = totalCollected,
            collectionRatePercent = collectionRate
        )
    }

    fun previewPayment(
        currentRemainingMinor: Long,
        paymentMinor: Long
    ): PaymentPreview {
        if (currentRemainingMinor <= 0L || paymentMinor <= 0L || paymentMinor > currentRemainingMinor) {
            return PaymentPreview(
                isValid = false,
                paymentMinor = paymentMinor,
                remainingAfterMinor = currentRemainingMinor,
                isFullSettlement = false
            )
        }
        val remainingAfter = currentRemainingMinor - paymentMinor
        return PaymentPreview(
            isValid = true,
            paymentMinor = paymentMinor,
            remainingAfterMinor = remainingAfter,
            isFullSettlement = remainingAfter == 0L
        )
    }

    fun previewPercentagePayment(currentRemainingMinor: Long, percent: Int): Long {
        if (currentRemainingMinor <= 0L || percent <= 0) return 0L
        if (percent >= 100) return currentRemainingMinor
        return BigDecimal(currentRemainingMinor)
            .multiply(BigDecimal(percent))
            .divide(HUNDRED, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun splitInstallments(principalMinor: Long, count: Int): List<Long> {
        require(principalMinor > 0L) { "Principal must be positive" }
        require(count > 0) { "Installment count must be positive" }
        val base = principalMinor / count
        val remainder = (principalMinor % count).toInt()
        return List(count) { index ->
            if (index < remainder) base + 1L else base
        }
    }

    fun computeReversalOutcome(
        debt: DebtItem,
        transaction: TransactionItem,
        nowMillis: Long
    ): ReversalOutcome {
        require(!transaction.reversed) { "Transaction already reversed" }
        val updatedRemaining = when (transaction.type) {
            TransactionType.PAYMENT_RECEIVED,
            TransactionType.PAYMENT_MADE,
            TransactionType.SETTLEMENT,
            TransactionType.ADJUSTMENT_REDUCTION -> (debt.remainingMinor + transaction.amountMinor)
                .coerceAtMost(debt.principalMinor)
            TransactionType.DEBT_INCREASE,
            TransactionType.ADJUSTMENT_INCREASE -> (debt.remainingMinor - transaction.amountMinor)
                .coerceAtLeast(0L)
            TransactionType.DEBT_CREATED -> 0L
            TransactionType.OVERPAYMENT_EXCESS,
            TransactionType.REVERSAL,
            TransactionType.INCOME,
            TransactionType.EXPENSE,
            TransactionType.INTERNAL_TRANSFER -> debt.remainingMinor
        }
        val updatedStatus = computeDebtStatus(
            principalMinor = debt.principalMinor,
            remainingMinor = updatedRemaining,
            dueDateMillis = debt.dueDateMillis,
            nowMillis = nowMillis
        )
        return ReversalOutcome(
            newRemainingMinor = updatedRemaining,
            newStatus = updatedStatus
        )
    }
}
