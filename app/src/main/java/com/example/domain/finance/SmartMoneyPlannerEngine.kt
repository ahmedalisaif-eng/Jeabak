package com.example.domain.finance

import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.ExpenseRecordItem
import com.example.domain.model.IncomeRecordItem
import com.example.domain.model.SavingsGoalRecord
import com.example.domain.model.SavingsGoalStatus
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure-Kotlin, transparent, deterministic Personal Financial Planner engine.
 * - Strictly uses Long minor units and BigDecimal (ZERO Float/Double).
 * - Non-mutating: never executes payments or modifies debt/account balances during planning or simulation.
 * - Strictly currency-isolated: never mixes currencies.
 * - Prevents double-counting: uncollected receivables and expected future income are NEVER counted as liquid cash,
 *   and already-paid essential expenses are NEVER re-reserved from cash.
 */

enum class PlannerPriorityWeight(val weight: Int) {
    DEBT_FIRST(1),
    BALANCED(2),
    SAVINGS_FIRST(3)
}

enum class AllocationBucket {
    ESSENTIALS,
    DEBTS,
    EMERGENCY,
    SAVINGS_GOALS,
    DAILY_LIVING,
    UNALLOCATED
}

enum class DailyBudgetStatus {
    ON_TRACK,
    CAUTION,
    OVER_BUDGET
}

enum class SavingsGoalTrackStatus {
    COMPLETED,
    ON_TRACK,
    BEHIND,
    UNFUNDED
}

enum class PlannedActualStatus {
    ON_TRACK,
    COMPLETED,
    OVER_SPENT,
    UNDER_FUNDED
}

enum class PriorityReasonCode {
    OVERDUE,
    DUE_VERY_SOON,
    DUE_THIS_WEEK,
    DUE_SOON,
    CREDIT_PRESSURE_REACHED,
    CREDIT_PRESSURE_HIGH,
    CREDIT_PRESSURE_WARNING,
    USER_TOP_PRIORITY,
    FULL_CASH_AVAILABLE,
    PARTIAL_CASH_ONLY,
    DEFERRED_INSUFFICIENT_CASH
}

enum class PlannerWarningCode {
    INSUFFICIENT_CASH_FOR_ESSENTIALS,
    INSUFFICIENT_CASH_FOR_DEBTS,
    EMERGENCY_UNDERFUNDED,
    DAILY_BUDGET_EXCEEDED,
    RECEIVABLES_NOT_CASH_NOTICE,
    EXPECTED_INCOME_NOT_CASH_NOTICE,
    SAVINGS_SHORTFALL
}

data class EssentialExpenseInput(
    val id: String,
    val title: String,
    val amountMinor: Long,
    val dueDateMillis: Long? = null,
    val alreadyPaid: Boolean = false
)

data class PlannerInput(
    val currencyCode: String,
    val currencyPrecision: Int = 2,
    val currencySymbol: String = currencyCode,
    val actualCashMinor: Long,
    val nextIncomeDateMillis: Long? = null,
    val expectedNextIncomeMinor: Long = 0L,
    val essentialExpenses: List<EssentialExpenseInput> = emptyList(),
    val debts: List<DebtItem> = emptyList(),
    val creditLimitEvaluations: List<CreditLimitEvaluation> = emptyList(),
    val savingsGoals: List<SavingsGoalRecord> = emptyList(),
    val incomeRecords: List<IncomeRecordItem> = emptyList(),
    val expenseRecords: List<ExpenseRecordItem> = emptyList(),
    val emergencyReserveTargetMinor: Long = 0L,
    val emergencyReserveCurrentMinor: Long = 0L,
    val emergencyMonthlyTargetMinor: Long = 0L,
    val plannedDailyLivingTotalMinor: Long = 0L,
    val dailyActualSpentInPeriodMinor: Long = 0L,
    val dailyActualTodayMinor: Long = 0L,
    val periodDaysTotal: Int = 30,
    val daysRemaining: Int = 15,
    val userDebtPriorityOrder: Map<String, Int> = emptyMap(),
    val priorityWeight: PlannerPriorityWeight = PlannerPriorityWeight.BALANCED,
    val actualPaidByDebtId: Map<String, Long> = emptyMap(),
    val actualEssentialPaidMinor: Long = 0L,
    val actualSavingsAddedMinor: Long = 0L,
    val actualEmergencyAddedMinor: Long = 0L,
    val delayedPurchaseReserveMinor: Long = 0L,
    val nowMillis: Long = System.currentTimeMillis()
)

data class MoneyClassification(
    val currencyCode: String,
    val actualCashMinor: Long,
    val reservedMinor: Long,
    val unallocatedMinor: Long,
    val receivablesNotCashMinor: Long,
    val totalLiabilitiesMinor: Long,
    val overdueLiabilitiesMinor: Long,
    val expectedFutureIncomeMinor: Long,
    val shortfallMinor: Long
)

data class AllocationItem(
    val bucket: AllocationBucket,
    val requestedMinor: Long,
    val allocatedMinor: Long,
    val shareOfCashPercent: Int,
    val isPartiallyFunded: Boolean
)

