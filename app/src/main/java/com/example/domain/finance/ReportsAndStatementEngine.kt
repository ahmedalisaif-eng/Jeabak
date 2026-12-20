package com.example.domain.finance

import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.LedgerFilter
import com.example.domain.model.PersonBalanceSummary
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportCategory {
    SUMMARY,
    RECEIVABLE,
    PAYABLE,
    OVERDUE,
    PEOPLE_BALANCES,
    TRANSACTIONS,
    PAYMENTS,
    INSTALLMENTS,
    CREDIT_LIMITS
}

enum class StatementPeriodPreset {
    THIS_MONTH,
    LAST_30_DAYS,
    LAST_90_DAYS,
    THIS_YEAR,
    ALL_TIME
}

data class PeriodRange(
    val startMillis: Long,
    val endMillis: Long
)

data class AccountStatementLine(
    val txId: String,
    val debtId: String,
    val referenceCode: String,
    val occurredAtMillis: Long,
    val type: TransactionType,
    val direction: DebtDirection,
    val description: String,
    val debitMinor: Long,
    val creditMinor: Long,
    val runningBalanceMinor: Long,
    val reversed: Boolean
)

data class AccountStatementDocument(
    val statementNumber: String,
    val issueDateMillis: Long,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val periodLabel: String,
    val businessName: String,
    val ledgerLabel: String,
    val counterpartyName: String,
    val counterpartyPhone: String?,
    val currencyCode: String,
    val currencyPrecision: Int,
    val currencySymbol: String,
    val openingBalanceMinor: Long,
    val lines: List<AccountStatementLine>,
    val totalAdditionsMinor: Long,
    val totalPaymentsMinor: Long,
    val closingBalanceMinor: Long,
    val totalReceivableMinor: Long,
    val totalPayableMinor: Long,
    val reversedCount: Int,
    val notes: String?,
    val isArabic: Boolean
)

data class CurrencyReportSnapshot(
    val category: ReportCategory,
    val currencyCode: String,
    val currencyPrecision: Int,
    val currencySymbol: String,
    val totalReceivableMinor: Long,
    val totalPayableMinor: Long,
    val netPositionMinor: Long,
    val totalOverdueMinor: Long,
    val totalPaymentsReceivedMinor: Long,
    val totalPaymentsMadeMinor: Long,
    val totalCollectedMinor: Long,
    val collectionRatePercent: Int,
    val activeDebtCount: Int,
    val overdueDebtCount: Int,
    val receivableDebts: List<DebtItem>,
    val payableDebts: List<DebtItem>,
    val overdueDebts: List<DebtItem>,
    val peopleBalances: List<PersonBalanceSummary>,
    val transactions: List<TransactionItem>,
    val payments: List<TransactionItem>,
    val installmentSchedules: List<InstallmentScheduleRecord>,
    val installments: List<InstallmentRecord>,
    val totalInstallmentDueMinor: Long,
    val totalInstallmentPaidMinor: Long,
    val overdueInstallmentCount: Int,
    val creditLimits: List<CreditLimitEvaluation>
)

/**
 * Pure-Kotlin reporting and account statement engine.
 * Strictly uses Long minor units and BigDecimal; Float and Double are prohibited.
 * Guarantees currency isolation and exact opening + additions - payments == closing math.
 */
object ReportsAndStatementEngine {

    private const val DAY_MILLIS = 86_400_000L

