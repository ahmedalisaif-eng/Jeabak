package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.BudgetPeriodType
import com.example.domain.model.BudgetRecord
import com.example.domain.model.ExpenseRecordItem
import com.example.domain.model.FinancialPlanItemRecord
import com.example.domain.model.FinancialPlanRecord
import com.example.domain.model.FinancialPlanStatus
import com.example.domain.model.IncomeRecordItem
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlanItemCategory
import com.example.domain.model.SavingsGoalRecord
import com.example.domain.model.SavingsGoalStatus
import com.example.domain.model.SyncStatus

@Entity(
    tableName = "income_records",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "receivedAtMillis"]),
        Index(value = ["ledgerId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class IncomeRecordEntity(
    @PrimaryKey val id: String,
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
    val syncStatus: String
) {
    fun toDomain(): IncomeRecordItem = IncomeRecordItem(
        id, userId, ledgerId, sourceName, category, currencyCode, currencyPrecision,
        amountMinor, receivedAtMillis, recurring, notes, demoData, createdAtMillis,
        updatedAtMillis, runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "expense_records",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "spentAtMillis"]),
        Index(value = ["ledgerId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class ExpenseRecordEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val title: String,
    val category: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val paymentMethod: String,
    val spentAtMillis: Long,
    val recurring: Boolean,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): ExpenseRecordItem = ExpenseRecordItem(
        id, userId, ledgerId, title, category, currencyCode, currencyPrecision,
        amountMinor, PaymentMethod.fromRaw(paymentMethod), spentAtMillis, recurring, notes,
        demoData, createdAtMillis, updatedAtMillis,
        runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId"]),
        Index(value = ["ledgerId", "category", "periodKey", "currencyCode"], unique = true),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val category: String,
    val periodType: String,
    val periodKey: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val allocatedMinor: Long,
    val warningThresholdPercent: Int,
    val active: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): BudgetRecord = BudgetRecord(
        id, userId, ledgerId, category, BudgetPeriodType.fromRaw(periodType), periodKey,
        currencyCode, currencyPrecision, allocatedMinor, warningThresholdPercent, active,
        demoData, createdAtMillis, updatedAtMillis,
        runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "financial_plans",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "status"]),
        Index(value = ["ledgerId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class FinancialPlanEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val name: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val plannedIncomeMinor: Long,
    val emergencyReserveMinor: Long,
    val status: String,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): FinancialPlanRecord = FinancialPlanRecord(
        id, userId, ledgerId, name, currencyCode, currencyPrecision, periodStartMillis,
        periodEndMillis, plannedIncomeMinor, emergencyReserveMinor,
        FinancialPlanStatus.fromRaw(status), notes, demoData, createdAtMillis,
        updatedAtMillis, runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "financial_plan_items",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = FinancialPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "planId", "priorityOrder"]),
        Index(value = ["ledgerId"]),
        Index(value = ["planId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class FinancialPlanItemEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val planId: String,
    val title: String,
    val category: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val targetAmountMinor: Long,
    val allocatedAmountMinor: Long,
    val priorityOrder: Int,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): FinancialPlanItemRecord = FinancialPlanItemRecord(
        id, userId, ledgerId, planId, title, PlanItemCategory.fromRaw(category),
        currencyCode, currencyPrecision, targetAmountMinor, allocatedAmountMinor,
        priorityOrder, demoData, createdAtMillis, updatedAtMillis,
        runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "savings_goals",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "status"]),
        Index(value = ["ledgerId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val name: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val targetAmountMinor: Long,
    val savedAmountMinor: Long,
    val targetDateMillis: Long?,
    val status: String,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): SavingsGoalRecord = SavingsGoalRecord(
        id, userId, ledgerId, name, currencyCode, currencyPrecision,
        targetAmountMinor, savedAmountMinor, targetDateMillis,
        SavingsGoalStatus.fromRaw(status), notes, demoData, createdAtMillis,
        updatedAtMillis, runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

fun IncomeRecordItem.toEntity(): IncomeRecordEntity = IncomeRecordEntity(
    id, userId, ledgerId, sourceName, category, currencyCode.uppercase(), currencyPrecision,
    amountMinor, receivedAtMillis, recurring, notes, demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)

fun ExpenseRecordItem.toEntity(): ExpenseRecordEntity = ExpenseRecordEntity(
    id, userId, ledgerId, title, category, currencyCode.uppercase(), currencyPrecision,
    amountMinor, paymentMethod.name, spentAtMillis, recurring, notes, demoData,
    createdAtMillis, updatedAtMillis, syncStatus.name
)

fun BudgetRecord.toEntity(): BudgetEntity = BudgetEntity(
    id, userId, ledgerId, category, periodType.name, periodKey, currencyCode.uppercase(),
    currencyPrecision, allocatedMinor, warningThresholdPercent, active, demoData,
    createdAtMillis, updatedAtMillis, syncStatus.name
)

fun FinancialPlanRecord.toEntity(): FinancialPlanEntity = FinancialPlanEntity(
    id, userId, ledgerId, name, currencyCode.uppercase(), currencyPrecision, periodStartMillis,
    periodEndMillis, plannedIncomeMinor, emergencyReserveMinor, status.name, notes,
    demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)

fun FinancialPlanItemRecord.toEntity(): FinancialPlanItemEntity = FinancialPlanItemEntity(
    id, userId, ledgerId, planId, title, category.name, currencyCode.uppercase(),
    currencyPrecision, targetAmountMinor, allocatedAmountMinor, priorityOrder, demoData,
    createdAtMillis, updatedAtMillis, syncStatus.name
)

fun SavingsGoalRecord.toEntity(): SavingsGoalEntity = SavingsGoalEntity(
    id, userId, ledgerId, name, currencyCode.uppercase(), currencyPrecision, targetAmountMinor,
    savedAmountMinor, targetDateMillis, status.name, notes, demoData,
    createdAtMillis, updatedAtMillis, syncStatus.name
)
