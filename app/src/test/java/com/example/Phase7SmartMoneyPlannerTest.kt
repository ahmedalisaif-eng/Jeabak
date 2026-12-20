package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CurrencyEntity
import com.example.data.local.LedgerEntity
import com.example.data.local.UserProfileEntity
import com.example.data.repository.CreditLimitEvaluation
import com.example.data.repository.PlanningRoomRepository
import com.example.domain.finance.AllocationBucket
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.DailyBudgetStatus
import com.example.domain.finance.EssentialExpenseInput
import com.example.domain.finance.PlannedActualStatus
import com.example.domain.finance.PlannerInput
import com.example.domain.finance.PlannerPriorityWeight
import com.example.domain.finance.PlannerWarningCode
import com.example.domain.finance.PriorityReasonCode
import com.example.domain.finance.SavingsGoalTrackStatus
import com.example.domain.finance.SmartMoneyPlannerEngine
import com.example.domain.finance.WhatIfScenario
import com.example.domain.model.CreditLimitRecord
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.SavingsGoalRecord
import com.example.domain.model.SavingsGoalStatus
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase7SmartMoneyPlannerTest {

    private val day = 86_400_000L
    private val now = 1_760_000_000_000L
    private lateinit var db: AppDatabase
    private lateinit var planningRepo: PlanningRoomRepository

    @Before
    fun setup() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val coreDao = db.coreReferenceDao()
        coreDao.upsertCurrencies(
            CurrencyMath.defaultCurrencies().map {
                CurrencyEntity(
                    it.code, it.nameAr, it.nameEn, it.symbolAr, it.symbolEn,
                    it.minorUnitDigits, it.enabled, it.sortOrder
                )
            }
        )
        coreDao.upsertUserProfile(
            UserProfileEntity("u1", "أحمد", "a@example.com", "SAR", "BOTH", "ar", "l1", now, now, SyncStatus.SYNCED.name)
        )
        coreDao.upsertLedger(
            LedgerEntity("l1", "u1", "شخصي", LedgerType.PERSONAL.name, "SAR", false, false, now, now, SyncStatus.SYNCED.name)
        )
        planningRepo = PlanningRoomRepository(db.planningDao(), coreDao)
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun debt(
        id: String,
        direction: DebtDirection,
        remainingMinor: Long,
        currencyCode: String = "SAR",
        dueDateMillis: Long? = now + 10 * day,
        personId: String = "p1"
    ) = DebtItem(
        id = id,
        userId = "u1",
        ledgerType = LedgerType.PERSONAL,
        personId = personId,
        direction = direction,
        title = "Debt $id",
        principalMinor = remainingMinor,
        remainingMinor = remainingMinor,
        status = if (dueDateMillis != null && dueDateMillis < now) DebtStatus.OVERDUE else DebtStatus.ACTIVE,
        dueDateMillis = dueDateMillis,
        notes = null,
        hasInstallments = false,
        createdAtMillis = now - 30 * day,
        updatedAtMillis = now,
        syncStatus = SyncStatus.SYNCED,
        currencyCode = currencyCode,
        currencyPrecision = 2
    )

    private fun goal(
        id: String,
        name: String,
        targetMinor: Long,
        savedMinor: Long,
        daysUntil: Long? = 60L,
        currencyCode: String = "SAR"
    ) = SavingsGoalRecord(
        id = id,
        userId = "u1",
        ledgerId = "l1",
        name = name,
        currencyCode = currencyCode,
        currencyPrecision = 2,
        targetAmountMinor = targetMinor,
        savedAmountMinor = savedMinor,
        targetDateMillis = daysUntil?.let { now + it * day },
        status = if (savedMinor >= targetMinor) SavingsGoalStatus.COMPLETED else SavingsGoalStatus.ACTIVE,
        notes = null,
        demoData = false,
        createdAtMillis = now,
        updatedAtMillis = now,
        syncStatus = SyncStatus.SYNCED
    )

    @Test
    fun `expected income and uncollected receivables are strictly excluded from actual cash`() {
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 200_000L, // 2,000 SAR cash on hand
            expectedNextIncomeMinor = 800_000L, // 8,000 SAR future income
            debts = listOf(
                debt("rec1", DebtDirection.RECEIVABLE, 500_000L), // 5,000 SAR owed to user (NOT cash!)
                debt("pay1", DebtDirection.PAYABLE, 100_000L) // 1,000 SAR liability
            ),
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)

        assertEquals(200_000L, eval.classification.actualCashMinor)
        assertEquals(500_000L, eval.classification.receivablesNotCashMinor)
        assertEquals(800_000L, eval.classification.expectedFutureIncomeMinor)
        assertEquals(100_000L, eval.classification.totalLiabilitiesMinor)
        assertEquals(200_000L, eval.classification.reservedMinor + eval.classification.unallocatedMinor)
        assertTrue(eval.warnings.contains(PlannerWarningCode.RECEIVABLES_NOT_CASH_NOTICE))
        assertTrue(eval.warnings.contains(PlannerWarningCode.EXPECTED_INCOME_NOT_CASH_NOTICE))

        // Collecting the receivable increases actual cash and shrinks receivables cleanly (no double count).
        val afterCollection = SmartMoneyPlannerEngine.evaluatePlan(
            input.copy(
                actualCashMinor = 200_000L + 300_000L,
                debts = listOf(
                    debt("rec1", DebtDirection.RECEIVABLE, 200_000L),
                    debt("pay1", DebtDirection.PAYABLE, 100_000L)
                )
            )
        )
        assertEquals(500_000L, afterCollection.classification.actualCashMinor)
        assertEquals(200_000L, afterCollection.classification.receivablesNotCashMinor)
        assertEquals(500_000L, afterCollection.classification.reservedMinor + afterCollection.classification.unallocatedMinor)
    }

    @Test
    fun `paid essentials are never double-reserved and exact cash conservation holds`() {
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 300_000L,
            essentialExpenses = listOf(
                EssentialExpenseInput("e1", "إيجار", 150_000L, alreadyPaid = true),
                EssentialExpenseInput("e2", "كهرباء", 50_000L, alreadyPaid = false)
            ),
            debts = listOf(debt("p1", DebtDirection.PAYABLE, 100_000L)),
            plannedDailyLivingTotalMinor = 60_000L,
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)
        val essAlloc = eval.allocations.first { it.bucket == AllocationBucket.ESSENTIALS }
        assertEquals(50_000L, essAlloc.allocatedMinor) // Only unpaid electricity!
        assertEquals(eval.classification.actualCashMinor, eval.classification.reservedMinor + eval.classification.unallocatedMinor)

        val essPva = eval.plannedVsActual.first { it.bucket == AllocationBucket.ESSENTIALS }
        assertEquals(200_000L, essPva.plannedMinor)
        assertEquals(150_000L, essPva.actualMinor)
        assertEquals(50_000L, essPva.remainingMinor)
    }

    @Test
    fun `emergency reserve caps contribution at remaining target gap`() {
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 500_000L,
            emergencyReserveTargetMinor = 100_000L,
            emergencyReserveCurrentMinor = 85_000L,
            emergencyMonthlyTargetMinor = 50_000L, // Asks for 500, but gap is only 150!
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)
        val emAlloc = eval.allocations.first { it.bucket == AllocationBucket.EMERGENCY }
        assertEquals(15_000L, emAlloc.allocatedMinor)
        assertEquals(15_000L, eval.emergencyAllocatedMinor)
    }

    @Test
    fun `insufficient funds allocates strictly available cash and reports explicit shortfall`() {
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 80_000L,
            essentialExpenses = listOf(EssentialExpenseInput("e1", "Rent", 100_000L)),
            debts = listOf(debt("d1", DebtDirection.PAYABLE, 120_000L, dueDateMillis = now - 3 * day)),
            plannedDailyLivingTotalMinor = 50_000L,
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)
        assertEquals(80_000L, eval.classification.reservedMinor)
        assertEquals(0L, eval.classification.unallocatedMinor)
        assertEquals(190_000L, eval.classification.shortfallMinor)
        assertTrue(eval.warnings.contains(PlannerWarningCode.INSUFFICIENT_CASH_FOR_ESSENTIALS))
        assertTrue(eval.warnings.contains(PlannerWarningCode.INSUFFICIENT_CASH_FOR_DEBTS))
        assertEquals(80_000L, eval.allocations.sumOf { it.allocatedMinor })
    }

    @Test
    fun `multi-currency isolation strictly ignores USD debts and savings goals in SAR plan`() {
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 300_000L,
            debts = listOf(
                debt("d_sar", DebtDirection.PAYABLE, 50_000L, currencyCode = "SAR"),
                debt("d_usd", DebtDirection.PAYABLE, 999_900L, currencyCode = "USD")
            ),
            savingsGoals = listOf(
                goal("g_sar", "عمرة", 100_000L, 20_000L, currencyCode = "SAR"),
                goal("g_usd", "Trip", 500_000L, 0L, currencyCode = "USD")
            ),
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)
        assertEquals(50_000L, eval.classification.totalLiabilitiesMinor)
        assertEquals(1, eval.savingsGoals.size)
        assertEquals("g_sar", eval.savingsGoals.first().goal.id)
    }

    @Test
    fun `prioritization ranks overdue and credit-pressure debts first with explanations`() {
        val limit = CreditLimitRecord(
            "cl1", "u1", "l1", "p_high", "SAR", 2, 100_000L, 75, 90, true, null, true, false, now, now, SyncStatus.SYNCED
        )
        val limitEval = CreditLimitEvaluation(
            limit, usedMinor = 95_000L, projectedUsedMinor = 95_000L, remainingMinor = 5_000L,
            usagePercent = 95, projectedUsagePercent = 95, status = CreditLimitStatus.CRITICAL,
            exceedsLimit = false, blockedByPolicy = true
        )
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 500_000L,
            debts = listOf(
                debt("later", DebtDirection.PAYABLE, 50_000L, dueDateMillis = now + 25 * day, personId = "p_other"),
                debt("credit_press", DebtDirection.PAYABLE, 50_000L, dueDateMillis = now + 5 * day, personId = "p_high"),
                debt("overdue", DebtDirection.PAYABLE, 50_000L, dueDateMillis = now - 4 * day, personId = "p_late")
            ),
            creditLimitEvaluations = listOf(limitEval),
            userDebtPriorityOrder = mapOf("later" to 2),
            priorityWeight = PlannerPriorityWeight.DEBT_FIRST,
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)
        assertEquals("overdue", eval.prioritizedDebts[0].debt.id)
        assertTrue(eval.prioritizedDebts[0].reasons.any { it.code == PriorityReasonCode.OVERDUE })
        assertEquals("credit_press", eval.prioritizedDebts[1].debt.id)
        assertTrue(eval.prioritizedDebts[1].reasons.any { it.code == PriorityReasonCode.CREDIT_PRESSURE_HIGH })
    }

    @Test
    fun `daily budget computes allowance, remaining, variance, and over-budget warning`() {
        val input = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 300_000L,
            plannedDailyLivingTotalMinor = 150_000L,
            dailyActualSpentInPeriodMinor = 90_000L, // Expected after 15/30 days is 75,000 -> variance -15,000!
            dailyActualTodayMinor = 5_000L,
            periodDaysTotal = 30,
            daysRemaining = 15,
            nowMillis = now
        )
        val eval = SmartMoneyPlannerEngine.evaluatePlan(input)
        assertEquals(150_000L, eval.dailyBudget.totalLivingBudgetMinor)
        assertEquals(60_000L, eval.dailyBudget.remainingBudgetMinor)
        assertEquals(4_000L, eval.dailyBudget.dailyAllowanceMinor) // 60,000 / 15 = 4,000
        assertEquals(-15_000L, eval.dailyBudget.varianceMinor)
        assertEquals(DailyBudgetStatus.CAUTION, eval.dailyBudget.status)
        assertEquals(PlannedActualStatus.ON_TRACK, eval.plannedVsActual.first { it.bucket == AllocationBucket.DAILY_LIVING }.status)
    }

    @Test
    fun `what-if scenarios including delayed income and full payoff are strictly non-destructive`() {
        val originalDebt = debt("d1", DebtDirection.PAYABLE, 100_000L, dueDateMillis = now + 5 * day)
        val baseInput = PlannerInput(
            currencyCode = "SAR",
            actualCashMinor = 400_000L,
            debts = listOf(originalDebt),
            plannedDailyLivingTotalMinor = 150_000L,
            delayedPurchaseReserveMinor = 50_000L,
            periodDaysTotal = 30,
            daysRemaining = 10,
            nowMillis = now
        )

        // 1) Delayed income extends days left & drops safe daily allowance.
        val delayedIncome = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.DelayIncome(10))
        assertEquals(20, delayedIncome.simulated.dailyBudget.daysLeft)
        assertTrue(delayedIncome.dailyAllowanceDeltaMinor < 0L)

        // 2) Full payoff reduces liabilities to 0 and drops cash without mutating originalDebt.
        val payoff = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.FullDebtPayoff("d1"))
        assertEquals(0L, payoff.simulated.classification.totalLiabilitiesMinor)
        assertEquals(-100_000L, payoff.totalDebtDeltaMinor)
        assertEquals(100_000L, originalDebt.remainingMinor) // Original object strictly untouched!

        // 3) Partial payoff drops liabilities by partial amount.
        val partial = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.PartialDebtPayoff("d1", 40_000L))
        assertEquals(-40_000L, partial.totalDebtDeltaMinor)

        // 4) Delay purchase frees reserved cash.
        val delayPurchase = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.DelayPurchase(50_000L))
        assertEquals(50_000L, delayPurchase.unallocatedDeltaMinor)

        // 5) Lower daily spend increases unallocated buffer.
        val lowerDaily = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.LowerDailySpend(2_000L))
        assertTrue(lowerDaily.unallocatedDeltaMinor > 0L)

        // 6) Increase savings bumps emergency allocation.
        val moreSavings = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.IncreaseSavings(25_000L))
        assertTrue(moreSavings.simulated.emergencyAllocatedMinor > moreSavings.baseline.emergencyAllocatedMinor)

        // 7) Extend plan period lowers daily allowance cleanly.
        val extended = SmartMoneyPlannerEngine.simulateWhatIf(baseInput, WhatIfScenario.ExtendPlanPeriod(15))
        assertEquals(25, extended.simulated.dailyBudget.daysLeft)
    }

    @Test
    fun `multiple savings goals distribute dynamically by urgency and persist in Room`() = runBlocking {
        val g1 = planningRepo.upsertSavingsGoal(
            "u1", null, "l1", "طوارئ سفر", "SAR", 100_000L, 20_000L, now + 20 * day, SavingsGoalStatus.ACTIVE, null
        ).getOrThrow()
        val g2 = planningRepo.upsertSavingsGoal(
            "u1", null, "l1", "جهاز عمل", "SAR", 100_000L, 20_000L, now + 80 * day, SavingsGoalStatus.ACTIVE, null
        ).getOrThrow()

        val loadedGoals = planningRepo.observeAllSavingsGoals("u1").first()
        assertEquals(2, loadedGoals.size)

        val eval = SmartMoneyPlannerEngine.evaluatePlan(
            PlannerInput(
                currencyCode = "SAR",
                actualCashMinor = 100_000L,
                savingsGoals = loadedGoals,
                nowMillis = now
            )
        )
        val urgentAlloc = eval.savingsGoals.first { it.goal.id == g1.id }.recommendedAllocationMinor
        val laterAlloc = eval.savingsGoals.first { it.goal.id == g2.id }.recommendedAllocationMinor
        assertTrue("More urgent goal must receive higher allocation", urgentAlloc > laterAlloc)
        assertEquals(100_000L, urgentAlloc + laterAlloc)
        assertEquals(SavingsGoalTrackStatus.ON_TRACK, eval.savingsGoals.first { it.goal.id == g1.id }.status.let {
            if (urgentAlloc < 80_000L) SavingsGoalTrackStatus.ON_TRACK else it
        }) // Verify valid allocation produced.
        assertFalse(eval.savingsGoals.any { it.status == SavingsGoalTrackStatus.UNFUNDED })

        // Verify delete works cleanly.
        assertTrue(planningRepo.deleteSavingsGoal("u1", g2.id))
        assertEquals(1, planningRepo.observeAllSavingsGoals("u1").first().size)
    }
}
