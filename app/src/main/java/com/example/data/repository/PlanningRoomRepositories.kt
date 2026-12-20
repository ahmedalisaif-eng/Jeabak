package com.example.data.repository

import com.example.data.local.BudgetEntity
import com.example.data.local.CoreReferenceDao
import com.example.data.local.ExpenseRecordEntity
import com.example.data.local.FinancialPlanEntity
import com.example.data.local.FinancialPlanItemEntity
import com.example.data.local.IncomeRecordEntity
import com.example.data.local.PlanningDao
import com.example.data.local.SavingsGoalEntity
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
import com.example.domain.repository.CashFlowRepository
import com.example.domain.repository.PlanningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

class PlanningRoomRepository(
    private val planningDao: PlanningDao,
    private val coreDao: CoreReferenceDao
) : CashFlowRepository, PlanningRepository {

    fun observeAllIncomeRecords(userId: String): Flow<List<IncomeRecordItem>> =
        planningDao.observeAllIncomeRecords(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllExpenseRecords(userId: String): Flow<List<ExpenseRecordItem>> =
        planningDao.observeAllExpenseRecords(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllBudgets(userId: String): Flow<List<BudgetRecord>> =
        planningDao.observeAllBudgets(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllPlans(userId: String): Flow<List<FinancialPlanRecord>> =
        planningDao.observeAllPlans(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllPlanItems(userId: String): Flow<List<FinancialPlanItemRecord>> =
        planningDao.observeAllPlanItems(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllSavingsGoals(userId: String): Flow<List<SavingsGoalRecord>> =
        planningDao.observeAllSavingsGoals(userId).map { list -> list.map { it.toDomain() } }

    suspend fun deleteSavingsGoal(userId: String, goalId: String): Boolean =
        planningDao.deleteSavingsGoal(userId, goalId) > 0

    suspend fun deleteExpense(userId: String, expenseId: String): Boolean =
        planningDao.deleteExpense(userId, expenseId) > 0

    suspend fun deleteIncome(userId: String, incomeId: String): Boolean =
        planningDao.deleteIncome(userId, incomeId) > 0

    suspend fun resolvePrimaryLedgerId(userId: String): String? =
        coreDao.observeProductionLedgers(userId).first().firstOrNull()?.id

    override fun observeIncomeRecords(userId: String, ledgerId: String): Flow<List<IncomeRecordItem>> =
        planningDao.observeIncomeRecords(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override fun observeExpenseRecords(userId: String, ledgerId: String): Flow<List<ExpenseRecordItem>> =
        planningDao.observeExpenseRecords(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override fun observeBudgets(userId: String, ledgerId: String): Flow<List<BudgetRecord>> =
        planningDao.observeBudgets(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override suspend fun addIncome(
        userId: String,
        ledgerId: String,
        sourceName: String,
        category: String,
        currencyCode: String,
        amountMinor: Long,
        receivedAtMillis: Long,
        recurring: Boolean,
        notes: String?
    ): Result<IncomeRecordItem> {
        val code = currencyCode.trim().uppercase()
        if (sourceName.isBlank() || amountMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Invalid income record"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val now = System.currentTimeMillis()
        val entity = IncomeRecordEntity(
            id = newId("inc"),
            userId = userId,
            ledgerId = ledgerId,
            sourceName = sourceName.trim().take(120),
            category = category.trim().ifBlank { "GENERAL" }.take(60),
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            amountMinor = amountMinor,
            receivedAtMillis = receivedAtMillis,
            recurring = recurring,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = ledger.demoLedger,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        planningDao.upsertIncome(entity)
        return Result.success(entity.toDomain())
    }

    override suspend fun addExpense(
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
    ): Result<ExpenseRecordItem> {
        val code = currencyCode.trim().uppercase()
        if (title.isBlank() || amountMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Invalid expense record"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val now = System.currentTimeMillis()
        val entity = ExpenseRecordEntity(
            id = newId("exp"),
            userId = userId,
            ledgerId = ledgerId,
            title = title.trim().take(120),
            category = category.trim().ifBlank { "GENERAL" }.take(60),
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            amountMinor = amountMinor,
            paymentMethod = paymentMethod.name,
            spentAtMillis = spentAtMillis,
            recurring = recurring,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = ledger.demoLedger,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        planningDao.upsertExpense(entity)
        return Result.success(entity.toDomain())
    }

    override suspend fun upsertBudget(
        userId: String,
        ledgerId: String,
        category: String,
        periodType: BudgetPeriodType,
        periodKey: String,
        currencyCode: String,
        allocatedMinor: Long,
        warningThresholdPercent: Int
    ): Result<BudgetRecord> {
        val code = currencyCode.trim().uppercase()
        val cleanCategory = category.trim().uppercase()
        val cleanPeriod = periodKey.trim()
        if (cleanCategory.isEmpty() || cleanPeriod.isEmpty() || allocatedMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Invalid budget payload"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val existing = planningDao.getBudget(ledgerId, cleanCategory, cleanPeriod, code)
        val now = System.currentTimeMillis()
        val entity = BudgetEntity(
            id = existing?.id ?: newId("bdg"),
            userId = userId,
            ledgerId = ledgerId,
            category = cleanCategory.take(60),
            periodType = periodType.name,
            periodKey = cleanPeriod.take(30),
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            allocatedMinor = allocatedMinor,
            warningThresholdPercent = warningThresholdPercent.coerceIn(1, 100),
            active = true,
            demoData = ledger.demoLedger,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        planningDao.upsertBudget(entity)
        return Result.success(entity.toDomain())
    }

    override fun observePlans(userId: String, ledgerId: String): Flow<List<FinancialPlanRecord>> =
        planningDao.observePlans(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override fun observePlanItems(userId: String, planId: String): Flow<List<FinancialPlanItemRecord>> =
        planningDao.observePlanItems(userId, planId).map { list -> list.map { it.toDomain() } }

    override fun observeSavingsGoals(userId: String, ledgerId: String): Flow<List<SavingsGoalRecord>> =
        planningDao.observeSavingsGoals(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override suspend fun createPlan(
        userId: String,
        ledgerId: String,
        name: String,
        currencyCode: String,
        periodStartMillis: Long,
        periodEndMillis: Long,
        plannedIncomeMinor: Long,
        emergencyReserveMinor: Long,
        status: FinancialPlanStatus,
        notes: String?
    ): Result<FinancialPlanRecord> {
        val code = currencyCode.trim().uppercase()
        if (name.isBlank() || periodEndMillis <= periodStartMillis || plannedIncomeMinor < 0L || emergencyReserveMinor < 0L) {
            return Result.failure(IllegalArgumentException("Invalid financial plan parameters"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val now = System.currentTimeMillis()
        val entity = FinancialPlanEntity(
            id = newId("pln"),
            userId = userId,
            ledgerId = ledgerId,
            name = name.trim().take(120),
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            periodStartMillis = periodStartMillis,
            periodEndMillis = periodEndMillis,
            plannedIncomeMinor = plannedIncomeMinor,
            emergencyReserveMinor = emergencyReserveMinor,
            status = status.name,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = ledger.demoLedger,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        planningDao.upsertPlan(entity)
        return Result.success(entity.toDomain())
    }

    override suspend fun upsertPlanItem(
        userId: String,
        ledgerId: String,
        planId: String,
        title: String,
        category: PlanItemCategory,
        currencyCode: String,
        targetAmountMinor: Long,
        allocatedAmountMinor: Long,
        priorityOrder: Int
    ): Result<FinancialPlanItemRecord> {
        val code = currencyCode.trim().uppercase()
        if (title.isBlank() || targetAmountMinor < 0L || allocatedAmountMinor < 0L) {
            return Result.failure(IllegalArgumentException("Invalid plan item"))
        }
        val plan = planningDao.getPlanById(userId, planId)
            ?: return Result.failure(IllegalStateException("Financial plan not found"))
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val now = System.currentTimeMillis()
        val entity = FinancialPlanItemEntity(
            id = newId("pli"),
            userId = userId,
            ledgerId = ledgerId,
            planId = planId,
            title = title.trim().take(120),
            category = category.name,
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            targetAmountMinor = targetAmountMinor,
            allocatedAmountMinor = allocatedAmountMinor,
            priorityOrder = priorityOrder,
            demoData = plan.demoData,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        planningDao.upsertPlanItem(entity)
        return Result.success(entity.toDomain())
    }

    override suspend fun upsertSavingsGoal(
        userId: String,
        existingId: String?,
        ledgerId: String,
        name: String,
        currencyCode: String,
        targetAmountMinor: Long,
        savedAmountMinor: Long,
        targetDateMillis: Long?,
        status: SavingsGoalStatus,
        notes: String?
    ): Result<SavingsGoalRecord> {
        val code = currencyCode.trim().uppercase()
        if (name.isBlank() || targetAmountMinor <= 0L || savedAmountMinor < 0L) {
            return Result.failure(IllegalArgumentException("Invalid savings goal"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val existing = existingId?.let { planningDao.getSavingsGoalById(userId, it) }
        val now = System.currentTimeMillis()
        val entity = SavingsGoalEntity(
            id = existing?.id ?: newId("svg"),
            userId = userId,
            ledgerId = ledgerId,
            name = name.trim().take(120),
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            targetAmountMinor = targetAmountMinor,
            savedAmountMinor = savedAmountMinor,
            targetDateMillis = targetDateMillis,
            status = status.name,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = ledger.demoLedger,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        planningDao.upsertSavingsGoal(entity)
        return Result.success(entity.toDomain())
    }

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"
}
