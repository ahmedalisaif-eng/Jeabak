package com.example.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Domain models and enumerations supporting the normalized JEEBAK Room database (v2).
 * All monetary amounts use integer minor units (Long) paired with an explicit ISO currencyCode
 * and currencyPrecision (decimal digits). Float and Double are strictly prohibited.
 */

enum class InstallmentFrequency {
    WEEKLY,
    BIWEEKLY,
    MONTHLY,
    QUARTERLY,
    CUSTOM;

    companion object {
        fun fromRaw(raw: String?): InstallmentFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class InstallmentScheduleStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): InstallmentScheduleStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class InstallmentStatus {
    PENDING,
    PARTIAL,
    PAID,
    OVERDUE,
    WAIVED;

    companion object {
        fun fromRaw(raw: String?): InstallmentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class SettlementKind {
    FULL_PAYMENT,
    NEGOTIATED_SETTLEMENT,
    WRITE_OFF,
    OFFSET;

    companion object {
        fun fromRaw(raw: String?): SettlementKind =
            entries.firstOrNull { it.name == raw } ?: FULL_PAYMENT
    }
}

enum class PromiseStatus {
    PENDING,
    KEPT,
    BROKEN,
    SNOOZED,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): PromiseStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ReminderTargetType {
    DEBT,
    INSTALLMENT,
    PAYMENT_PROMISE,
    CREDIT_LIMIT,
    BUDGET,
    SAVINGS_GOAL;

    companion object {
        fun fromRaw(raw: String?): ReminderTargetType =
            entries.firstOrNull { it.name == raw } ?: DEBT
    }
}

enum class ReminderStatus {
    SCHEDULED,
    TRIGGERED,
    SNOOZED,
    DISMISSED,
    COMPLETED;

    companion object {
        fun fromRaw(raw: String?): ReminderStatus =
            entries.firstOrNull { it.name == raw } ?: SCHEDULED
    }
}

enum class ReminderRepeatRule {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY;

    companion object {
        fun fromRaw(raw: String?): ReminderRepeatRule =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class AttachmentOwnerType {
    DEBT,
    PAYMENT,
    SETTLEMENT,
    TRANSACTION,
    INCOME,
    EXPENSE,
    PERSON;

    companion object {
        fun fromRaw(raw: String?): AttachmentOwnerType =
            entries.firstOrNull { it.name == raw } ?: TRANSACTION
    }
}

enum class BudgetPeriodType {
    WEEKLY,
    MONTHLY,
    QUARTERLY,
    YEARLY;

    companion object {
        fun fromRaw(raw: String?): BudgetPeriodType =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class FinancialPlanStatus {
    DRAFT,
    ACTIVE,
    ARCHIVED;

    companion object {
        fun fromRaw(raw: String?): FinancialPlanStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class PlanItemCategory {
    DEBT_REPAYMENT,
    FIXED_EXPENSE,
    SAVINGS,
    EMERGENCY_RESERVE,
    DISCRETIONARY,
    INCOME_TARGET;

    companion object {
        fun fromRaw(raw: String?): PlanItemCategory =
            entries.firstOrNull { it.name == raw } ?: FIXED_EXPENSE
    }
}

enum class SavingsGoalStatus {
    ACTIVE,
    COMPLETED,
    PAUSED,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): SavingsGoalStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class ExchangeRateSource {
    MANUAL,
    USER_CONFIRMED_QUOTE;

    companion object {
        fun fromRaw(raw: String?): ExchangeRateSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class AuditAction {
    CREATE,
    UPDATE,
    REVERSE,
    ARCHIVE,
    SETTLE,
    MIGRATE,
    DEMO_SEED,
    DEMO_RESET;

    companion object {
        fun fromRaw(raw: String?): AuditAction =
            entries.firstOrNull { it.name == raw } ?: CREATE
    }
}

data class UserProfileRecord(
    val userId: String,
    val displayName: String,
    val email: String?,
    val defaultCurrencyCode: String,
    val usageMode: UsageMode,
    val languageTag: String,
    val activeLedgerId: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class CurrencyRecord(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val symbolAr: String,
    val symbolEn: String,
    val minorUnitDigits: Int,
    val enabled: Boolean,
    val sortOrder: Int
)

data class LedgerRecord(
    val id: String,
    val userId: String,
    val name: String,
    val type: LedgerType,
    val defaultCurrencyCode: String,
    val demoLedger: Boolean,
    val archived: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class PaymentRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val debtId: String,
    val personId: String,
    val transactionId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val paymentMethod: PaymentMethod,
    val paidAtMillis: Long,
    val notes: String?,
    val reversed: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class SettlementRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val debtId: String,
    val personId: String,
    val transactionId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val kind: SettlementKind,
    val settledAmountMinor: Long,
    val waivedAmountMinor: Long,
    val settledAtMillis: Long,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class InstallmentScheduleRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val debtId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val totalPrincipalMinor: Long,
    val installmentCount: Int,
    val frequency: InstallmentFrequency,
    val startDateMillis: Long,
    val status: InstallmentScheduleStatus,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class InstallmentRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val scheduleId: String,
    val debtId: String,
    val installmentNumber: Int,
    val currencyCode: String,
    val currencyPrecision: Int,
    val dueAmountMinor: Long,
    val paidAmountMinor: Long,
    val dueDateMillis: Long,
    val paidAtMillis: Long?,
    val status: InstallmentStatus,
    val paymentId: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class CreditLimitRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val personId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val limitMinor: Long,
    val warningThresholdPercent: Int,
    val criticalThresholdPercent: Int,
    val blockOnExceed: Boolean = false,
    val notes: String?,
    val active: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class PaymentPromiseRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val personId: String,
    val debtId: String?,
    val currencyCode: String,
    val currencyPrecision: Int,
    val promisedAmountMinor: Long,
    val promisedDateMillis: Long,
    val status: PromiseStatus,
    val fulfilledTransactionId: String?,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class ReminderRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val targetType: ReminderTargetType,
    val targetId: String,
    val title: String,
    val message: String?,
    val scheduledAtMillis: Long,
    val snoozedUntilMillis: Long?,
    val repeatRule: ReminderRepeatRule = ReminderRepeatRule.NONE,
    val workRequestId: String? = null,
    val status: ReminderStatus,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class AttachmentRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val ownerType: AttachmentOwnerType,
    val ownerId: String,
    val fileName: String,
    val mimeType: String,
    val localUri: String,
    val sizeBytes: Long,
    val checksumSha256: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class IncomeRecordItem(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val sourceName: String,
    val category: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val receivedAtMillis: Long,
    val recurring: Boolean,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class ExpenseRecordItem(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val title: String,
    val category: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val paymentMethod: PaymentMethod,
    val spentAtMillis: Long,
    val recurring: Boolean,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class BudgetRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val category: String,
    val periodType: BudgetPeriodType,
    val periodKey: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val allocatedMinor: Long,
    val warningThresholdPercent: Int,
    val active: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class FinancialPlanRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val name: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val plannedIncomeMinor: Long,
    val emergencyReserveMinor: Long,
    val status: FinancialPlanStatus,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class FinancialPlanItemRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val planId: String,
    val title: String,
    val category: PlanItemCategory,
    val currencyCode: String,
    val currencyPrecision: Int,
    val targetAmountMinor: Long,
    val allocatedAmountMinor: Long,
    val priorityOrder: Int,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class SavingsGoalRecord(
    val id: String,
    val userId: String,
    val ledgerId: String,
    val name: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val targetAmountMinor: Long,
    val savedAmountMinor: Long,
    val targetDateMillis: Long?,
    val status: SavingsGoalStatus,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus
)

data class ExchangeRateRecord(
    val id: String,
    val userId: String,
    val ledgerId: String?,
    val baseCurrencyCode: String,
    val quoteCurrencyCode: String,
    val rate: BigDecimal,
    val roundingMode: RoundingMode,
    val source: ExchangeRateSource,
    val effectiveAtMillis: Long,
    val notes: String?,
    val createdAtMillis: Long
)

data class AuditLogRecord(
    val id: String,
    val userId: String,
    val ledgerId: String?,
    val entityType: String,
    val entityId: String,
    val action: AuditAction,
    val summary: String,
    val createdAtMillis: Long,
    val demoData: Boolean
)

data class ConvertedMoney(
    val sourceMinor: Long,
    val sourceCurrencyCode: String,
    val sourcePrecision: Int,
    val targetMinor: Long,
    val targetCurrencyCode: String,
    val targetPrecision: Int,
    val rateUsed: BigDecimal,
    val roundingMode: RoundingMode,
    val exchangeRateId: String
)
