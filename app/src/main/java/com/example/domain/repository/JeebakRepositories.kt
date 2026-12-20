package com.example.domain.repository

import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.BudgetPeriodType
import com.example.domain.model.BudgetRecord
import com.example.domain.model.CreditLimitRecord
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.ExchangeRateRecord
import com.example.domain.model.ExchangeRateSource
import com.example.domain.model.ExpenseRecordItem
import com.example.domain.model.FinancialPlanItemRecord
import com.example.domain.model.FinancialPlanRecord
import com.example.domain.model.FinancialPlanStatus
import com.example.domain.model.IncomeRecordItem
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.LedgerRecord
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PaymentPromiseRecord
import com.example.domain.model.PaymentRecord
import com.example.domain.model.PersonItem
import com.example.domain.model.PlanItemCategory
import com.example.domain.model.PromiseStatus
import com.example.domain.model.RelationshipType
import com.example.domain.model.ReminderRecord
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SavingsGoalRecord
import com.example.domain.model.SavingsGoalStatus
import com.example.domain.model.SettlementKind
import com.example.domain.model.SettlementRecord
import com.example.domain.model.TransactionItem
import com.example.domain.model.UsageMode
import com.example.domain.model.UserProfileRecord
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.math.RoundingMode

interface LedgerRepositoryContract {
    fun observePeople(userId: String): Flow<List<PersonItem>>
    fun observeDebts(userId: String): Flow<List<DebtItem>>
    fun observeTransactions(userId: String): Flow<List<TransactionItem>>
    fun observePayments(userId: String, ledgerId: String): Flow<List<PaymentRecord>>
    fun observeSettlements(userId: String, ledgerId: String): Flow<List<SettlementRecord>>

    suspend fun getPerson(userId: String, personId: String): PersonItem?
    suspend fun getDebt(userId: String, debtId: String): DebtItem?
    suspend fun getTransaction(userId: String, txId: String): TransactionItem?

    suspend fun addOrUpdatePerson(
        userId: String,
        existingId: String? = null,
        name: String,
        phone: String?,
        relationshipType: RelationshipType,
        ledgerType: LedgerType,
        creditLimitMinor: Long?,
        notes: String?
    ): Result<PersonItem>

    suspend fun createDebt(
        userId: String,
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        principalMinor: Long,
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean
    ): Result<DebtItem>

    suspend fun recordPayment(
        userId: String,
        debtId: String,
        paymentMinor: Long,
        paymentMethod: PaymentMethod,
        occurredAtMillis: Long,
        notes: String?
    ): Result<TransactionItem>

    suspend fun recordSettlement(
        userId: String,
        debtId: String,
        kind: SettlementKind,
        settledAmountMinor: Long,
        waivedAmountMinor: Long,
        paymentMethod: PaymentMethod,
        settledAtMillis: Long,
        notes: String?
    ): Result<SettlementRecord>

    suspend fun reverseTransaction(
        userId: String,
        transactionId: String,
        reasonNote: String? = null
    ): Result<Unit>

    suspend fun syncPending(userId: String): Result<Unit>

    suspend fun mergeCloudSnapshot(
        userId: String,
        cloudPeople: List<PersonItem>,
        cloudDebts: List<DebtItem>,
        cloudTxs: List<TransactionItem>
    )
}

interface CoreReferenceRepository {
    fun observeCurrencies(enabledOnly: Boolean = false): Flow<List<CurrencyRecord>>
    suspend fun getCurrency(code: String): CurrencyRecord?
    suspend fun upsertCurrency(currency: CurrencyRecord): Result<Unit>
    suspend fun ensureDefaultCurrenciesSeeded()

