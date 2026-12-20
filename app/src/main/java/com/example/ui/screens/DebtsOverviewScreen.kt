package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.DashboardSummary
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.PersonItem
import com.example.ui.components.DebtStatusBadge
import com.example.ui.components.DirectionBadge
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.DebtsFilterChip

@Composable
fun DebtsOverviewScreen(
    summary: DashboardSummary,
    debts: List<DebtItem>,
    people: List<PersonItem>,
    selectedChip: DebtsFilterChip,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onSelectChip: (DebtsFilterChip) -> Unit,
    onAddDebt: () -> Unit,
    onOpenDebt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val peopleById = remember(people) { people.associateBy { it.id } }
    val now = remember { System.currentTimeMillis() }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.debtsOverviewTitle,
            subtitle = strings.debtsCountSubtitle(summary.activeDebtCount, summary.overdueDebtCount),
            strings = strings,
            onBack = onBack,
            trailing = {
                Button(
                    onClick = onAddDebt,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("debts_new_debt_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(strings.newDebtButton, style = MaterialTheme.typography.labelMedium)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Split Totals Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TonalCard(modifier = Modifier.weight(1f)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = JeebakTheme.colors.success,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = strings.receivableLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JeebakTheme.colors.success
                                )
                            }
                            MoneyAmountText(
                                minorUnits = summary.totalReceivableMinor,
                                currencySymbol = strings.currencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    }

                    TonalCard(modifier = Modifier.weight(1f)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = strings.payableLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            MoneyAmountText(
                                minorUnits = summary.totalPayableMinor,
                                currencySymbol = strings.currencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    }
                }
            }

            // Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        DebtsFilterChip.ALL to strings.filterAll,
                        DebtsFilterChip.RECEIVABLE to strings.receivableLabel,
                        DebtsFilterChip.PAYABLE to strings.payableLabel,
                        DebtsFilterChip.OVERDUE to strings.filterOverdue,
                        DebtsFilterChip.SETTLED to strings.filterSettled
                    )
                    chips.forEach { (chip, label) ->
                        val selected = chip == selectedChip
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectChip(chip) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = JeebakTheme.colors.surfaceContainerLowest,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            if (debts.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.Receipt,
                        title = strings.emptyDashboardTitle,
                        subtitle = strings.emptyDashboardSubtitle,
                        actionLabel = strings.newDebtButton,
                        onAction = onAddDebt
                    )
                }
            } else {
                items(debts, key = { it.id }) { debt ->
                    val personName = peopleById[debt.personId]?.name ?: strings.defaultUserName
                    val effectiveStatus = FinancialCalculator.computeDebtStatus(
                        principalMinor = debt.principalMinor,
                        remainingMinor = debt.remainingMinor,
                        dueDateMillis = debt.dueDateMillis,
                        nowMillis = now
                    )
                    val borderColor = if (effectiveStatus == DebtStatus.OVERDUE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                    val paidMinor = (debt.principalMinor - debt.remainingMinor).coerceAtLeast(0L)
                    val paidPct = FinancialCalculator.computeUtilizationPercent(paidMinor, debt.principalMinor)
                        .coerceIn(0, 100)

                    TonalCard(
                        borderColor = borderColor,
                        onClick = { onOpenDebt(debt.id) },
                        modifier = Modifier.testTag("debt_card_${debt.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        DirectionBadge(debt.direction, strings)
                                        if (effectiveStatus == DebtStatus.OVERDUE || effectiveStatus == DebtStatus.SETTLED) {
                                            DebtStatusBadge(effectiveStatus, strings)
                                        }
                                    }
                                    Text(
                                        text = "${debt.title} — $personName",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val dueLabel = debt.dueDateMillis?.let {
                                        "${strings.dueDatePrefix} ${strings.formatDate(it)}"
                                    } ?: strings.formatDate(debt.createdAtMillis)
                                    Text(
                                        text = dueLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (effectiveStatus == DebtStatus.OVERDUE) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.size(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    val amtColor = if (debt.direction == DebtDirection.RECEIVABLE) {
                                        JeebakTheme.colors.success
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                    MoneyAmountText(
                                        minorUnits = debt.remainingMinor,
                                        currencySymbol = strings.currencySymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = amtColor
                                    )
                                    val principalText = if (hideBalances) {
                                        "••••"
                                    } else {
                                        FinancialCalculator.formatMinorUnits(
                                            debt.principalMinor,
                                            strings.currencySymbol,
                                            includeCurrency = false
                                        )
                                    }
                                    Text(
                                        text = strings.remainingFromLabel(principalText),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (debt.principalMinor > 0L && paidPct > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(JeebakTheme.colors.surfaceContainerHigh)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(paidPct / 100f)
                                            .height(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondary)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