data class PriorityReason(
    val code: PriorityReasonCode,
    val detailValue: Int = 0
)

data class PrioritizedDebtItem(
    val debt: DebtItem,
    val rank: Int,
    val priorityScore: Int,
    val recommendedPaymentMinor: Long,
    val remainingAfterRecommendedMinor: Long,
    val isOverdue: Boolean,
    val daysUntilDue: Int?,
    val creditUsagePercent: Int?,
    val reasons: List<PriorityReason>
)

data class DailyBudgetPlan(
    val totalLivingBudgetMinor: Long,
    val daysLeft: Int,
    val dailyAllowanceMinor: Long,
    val actualSpentInPeriodMinor: Long,
    val actualTodayMinor: Long,
    val remainingBudgetMinor: Long,
    val todayRemainingMinor: Long,
    val varianceMinor: Long,
    val status: DailyBudgetStatus
)

data class SavingsGoalProgress(
    val goal: SavingsGoalRecord,
    val remainingMinor: Long,
    val progressPercent: Int,
    val daysToTarget: Int?,
    val requiredPerDayMinor: Long,
    val recommendedAllocationMinor: Long,
    val status: SavingsGoalTrackStatus
)

data class PlannedVsActualRow(
    val bucket: AllocationBucket,
    val plannedMinor: Long,
    val actualMinor: Long,
    val diffMinor: Long,
    val remainingMinor: Long,
    val progressPercent: Int,
    val status: PlannedActualStatus
)

data class PlannerEvaluation(
    val currencyCode: String,
    val currencyPrecision: Int,
    val currencySymbol: String,
    val classification: MoneyClassification,
    val allocations: List<AllocationItem>,
    val prioritizedDebts: List<PrioritizedDebtItem>,
    val dailyBudget: DailyBudgetPlan,
    val savingsGoals: List<SavingsGoalProgress>,
    val plannedVsActual: List<PlannedVsActualRow>,
    val warnings: List<PlannerWarningCode>,
    val emergencyCurrentMinor: Long,
    val emergencyTargetMinor: Long,
    val emergencyProgressPercent: Int,
    val emergencyAllocatedMinor: Long,
    val totalPlannedNeedsMinor: Long
)

sealed interface WhatIfScenario {
    data class FullDebtPayoff(val debtId: String) : WhatIfScenario
    data class PartialDebtPayoff(val debtId: String, val amountMinor: Long) : WhatIfScenario
    data class IncreaseSavings(val extraAmountMinor: Long) : WhatIfScenario
    data class LowerDailySpend(val dailyReductionMinor: Long) : WhatIfScenario
    data class ExtendPlanPeriod(val extraDays: Int) : WhatIfScenario
    data class DelayPurchase(val purchaseAmountMinor: Long) : WhatIfScenario
    data class DelayIncome(val delayDays: Int) : WhatIfScenario
}

data class WhatIfComparison(
    val scenario: WhatIfScenario,
    val baseline: PlannerEvaluation,
    val simulated: PlannerEvaluation,
    val cashDeltaMinor: Long,
    val reservedDeltaMinor: Long,
    val unallocatedDeltaMinor: Long,
    val dailyAllowanceDeltaMinor: Long,
    val totalDebtDeltaMinor: Long,
    val savingsAllocationDeltaMinor: Long,
    val shortfallDeltaMinor: Long
)

object SmartMoneyPlannerEngine {

    private const val DAY_MILLIS = 86_400_000L

    /**
     * Evaluates a complete, transparent, single-currency financial plan.
     * Strictly non-mutating: does not alter any debt or balance records.
     */
    fun evaluatePlan(input: PlannerInput): PlannerEvaluation {
        val code = input.currencyCode.trim().uppercase()
        val safeCash = input.actualCashMinor.coerceAtLeast(0L)
        val safeDaysTotal = input.periodDaysTotal.coerceAtLeast(1)
        val safeDaysLeft = input.daysRemaining.coerceAtLeast(1)
        val warnings = mutableListOf<PlannerWarningCode>()

        // Strictly isolate debts, credit limits, and savings goals to this plan's currency.
        val scopedDebts = input.debts.filter {
            it.currencyCode.equals(code, ignoreCase = true) && it.remainingMinor > 0L
        }
        val receivables = scopedDebts.filter { it.direction == DebtDirection.RECEIVABLE }
        val liabilities = scopedDebts.filter { it.direction == DebtDirection.PAYABLE }

        val receivablesNotCash = receivables.sumOf { it.remainingMinor }
        val totalLiabilities = liabilities.sumOf { it.remainingMinor }
        val overdueLiabilities = liabilities
            .filter { isOverdue(it, input.nowMillis) }
            .sumOf { it.remainingMinor }

        val expectedIncome = input.expectedNextIncomeMinor.coerceAtLeast(0L)

        // Notice banners prevent treating receivables/expected income as liquid cash.
        if (receivablesNotCash > 0L) warnings.add(PlannerWarningCode.RECEIVABLES_NOT_CASH_NOTICE)
        if (expectedIncome > 0L) warnings.add(PlannerWarningCode.EXPECTED_INCOME_NOT_CASH_NOTICE)

        val scopedLimitsByPerson = input.creditLimitEvaluations
            .filter { it.limit.currencyCode.equals(code, ignoreCase = true) }
            .associateBy { it.limit.personId }

        val scopedGoals = input.savingsGoals.filter {
            it.currencyCode.equals(code, ignoreCase = true) &&
                it.status != SavingsGoalStatus.CANCELLED
        }

        // 1) Essentials: exclude already-paid essentials to prevent double-counting!
        val unpaidEssentialsTotal = input.essentialExpenses
            .filter { !it.alreadyPaid && it.amountMinor > 0L }
            .sumOf { it.amountMinor }

        // 2) Emergency Reserve requested contribution capped strictly at remaining gap.
        val emergencyCurrent = input.emergencyReserveCurrentMinor.coerceAtLeast(0L)
        val emergencyTarget = input.emergencyReserveTargetMinor.coerceAtLeast(0L)
        val emergencyGap = (emergencyTarget - emergencyCurrent).coerceAtLeast(0L)
        val emergencyRequested = if (input.emergencyMonthlyTargetMinor > 0L) {
            minOf(input.emergencyMonthlyTargetMinor, emergencyGap)
        } else {
            0L
        }

        // 3) Daily living budget request (excluding what is already spent from current cash pool).
        val requestedLivingTotal = (input.plannedDailyLivingTotalMinor.coerceAtLeast(0L) - input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L))
            .coerceAtLeast(0L)

