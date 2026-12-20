package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.finance.AllocationBucket
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.DailyBudgetStatus
import com.example.domain.finance.EssentialExpenseInput
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.PlannerInput
import com.example.domain.finance.PlannerPriorityWeight
import com.example.domain.finance.PlannerWarningCode
import com.example.domain.finance.SmartMoneyPlannerEngine
import com.example.domain.finance.WhatIfScenario
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DebtItem
import com.example.domain.model.ExpenseRecordItem
import com.example.domain.model.FinancialPlanRecord
import com.example.domain.model.IncomeRecordItem
import com.example.domain.model.PersonItem
import com.example.domain.model.SavingsGoalRecord
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakPrimaryButton
import com.example.ui.components.JeebakProgressBar
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.ext
import com.example.ui.i18n.p7
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle
import java.util.Locale

private enum class PlannerTab {
    OVERVIEW,
    PRIORITIES,
    GOALS_TRACK,
    WHAT_IF
}

/**
 * Phase 7 Personal Financial Planner ("Smart Money Planner").
 * Transparent, non-destructive planning engine backed by live Room ledger obligations,
 * strict currency isolation, dynamic allocation, priorities with explanations,
 * savings goals, planned-vs-actual tracking, and interactive What-If simulations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialPlanningScreen(
    activePayableMinor: Long,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    // Optional live Phase 7 Room inputs & persistence callbacks
    people: List<PersonItem> = emptyList(),
    debts: List<DebtItem> = emptyList(),
    creditLimitEvaluations: List<CreditLimitEvaluation> = emptyList(),
    currencies: List<CurrencyRecord> = emptyList(),
    savedPlans: List<FinancialPlanRecord> = emptyList(),
    savingsGoals: List<SavingsGoalRecord> = emptyList(),
    incomeRecords: List<IncomeRecordItem> = emptyList(),
    expenseRecords: List<ExpenseRecordItem> = emptyList(),
    onSavePlan: (
        name: String,
        currencyCode: String,
        periodStartMillis: Long,
        periodEndMillis: Long,
        plannedIncomeMinor: Long,
        emergencyReserveMinor: Long
    ) -> Unit = { _, _, _, _, _, _ -> },
    onSaveGoal: (
        name: String,
        currencyCode: String,
        targetAmountMinor: Long,
        savedAmountMinor: Long,
        targetDateMillis: Long?
    ) -> Unit = { _, _, _, _, _ -> },
    onDeleteGoal: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = strings.ext
    val p7 = strings.p7
    val nowMillis = remember { System.currentTimeMillis() }

    val availableCurrencies = remember(currencies, debts, savingsGoals) {
        val codes = (debts.map { it.currencyCode } + savingsGoals.map { it.currencyCode } + listOf("SAR"))
            .map { it.uppercase(Locale.US) }
            .distinct()
        val enabled = currencies.filter { it.enabled }.map { it.code.uppercase(Locale.US) }
        (codes + enabled).distinct()
    }
    var selectedCurrency by rememberSaveable { mutableStateOf(availableCurrencies.firstOrNull() ?: "SAR") }
    if (selectedCurrency !in availableCurrencies && availableCurrencies.isNotEmpty()) {
        selectedCurrency = availableCurrencies.first()
    }
    val currencyRecord = remember(currencies, selectedCurrency) {
        currencies.firstOrNull { it.code.equals(selectedCurrency, ignoreCase = true) }
    }
    val precision = currencyRecord?.minorUnitDigits ?: 2
    val currencySymbol = currencyRecord?.let { if (strings.isArabic) it.symbolAr else it.symbolEn } ?: strings.currencySymbol

    val latestPlan = remember(savedPlans, selectedCurrency) {
        savedPlans.firstOrNull { it.currencyCode.equals(selectedCurrency, ignoreCase = true) }
    }

    // Core planner inputs (zero hardcoded production balances!)
    var activeTabName by rememberSaveable { mutableStateOf(PlannerTab.OVERVIEW.name) }
    val activeTab = remember(activeTabName) {
        PlannerTab.entries.firstOrNull { it.name == activeTabName } ?: PlannerTab.OVERVIEW
    }

    var actualCashMinor by remember(latestPlan?.id) { mutableLongStateOf(latestPlan?.plannedIncomeMinor ?: 0L) }
    var expectedIncomeMinor by remember { mutableLongStateOf(0L) }
    var essentialTotalMinor by remember { mutableLongStateOf(0L) }
    var livingBudgetMinor by remember { mutableLongStateOf(0L) }
    var dailySpentSoFarMinor by remember { mutableLongStateOf(0L) }
    var dailySpentTodayMinor by remember { mutableLongStateOf(0L) }
    var emergencySavedMinor by remember { mutableLongStateOf(0L) }
    var emergencyTargetMinor by remember(latestPlan?.id) { mutableLongStateOf(latestPlan?.emergencyReserveMinor ?: 0L) }
    var emergencyContributionMinor by remember { mutableLongStateOf(0L) }
    var daysRemaining by remember { mutableIntStateOf(15) }
    var priorityWeight by remember { mutableStateOf(PlannerPriorityWeight.BALANCED) }

    val userDebtPriorityOrder = remember { mutableStateMapOf<String, Int>() }
    var showEditSheet by remember { mutableStateOf(false) }
    var showAddGoalSheet by remember { mutableStateOf(false) }

    // What-If simulator state (strictly non-destructive!)
    var selectedScenarioType by remember { mutableStateOf(WhatIfType.DELAY_INCOME) }
    var scenarioAmountText by remember { mutableStateOf("500") }
    var scenarioDaysText by remember { mutableStateOf("7") }

    val essentialInputs = remember(essentialTotalMinor) {
        if (essentialTotalMinor > 0L) {
            listOf(EssentialExpenseInput("ess_main", p7.bucketEssentials, essentialTotalMinor))
        } else {
            emptyList()
        }
    }

    // Compute live transparent plan strictly in selected currency.
    val plannerInput = remember(
        selectedCurrency, precision, currencySymbol, actualCashMinor, expectedIncomeMinor,
        essentialInputs, debts, creditLimitEvaluations, savingsGoals, incomeRecords, expenseRecords,
        emergencyTargetMinor, emergencySavedMinor, emergencyContributionMinor, livingBudgetMinor,
        dailySpentSoFarMinor, dailySpentTodayMinor, daysRemaining, priorityWeight,
        userDebtPriorityOrder.toMap(), nowMillis
    ) {
        PlannerInput(
            currencyCode = selectedCurrency,
            currencyPrecision = precision,
            currencySymbol = currencySymbol,
            actualCashMinor = actualCashMinor,
            expectedNextIncomeMinor = expectedIncomeMinor,
            essentialExpenses = essentialInputs,
            debts = debts,
            creditLimitEvaluations = creditLimitEvaluations,
            savingsGoals = savingsGoals,
            incomeRecords = incomeRecords,
            expenseRecords = expenseRecords,
            emergencyReserveTargetMinor = emergencyTargetMinor,
            emergencyReserveCurrentMinor = emergencySavedMinor,
            emergencyMonthlyTargetMinor = emergencyContributionMinor,
            plannedDailyLivingTotalMinor = livingBudgetMinor,
            dailyActualSpentInPeriodMinor = dailySpentSoFarMinor,
            dailyActualTodayMinor = dailySpentTodayMinor,
            periodDaysTotal = 30,
            daysRemaining = daysRemaining,
            userDebtPriorityOrder = userDebtPriorityOrder.toMap(),
            priorityWeight = priorityWeight,
            nowMillis = nowMillis
        )
    }

    val evaluation = remember(plannerInput) {
        SmartMoneyPlannerEngine.evaluatePlan(plannerInput)
    }

    val firstLiabilityId = remember(evaluation.prioritizedDebts) {
        evaluation.prioritizedDebts.firstOrNull()?.debt?.id
    }
    val whatIfComparison = remember(plannerInput, selectedScenarioType, scenarioAmountText, scenarioDaysText, firstLiabilityId) {
        val amountMinor = CurrencyMath.parseDecimalToMinorUnits(scenarioAmountText, precision) ?: 0L
        val daysVal = scenarioDaysText.trim().toIntOrNull()?.coerceIn(1, 365) ?: 7
        val scenario: WhatIfScenario? = when (selectedScenarioType) {
            WhatIfType.FULL_PAYOFF -> firstLiabilityId?.let { WhatIfScenario.FullDebtPayoff(it) }
            WhatIfType.PARTIAL_PAYOFF -> firstLiabilityId?.let { WhatIfScenario.PartialDebtPayoff(it, amountMinor) }
            WhatIfType.HIGHER_SAVINGS -> WhatIfScenario.IncreaseSavings(amountMinor)
            WhatIfType.LOWER_DAILY -> WhatIfScenario.LowerDailySpend(amountMinor)
            WhatIfType.EXTEND_PERIOD -> WhatIfScenario.ExtendPlanPeriod(daysVal)
            WhatIfType.DELAY_PURCHASE -> WhatIfScenario.DelayPurchase(amountMinor)
            WhatIfType.DELAY_INCOME -> WhatIfScenario.DelayIncome(daysVal)
        }
        scenario?.let { SmartMoneyPlannerEngine.simulateWhatIf(plannerInput, it) }
    }

    val peopleById = remember(people) { people.associateBy { it.id } }

    // Fallback payable display if screen opened in standalone test mode without full Debt list.
    val displayedLiabilitiesMinor = if (debts.isNotEmpty()) {
        evaluation.classification.totalLiabilitiesMinor
    } else {
        activePayableMinor.coerceAtLeast(0L)
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = ext.planningTitle,
            subtitle = ext.planningSubtitle,
            strings = strings,
            onBack = onBack,
            trailing = {
                Button(
                    onClick = { showEditSheet = true },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("planning_allocate_income_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(ext.allocateIncomeButton, style = MaterialTheme.typography.labelMedium)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Currency selector when multiple currencies exist
            if (availableCurrencies.size > 1) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableCurrencies.forEach { code ->
                            FilterChip(
                                selected = code == selectedCurrency,
                                onClick = { selectedCurrency = code },
                                label = { Text(code, style = MaterialTheme.typography.labelSmall) },
                                shape = CircleShape,
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            }

            // Tab chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf(
                        PlannerTab.OVERVIEW to p7.tabOverview,
                        PlannerTab.PRIORITIES to p7.tabPriorities,
                        PlannerTab.GOALS_TRACK to p7.tabGoalsTrack,
                        PlannerTab.WHAT_IF to p7.tabWhatIf
                    )
                    tabs.forEach { (tab, label) ->
                        FilterChip(
                            selected = tab == activeTab,
                            onClick = { activeTabName = tab.name },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("planner_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            when (activeTab) {
                PlannerTab.OVERVIEW -> {
                    // Daily Spending Budget Hero (preserves approved Stitch hero & test tag)
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("planning_daily_hero_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = p7.dailyBudgetTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.inversePrimary
                                    )
                                    Surface(
                                        color = when (evaluation.dailyBudget.status) {
                                            DailyBudgetStatus.OVER_BUDGET -> MaterialTheme.colorScheme.error
                                            DailyBudgetStatus.CAUTION -> MaterialTheme.colorScheme.tertiary
                                            DailyBudgetStatus.ON_TRACK -> MaterialTheme.colorScheme.secondary
                                        },
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${ext.daysRemainingPill(evaluation.dailyBudget.daysLeft)} • ${p7.dailyStatusLabel(evaluation.dailyBudget.status)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MoneyAmountText(
                                        minorUnits = evaluation.dailyBudget.dailyAllowanceMinor,
                                        currencySymbol = currencySymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.displayLarge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        includeCurrency = false
                                    )
                                    Text(
                                        text = ext.perDayUnit,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.inversePrimary,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }

                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.3f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${p7.dailySpentLabel}: ${fmtPlanMoney(evaluation.dailyBudget.actualSpentInPeriodMinor, evaluation, hideBalances)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inversePrimary
                                    )
                                    Text(
                                        text = "${p7.dailyRemainingLabel}: ${fmtPlanMoney(evaluation.dailyBudget.remainingBudgetMinor, evaluation, hideBalances)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inversePrimary
                                    )
                                    Text(
                                        text = "${p7.dailyVarianceLabel}: ${fmtPlanMoney(evaluation.dailyBudget.varianceMinor, evaluation, hideBalances, showPlus = true)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inversePrimary
                                    )
                                }
                            }
                        }
                    }

                    // Emergency Reserve Card (preserves test tag `planning_emergency_card`)
                    item {
                        TonalCard(modifier = Modifier.testTag("planning_emergency_card")) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                                        Text(ext.emergencyReserveTitle, style = MaterialTheme.typography.headlineSmall)
                                    }
                                    Text(
                                        text = "${evaluation.emergencyProgressPercent}%",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                JeebakProgressBar(
                                    progress = evaluation.emergencyProgressPercent.coerceIn(0, 100) / 100f,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = ext.availableReserveLabel(fmtPlanMoney(evaluation.emergencyCurrentMinor, evaluation, hideBalances)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = ext.targetReserveLabel(fmtPlanMoney(evaluation.emergencyTargetMinor, evaluation, hideBalances)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Strict Financial Classification Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ClassificationTile(
                                    label = p7.classActualCash,
                                    value = fmtPlanMoney(evaluation.classification.actualCashMinor, evaluation, hideBalances),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                ClassificationTile(
                                    label = p7.classReserved,
                                    value = fmtPlanMoney(evaluation.classification.reservedMinor, evaluation, hideBalances),
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ClassificationTile(
                                    label = p7.classUnallocated,
                                    value = fmtPlanMoney(evaluation.classification.unallocatedMinor, evaluation, hideBalances),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                ClassificationTile(
                                    label = p7.classLiabilities,
                                    value = fmtPlanMoney(displayedLiabilitiesMinor, evaluation, hideBalances),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ClassificationTile(
                                    label = p7.classReceivablesNotCash,
                                    value = fmtPlanMoney(evaluation.classification.receivablesNotCashMinor, evaluation, hideBalances),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.weight(1f)
                                )
                                ClassificationTile(
                                    label = p7.classExpectedIncome,
                                    value = fmtPlanMoney(evaluation.classification.expectedFutureIncomeMinor, evaluation, hideBalances),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (evaluation.classification.shortfallMinor > 0L) {
                                JeebakInfoBanner(
                                    text = "${p7.classShortfall}: ${fmtPlanMoney(evaluation.classification.shortfallMinor, evaluation, hideBalances)}",
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // Dynamic Allocation Breakdown or Empty Setup State
                    if (actualCashMinor <= 0L) {
                        item {
                            EmptyLedgerState(
                                icon = Icons.Rounded.Savings,
                                title = ext.planningEmptyTitle,
                                subtitle = ext.planningEmptySubtitle,
                                actionLabel = ext.allocateIncomeButton,
                                onAction = { showEditSheet = true }
                            )
                        }
                    } else {
                        item {
                            TonalCard {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "${p7.priorityModeLabel}: ${p7.weightLabel(priorityWeight)}",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    evaluation.allocations.forEach { alloc ->
                                        val color = when (alloc.bucket) {
                                            AllocationBucket.ESSENTIALS -> MaterialTheme.colorScheme.primary
                                            AllocationBucket.DEBTS -> MaterialTheme.colorScheme.error
                                            AllocationBucket.EMERGENCY -> MaterialTheme.colorScheme.secondary
                                            AllocationBucket.SAVINGS_GOALS -> MaterialTheme.colorScheme.tertiary
                                            AllocationBucket.DAILY_LIVING -> JeebakTheme.colors.accent
                                            AllocationBucket.UNALLOCATED -> MaterialTheme.colorScheme.outline
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(p7.bucketLabel(alloc.bucket), style = MaterialTheme.typography.labelMedium)
                                                Text(
                                                    "${fmtPlanMoney(alloc.allocatedMinor, evaluation, hideBalances)} (${alloc.shareOfCashPercent}%)",
                                                    style = MonoCodeStyle,
                                                    color = color
                                                )
                                            }
                                            JeebakProgressBar(
                                                progress = alloc.shareOfCashPercent.coerceIn(0, 100) / 100f,
                                                color = color,
                                                height = 8.dp
                                            )
                                        }
                                    }
                                    JeebakSecondaryButton(
                                        text = p7.savePlanToDbAction,
                                        onClick = {
                                            val dayMs = 86_400_000L
                                            onSavePlan(
                                                "${ext.planningTitle} $selectedCurrency",
                                                selectedCurrency,
                                                nowMillis,
                                                nowMillis + daysRemaining.coerceAtLeast(1) * dayMs,
                                                actualCashMinor,
                                                emergencyTargetMinor
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    // Transparent Warnings
                    evaluation.warnings.filter {
                        it != PlannerWarningCode.EMERGENCY_UNDERFUNDED || emergencyTargetMinor > 0L
                    }.forEach { warn ->
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = p7.warningLabel(warn),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                PlannerTab.PRIORITIES -> {
                    prioritiesTabContent(
                        evaluation = evaluation,
                        peopleById = peopleById,
                        userDebtPriorityOrder = userDebtPriorityOrder,
                        hideBalances = hideBalances,
                        strings = strings,
                        onBoostPriority = { id -> userDebtPriorityOrder[id] = 1 },
                        onClearPriority = { id -> userDebtPriorityOrder.remove(id) }
                    )
                }

                PlannerTab.GOALS_TRACK -> {
                    goalsAndTrackTabContent(
                        evaluation = evaluation,
                        hideBalances = hideBalances,
                        strings = strings,
                        onAddGoal = { showAddGoalSheet = true },
                        onDeleteGoal = onDeleteGoal
                    )
                }

                PlannerTab.WHAT_IF -> {
                    whatIfTabContent(
                        selectedType = selectedScenarioType,
                        onSelectType = { selectedScenarioType = it },
                        amountText = scenarioAmountText,
                        onAmountChange = { scenarioAmountText = it },
                        daysText = scenarioDaysText,
                        onDaysChange = { scenarioDaysText = it },
                        comparison = whatIfComparison,
                        hasLiabilities = evaluation.prioritizedDebts.isNotEmpty(),
                        hideBalances = hideBalances,
                        strings = strings
                    )
                }
            }

            item {
                JeebakInfoBanner(
                    text = p7.simulationSafeNotice,
                    containerColor = JeebakTheme.colors.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showEditSheet) {
        var cashInput by remember { mutableStateOf(minorToEditable(actualCashMinor, precision)) }
        var expectedInput by remember { mutableStateOf(minorToEditable(expectedIncomeMinor, precision)) }
        var essentialsInput by remember { mutableStateOf(minorToEditable(essentialTotalMinor, precision)) }
        var livingInput by remember { mutableStateOf(minorToEditable(livingBudgetMinor, precision)) }
        var spentInput by remember { mutableStateOf(minorToEditable(dailySpentSoFarMinor, precision)) }
        var todayInput by remember { mutableStateOf(minorToEditable(dailySpentTodayMinor, precision)) }
        var savedInput by remember { mutableStateOf(minorToEditable(emergencySavedMinor, precision)) }
        var targetInput by remember { mutableStateOf(minorToEditable(emergencyTargetMinor, precision)) }
        var contribInput by remember { mutableStateOf(minorToEditable(emergencyContributionMinor, precision)) }
        var daysInput by remember { mutableStateOf(daysRemaining.toString()) }
        var weightDraft by remember { mutableStateOf(priorityWeight) }

        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            containerColor = JeebakTheme.colors.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(ext.planningSetupSheetTitle, style = MaterialTheme.typography.headlineSmall)

                OutlinedTextField(value = cashInput, onValueChange = { cashInput = it }, label = { Text(p7.actualCashLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = expectedInput, onValueChange = { expectedInput = it }, label = { Text(p7.expectedIncomeLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = essentialsInput, onValueChange = { essentialsInput = it }, label = { Text(p7.essentialExpensesLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = livingInput, onValueChange = { livingInput = it }, label = { Text(p7.dailyLivingPlannedLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = spentInput, onValueChange = { spentInput = it }, label = { Text(p7.dailySpentSoFarLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = todayInput, onValueChange = { todayInput = it }, label = { Text(p7.dailySpentTodayLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = savedInput, onValueChange = { savedInput = it }, label = { Text(ext.emergencySavedLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = targetInput, onValueChange = { targetInput = it }, label = { Text(ext.emergencyTargetLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = contribInput, onValueChange = { contribInput = it }, label = { Text(p7.emergencyContributionLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = daysInput, onValueChange = { daysInput = it }, label = { Text(ext.daysLeftInMonthLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }

                Text(p7.priorityModeLabel, style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlannerPriorityWeight.entries.forEach { w ->
                        FilterChip(
                            selected = w == weightDraft,
                            onClick = { weightDraft = w },
                            label = { Text(p7.weightLabel(w), style = MaterialTheme.typography.labelSmall) },
                            shape = CircleShape,
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                JeebakPrimaryButton(
                    text = ext.applyPlanAction,
                    onClick = {
                        actualCashMinor = parseMinor(cashInput, precision)
                        expectedIncomeMinor = parseMinor(expectedInput, precision)
                        essentialTotalMinor = parseMinor(essentialsInput, precision)
                        livingBudgetMinor = parseMinor(livingInput, precision)
                        dailySpentSoFarMinor = parseMinor(spentInput, precision)
                        dailySpentTodayMinor = parseMinor(todayInput, precision)
                        emergencySavedMinor = parseMinor(savedInput, precision)
                        emergencyTargetMinor = parseMinor(targetInput, precision)
                        emergencyContributionMinor = parseMinor(contribInput, precision)
                        daysRemaining = daysInput.trim().toIntOrNull()?.coerceIn(1, 365) ?: 15
                        priorityWeight = weightDraft
                        showEditSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAddGoalSheet) {
        var nameInput by remember { mutableStateOf("") }
        var targetInput by remember { mutableStateOf("") }
        var savedInput by remember { mutableStateOf("0") }
        var daysUntilInput by remember { mutableStateOf("90") }

        ModalBottomSheet(
            onDismissRequest = { showAddGoalSheet = false },
            containerColor = JeebakTheme.colors.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(p7.addGoalAction, style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(p7.goalNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetInput, onValueChange = { targetInput = it }, label = { Text(p7.goalTargetLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = savedInput, onValueChange = { savedInput = it }, label = { Text(p7.goalSavedLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = daysUntilInput, onValueChange = { daysUntilInput = it }, label = { Text(p7.goalDaysUntilLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                JeebakPrimaryButton(
                    text = ext.applyPlanAction,
                    enabled = nameInput.isNotBlank() && parseMinor(targetInput, precision) > 0L,
                    onClick = {
                        val days = daysUntilInput.trim().toIntOrNull()?.takeIf { it > 0 }
                        val targetDate = days?.let { nowMillis + it * 86_400_000L }
                        onSaveGoal(
                            nameInput.trim(),
                            selectedCurrency,
                            parseMinor(targetInput, precision),
                            parseMinor(savedInput, precision),
                            targetDate
                        )
                        showAddGoalSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ClassificationTile(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    TonalCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MonoCodeStyle,
                color = color,
                maxLines = 1
            )
        }
    }
}

private fun parseMinor(raw: String, precision: Int): Long =
    CurrencyMath.parseDecimalToMinorUnits(raw, precision) ?: 0L

private fun minorToEditable(minor: Long, precision: Int): String =
    if (minor > 0L) CurrencyMath.formatMinorUnits(minor, precision, "", includeCurrency = false).replace(",", "")
    else ""