    fun observeUserProfile(userId: String): Flow<UserProfileRecord?>
    suspend fun upsertUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        defaultCurrencyCode: String,
        usageMode: UsageMode,
        languageTag: String,
        activeLedgerId: String? = null
    ): Result<UserProfileRecord>

    fun observeLedgers(userId: String, includeDemo: Boolean = false): Flow<List<LedgerRecord>>
    suspend fun ensureDefaultLedgers(userId: String, defaultCurrencyCode: String = "SAR"): List<LedgerRecord>
    suspend fun createLedger(
        userId: String,
        name: String,
        type: LedgerType,
        defaultCurrencyCode: String,
        demoLedger: Boolean = false
    ): Result<LedgerRecord>

    fun observeExchangeRates(userId: String, baseCode: String, quoteCode: String): Flow<List<ExchangeRateRecord>>
    suspend fun getLatestExchangeRate(userId: String, baseCode: String, quoteCode: String): ExchangeRateRecord?
    suspend fun addExchangeRate(
        userId: String,
        ledgerId: String?,
        baseCurrencyCode: String,
        quoteCurrencyCode: String,
        rate: BigDecimal,
        roundingMode: RoundingMode,
        source: ExchangeRateSource,
        effectiveAtMillis: Long,
        notes: String?
    ): Result<ExchangeRateRecord>
}

interface InstallmentRepository {
    fun observeSchedulesForLedger(userId: String, ledgerId: String): Flow<List<InstallmentScheduleRecord>>
    fun observeScheduleForDebt(userId: String, debtId: String): Flow<InstallmentScheduleRecord?>
    fun observeInstallmentsForSchedule(userId: String, scheduleId: String): Flow<List<InstallmentRecord>>
    fun observeUpcomingInstallments(userId: String, ledgerId: String): Flow<List<InstallmentRecord>>

    suspend fun createScheduleWithInstallments(
        userId: String,
        debtId: String,
        installmentCount: Int,
        frequency: InstallmentFrequency,
        startDateMillis: Long,
        customIntervalDays: Int = 30,
        notes: String? = null
    ): Result<Pair<InstallmentScheduleRecord, List<InstallmentRecord>>>

    suspend fun markInstallmentPaid(
        userId: String,
        installmentId: String,
        paymentId: String?,
        paidAmountMinor: Long,
        paidAtMillis: Long
    ): Result<InstallmentRecord>
}

interface CreditLimitRepository {
    fun observeCreditLimits(userId: String, ledgerId: String): Flow<List<CreditLimitRecord>>
    suspend fun getCreditLimit(userId: String, ledgerId: String, personId: String, currencyCode: String): CreditLimitRecord?
    suspend fun upsertCreditLimit(
        userId: String,
        ledgerId: String,
        personId: String,
        currencyCode: String,
        limitMinor: Long,
        warningThresholdPercent: Int = 75,
        criticalThresholdPercent: Int = 90,
        notes: String? = null
    ): Result<CreditLimitRecord>
}

interface PromiseReminderRepository {
    fun observePromises(userId: String, ledgerId: String): Flow<List<PaymentPromiseRecord>>
    fun observeReminders(userId: String, ledgerId: String): Flow<List<ReminderRecord>>

    suspend fun createPromise(
        userId: String,
        ledgerId: String,
        personId: String,
        debtId: String?,
        currencyCode: String,
        promisedAmountMinor: Long,
        promisedDateMillis: Long,
        notes: String?
    ): Result<PaymentPromiseRecord>

    suspend fun updatePromiseStatus(
        userId: String,
        promiseId: String,
        status: PromiseStatus,
        fulfilledTransactionId: String? = null,
        newPromisedDateMillis: Long? = null
    ): Result<PaymentPromiseRecord>

    suspend fun scheduleReminder(
        userId: String,
        ledgerId: String,
        targetType: ReminderTargetType,
        targetId: String,
        title: String,
        message: String?,
        scheduledAtMillis: Long
    ): Result<ReminderRecord>

    suspend fun updateReminderStatus(
        userId: String,
        reminderId: String,
        status: ReminderStatus,
        snoozedUntilMillis: Long? = null
    ): Result<ReminderRecord>
}

