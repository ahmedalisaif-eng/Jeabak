package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.AllocationBucket
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.PlannedActualStatus
import com.example.domain.finance.PlannerEvaluation
import com.example.domain.finance.PriorityReasonCode
import com.example.domain.finance.SavingsGoalTrackStatus
import com.example.domain.finance.WhatIfComparison
import com.example.domain.finance.WhatIfScenario
import com.example.domain.model.PersonItem
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakProgressBar
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.p7
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle

internal enum class WhatIfType {
    FULL_PAYOFF,
    PARTIAL_PAYOFF,
    HIGHER_SAVINGS,
    LOWER_DAILY,
    EXTEND_PERIOD,
    DELAY_PURCHASE,
    DELAY_INCOME
}

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.prioritiesTabContent(
    evaluation: PlannerEvaluation,
    peopleById: Map<String, PersonItem>,
    userDebtPriorityOrder: Map<String, Int>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBoostPriority: (String) -> Unit,
    onClearPriority: (String) -> Unit
) {
    val p7 = strings.p7
    if (evaluation.prioritizedDebts.isEmpty()) {
        item {
            EmptyLedgerState(
                icon = Icons.Rounded.PriorityHigh,
                title = p7.prioritiesTitle,
                subtitle = p7.prioritiesEmpty
            )
        }
    } else {
        items(evaluation.prioritizedDebts, key = { it.debt.id }) { item ->
            val personName = peopleById[item.debt.personId]?.name.orEmpty()
            val hasBoost = userDebtPriorityOrder.containsKey(item.debt.id)
            TonalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("planner_priority_card_${item.debt.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "#${item.rank} • ${item.debt.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (item.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (personName.isNotBlank()) {
                                Text(
                                    text = personName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = fmtPlanMoney(item.debt.remainingMinor, evaluation, hideBalances),
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.reasons.forEach { reason ->
                            val isAlert = reason.code == PriorityReasonCode.OVERDUE ||
                                reason.code == PriorityReasonCode.CREDIT_PRESSURE_REACHED ||
                                reason.code == PriorityReasonCode.DEFERRED_INSUFFICIENT_CASH
                            Surface(
                                color = if (isAlert) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = p7.reasonLabel(reason.code, reason.detailValue),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isAlert) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${p7.recommendedPayLabel}: ${fmtPlanMoney(item.recommendedPaymentMinor, evaluation, hideBalances)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hasBoost) {
                                TextButton(
                                    onClick = { onClearPriority(item.debt.id) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(p7.clearPriorityAction, style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                TextButton(
                                    onClick = { onBoostPriority(item.debt.id) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(p7.boostPriorityAction, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.goalsAndTrackTabContent(
    evaluation: PlannerEvaluation,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onAddGoal: () -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    val p7 = strings.p7

    item {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = p7.savingsGoalsTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            JeebakSecondaryButton(
                text = p7.addGoalAction,
                icon = Icons.Rounded.Add,
                onClick = onAddGoal,
                modifier = Modifier.testTag("planner_add_goal_button")
            )
        }
    }

    if (evaluation.savingsGoals.isEmpty()) {
        item {
            EmptyLedgerState(
                icon = Icons.Rounded.Flag,
                title = p7.noGoalsYet,
                subtitle = p7.savingsGoalsTitle,
                actionLabel = p7.addGoalAction,
                onAction = onAddGoal
            )
        }
    } else {
        items(evaluation.savingsGoals, key = { it.goal.id }) { item ->
            val barColor = when (item.status) {
                SavingsGoalTrackStatus.COMPLETED, SavingsGoalTrackStatus.ON_TRACK -> MaterialTheme.colorScheme.secondary
                SavingsGoalTrackStatus.BEHIND -> MaterialTheme.colorScheme.tertiary
                SavingsGoalTrackStatus.UNFUNDED -> MaterialTheme.colorScheme.error
            }
            TonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.goal.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = p7.goalStatusLabel(item.status),
                                style = MaterialTheme.typography.labelSmall,
                                color = barColor
                            )
                        }
                        Text(
                            text = "${item.progressPercent}%",
                            style = MonoCodeStyle,
                            color = barColor
                        )
                        IconButton(onClick = { onDeleteGoal(item.goal.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = p7.deleteAction,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    JeebakProgressBar(
                        progress = (item.progressPercent / 100f).coerceIn(0f, 1f),
                        color = barColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${fmtPlanMoney(item.goal.savedAmountMinor, evaluation, hideBalances)} / ${fmtPlanMoney(item.goal.targetAmountMinor, evaluation, hideBalances)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.requiredPerDayMinor > 0L) {
                            Text(
                                text = p7.goalRequiredPerDay(fmtPlanMoney(item.requiredPerDayMinor, evaluation, hideBalances)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = p7.goalRecommendedAlloc(fmtPlanMoney(item.recommendedAllocationMinor, evaluation, hideBalances)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }

    // Planned vs Actual Breakdown
    item {
        TonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = p7.plannedVsActualTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                evaluation.plannedVsActual.forEachIndexed { idx, row ->
                    val statusColor = when (row.status) {
                        PlannedActualStatus.COMPLETED, PlannedActualStatus.ON_TRACK -> MaterialTheme.colorScheme.secondary
                        PlannedActualStatus.OVER_SPENT -> MaterialTheme.colorScheme.error
                        PlannedActualStatus.UNDER_FUNDED -> MaterialTheme.colorScheme.tertiary
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = p7.bucketLabel(row.bucket),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = p7.pvaStatusLabel(row.status),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                        JeebakProgressBar(
                            progress = (row.progressPercent / 100f).coerceIn(0f, 1f),
                            color = statusColor,
                            height = 6.dp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${p7.colPlanned}: ${fmtPlanMoney(row.plannedMinor, evaluation, hideBalances)}", style = MaterialTheme.typography.labelSmall)
                            Text("${p7.colActual}: ${fmtPlanMoney(row.actualMinor, evaluation, hideBalances)}", style = MaterialTheme.typography.labelSmall)
                            Text(
                                "${p7.colDiff}: ${fmtPlanMoney(row.diffMinor, evaluation, hideBalances, showPlus = true)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (row.diffMinor < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    if (idx < evaluation.plannedVsActual.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.whatIfTabContent(
    selectedType: WhatIfType,
    onSelectType: (WhatIfType) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    daysText: String,
    onDaysChange: (String) -> Unit,
    comparison: WhatIfComparison?,
    hasLiabilities: Boolean,
    hideBalances: Boolean,
    strings: JeebakStrings
) {
    val p7 = strings.p7

    item {
        TonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(p7.whatIfTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            p7.whatIfSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val items = listOf(
                        WhatIfType.DELAY_INCOME to p7.scenarioDelayIncome,
                        WhatIfType.LOWER_DAILY to p7.scenarioLowerDaily,
                        WhatIfType.HIGHER_SAVINGS to p7.scenarioHigherSavings,
                        WhatIfType.EXTEND_PERIOD to p7.scenarioExtendPeriod,
                        WhatIfType.DELAY_PURCHASE to p7.scenarioDelayPurchase,
                        WhatIfType.PARTIAL_PAYOFF to p7.scenarioPartialPayoff,
                        WhatIfType.FULL_PAYOFF to p7.scenarioFullPayoff
                    )
                    items.forEach { (type, label) ->
                        FilterChip(
                            selected = type == selectedType,
                            onClick = { onSelectType(type) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("whatif_chip_${type.name.lowercase()}")
                        )
                    }
                }

                val needsDays = selectedType == WhatIfType.DELAY_INCOME || selectedType == WhatIfType.EXTEND_PERIOD
                val needsAmount = selectedType == WhatIfType.PARTIAL_PAYOFF ||
                    selectedType == WhatIfType.HIGHER_SAVINGS ||
                    selectedType == WhatIfType.LOWER_DAILY ||
                    selectedType == WhatIfType.DELAY_PURCHASE

                if (needsDays) {
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = onDaysChange,
                        label = { Text(p7.scenarioDaysInputLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (needsAmount) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = onAmountChange,
                        label = { Text(p7.scenarioAmountInputLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if ((selectedType == WhatIfType.FULL_PAYOFF || selectedType == WhatIfType.PARTIAL_PAYOFF) && !hasLiabilities) {
        item {
            EmptyLedgerState(
                icon = Icons.Rounded.Science,
                title = p7.noDebtsForScenario,
                subtitle = p7.simulationSafeNotice
            )
        }
    } else if (comparison != null) {
        item {
            TonalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whatif_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(p7.baselineLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(p7.simulatedLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    DeltaRow(
                        label = p7.deltaDailyAllowance,
                        base = fmtPlanMoney(comparison.baseline.dailyBudget.dailyAllowanceMinor, comparison.baseline, hideBalances),
                        sim = fmtPlanMoney(comparison.simulated.dailyBudget.dailyAllowanceMinor, comparison.simulated, hideBalances),
                        deltaMinor = comparison.dailyAllowanceDeltaMinor,
                        eval = comparison.baseline,
                        hideBalances = hideBalances
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    DeltaRow(
                        label = p7.deltaUnallocated,
                        base = fmtPlanMoney(comparison.baseline.classification.unallocatedMinor, comparison.baseline, hideBalances),
                        sim = fmtPlanMoney(comparison.simulated.classification.unallocatedMinor, comparison.simulated, hideBalances),
                        deltaMinor = comparison.unallocatedDeltaMinor,
                        eval = comparison.baseline,
                        hideBalances = hideBalances
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    DeltaRow(
                        label = p7.deltaDebtTotal,
                        base = fmtPlanMoney(comparison.baseline.classification.totalLiabilitiesMinor, comparison.baseline, hideBalances),
                        sim = fmtPlanMoney(comparison.simulated.classification.totalLiabilitiesMinor, comparison.simulated, hideBalances),
                        deltaMinor = comparison.totalDebtDeltaMinor,
                        eval = comparison.baseline,
                        hideBalances = hideBalances,
                        invertColor = true
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    DeltaRow(
                        label = p7.deltaShortfall,
                        base = fmtPlanMoney(comparison.baseline.classification.shortfallMinor, comparison.baseline, hideBalances),
                        sim = fmtPlanMoney(comparison.simulated.classification.shortfallMinor, comparison.simulated, hideBalances),
                        deltaMinor = comparison.shortfallDeltaMinor,
                        eval = comparison.baseline,
                        hideBalances = hideBalances,
                        invertColor = true
                    )
                }
            }
        }
    }
}

@Composable
private fun DeltaRow(
    label: String,
    base: String,
    sim: String,
    deltaMinor: Long,
    eval: PlannerEvaluation,
    hideBalances: Boolean,
    invertColor: Boolean = false
) {
    val isPositiveOutcome = if (invertColor) deltaMinor <= 0L else deltaMinor >= 0L
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                text = fmtPlanMoney(deltaMinor, eval, hideBalances, showPlus = true),
                style = MonoCodeStyle,
                color = if (deltaMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant
                else if (isPositiveOutcome) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.error
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(base, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sim, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

internal fun fmtPlanMoney(
    minor: Long,
    eval: PlannerEvaluation,
    hideBalances: Boolean,
    showPlus: Boolean = false
): String {
    if (hideBalances) return "•••• ${eval.currencySymbol}"
    return CurrencyMath.formatMinorUnits(
        minorUnits = minor,
        minorUnitDigits = eval.currencyPrecision,
        currencyLabel = eval.currencySymbol,
        showExplicitPositiveSign = showPlus
    )
}