        // 4) Optional pending purchase reservation (used by DelayPurchase simulation / tracking).
        val purchaseReserve = input.delayedPurchaseReserveMinor.coerceAtLeast(0L)

        // 5) Savings goals remaining gap.
        val goalGaps = scopedGoals.associate { g ->
            g.id to (g.targetAmountMinor - g.savedAmountMinor).coerceAtLeast(0L)
        }
        val totalGoalsRemaining = goalGaps.values.sum()

        // Score liabilities deterministically for transparent prioritization.
        val scoredDebts = liabilities.map { debt ->
            scoreDebt(debt, scopedLimitsByPerson[debt.personId], input.userDebtPriorityOrder[debt.id], input.nowMillis)
        }.sortedWith(
            compareByDescending<ScoredDebt> { it.score }
                .thenBy { it.debt.dueDateMillis ?: Long.MAX_VALUE }
                .thenByDescending { it.debt.remainingMinor }
        )

        // Dynamic allocation from ACTUAL cash only (no fixed percentages!).
        var remainingCash = safeCash

        // Tier 1: Unpaid Essential Expenses (always first).
        val essentialsAllocated = minOf(remainingCash, unpaidEssentialsTotal)
        remainingCash -= essentialsAllocated
        if (essentialsAllocated < unpaidEssentialsTotal) {
            warnings.add(PlannerWarningCode.INSUFFICIENT_CASH_FOR_ESSENTIALS)
        }

        // Tier 2: Prioritized Debt Repayments vs Savings/Emergency ordering based on user preference.
        var debtAllocatedTotal = 0L
        var emergencyAllocated = 0L
        var savingsAllocatedTotal = 0L
        val goalAllocMap = mutableMapOf<String, Long>()
        val prioritizedResults = mutableListOf<PrioritizedDebtItem>()

        fun allocateDebts() {
            scoredDebts.forEachIndexed { idx, sd ->
                val targetPay = sd.debt.remainingMinor
                val alloc = minOf(remainingCash, targetPay)
                remainingCash -= alloc
                debtAllocatedTotal += alloc

                val finalReasons = sd.reasons.toMutableList()
                when {
                    alloc == targetPay && targetPay > 0L -> finalReasons.add(PriorityReason(PriorityReasonCode.FULL_CASH_AVAILABLE))
                    alloc > 0L -> finalReasons.add(PriorityReason(PriorityReasonCode.PARTIAL_CASH_ONLY))
                    else -> finalReasons.add(PriorityReason(PriorityReasonCode.DEFERRED_INSUFFICIENT_CASH))
                }
                prioritizedResults.add(
                    PrioritizedDebtItem(
                        debt = sd.debt,
                        rank = idx + 1,
                        priorityScore = sd.score,
                        recommendedPaymentMinor = alloc,
                        remainingAfterRecommendedMinor = (targetPay - alloc).coerceAtLeast(0L),
                        isOverdue = sd.isOverdue,
                        daysUntilDue = sd.daysUntilDue,
                        creditUsagePercent = sd.creditUsagePercent,
                        reasons = finalReasons
                    )
                )
            }
        }

        fun allocateEmergency() {
            emergencyAllocated = minOf(remainingCash, emergencyRequested)
            remainingCash -= emergencyAllocated
        }

        fun allocateLiving() {
            // Allocated after essentials/priority debts below or before savings depending on weight.
        }

