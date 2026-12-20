package com.example.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/**
 * Dedicated DAO for full-snapshot backup/restore and lightweight widget summary queries.
 * Adding a DAO does not change the Room schema version.
 */
@Dao
interface BackupDao {

    // --- Full snapshot reads (excludes isolated demo rows) ---
    @Query("SELECT * FROM currencies ORDER BY sortOrder ASC")
    suspend fun getAllCurrenciesOnce(): List<CurrencyEntity>

    @Query("SELECT * FROM user_profiles WHERE userId = :userId LIMIT 1")
    suspend fun getUserProfileOnce(userId: String): UserProfileEntity?

    @Query("SELECT * FROM ledgers WHERE userId = :userId AND demoLedger = 0")
    suspend fun getLedgersOnce(userId: String): List<LedgerEntity>

    @Query("SELECT * FROM payments WHERE userId = :userId AND demoData = 0")
    suspend fun getPaymentsOnce(userId: String): List<PaymentEntity>

    @Query("SELECT * FROM settlements WHERE userId = :userId AND demoData = 0")
    suspend fun getSettlementsOnce(userId: String): List<SettlementEntity>

    @Query("SELECT * FROM installment_schedules WHERE userId = :userId AND demoData = 0")
    suspend fun getSchedulesOnce(userId: String): List<InstallmentScheduleEntity>

    @Query("SELECT * FROM installments WHERE userId = :userId AND demoData = 0")
    suspend fun getInstallmentsOnce(userId: String): List<InstallmentEntity>

    @Query("SELECT * FROM credit_limits WHERE userId = :userId AND demoData = 0")
    suspend fun getCreditLimitsOnce(userId: String): List<CreditLimitEntity>

    @Query("SELECT * FROM payment_promises WHERE userId = :userId AND demoData = 0")
    suspend fun getPromisesOnce(userId: String): List<PaymentPromiseEntity>

    @Query("SELECT * FROM reminders WHERE userId = :userId AND demoData = 0")
    suspend fun getRemindersOnce(userId: String): List<ReminderEntity>

    @Query("SELECT * FROM attachments WHERE userId = :userId AND demoData = 0")
    suspend fun getAttachmentsOnce(userId: String): List<AttachmentEntity>

    @Query("SELECT * FROM income_records WHERE userId = :userId AND demoData = 0")
    suspend fun getIncomeRecordsOnce(userId: String): List<IncomeRecordEntity>

    @Query("SELECT * FROM expense_records WHERE userId = :userId AND demoData = 0")
    suspend fun getExpenseRecordsOnce(userId: String): List<ExpenseRecordEntity>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND demoData = 0")
    suspend fun getBudgetsOnce(userId: String): List<BudgetEntity>

    @Query("SELECT * FROM financial_plans WHERE userId = :userId AND demoData = 0")
    suspend fun getPlansOnce(userId: String): List<FinancialPlanEntity>

    @Query("SELECT * FROM financial_plan_items WHERE userId = :userId AND demoData = 0")
    suspend fun getPlanItemsOnce(userId: String): List<FinancialPlanItemEntity>

    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND demoData = 0")
    suspend fun getSavingsGoalsOnce(userId: String): List<SavingsGoalEntity>

    @Query("SELECT * FROM exchange_rates WHERE userId = :userId")
    suspend fun getExchangeRatesOnce(userId: String): List<ExchangeRateEntity>

    @Query("SELECT * FROM audit_logs WHERE userId = :userId AND demoData = 0 ORDER BY createdAtMillis DESC LIMIT 500")
    suspend fun getAuditLogsOnce(userId: String): List<AuditLogEntity>

    // --- Lightweight bounded widget queries ---
    @Query("SELECT * FROM reminders WHERE userId = :userId AND demoData = 0 AND status IN ('SCHEDULED', 'SNOOZED') ORDER BY scheduledAtMillis ASC LIMIT :limit")
    suspend fun getUpcomingRemindersLimited(userId: String, limit: Int): List<ReminderEntity>

    @Query("SELECT COUNT(*) FROM reminders WHERE userId = :userId AND demoData = 0 AND status IN ('SCHEDULED', 'SNOOZED')")
    suspend fun countActiveReminders(userId: String): Int