    fun resolvePeriodRange(preset: StatementPeriodPreset, nowMillis: Long): PeriodRange {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val endOfToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val start = when (preset) {
            StatementPeriodPreset.THIS_MONTH -> cal.apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            StatementPeriodPreset.LAST_30_DAYS -> endOfToday - (30L * DAY_MILLIS) + 1L
            StatementPeriodPreset.LAST_90_DAYS -> endOfToday - (90L * DAY_MILLIS) + 1L
            StatementPeriodPreset.THIS_YEAR -> cal.apply {
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            StatementPeriodPreset.ALL_TIME -> 0L
        }
        return PeriodRange(startMillis = start, endMillis = endOfToday)
    }

    /**
     * Generates a deterministic, human-readable statement number (e.g., ST-20261218-SAR-04F2).
     */
    fun generateStatementNumber(
        issueDateMillis: Long,
        currencyCode: String,
        personId: String?
    ): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(issueDateMillis))
        val cur = currencyCode.uppercase(Locale.US).take(3)
        val seed = (personId ?: "ALL").hashCode().let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) }
        val suffix = (seed % 0xFFFF).toString(16).uppercase(Locale.US).padStart(4, '0')
        return "ST-$datePart-$cur-$suffix"
    }

    /**
     * Maps a ledger transaction into (debitMinor, creditMinor) relative to net receivable-minus-payable position.
     * Ensures: runningBalance = opening + sum(debit) - sum(credit) for both receivable and payable debts.
     */
    fun classifyDebitCredit(
        type: TransactionType,
        direction: DebtDirection,
        amountMinor: Long
    ): Pair<Long, Long> {
        val safeAmount = amountMinor.coerceAtLeast(0L)
        return when (type) {
            TransactionType.DEBT_CREATED,
            TransactionType.DEBT_INCREASE,
            TransactionType.ADJUSTMENT_INCREASE -> when (direction) {
                DebtDirection.RECEIVABLE -> safeAmount to 0L
                DebtDirection.PAYABLE -> 0L to safeAmount
            }
            TransactionType.PAYMENT_RECEIVED,
            TransactionType.PAYMENT_MADE,
            TransactionType.SETTLEMENT,
            TransactionType.ADJUSTMENT_REDUCTION -> when (direction) {
                DebtDirection.RECEIVABLE -> 0L to safeAmount
                DebtDirection.PAYABLE -> safeAmount to 0L
            }
            TransactionType.OVERPAYMENT_EXCESS,
            TransactionType.REVERSAL,
            TransactionType.INCOME,
            TransactionType.EXPENSE,
            TransactionType.INTERNAL_TRANSFER -> 0L to 0L
        }
    }

    fun buildAccountStatement(
        businessName: String,
        ledgerLabel: String,
        person: PersonItem?,
        debts: List<DebtItem>,
        transactions: List<TransactionItem>,
        currencyCode: String,
        currency: CurrencyRecord?,
        periodStartMillis: Long,
        periodEndMillis: Long,
        periodLabel: String,
        issueDateMillis: Long,
        isArabic: Boolean,
        notes: String? = null,
        statementNumber: String? = null,
        descriptionProvider: (TransactionItem) -> String = { tx ->
            tx.notes?.takeIf { it.isNotBlank() } ?: tx.type.name
        }
    ): AccountStatementDocument {
        val normalizedCurrency = currencyCode.trim().uppercase(Locale.US)
        val precision = currency?.minorUnitDigits
            ?: debts.firstOrNull { it.currencyCode.equals(normalizedCurrency, ignoreCase = true) }?.currencyPrecision
            ?: transactions.firstOrNull { it.currencyCode.equals(normalizedCurrency, ignoreCase = true) }?.currencyPrecision
            ?: 2
        val symbol = when {
            currency != null -> if (isArabic) currency.symbolAr else currency.symbolEn
            else -> normalizedCurrency
        }

        val debtsById = debts
            .filter { it.currencyCode.equals(normalizedCurrency, ignoreCase = true) }
            .associateBy { it.id }

        // Strict currency & optional person scoping.
        val scopedTx = transactions
            .filter { tx ->
                tx.currencyCode.equals(normalizedCurrency, ignoreCase = true) &&
                    (person == null || tx.personId == person.id)
            }
            .sortedWith(compareBy<TransactionItem> { it.occurredAtMillis }.thenBy { it.createdAtMillis }.thenBy { it.id })

        var openingBalance = 0L
        var runningBalance = 0L
        var totalAdditions = 0L
        var totalPayments = 0L
        var reversedCount = 0

        val inPeriodLines = mutableListOf<AccountStatementLine>()

        for (tx in scopedTx) {
            val direction = debtsById[tx.debtId]?.direction ?: DebtDirection.RECEIVABLE
            val (rawDebit, rawCredit) = classifyDebitCredit(tx.type, direction, tx.amountMinor)

            if (tx.occurredAtMillis < periodStartMillis) {
                if (!tx.reversed) {
                    openingBalance += (rawDebit - rawCredit)
                    runningBalance = openingBalance
                }
            } else if (tx.occurredAtMillis <= periodEndMillis) {
                if (tx.reversed) {
                    reversedCount++
                    inPeriodLines.add(
                        AccountStatementLine(
                            txId = tx.id,
                            debtId = tx.debtId,
                            referenceCode = tx.referenceCode,
                            occurredAtMillis = tx.occurredAtMillis,
                            type = tx.type,
                            direction = direction,
                            description = descriptionProvider(tx),
                            debitMinor = rawDebit,
                            creditMinor = rawCredit,
                            runningBalanceMinor = runningBalance,
                            reversed = true
                        )
                    )
                } else {
                    totalAdditions += rawDebit
                    totalPayments += rawCredit
                    runningBalance += (rawDebit - rawCredit)
                    inPeriodLines.add(
                        AccountStatementLine(
                            txId = tx.id,
                            debtId = tx.debtId,
                            referenceCode = tx.referenceCode,
                            occurredAtMillis = tx.occurredAtMillis,
                            type = tx.type,
                            direction = direction,
                            description = descriptionProvider(tx),
                            debitMinor = rawDebit,
                            creditMinor = rawCredit,
                            runningBalanceMinor = runningBalance,
                            reversed = false
                        )
                    )
                }
            }
        }

        val scopedOpenDebts = debts.filter {
            it.currencyCode.equals(normalizedCurrency, ignoreCase = true) &&
                (person == null || it.personId == person.id) &&
                it.remainingMinor > 0L
        }
        val totalReceivable = scopedOpenDebts
            .filter { it.direction == DebtDirection.RECEIVABLE }
            .sumOf { it.remainingMinor }
        val totalPayable = scopedOpenDebts
            .filter { it.direction == DebtDirection.PAYABLE }
            .sumOf { it.remainingMinor }

        val effectiveStatementNumber = statementNumber
            ?.takeIf { it.isNotBlank() }
            ?: generateStatementNumber(issueDateMillis, normalizedCurrency, person?.id)

        val counterpartyFallback = if (isArabic) "جميع الأشخاص (كشف موحد)" else "All Counterparties (Consolidated)"

        return AccountStatementDocument(
            statementNumber = effectiveStatementNumber,
            issueDateMillis = issueDateMillis,
            periodStartMillis = periodStartMillis,
            periodEndMillis = periodEndMillis,
            periodLabel = periodLabel,
            businessName = businessName,
            ledgerLabel = ledgerLabel,
            counterpartyName = person?.name ?: counterpartyFallback,
            counterpartyPhone = person?.phone?.takeIf { it.isNotBlank() },
            currencyCode = normalizedCurrency,
            currencyPrecision = precision,
            currencySymbol = symbol,
            openingBalanceMinor = openingBalance,
            lines = inPeriodLines,
            totalAdditionsMinor = totalAdditions,
            totalPaymentsMinor = totalPayments,
            closingBalanceMinor = runningBalance,
            totalReceivableMinor = totalReceivable,
            totalPayableMinor = totalPayable,
            reversedCount = reversedCount,
            notes = notes?.takeIf { it.isNotBlank() },
            isArabic = isArabic
        )
    }

    /**
     * Mathematically verifies the statement invariants:
     * 1) openingBalance + totalAdditions - totalPayments == closingBalance
     * 2) Every line's runningBalance matches cumulative non-reversed debit - credit
     * 3) totalAdditions and totalPayments equal the sum of non-reversed debits and credits
     */
    fun verifyStatementMath(doc: AccountStatementDocument): Boolean {
        var expectedRunning = doc.openingBalanceMinor
        var expectedAdditions = 0L
        var expectedPayments = 0L

        for (line in doc.lines) {
            if (!line.reversed) {
                expectedAdditions += line.debitMinor
                expectedPayments += line.creditMinor
                expectedRunning += (line.debitMinor - line.creditMinor)
            }
            if (line.runningBalanceMinor != expectedRunning) {
                return false
            }
        }
        return expectedAdditions == doc.totalAdditionsMinor &&
            expectedPayments == doc.totalPaymentsMinor &&
            expectedRunning == doc.closingBalanceMinor &&
            (doc.openingBalanceMinor + doc.totalAdditionsMinor - doc.totalPaymentsMinor) == doc.closingBalanceMinor
    }

    /**
     * Aggregates a strict single-currency report snapshot from live Room data.
     */
    fun buildReportSnapshot(
        category: ReportCategory,
        ledgerFilter: LedgerFilter,
        currencyCode: String,
        currency: CurrencyRecord?,
        people: List<PersonItem>,
        debts: List<DebtItem>,
        transactions: List<TransactionItem>,
        installmentSchedules: List<InstallmentScheduleRecord>,
        installments: List<InstallmentRecord>,
        creditLimitEvaluations: List<CreditLimitEvaluation>,
        periodRange: PeriodRange,
        isArabic: Boolean,
        nowMillis: Long
    ): CurrencyReportSnapshot {
        val normalizedCurrency = currencyCode.trim().uppercase(Locale.US)
        val matchesLedger: (com.example.domain.model.LedgerType) -> Boolean = { type ->
            when (ledgerFilter) {
                LedgerFilter.ALL -> true
                LedgerFilter.PERSONAL -> type == com.example.domain.model.LedgerType.PERSONAL
                LedgerFilter.BUSINESS -> type == com.example.domain.model.LedgerType.BUSINESS
            }
        }

        val scopedPeople = people.filter { !it.archived && matchesLedger(it.ledgerType) }
        val scopedPersonIds = scopedPeople.map { it.id }.toSet()

        val scopedDebts = debts.filter {
            matchesLedger(it.ledgerType) &&
                it.currencyCode.equals(normalizedCurrency, ignoreCase = true)
        }
        val periodDebts = scopedDebts.filter {
            it.createdAtMillis in periodRange.startMillis..periodRange.endMillis
        }

        val receivableDebts = scopedDebts
            .filter { it.direction == DebtDirection.RECEIVABLE && it.remainingMinor > 0L }
            .sortedByDescending { it.remainingMinor }
        val payableDebts = scopedDebts
            .filter { it.direction == DebtDirection.PAYABLE && it.remainingMinor > 0L }
            .sortedByDescending { it.remainingMinor }
        val overdueDebts = scopedDebts
            .filter {
                it.remainingMinor > 0L &&
                    FinancialCalculator.computeDebtStatus(
                        principalMinor = it.principalMinor,
                        remainingMinor = it.remainingMinor,
                        dueDateMillis = it.dueDateMillis,
                        nowMillis = nowMillis
                    ) == DebtStatus.OVERDUE
            }
            .sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }

        val scopedTx = transactions
            .filter {
                matchesLedger(it.ledgerType) &&
                    it.currencyCode.equals(normalizedCurrency, ignoreCase = true) &&
                    it.occurredAtMillis in periodRange.startMillis..periodRange.endMillis
            }
            .sortedByDescending { it.occurredAtMillis }

        val paymentTx = scopedTx.filter {
            it.type == TransactionType.PAYMENT_RECEIVED ||
                it.type == TransactionType.PAYMENT_MADE ||
                it.type == TransactionType.SETTLEMENT
        }

        val totalReceivable = receivableDebts.sumOf { it.remainingMinor }
        val totalPayable = payableDebts.sumOf { it.remainingMinor }
        val netPosition = totalReceivable - totalPayable
        val totalOverdue = overdueDebts.sumOf { it.remainingMinor }

        val totalPaymentsReceived = paymentTx
            .filter { !it.reversed && (it.type == TransactionType.PAYMENT_RECEIVED || it.type == TransactionType.SETTLEMENT) }
            .sumOf { it.amountMinor }
        val totalPaymentsMade = paymentTx
            .filter { !it.reversed && it.type == TransactionType.PAYMENT_MADE }
            .sumOf { it.amountMinor }

        val totalPrincipalReceivable = periodDebts
            .filter { it.direction == DebtDirection.RECEIVABLE }
            .sumOf { it.principalMinor }
        val collectionBase = if (totalPrincipalReceivable > 0L) {
            totalPrincipalReceivable
        } else {
            scopedDebts.filter { it.direction == DebtDirection.RECEIVABLE }.sumOf { it.principalMinor }
        }
        val collectionRate = if (collectionBase > 0L) {
            val collectedAgainstBase = (collectionBase - totalReceivable).coerceAtLeast(0L)
            FinancialCalculator.computeUtilizationPercent(collectedAgainstBase, collectionBase).coerceIn(0, 100)
        } else {
            0
        }

        val peopleBalances = scopedPeople
            .map { FinancialCalculator.computePersonBalance(it, scopedDebts, nowMillis) }
            .filter { it.receivableMinor > 0L || it.payableMinor > 0L }
            .sortedByDescending { kotlin.math.abs(it.netBalanceMinor) }

        val scopedSchedules = installmentSchedules.filter {
            it.currencyCode.equals(normalizedCurrency, ignoreCase = true)
        }
        val scheduleIds = scopedSchedules.map { it.id }.toSet()
        val scopedInstallments = installments
            .filter {
                it.currencyCode.equals(normalizedCurrency, ignoreCase = true) &&
                    it.scheduleId in scheduleIds
            }
            .sortedBy { it.dueDateMillis }

        val totalInstallmentDue = scopedInstallments.sumOf { it.dueAmountMinor }
        val totalInstallmentPaid = scopedInstallments.sumOf { it.paidAmountMinor }
        val overdueInstallments = scopedInstallments.count { inst ->
            val remaining = inst.dueAmountMinor - inst.paidAmountMinor
            remaining > 0L && (inst.status == InstallmentStatus.OVERDUE || inst.dueDateMillis < nowMillis)
        }

        val scopedCreditLimits = creditLimitEvaluations
            .filter {
                it.limit.currencyCode.equals(normalizedCurrency, ignoreCase = true) &&
                    (ledgerFilter == LedgerFilter.ALL || it.limit.personId in scopedPersonIds)
            }
            .sortedByDescending { it.usagePercent }

        val precision = currency?.minorUnitDigits
            ?: scopedDebts.firstOrNull()?.currencyPrecision
            ?: scopedTx.firstOrNull()?.currencyPrecision
            ?: 2
        val symbol = when {
            currency != null -> if (isArabic) currency.symbolAr else currency.symbolEn
            else -> normalizedCurrency
        }

        return CurrencyReportSnapshot(
            category = category,
            currencyCode = normalizedCurrency,
            currencyPrecision = precision,
            currencySymbol = symbol,
            totalReceivableMinor = totalReceivable,
            totalPayableMinor = totalPayable,
            netPositionMinor = netPosition,
            totalOverdueMinor = totalOverdue,
            totalPaymentsReceivedMinor = totalPaymentsReceived,
            totalPaymentsMadeMinor = totalPaymentsMade,
            totalCollectedMinor = totalPaymentsReceived,
            collectionRatePercent = collectionRate,
            activeDebtCount = receivableDebts.size + payableDebts.size,
            overdueDebtCount = overdueDebts.size,
            receivableDebts = receivableDebts,
            payableDebts = payableDebts,
            overdueDebts = overdueDebts,
            peopleBalances = peopleBalances,
            transactions = scopedTx,
            payments = paymentTx,
            installmentSchedules = scopedSchedules,
            installments = scopedInstallments,
            totalInstallmentDueMinor = totalInstallmentDue,
            totalInstallmentPaidMinor = totalInstallmentPaid,
            overdueInstallmentCount = overdueInstallments,
            creditLimits = scopedCreditLimits
        )
    }

    /**
     * Formats exact minor units into a plain ungrouped decimal string for CSV/spreadsheets.
     * Uses BigDecimal exclusively; never Float/Double.
     */
    fun formatMinorForCsv(minorUnits: Long, precision: Int): String {
        val factor = CurrencyMath.factorForPrecision(precision)
        return BigDecimal(minorUnits)
            .divide(factor, precision, RoundingMode.UNNECESSARY)
            .toPlainString()
    }
}