        fun allocateSavingsGoals() {
            if (remainingCash <= 0L || scopedGoals.isEmpty()) {
                scopedGoals.forEach { goalAllocMap[it.id] = 0L }
                return
            }
            val activeGoals = scopedGoals.filter { (goalGaps[it.id] ?: 0L) > 0L && it.status == SavingsGoalStatus.ACTIVE }
            if (activeGoals.isEmpty()) {
                scopedGoals.forEach { goalAllocMap[it.id] = 0L }
                return
            }
            val targetPool = minOf(remainingCash, totalGoalsRemaining)
            val distributed = distributeAcrossGoals(activeGoals, goalGaps, targetPool, input.nowMillis)
            distributed.forEach { (id, amt) ->
                goalAllocMap[id] = amt
                savingsAllocatedTotal += amt
            }
            remainingCash -= savingsAllocatedTotal
        }

        // Dynamic ordering driven strictly by user priority weight.
        var livingAllocated = 0L
        when (input.priorityWeight) {
            PlannerPriorityWeight.DEBT_FIRST -> {
                allocateDebts()
                allocateEmergency()
                livingAllocated = minOf(remainingCash, requestedLivingTotal)
                remainingCash -= livingAllocated
                allocateSavingsGoals()
            }
            PlannerPriorityWeight.BALANCED -> {
                // Overdue debts always come right after essentials.
                val overduePool = scoredDebts.filter { it.isOverdue }
                val regularPool = scoredDebts.filterNot { it.isOverdue }
                val tempAllocByDebt = mutableMapOf<String, Long>()
                for (sd in overduePool) {
                    val alloc = minOf(remainingCash, sd.debt.remainingMinor)
                    tempAllocByDebt[sd.debt.id] = alloc
                    remainingCash -= alloc
                    debtAllocatedTotal += alloc
                }
                allocateEmergency()
                livingAllocated = minOf(remainingCash, requestedLivingTotal)
                remainingCash -= livingAllocated
                for (sd in regularPool) {
                    val alloc = minOf(remainingCash, sd.debt.remainingMinor)
                    tempAllocByDebt[sd.debt.id] = alloc
                    remainingCash -= alloc
                    debtAllocatedTotal += alloc
                }
                allocateSavingsGoals()
                scoredDebts.forEachIndexed { idx, sd ->
                    val alloc = tempAllocByDebt[sd.debt.id] ?: 0L
                    val finalReasons = sd.reasons.toMutableList()
                    when {
                        alloc == sd.debt.remainingMinor && sd.debt.remainingMinor > 0L ->
                            finalReasons.add(PriorityReason(PriorityReasonCode.FULL_CASH_AVAILABLE))
                        alloc > 0L -> finalReasons.add(PriorityReason(PriorityReasonCode.PARTIAL_CASH_ONLY))
                        else -> finalReasons.add(PriorityReason(PriorityReasonCode.DEFERRED_INSUFFICIENT_CASH))
                    }
                    prioritizedResults.add(
                        PrioritizedDebtItem(
                            debt = sd.debt,
                            rank = idx + 1,
                            priorityScore = sd.score,
                            recommendedPaymentMinor = alloc,
                            remainingAfterRecommendedMinor = (sd.debt.remainingMinor - alloc).coerceAtLeast(0L),
                            isOverdue = sd.isOverdue,
                            daysUntilDue = sd.daysUntilDue,
                            creditUsagePercent = sd.creditUsagePercent,
                            reasons = finalReasons
                        )
                    )
                }
            }
            PlannerPriorityWeight.SAVINGS_FIRST -> {
                allocateEmergency()
                allocateSavingsGoals()
                livingAllocated = minOf(remainingCash, requestedLivingTotal)
                remainingCash -= livingAllocated
                allocateDebts()
            }
        }

        // Apply optional pending purchase reservation only from remaining cash.
        val purchaseAllocated = minOf(remainingCash, purchaseReserve)
        remainingCash -= purchaseAllocated

        // Exact cash conservation law: reserved + unallocated == actualCashMinor.
        val reservedMinor = essentialsAllocated + debtAllocatedTotal + emergencyAllocated + savingsAllocatedTotal + livingAllocated + purchaseAllocated
        val unallocatedMinor = (safeCash - reservedMinor).coerceAtLeast(0L)

        val totalPlannedNeeds = unpaidEssentialsTotal + totalLiabilities + emergencyRequested + totalGoalsRemaining + requestedLivingTotal + purchaseReserve
        val shortfallMinor = (totalPlannedNeeds - safeCash).coerceAtLeast(0L)

        if (debtAllocatedTotal < totalLiabilities && totalLiabilities > 0L) {
            warnings.add(PlannerWarningCode.INSUFFICIENT_CASH_FOR_DEBTS)
        }
        if (emergencyTarget > 0L && emergencyCurrent + emergencyAllocated < emergencyTarget) {
            warnings.add(PlannerWarningCode.EMERGENCY_UNDERFUNDED)
        }
        if (savingsAllocatedTotal < totalGoalsRemaining && totalGoalsRemaining > 0L) {
            warnings.add(PlannerWarningCode.SAVINGS_SHORTFALL)
        }