    @Query("SELECT * FROM financial_plans WHERE userId = :userId AND demoData = 0 AND status = 'ACTIVE' ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getActivePlanOnce(userId: String): FinancialPlanEntity?

    @Query("SELECT * FROM expense_records WHERE userId = :userId AND demoData = 0 AND spentAtMillis >= :startMillis")
    suspend fun getExpensesSinceOnce(userId: String, startMillis: Long): List<ExpenseRecordEntity>

    // --- Bulk upserts (FK-safe parent-before-child ordering enforced by caller) ---
    @Upsert suspend fun upsertCurrencies(items: List<CurrencyEntity>)
    @Upsert suspend fun upsertUserProfile(item: UserProfileEntity)
    @Upsert suspend fun upsertLedgers(items: List<LedgerEntity>)
    @Upsert suspend fun upsertPeople(items: List<PersonEntity>)
    @Upsert suspend fun upsertDebts(items: List<DebtEntity>)
    @Upsert suspend fun upsertTransactions(items: List<TransactionEntity>)
    @Upsert suspend fun upsertPayments(items: List<PaymentEntity>)
    @Upsert suspend fun upsertSettlements(items: List<SettlementEntity>)
    @Upsert suspend fun upsertSchedules(items: List<InstallmentScheduleEntity>)
    @Upsert suspend fun upsertInstallments(items: List<InstallmentEntity>)
    @Upsert suspend fun upsertCreditLimits(items: List<CreditLimitEntity>)
    @Upsert suspend fun upsertPromises(items: List<PaymentPromiseEntity>)
    @Upsert suspend fun upsertReminders(items: List<ReminderEntity>)
    @Upsert suspend fun upsertAttachments(items: List<AttachmentEntity>)
    @Upsert suspend fun upsertIncomeRecords(items: List<IncomeRecordEntity>)
    @Upsert suspend fun upsertExpenseRecords(items: List<ExpenseRecordEntity>)
    @Upsert suspend fun upsertBudgets(items: List<BudgetEntity>)
    @Upsert suspend fun upsertPlans(items: List<FinancialPlanEntity>)
    @Upsert suspend fun upsertPlanItems(items: List<FinancialPlanItemEntity>)
    @Upsert suspend fun upsertSavingsGoals(items: List<SavingsGoalEntity>)
    @Upsert suspend fun upsertExchangeRates(items: List<ExchangeRateEntity>)
    @Upsert suspend fun upsertAuditLogs(items: List<AuditLogEntity>)

    // --- Child-before-parent deletes for atomic overwrite restore ---
    @Query("DELETE FROM installments WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionInstallments(userId: String)
    @Query("DELETE FROM installment_schedules WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionSchedules(userId: String)
    @Query("DELETE FROM payment_promises WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionPromises(userId: String)
    @Query("DELETE FROM reminders WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionReminders(userId: String)
    @Query("DELETE FROM attachments WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionAttachments(userId: String)
    @Query("DELETE FROM credit_limits WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionCreditLimits(userId: String)
    @Query("DELETE FROM settlements WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionSettlements(userId: String)
    @Query("DELETE FROM payments WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionPayments(userId: String)
    @Query("DELETE FROM transactions WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionTransactions(userId: String)
    @Query("DELETE FROM debts WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionDebts(userId: String)
    @Query("DELETE FROM people WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionPeople(userId: String)
    @Query("DELETE FROM financial_plan_items WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionPlanItems(userId: String)
    @Query("DELETE FROM financial_plans WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionPlans(userId: String)
    @Query("DELETE FROM savings_goals WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionSavingsGoals(userId: String)
    @Query("DELETE FROM budgets WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionBudgets(userId: String)
    @Query("DELETE FROM expense_records WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionExpenses(userId: String)
    @Query("DELETE FROM income_records WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionIncome(userId: String)
    @Query("DELETE FROM exchange_rates WHERE userId = :userId") suspend fun deleteProductionExchangeRates(userId: String)
    @Query("DELETE FROM audit_logs WHERE userId = :userId AND demoData = 0") suspend fun deleteProductionAuditLogs(userId: String)
    @Query("DELETE FROM ledgers WHERE userId = :userId AND demoLedger = 0") suspend fun deleteProductionLedgers(userId: String)
}
