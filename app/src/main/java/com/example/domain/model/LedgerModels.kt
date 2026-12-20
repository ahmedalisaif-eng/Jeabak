package com.example.domain.model

enum class LedgerType {
    PERSONAL,
    BUSINESS;

    companion object {
        fun fromRaw(raw: String?): LedgerType =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class LedgerFilter {
    ALL,
    PERSONAL,
    BUSINESS
}

enum class UsageMode {
    PERSONAL,
    BUSINESS,
    BOTH;

    companion object {
        fun fromRaw(raw: String?): UsageMode =
            entries.firstOrNull { it.name == raw } ?: BOTH
    }
}

enum class RelationshipType {
    CLIENT,
    SUPPLIER,
    PERSONAL;

    companion object {
        fun fromRaw(raw: String?): RelationshipType =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class DebtDirection {
    RECEIVABLE, // مستحق لك
    PAYABLE;    // مستحق عليك

    companion object {
        fun fromRaw(raw: String?): DebtDirection =
            entries.firstOrNull { it.name == raw } ?: RECEIVABLE
    }
}

enum class DebtStatus {
    ACTIVE,
    PARTIAL,
    SETTLED,
    OVERDUE;

    companion object {
        fun fromRaw(raw: String?): DebtStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class FinancialFlowDirection {
    INCREASE_DEBT,
    DECREASE_DEBT,
    INFLOW,
    OUTFLOW,
    INTERNAL_TRANSFER,
    REVERSAL_ENTRY;

    companion object {
        fun fromRaw(raw: String?): FinancialFlowDirection =
            entries.firstOrNull { it.name == raw } ?: INCREASE_DEBT
    }
}

enum class TransactionType {
    DEBT_CREATED,
    DEBT_INCREASE,
    PAYMENT_RECEIVED,
    PAYMENT_MADE,
    SETTLEMENT,
    ADJUSTMENT_INCREASE,
    ADJUSTMENT_REDUCTION,
    OVERPAYMENT_EXCESS,
    REVERSAL,
    INCOME,
    EXPENSE,
    INTERNAL_TRANSFER;

    fun defaultFlowDirection(): FinancialFlowDirection = when (this) {
        DEBT_CREATED,
        DEBT_INCREASE,
        ADJUSTMENT_INCREASE -> FinancialFlowDirection.INCREASE_DEBT
        PAYMENT_RECEIVED,
        PAYMENT_MADE,
        SETTLEMENT,
        ADJUSTMENT_REDUCTION -> FinancialFlowDirection.DECREASE_DEBT
        OVERPAYMENT_EXCESS,
        INCOME -> FinancialFlowDirection.INFLOW
        EXPENSE -> FinancialFlowDirection.OUTFLOW
        INTERNAL_TRANSFER -> FinancialFlowDirection.INTERNAL_TRANSFER
        REVERSAL -> FinancialFlowDirection.REVERSAL_ENTRY
    }

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: PAYMENT_RECEIVED
    }
}

enum class PaymentMethod {
    BANK_TRANSFER,
    CASH,
    MADA_CARD,
    OTHER;

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: BANK_TRANSFER
    }
}

enum class CreditLimitStatus {
    NONE,
    SAFE,      // < 75%
    WARNING,   // 75% .. 89%
    CRITICAL,  // 90% .. 99%
    REACHED    // >= 100%
}

enum class SyncStatus {
    PENDING,
    SYNCED,
    FAILED
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: LIGHT
    }
}

data class PersonItem(
    val id: String,
    val userId: String,
    val ledgerType: LedgerType,
    val name: String,
    val phone: String?,
    val relationshipType: RelationshipType,
    val creditLimitMinor: Long?,
    val notes: String?,
    val archived: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus,
    val ledgerId: String? = null,
    val currencyCode: String = "SAR",
    val demoData: Boolean = false
)

data class DebtItem(
    val id: String,
    val userId: String,
    val ledgerType: LedgerType,
    val personId: String,
    val direction: DebtDirection,
    val title: String,
    val principalMinor: Long,
    val remainingMinor: Long,
    val status: DebtStatus,
    val dueDateMillis: Long?,
    val notes: String?,
    val hasInstallments: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus,
    val ledgerId: String? = null,
    val currencyCode: String = "SAR",
    val currencyPrecision: Int = 2,
    val demoData: Boolean = false
)

data class TransactionItem(
    val id: String,
    val userId: String,
    val ledgerType: LedgerType,
    val personId: String,
    val debtId: String,
    val type: TransactionType,
    val amountMinor: Long,
    val paymentMethod: PaymentMethod,
    val balanceAfterMinor: Long,
    val referenceCode: String,
    val notes: String?,
    val occurredAtMillis: Long,
    val reversed: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: SyncStatus,
    val ledgerId: String? = null,
    val currencyCode: String = "SAR",
    val currencyPrecision: Int = 2,
    val idempotencyKey: String? = null,
    val demoData: Boolean = false
)

data class PersonBalanceSummary(
    val person: PersonItem,
    val receivableMinor: Long,
    val payableMinor: Long,
    val netBalanceMinor: Long,
    val creditUtilizationPercent: Int,
    val creditLimitStatus: CreditLimitStatus,
    val remainingCreditMinor: Long?,
    val activeDebtCount: Int,
    val overdueDebtCount: Int,
    val lastActivityMillis: Long?
)

data class DashboardSummary(
    val totalReceivableMinor: Long,
    val totalPayableMinor: Long,
    val netPositionMinor: Long,
    val surplusRatioPercent: Int,
    val receivableCounterpartyCount: Int,
    val payableCounterpartyCount: Int,
    val activeDebtCount: Int,
    val overdueDebtCount: Int,
    val topCreditWarningPerson: PersonBalanceSummary?,
    val totalCollectedMinor: Long,
    val collectionRatePercent: Int
)

data class PaymentPreview(
    val isValid: Boolean,
    val paymentMinor: Long,
    val remainingAfterMinor: Long,
    val isFullSettlement: Boolean
)

data class ReversalOutcome(
    val newRemainingMinor: Long,
    val newStatus: DebtStatus
)