        val allocations = listOf(
            AllocationItem(
                bucket = AllocationBucket.ESSENTIALS,
                requestedMinor = unpaidEssentialsTotal,
                allocatedMinor = essentialsAllocated,
                shareOfCashPercent = sharePct(essentialsAllocated, safeCash),
                isPartiallyFunded = essentialsAllocated < unpaidEssentialsTotal
            ),
            AllocationItem(
                bucket = AllocationBucket.DEBTS,
                requestedMinor = totalLiabilities,
                allocatedMinor = debtAllocatedTotal,
                shareOfCashPercent = sharePct(debtAllocatedTotal, safeCash),
                isPartiallyFunded = debtAllocatedTotal < totalLiabilities
            ),
            AllocationItem(
                bucket = AllocationBucket.EMERGENCY,
                requestedMinor = emergencyRequested,
                allocatedMinor = emergencyAllocated,
                shareOfCashPercent = sharePct(emergencyAllocated, safeCash),
                isPartiallyFunded = emergencyAllocated < emergencyRequested
            ),
            AllocationItem(
                bucket = AllocationBucket.SAVINGS_GOALS,
                requestedMinor = totalGoalsRemaining,
                allocatedMinor = savingsAllocatedTotal,
                shareOfCashPercent = sharePct(savingsAllocatedTotal, safeCash),
                isPartiallyFunded = savingsAllocatedTotal < totalGoalsRemaining
            ),
            AllocationItem(
                bucket = AllocationBucket.DAILY_LIVING,
                requestedMinor = requestedLivingTotal,
                allocatedMinor = livingAllocated,
                shareOfCashPercent = sharePct(livingAllocated, safeCash),
                isPartiallyFunded = livingAllocated < requestedLivingTotal
            ),
            AllocationItem(
                bucket = AllocationBucket.UNALLOCATED,
                requestedMinor = 0L,
                allocatedMinor = unallocatedMinor,
                shareOfCashPercent = sharePct(unallocatedMinor, safeCash),
                isPartiallyFunded = false
            )
        )