/**
 * Spreadsheet-ready RFC 4180 CSV exporters with UTF-8 BOM (for Arabic Excel compatibility)
 * and formula-injection neutralization (CWE-1236).
 */
object StatementSpreadsheetExporter {

    private const val UTF8_BOM = "\uFEFF"

    internal fun sanitizeFormulaCell(raw: String): String {
        if (raw.isEmpty()) return raw
        val first = raw[0]
        return if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            "'$raw"
        } else {
            raw
        }
    }

    internal fun escapeCsvField(raw: String, protectFormula: Boolean = true): String {
        val safe = if (protectFormula) sanitizeFormulaCell(raw) else raw
        val needsQuote = safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')
        return if (needsQuote) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }

    fun toCsv(doc: AccountStatementDocument): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val precision = doc.currencyPrecision
        return buildString {
            append(UTF8_BOM)
            appendLine(
                listOf(
                    "Statement #",
                    "Counterparty",
                    "Date",
                    "Reference",
                    "Type",
                    "Description",
                    "Currency",
                    "Debit",
                    "Credit",
                    "Running Balance",
                    "Status"
                ).joinToString(",") { escapeCsvField(it, protectFormula = false) }
            )
            // Opening balance row
            appendLine(
                listOf(
                    escapeCsvField(doc.statementNumber),
                    escapeCsvField(doc.counterpartyName),
                    escapeCsvField(dateFmt.format(Date(doc.periodStartMillis)), protectFormula = false),
                    escapeCsvField("OPENING", protectFormula = false),
                    escapeCsvField("OPENING_BALANCE", protectFormula = false),
                    escapeCsvField(if (doc.isArabic) "الرصيد الافتتاحي" else "Opening Balance"),
                    escapeCsvField(doc.currencyCode, protectFormula = false),
                    "0",
                    "0",
                    ReportsAndStatementEngine.formatMinorForCsv(doc.openingBalanceMinor, precision),
                    escapeCsvField("VERIFIED", protectFormula = false)
                ).joinToString(",")
            )
            // Detail rows
            for (line in doc.lines) {
                appendLine(
                    listOf(
                        escapeCsvField(doc.statementNumber),
                        escapeCsvField(doc.counterpartyName),
                        escapeCsvField(dateFmt.format(Date(line.occurredAtMillis)), protectFormula = false),
                        escapeCsvField(line.referenceCode),
                        escapeCsvField(line.type.name, protectFormula = false),
                        escapeCsvField(line.description),
                        escapeCsvField(doc.currencyCode, protectFormula = false),
                        ReportsAndStatementEngine.formatMinorForCsv(line.debitMinor, precision),
                        ReportsAndStatementEngine.formatMinorForCsv(line.creditMinor, precision),
                        ReportsAndStatementEngine.formatMinorForCsv(line.runningBalanceMinor, precision),
                        escapeCsvField(if (line.reversed) "REVERSED" else "POSTED", protectFormula = false)
                    ).joinToString(",")
                )
            }
            // Closing summary row
            appendLine(
                listOf(
                    escapeCsvField(doc.statementNumber),
                    escapeCsvField(doc.counterpartyName),
                    escapeCsvField(dateFmt.format(Date(doc.periodEndMillis)), protectFormula = false),
                    escapeCsvField("CLOSING", protectFormula = false),
                    escapeCsvField("CLOSING_BALANCE", protectFormula = false),
                    escapeCsvField(if (doc.isArabic) "الرصيد الختامي" else "Closing Balance"),
                    escapeCsvField(doc.currencyCode, protectFormula = false),
                    ReportsAndStatementEngine.formatMinorForCsv(doc.totalAdditionsMinor, precision),
                    ReportsAndStatementEngine.formatMinorForCsv(doc.totalPaymentsMinor, precision),
                    ReportsAndStatementEngine.formatMinorForCsv(doc.closingBalanceMinor, precision),
                    escapeCsvField(
                        if (ReportsAndStatementEngine.verifyStatementMath(doc)) "MATH_VERIFIED" else "CHECK_REQUIRED",
                        protectFormula = false
                    )
                ).joinToString(",")
            )
        }
    }
}