interface AttachmentRepository {
    fun observeAttachmentsForOwner(
        userId: String,
        ownerType: AttachmentOwnerType,
        ownerId: String
    ): Flow<List<AttachmentRecord>>

    suspend fun addAttachment(
        userId: String,
        ledgerId: String,
        ownerType: AttachmentOwnerType,
        ownerId: String,
        fileName: String,
        mimeType: String,
        localUri: String,
        sizeBytes: Long,
        checksumSha256: String? = null
    ): Result<AttachmentRecord>

    suspend fun deleteAttachment(userId: String, attachmentId: String): Result<Unit>
}

interface CashFlowRepository {
    fun observeIncomeRecords(userId: String, ledgerId: String): Flow<List<IncomeRecordItem>>
    fun observeExpenseRecords(userId: String, ledgerId: String): Flow<List<ExpenseRecordItem>>
    fun observeBudgets(userId: String, ledgerId: String): Flow<List<BudgetRecord>>

    suspend fun addIncome(
        userId: String,
        ledgerId: String,
        sourceName: String,
        category: String,
        currencyCode: String,
        amountMinor: Long,
        receivedAtMillis: Long,
        recurring: Boolean,
        notes: String?
    ): Result<IncomeRecordItem>

    suspend fun addExpense(
        userId: String,
        ledgerId: String,
        title: String,
        category: String,
        currencyCode: String,
        amountMinor: Long,
        paymentMethod: PaymentMethod,
        spentAtMillis: Long,
        recurring: Boolean,
        notes: String?
    ): Result<ExpenseRecordItem>

    suspend fun upsertBudget(
        userId: String,
        ledgerId: String,
        category: String,
        periodType: BudgetPeriodType,
        periodKey: String,
        currencyCode: String,
        allocatedMinor: Long,
        warningThresholdPercent: Int = 80
    ): Result<BudgetRecord>
}

interface PlanningRepository {
    fun observePlans(userId: String, ledgerId: String): Flow<List<FinancialPlanRecord>>
    fun observePlanItems(userId: String, planId: String): Flow<List<FinancialPlanItemRecord>>
    fun observeSavingsGoals(userId: String, ledgerId: String): Flow<List<SavingsGoalRecord>>

    suspend fun createPlan(
        userId: String,
        ledgerId: String,
        name: String,
        currencyCode: String,
        periodStartMillis: Long,
        periodEndMillis: Long,
        plannedIncomeMinor: Long,
        emergencyReserveMinor: Long,
        status: FinancialPlanStatus = FinancialPlanStatus.ACTIVE,
        notes: String? = null
    ): Result<FinancialPlanRecord>

    suspend fun upsertPlanItem(
        userId: String,
        ledgerId: String,
        planId: String,
        title: String,
        category: PlanItemCategory,
        currencyCode: String,
        targetAmountMinor: Long,
        allocatedAmountMinor: Long,
        priorityOrder: Int
    ): Result<FinancialPlanItemRecord>

    suspend fun upsertSavingsGoal(
        userId: String,
        existingId: String? = null,
        ledgerId: String,
        name: String,
        currencyCode: String,
        targetAmountMinor: Long,
        savedAmountMinor: Long,
        targetDateMillis: Long?,
        status: SavingsGoalStatus = SavingsGoalStatus.ACTIVE,
        notes: String? = null
    ): Result<SavingsGoalRecord>
}

interface AuditRepository {
    fun observeAuditLogs(userId: String, ledgerId: String? = null, limit: Int = 100): Flow<List<AuditLogRecord>>
    suspend fun logEvent(
        userId: String,
        ledgerId: String?,
        entityType: String,
        entityId: String,
        action: AuditAction,
        summary: String,
        demoData: Boolean = false
    )
}

interface DemoDataController {
    suspend fun seedIsolatedDemoLedger(userId: String): Result<LedgerRecord>
    suspend fun resetDemoDataSafely(userId: String): Result<Int>
    suspend fun hasDemoLedger(userId: String): Boolean
}
