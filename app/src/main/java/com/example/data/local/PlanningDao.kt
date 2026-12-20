package com.example.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanningDao {

    // --- Income Records ---
    @Query("SELECT * FROM income_records WHERE userId = :userId AND demoData = 0 ORDER BY receivedAtMillis DESC")
    fun observeAllIncomeRecords(userId: String): Flow<List<IncomeRecordEntity>>

    @Query("SELECT * FROM income_records WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY receivedAtMillis DESC")
    fun observeIncomeRecords(userId: String, ledgerId: String): Flow<List<IncomeRecordEntity>>

    @Upsert
    suspend fun upsertIncome(record: IncomeRecordEntity)

    @Query("DELETE FROM income_records WHERE userId = :userId AND id = :incomeId")
    suspend fun deleteIncome(userId: String, incomeId: String): Int

    // --- Expense Records ---
    @Query("SELECT * FROM expense_records WHERE userId = :userId AND demoData = 0 ORDER BY spentAtMillis DESC")
    fun observeAllExpenseRecords(userId: String): Flow<List<ExpenseRecordEntity>>

    @Query("SELECT * FROM expense_records WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY spentAtMillis DESC")
    fun observeExpenseRecords(userId: String, ledgerId: String): Flow<List<ExpenseRecordEntity>>

    @Upsert
    suspend fun upsertExpense(record: ExpenseRecordEntity)

    @Query("DELETE FROM expense_records WHERE userId = :userId AND id = :expenseId")
    suspend fun deleteExpense(userId: String, expenseId: String): Int

    // --- Budgets ---
    @Query("SELECT * FROM budgets WHERE userId = :userId AND demoData = 0 AND active = 1 ORDER BY category ASC")
    fun observeAllBudgets(userId: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND ledgerId = :ledgerId AND active = 1 ORDER BY category ASC")
    fun observeBudgets(userId: String, ledgerId: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE ledgerId = :ledgerId AND category = :category AND periodKey = :periodKey AND currencyCode = :currencyCode LIMIT 1")
    suspend fun getBudget(ledgerId: String, category: String, periodKey: String, currencyCode: String): BudgetEntity?

    @Upsert
    suspend fun upsertBudget(budget: BudgetEntity)

    // --- Financial Plans & Items ---
    @Query("SELECT * FROM financial_plans WHERE userId = :userId AND demoData = 0 ORDER BY updatedAtMillis DESC")
    fun observeAllPlans(userId: String): Flow<List<FinancialPlanEntity>>

    @Query("SELECT * FROM financial_plans WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY periodStartMillis DESC")
    fun observePlans(userId: String, ledgerId: String): Flow<List<FinancialPlanEntity>>

    @Query("SELECT * FROM financial_plans WHERE id = :planId AND userId = :userId LIMIT 1")
    suspend fun getPlanById(userId: String, planId: String): FinancialPlanEntity?

    @Upsert
    suspend fun upsertPlan(plan: FinancialPlanEntity)

    @Query("SELECT * FROM financial_plan_items WHERE userId = :userId AND demoData = 0 ORDER BY priorityOrder ASC")
    fun observeAllPlanItems(userId: String): Flow<List<FinancialPlanItemEntity>>

    @Query("SELECT * FROM financial_plan_items WHERE userId = :userId AND planId = :planId ORDER BY priorityOrder ASC")
    fun observePlanItems(userId: String, planId: String): Flow<List<FinancialPlanItemEntity>>

    @Upsert
    suspend fun upsertPlanItem(item: FinancialPlanItemEntity)

    // --- Savings Goals ---
    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND demoData = 0 ORDER BY updatedAtMillis DESC")
    fun observeAllSavingsGoals(userId: String): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY updatedAtMillis DESC")
    fun observeSavingsGoals(userId: String, ledgerId: String): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE id = :goalId AND userId = :userId LIMIT 1")
    suspend fun getSavingsGoalById(userId: String, goalId: String): SavingsGoalEntity?

    @Upsert
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals WHERE userId = :userId AND id = :goalId")
    suspend fun deleteSavingsGoal(userId: String, goalId: String): Int

    // --- Isolated demo cleanup ---
    @Query("DELETE FROM financial_plan_items WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoPlanItems(userId: String): Int

    @Query("DELETE FROM financial_plans WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoPlans(userId: String): Int

    @Query("DELETE FROM savings_goals WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoSavingsGoals(userId: String): Int

    @Query("DELETE FROM budgets WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoBudgets(userId: String): Int

    @Query("DELETE FROM expense_records WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoExpenses(userId: String): Int

    @Query("DELETE FROM income_records WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoIncome(userId: String): Int
}