        // Daily spending budget calculation using exact BigDecimal RoundingMode.DOWN.
        val totalLivingPoolForPeriod = livingAllocated + input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L)
        val remainingLivingPool = (totalLivingPoolForPeriod - input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L))
            .coerceAtLeast(0L)
        val dailyAllowanceMinor = if (remainingLivingPool <= 0L) 0L else {
            BigDecimal.valueOf(remainingLivingPool)
                .divide(BigDecimal.valueOf(safeDaysLeft.toLong()), 0, RoundingMode.DOWN)
                .toLong()
        }
        val elapsedDays = (safeDaysTotal - safeDaysLeft).coerceIn(0, safeDaysTotal)
        val expectedSpentToDate = if (totalLivingPoolForPeriod <= 0L || safeDaysTotal <= 0) 0L else {
            BigDecimal.valueOf(totalLivingPoolForPeriod)
                .multiply(BigDecimal.valueOf(elapsedDays.toLong()))
                .divide(BigDecimal.valueOf(safeDaysTotal.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
        }
        val varianceMinor = expectedSpentToDate - input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L)
        val todayRemainingMinor = dailyAllowanceMinor - input.dailyActualTodayMinor.coerceAtLeast(0L)
        val dailyStatus = when {
            input.dailyActualSpentInPeriodMinor > totalLivingPoolForPeriod && totalLivingPoolForPeriod > 0L -> {
                warnings.add(PlannerWarningCode.DAILY_BUDGET_EXCEEDED)
                DailyBudgetStatus.OVER_BUDGET
            }
            varianceMinor < 0L -> {
                warnings.add(PlannerWarningCode.DAILY_BUDGET_EXCEEDED)
                DailyBudgetStatus.CAUTION
            }
            else -> DailyBudgetStatus.ON_TRACK
        }

        val dailyBudget = DailyBudgetPlan(
            totalLivingBudgetMinor = totalLivingPoolForPeriod,
            daysLeft = safeDaysLeft,
            dailyAllowanceMinor = dailyAllowanceMinor,
            actualSpentInPeriodMinor = input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L),
            actualTodayMinor = input.dailyActualTodayMinor.coerceAtLeast(0L),
            remainingBudgetMinor = totalLivingPoolForPeriod - input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L),
            todayRemainingMinor = todayRemainingMinor,
            varianceMinor = varianceMinor,
            status = dailyStatus
        )

        // Savings goal progress rows.
        val savingsProgress = scopedGoals.map { goal ->
            val remaining = (goal.targetAmountMinor - goal.savedAmountMinor).coerceAtLeast(0L)
            val pct = FinancialCalculator.computeUtilizationPercent(goal.savedAmountMinor, goal.targetAmountMinor).coerceIn(0, 100)
            val daysToTarget = goal.targetDateMillis?.let { target ->
                ((target - input.nowMillis) / DAY_MILLIS).toInt().coerceAtLeast(1)
            }
            val requiredPerDay = if (remaining > 0L && daysToTarget != null) {
                BigDecimal.valueOf(remaining)
                    .divide(BigDecimal.valueOf(daysToTarget.toLong()), 0, RoundingMode.UP)
                    .toLong()
            } else 0L
            val alloc = goalAllocMap[goal.id] ?: 0L
            val trackStatus = when {
                remaining <= 0L -> SavingsGoalTrackStatus.COMPLETED
                alloc >= remaining -> SavingsGoalTrackStatus.ON_TRACK
                alloc > 0L -> SavingsGoalTrackStatus.BEHIND
                else -> SavingsGoalTrackStatus.UNFUNDED
            }
            SavingsGoalProgress(
                goal = goal,
                remainingMinor = remaining,
                progressPercent = pct,
                daysToTarget = daysToTarget,
                requiredPerDayMinor = requiredPerDay,
                recommendedAllocationMinor = alloc,
                status = trackStatus
            )
        }

        // Planned vs Actual comparison rows.
        val totalActualDebtPaid = input.actualPaidByDebtId.values.sumOf { it.coerceAtLeast(0L) }
        val actualEssentialsPaid = input.actualEssentialPaidMinor.coerceAtLeast(0L) +
            input.essentialExpenses.filter { it.alreadyPaid }.sumOf { it.amountMinor.coerceAtLeast(0L) }
        val plannedVsActual = listOf(
            buildPvaRow(AllocationBucket.ESSENTIALS, unpaidEssentialsTotal + input.essentialExpenses.filter { it.alreadyPaid }.sumOf { it.amountMinor.coerceAtLeast(0L) }, actualEssentialsPaid),
            buildPvaRow(AllocationBucket.DEBTS, debtAllocatedTotal + totalActualDebtPaid, totalActualDebtPaid),
            buildPvaRow(AllocationBucket.EMERGENCY, emergencyRequested, input.actualEmergencyAddedMinor.coerceAtLeast(0L)),
            buildPvaRow(AllocationBucket.SAVINGS_GOALS, savingsAllocatedTotal, input.actualSavingsAddedMinor.coerceAtLeast(0L)),
            buildPvaRow(AllocationBucket.DAILY_LIVING, totalLivingPoolForPeriod, input.dailyActualSpentInPeriodMinor.coerceAtLeast(0L))
        )

        val emergencyPct = if (emergencyTarget > 0L) {
            FinancialCalculator.computeUtilizationPercent(emergencyCurrent, emergencyTarget).coerceIn(0, 100)
        } else 0

        return PlannerEvaluation(
            currencyCode = code,
            currencyPrecision = input.currencyPrecision,
            currencySymbol = input.currencySymbol,
            classification = MoneyClassification(
                currencyCode = code,
                actualCashMinor = safeCash,
                reservedMinor = reservedMinor,
                unallocatedMinor = unallocatedMinor,
                receivablesNotCashMinor = receivablesNotCash,
                totalLiabilitiesMinor = totalLiabilities,
                overdueLiabilitiesMinor = overdueLiabilities,
                expectedFutureIncomeMinor = expectedIncome,
                shortfallMinor = shortfallMinor
            ),
            allocations = allocations,
            prioritizedDebts = prioritizedResults,
            dailyBudget = dailyBudget,
            savingsGoals = savingsProgress,
            plannedVsActual = plannedVsActual,
            warnings = warnings.distinct(),
            emergencyCurrentMinor = emergencyCurrent,
            emergencyTargetMinor = emergencyTarget,
            emergencyProgressPercent = emergencyPct,
            emergencyAllocatedMinor = emergencyAllocated,
            totalPlannedNeedsMinor = totalPlannedNeeds
        )
    }

    /**
     * Pure non-destructive What-If scenario simulator.
     * Always clones inputs and returns a baseline vs simulated comparison without touching the DB.
     */
    fun simulateWhatIf(baseInput: PlannerInput, scenario: WhatIfScenario): WhatIfComparison {
        val baseline = evaluatePlan(baseInput)
        val modified = when (scenario) {
            is WhatIfScenario.FullDebtPayoff -> {
                val targetDebt = baseInput.debts.firstOrNull {
                    it.id == scenario.debtId && it.currencyCode.equals(baseInput.currencyCode, ignoreCase = true)
                }
                val payAmount = targetDebt?.remainingMinor ?: 0L
                val updatedDebts = baseInput.debts.map {
                    if (it.id == scenario.debtId) it.copy(remainingMinor = 0L, status = DebtStatus.SETTLED) else it
                }
                baseInput.copy(
                    actualCashMinor = (baseInput.actualCashMinor - payAmount).coerceAtLeast(0L),
                    debts = updatedDebts,
                    actualPaidByDebtId = baseInput.actualPaidByDebtId + (scenario.debtId to ((baseInput.actualPaidByDebtId[scenario.debtId] ?: 0L) + payAmount))
                )
            }
            is WhatIfScenario.PartialDebtPayoff -> {
                val targetDebt = baseInput.debts.firstOrNull {
                    it.id == scenario.debtId && it.currencyCode.equals(baseInput.currencyCode, ignoreCase = true)
                }
                val payAmount = minOf(scenario.amountMinor.coerceAtLeast(0L), targetDebt?.remainingMinor ?: 0L)
                val updatedDebts = baseInput.debts.map {
                    if (it.id == scenario.debtId) {
                        val rem = (it.remainingMinor - payAmount).coerceAtLeast(0L)
                        it.copy(remainingMinor = rem, status = if (rem == 0L) DebtStatus.SETTLED else DebtStatus.PARTIAL)
                    } else it
                }
                baseInput.copy(
                    actualCashMinor = (baseInput.actualCashMinor - payAmount).coerceAtLeast(0L),
                    debts = updatedDebts,
                    actualPaidByDebtId = baseInput.actualPaidByDebtId + (scenario.debtId to ((baseInput.actualPaidByDebtId[scenario.debtId] ?: 0L) + payAmount))
                )
            }
            is WhatIfScenario.IncreaseSavings -> {
                val extra = scenario.extraAmountMinor.coerceAtLeast(0L)
                baseInput.copy(
                    emergencyMonthlyTargetMinor = baseInput.emergencyMonthlyTargetMinor + extra,
                    emergencyReserveTargetMinor = maxOf(
                        baseInput.emergencyReserveTargetMinor,
                        baseInput.emergencyReserveCurrentMinor + baseInput.emergencyMonthlyTargetMinor + extra
                    ),
                    priorityWeight = PlannerPriorityWeight.SAVINGS_FIRST
                )
            }
            is WhatIfScenario.LowerDailySpend -> {
                val reductionTotal = scenario.dailyReductionMinor.coerceAtLeast(0L) * baseInput.daysRemaining.coerceAtLeast(1).toLong()
                baseInput.copy(
                    plannedDailyLivingTotalMinor = (baseInput.plannedDailyLivingTotalMinor - reductionTotal).coerceAtLeast(0L)
                )
            }
            is WhatIfScenario.ExtendPlanPeriod -> {
                val added = scenario.extraDays.coerceAtLeast(1)
                baseInput.copy(
                    periodDaysTotal = baseInput.periodDaysTotal + added,
                    daysRemaining = baseInput.daysRemaining.coerceAtLeast(1) + added
                )
            }
            is WhatIfScenario.DelayPurchase -> {
                // Delaying a planned purchase frees that reserved cash back into unallocated / living / debt!
                baseInput.copy(
                    delayedPurchaseReserveMinor = (baseInput.delayedPurchaseReserveMinor - scenario.purchaseAmountMinor.coerceAtLeast(0L)).coerceAtLeast(0L)
                )
            }
            is WhatIfScenario.DelayIncome -> {
                val added = scenario.delayDays.coerceAtLeast(1)
                baseInput.copy(
                    daysRemaining = baseInput.daysRemaining.coerceAtLeast(1) + added,
                    periodDaysTotal = baseInput.periodDaysTotal.coerceAtLeast(1) + added,
                    nextIncomeDateMillis = baseInput.nextIncomeDateMillis?.let { it + added * DAY_MILLIS }
                )
            }
        }
        val simulated = evaluatePlan(modified)
        val baseSavings = baseline.allocations.firstOrNull { it.bucket == AllocationBucket.SAVINGS_GOALS }?.allocatedMinor ?: 0L
        val simSavings = simulated.allocations.firstOrNull { it.bucket == AllocationBucket.SAVINGS_GOALS }?.allocatedMinor ?: 0L

        return WhatIfComparison(
            scenario = scenario,
            baseline = baseline,
            simulated = simulated,
            cashDeltaMinor = simulated.classification.actualCashMinor - baseline.classification.actualCashMinor,
            reservedDeltaMinor = simulated.classification.reservedMinor - baseline.classification.reservedMinor,
            unallocatedDeltaMinor = simulated.classification.unallocatedMinor - baseline.classification.unallocatedMinor,
            dailyAllowanceDeltaMinor = simulated.dailyBudget.dailyAllowanceMinor - baseline.dailyBudget.dailyAllowanceMinor,
            totalDebtDeltaMinor = simulated.classification.totalLiabilitiesMinor - baseline.classification.totalLiabilitiesMinor,
            savingsAllocationDeltaMinor = simSavings - baseSavings,
            shortfallDeltaMinor = simulated.classification.shortfallMinor - baseline.classification.shortfallMinor
        )
    }

    private data class ScoredDebt(
        val debt: DebtItem,
        val score: Int,
        val isOverdue: Boolean,
        val daysUntilDue: Int?,
        val creditUsagePercent: Int?,
        val reasons: List<PriorityReason>
    )

    private fun scoreDebt(
        debt: DebtItem,
        limitEval: CreditLimitEvaluation?,
        userRank: Int?,
        nowMillis: Long
    ): ScoredDebt {
        var score = 0
        val reasons = mutableListOf<PriorityReason>()
        val overdue = isOverdue(debt, nowMillis)
        val daysUntilDue = debt.dueDateMillis?.let { ((it - nowMillis) / DAY_MILLIS).toInt() }

        if (overdue) {
            val daysOverdue = (daysUntilDue?.let { -it } ?: 1).coerceAtLeast(1)
            score += 1000 + daysOverdue.coerceAtMost(365)
            reasons.add(PriorityReason(PriorityReasonCode.OVERDUE, daysOverdue))
        } else if (daysUntilDue != null) {
            when {
                daysUntilDue <= 3 -> {
                    score += 400
                    reasons.add(PriorityReason(PriorityReasonCode.DUE_VERY_SOON, daysUntilDue.coerceAtLeast(0)))
                }
                daysUntilDue <= 7 -> {
                    score += 250
                    reasons.add(PriorityReason(PriorityReasonCode.DUE_THIS_WEEK, daysUntilDue))
                }
                daysUntilDue <= 30 -> {
                    score += 100
                    reasons.add(PriorityReason(PriorityReasonCode.DUE_SOON, daysUntilDue))
                }
            }
        }

        val creditPct = limitEval?.usagePercent
        if (creditPct != null) {
            when {
                creditPct >= 100 -> {
                    score += 300
                    reasons.add(PriorityReason(PriorityReasonCode.CREDIT_PRESSURE_REACHED, creditPct))
                }
                creditPct >= 90 -> {
                    score += 200
                    reasons.add(PriorityReason(PriorityReasonCode.CREDIT_PRESSURE_HIGH, creditPct))
                }
                creditPct >= 75 -> {
                    score += 100
                    reasons.add(PriorityReason(PriorityReasonCode.CREDIT_PRESSURE_WARNING, creditPct))
                }
            }
        }

        if (userRank != null && userRank in 1..5) {
            score += (6 - userRank) * 60
            reasons.add(PriorityReason(PriorityReasonCode.USER_TOP_PRIORITY, userRank))
        }

        return ScoredDebt(
            debt = debt,
            score = score,
            isOverdue = overdue,
            daysUntilDue = daysUntilDue,
            creditUsagePercent = creditPct,
            reasons = reasons
        )
    }

    private fun distributeAcrossGoals(
        activeGoals: List<SavingsGoalRecord>,
        gaps: Map<String, Long>,
        poolMinor: Long,
        nowMillis: Long
    ): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        if (poolMinor <= 0L || activeGoals.isEmpty()) {
            activeGoals.forEach { result[it.id] = 0L }
            return result
        }
        // Weight dynamically by urgency: remaining / max(1, daysToTarget), fallback 100L weight if undated.
        val weights = activeGoals.associate { g ->
            val gap = gaps[g.id] ?: 0L
            val days = g.targetDateMillis?.let { ((it - nowMillis) / DAY_MILLIS).coerceAtLeast(1L) } ?: 30L
            g.id to (gap / days).coerceAtLeast(1L)
        }
        val weightSum = weights.values.sum().coerceAtLeast(1L)
        var left = poolMinor
        for (goal in activeGoals) {
            val gap = gaps[goal.id] ?: 0L
            val share = BigDecimal.valueOf(poolMinor)
                .multiply(BigDecimal.valueOf(weights[goal.id] ?: 1L))
                .divide(BigDecimal.valueOf(weightSum), 0, RoundingMode.DOWN)
                .toLong()
            val capped = minOf(share, gap, left)
            result[goal.id] = capped
            left -= capped
        }
        // Assign any rounding remainder to highest-urgency goal with remaining gap.
        for (goal in activeGoals.sortedByDescending { weights[it.id] ?: 0L }) {
            if (left <= 0L) break
            val gapLeft = (gaps[goal.id] ?: 0L) - (result[goal.id] ?: 0L)
            if (gapLeft > 0L) {
                val extra = minOf(gapLeft, left)
                result[goal.id] = (result[goal.id] ?: 0L) + extra
                left -= extra
            }
        }
        return result
    }

    private fun buildPvaRow(bucket: AllocationBucket, plannedMinor: Long, actualMinor: Long): PlannedVsActualRow {
        val diff = plannedMinor - actualMinor
        val remaining = diff.coerceAtLeast(0L)
        val pct = if (plannedMinor > 0L) {
            FinancialCalculator.computeUtilizationPercent(actualMinor, plannedMinor).coerceIn(0, 200)
        } else 0
        val status = when {
            plannedMinor <= 0L && actualMinor <= 0L -> PlannedActualStatus.ON_TRACK
            actualMinor > plannedMinor -> PlannedActualStatus.OVER_SPENT
            actualMinor == plannedMinor && plannedMinor > 0L -> PlannedActualStatus.COMPLETED
            actualMinor == 0L && plannedMinor > 0L -> PlannedActualStatus.UNDER_FUNDED
            else -> PlannedActualStatus.ON_TRACK
        }
        return PlannedVsActualRow(
            bucket = bucket,
            plannedMinor = plannedMinor,
            actualMinor = actualMinor,
            diffMinor = diff,
            remainingMinor = remaining,
            progressPercent = pct,
            status = status
        )
    }

    private fun isOverdue(debt: DebtItem, nowMillis: Long): Boolean {
        return FinancialCalculator.computeDebtStatus(
            principalMinor = debt.principalMinor,
            remainingMinor = debt.remainingMinor,
            dueDateMillis = debt.dueDateMillis,
            nowMillis = nowMillis
        ) == DebtStatus.OVERDUE
    }

    private fun sharePct(part: Long, whole: Long): Int {
        if (whole <= 0L || part <= 0L) return 0
        return FinancialCalculator.computeUtilizationPercent(part, whole).coerceIn(0, 100)
    }
}