object ReportsSpreadsheetExporter {

    private const val UTF8_BOM = "\uFEFF"

    private fun csv(raw: String, protectFormula: Boolean = true): String =
        StatementSpreadsheetExporter.escapeCsvField(raw, protectFormula)

    fun toCsv(
        snapshot: CurrencyReportSnapshot,
        peopleById: Map<String, PersonItem>,
        isArabic: Boolean
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val p = snapshot.currencyPrecision
        return buildString {
            append(UTF8_BOM)
            when (snapshot.category) {
                ReportCategory.SUMMARY, ReportCategory.PEOPLE_BALANCES -> {
                    appendLine("Person,Phone,Currency,Receivable,Payable,Net Balance,Active Debts,Overdue Debts,Credit Usage %")
                    for (item in snapshot.peopleBalances) {
                        appendLine(
                            listOf(
                                csv(item.person.name),
                                csv(item.person.phone.orEmpty()),
                                csv(snapshot.currencyCode, false),
                                ReportsAndStatementEngine.formatMinorForCsv(item.receivableMinor, p),
                                ReportsAndStatementEngine.formatMinorForCsv(item.payableMinor, p),
                                ReportsAndStatementEngine.formatMinorForCsv(item.netBalanceMinor, p),
                                item.activeDebtCount.toString(),
                                item.overdueDebtCount.toString(),
                                item.creditUtilizationPercent.toString()
                            ).joinToString(",")
                        )
                    }
                }
                ReportCategory.RECEIVABLE, ReportCategory.PAYABLE, ReportCategory.OVERDUE -> {
                    val rows = when (snapshot.category) {
                        ReportCategory.RECEIVABLE -> snapshot.receivableDebts
                        ReportCategory.PAYABLE -> snapshot.payableDebts
                        else -> snapshot.overdueDebts
                    }
                    appendLine("Title,Person,Direction,Status,Currency,Principal,Remaining,Due Date")
                    for (debt in rows) {
                        appendLine(
                            listOf(
                                csv(debt.title),
                                csv(peopleById[debt.personId]?.name ?: debt.personId),
                                csv(debt.direction.name, false),
                                csv(debt.status.name, false),
                                csv(debt.currencyCode, false),
                                ReportsAndStatementEngine.formatMinorForCsv(debt.principalMinor, debt.currencyPrecision),
                                ReportsAndStatementEngine.formatMinorForCsv(debt.remainingMinor, debt.currencyPrecision),
                                csv(debt.dueDateMillis?.let { dateFmt.format(Date(it)) }.orEmpty(), false)
                            ).joinToString(",")
                        )
                    }
                }
                ReportCategory.TRANSACTIONS, ReportCategory.PAYMENTS -> {
                    val rows = if (snapshot.category == ReportCategory.PAYMENTS) snapshot.payments else snapshot.transactions
                    appendLine("Date,Reference,Person,Type,Currency,Amount,Method,Status,Notes")
                    for (tx in rows) {
                        appendLine(
                            listOf(
                                csv(dateFmt.format(Date(tx.occurredAtMillis)), false),
                                csv(tx.referenceCode),
                                csv(peopleById[tx.personId]?.name ?: tx.personId),
                                csv(tx.type.name, false),
                                csv(tx.currencyCode, false),
                                ReportsAndStatementEngine.formatMinorForCsv(tx.amountMinor, tx.currencyPrecision),
                                csv(tx.paymentMethod.name, false),
                                csv(if (tx.reversed) "REVERSED" else "POSTED", false),
                                csv(tx.notes.orEmpty())
                            ).joinToString(",")
                        )
                    }
                }
                ReportCategory.INSTALLMENTS -> {
                    appendLine("Schedule ID,Installment #,Due Date,Currency,Due Amount,Paid Amount,Remaining,Status")
                    for (inst in snapshot.installments) {
                        val rem = (inst.dueAmountMinor - inst.paidAmountMinor).coerceAtLeast(0L)
                        appendLine(
                            listOf(
                                csv(inst.scheduleId, false),
                                inst.installmentNumber.toString(),
                                csv(dateFmt.format(Date(inst.dueDateMillis)), false),
                                csv(inst.currencyCode, false),
                                ReportsAndStatementEngine.formatMinorForCsv(inst.dueAmountMinor, inst.currencyPrecision),
                                ReportsAndStatementEngine.formatMinorForCsv(inst.paidAmountMinor, inst.currencyPrecision),
                                ReportsAndStatementEngine.formatMinorForCsv(rem, inst.currencyPrecision),
                                csv(inst.status.name, false)
                            ).joinToString(",")
                        )
                    }
                }
                ReportCategory.CREDIT_LIMITS -> {
                    appendLine("Person,Currency,Limit,Used,Remaining,Usage %,Status,Blocking")
                    for (eval in snapshot.creditLimits) {
                        val label = peopleById[eval.limit.personId]?.name
                            ?: if (isArabic) "غير معروف" else "Unknown"
                        appendLine(
                            listOf(
                                csv(label),
                                csv(eval.limit.currencyCode, false),
                                ReportsAndStatementEngine.formatMinorForCsv(eval.limit.limitMinor, eval.limit.currencyPrecision),
                                ReportsAndStatementEngine.formatMinorForCsv(eval.usedMinor, eval.limit.currencyPrecision),
                                ReportsAndStatementEngine.formatMinorForCsv(eval.remainingMinor, eval.limit.currencyPrecision),
                                eval.usagePercent.toString(),
                                csv(eval.status.name, false),
                                if (eval.blockedByPolicy) "BLOCKED" else "ACTIVE"
                            ).joinToString(",")
                        )
                    }
                }
            }
        }
    }
}
