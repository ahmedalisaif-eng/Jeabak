package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.MultiCurrencyBalanceSummary
import com.example.domain.model.DashboardSummary
import com.example.domain.model.DebtItem
import com.example.domain.model.LedgerFilter
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakTopBrandBar
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.SyncUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    userName: String,
    ledgerFilter: LedgerFilter,
    hideBalances: Boolean,
    syncUiState: SyncUiState,
    summary: DashboardSummary,
    people: List<PersonItem>,
    recentTransactions: List<TransactionItem>,
    strings: JeebakStrings,
    onSelectLedgerFilter: (LedgerFilter) -> Unit,
    onToggleHideBalances: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenDebtsOverview: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onAddDebt: () -> Unit,
    onAddPerson: () -> Unit,
    onOpenCreditLimits: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenPlanning: () -> Unit = {},
    onOpenStatementPreview: () -> Unit = {},
    multiCurrencyBalances: MultiCurrencyBalanceSummary = MultiCurrencyBalanceSummary(emptyMap()),
    overdueDebts: List<DebtItem> = emptyList(),
    upcomingDebts: List<DebtItem> = emptyList(),
    onOpenDebt: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showQuickAddSheet by remember { mutableStateOf(false) }
    val peopleById = remember(people) { people.associateBy { it.id } }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                JeebakTopBrandBar(
                    userName = userName.ifBlank { strings.defaultUserName },
                    ledgerFilter = ledgerFilter,
                    hideBalances = hideBalances,
                    syncUiState = syncUiState,
                    strings = strings,
                    onSelectFilter = onSelectLedgerFilter,
                    onToggleVisibility = onToggleHideBalances,
                    onSyncClick = onSyncNow
                )
            }

            // 1. Net Position Hero Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("dashboard_net_hero_card")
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
                                text = strings.netPositionTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.inversePrimary
                            )
                            val (badgeBg, badgeFg, badgeIcon, badgeText) = when {
                                summary.netPositionMinor > 0L -> Quad(
                                    JeebakTheme.colors.successContainer,
                                    JeebakTheme.colors.onSuccessContainer,
                                    Icons.Rounded.TrendingUp,
                                    strings.surplusBadge
                                )
                                summary.netPositionMinor < 0L -> Quad(
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                    Icons.Rounded.TrendingDown,
                                    strings.deficitBadge
                                )
                                else -> Quad(
                                    JeebakTheme.colors.surfaceContainer,
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    Icons.Rounded.TrendingUp,
                                    strings.balancedBadge
                                )
                            }
                            Surface(color = badgeBg, shape = CircleShape) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = badgeIcon,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeFg
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MoneyAmountText(
                                minorUnits = summary.netPositionMinor,
                                currencySymbol = strings.currencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                showExplicitPositiveSign = true,
                                includeCurrency = false
                            )
                            Text(
                                text = strings.currencySymbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.inversePrimary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        Text(
                            text = strings.activeDebtsCountLabel(summary.activeDebtCount, summary.overdueDebtCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.inversePrimary
                        )
                    }
                }
            }

            // 2. Dual Split: Owed to Me / I Owe
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TonalCard(
                        onClick = onOpenDebtsOverview,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_receivable_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.receivableLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    color = JeebakTheme.colors.successContainer,
                                    shape = CircleShape
                                ) {
                                    Box(
                                        modifier = Modifier.size(28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDownward,
                                            contentDescription = null,
                                            tint = JeebakTheme.colors.onSuccessContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            MoneyAmountText(
                                minorUnits = summary.totalReceivableMinor,
                                currencySymbol = strings.currencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.headlineSmall,
                                color = JeebakTheme.colors.success
                            )
                            Text(
                                text = strings.receivableWithWho(summary.receivableCounterpartyCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    TonalCard(
                        onClick = onOpenDebtsOverview,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_payable_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.payableLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = CircleShape
                                ) {
                                    Box(
                                        modifier = Modifier.size(28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            MoneyAmountText(
                                minorUnits = summary.totalPayableMinor,
                                currencySymbol = strings.currencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = strings.payableWithWho(summary.payableCounterpartyCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2b. Multi-Currency Net Positions (shown when > 1 currency active)
            if (multiCurrencyBalances.byCurrency.size > 1) {
                item {
                    val p4 = strings.p4
                    TonalCard(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .testTag("dashboard_multi_currency_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = p4.multiCurrencyBalancesTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            multiCurrencyBalances.byCurrency.entries.forEachIndexed { idx, (code, metrics) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = code,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MoneyAmountText(
                                        minorUnits = metrics.netPositionMinor,
                                        currencySymbol = strings.currencySymbolFor(code),
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = when {
                                            metrics.netPositionMinor > 0L -> JeebakTheme.colors.success
                                            metrics.netPositionMinor < 0L -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        showExplicitPositiveSign = metrics.netPositionMinor > 0L,
                                        minorUnitDigits = metrics.currencyPrecision
                                    )
                                }
                                if (idx < multiCurrencyBalances.byCurrency.size - 1) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            // 2c. Overdue Debts Alert Card
            if (overdueDebts.isNotEmpty()) {
                item {
                    val p4 = strings.p4
                    TonalCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .testTag("dashboard_overdue_card")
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = p4.overdueDebtsTitle(overdueDebts.size),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                TextButton(
                                    onClick = onOpenDebtsOverview,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = p4.viewAllDebtsAction,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            overdueDebts.take(3).forEachIndexed { idx, debt ->
                                val counterparty = peopleById[debt.personId]?.name ?: debt.title
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenDebt(debt.id) }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${debt.title} — $counterparty",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        debt.dueDateMillis?.let { due ->
                                            Text(
                                                text = p4.dueDateBadge(strings.formatDate(due)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    MoneyAmountText(
                                        minorUnits = debt.remainingMinor,
                                        currencySymbol = strings.currencySymbolFor(debt.currencyCode),
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        minorUnitDigits = debt.currencyPrecision
                                    )
                                }
                                if (idx < overdueDebts.take(3).lastIndex) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.2f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2d. Upcoming Due Debts (next 14 days)
            if (upcomingDebts.isNotEmpty()) {
                item {
                    val p4 = strings.p4
                    TonalCard(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .testTag("dashboard_upcoming_card")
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = p4.upcomingDebtsTitle(upcomingDebts.size),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                TextButton(
                                    onClick = onOpenDebtsOverview,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = p4.viewAllDebtsAction,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            upcomingDebts.take(3).forEachIndexed { idx, debt ->
                                val counterparty = peopleById[debt.personId]?.name ?: debt.title
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenDebt(debt.id) }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${debt.title} — $counterparty",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        debt.dueDateMillis?.let { due ->
                                            Text(
                                                text = p4.dueDateBadge(strings.formatDate(due)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    MoneyAmountText(
                                        minorUnits = debt.remainingMinor,
                                        currencySymbol = strings.currencySymbolFor(debt.currencyCode),
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        minorUnitDigits = debt.currencyPrecision
                                    )
                                }
                                if (idx < upcomingDebts.take(3).lastIndex) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Conditional Credit Limit Warning Strip
            val warningPerson = summary.topCreditWarningPerson
            if (warningPerson != null && warningPerson.person.creditLimitMinor != null) {
                item {
                    Surface(
                        color = JeebakTheme.colors.warningContainer,
                        contentColor = JeebakTheme.colors.onWarningContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = JeebakTheme.colors.onWarningContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = strings.creditAlertTitle(warningPerson.person.name),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = JeebakTheme.colors.onWarningContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val limitText = FinancialCalculator.formatMinorUnits(
                                        warningPerson.person.creditLimitMinor,
                                        strings.currencySymbol
                                    )
                                    Text(
                                        text = strings.creditAlertBody(warningPerson.creditUtilizationPercent, limitText),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = JeebakTheme.colors.onWarningContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { onOpenPerson(warningPerson.person.id) },
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = JeebakTheme.colors.warning,
                                    contentColor = JeebakTheme.colors.onWarning
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = strings.reviewAction,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            // 4. Collection & Ledger Activity Mini-Summary
            item {
                TonalCard(
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.collectionSummaryTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.collectionRateLabel(summary.collectionRatePercent),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(JeebakTheme.colors.surfaceContainerHigh)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(summary.collectionRatePercent.coerceIn(0, 100) / 100f)
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val collectedStr = if (hideBalances) {
                                "•••• ${strings.currencySymbol}"
                            } else {
                                FinancialCalculator.formatMinorUnits(summary.totalCollectedMinor, strings.currencySymbol)
                            }
                            Text(
                                text = strings.collectedAmountLabel(collectedStr),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onOpenDebtsOverview,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = strings.viewDebtsAction,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Quick Tool Shortcuts matching Stitch Home links
            item {
                val ext = strings.ext
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickToolChip(Icons.Rounded.Shield, ext.toolCreditLimits, onOpenCreditLimits, "home_chip_credit_limits")
                    QuickToolChip(Icons.Rounded.NotificationsActive, ext.toolReminders, onOpenReminders, "home_chip_reminders")
                    QuickToolChip(Icons.Rounded.Savings, ext.toolPlanning, onOpenPlanning, "home_chip_planning")
                    QuickToolChip(Icons.Rounded.Description, ext.viewStatementAction, onOpenStatementPreview, "home_chip_statement")
                }
            }

            // 5. Recent 3 Transactions OR Clean Empty Onboarding Prompt
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.recentTransactionsTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (recentTransactions.isNotEmpty()) {
                            TextButton(
                                onClick = onOpenTransactions,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = strings.viewAllAction,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    if (recentTransactions.isEmpty()) {
                        EmptyLedgerState(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = strings.emptyDashboardTitle,
                            subtitle = strings.emptyDashboardSubtitle,
                            actionLabel = if (people.isEmpty()) strings.quickAddPerson else strings.quickAddDebt,
                            onAction = {
                                if (people.isEmpty()) onAddPerson() else onAddDebt()
                            }
                        )
                    } else {
                        TonalCard {
                            Column {
                                recentTransactions.take(3).forEachIndexed { index, tx ->
                                    val personName = peopleById[tx.personId]?.name ?: strings.defaultUserName
                                    TransactionRowItem(
                                        tx = tx,
                                        personName = personName,
                                        hideBalances = hideBalances,
                                        strings = strings,
                                        onClick = { onOpenTransaction(tx.id) }
                                    )
                                    if (index < recentTransactions.take(3).lastIndex) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Prominent Quick-Add FAB
        ExtendedFloatingActionButton(
            onClick = { showQuickAddSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = strings.quickAddButton
                )
            },
            text = {
                Text(
                    text = strings.quickAddButton,
                    style = MaterialTheme.typography.labelLarge
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("dashboard_quick_add_fab")
        )
    }

    if (showQuickAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuickAddSheet = false },
            containerColor = JeebakTheme.colors.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.quickAddButton,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TonalCard(
                    containerColor = JeebakTheme.colors.surfaceContainerLow,
                    onClick = {
                        showQuickAddSheet = false
                        onAddDebt()
                    },
                    modifier = Modifier.testTag("quick_add_debt_option")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Receipt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.quickAddDebt,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                TonalCard(
                    containerColor = JeebakTheme.colors.surfaceContainerLow,
                    onClick = {
                        showQuickAddSheet = false
                        onAddPerson()
                    },
                    modifier = Modifier.testTag("quick_add_person_option")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = strings.quickAddPerson,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun TransactionRowItem(
    tx: TransactionItem,
    personName: String,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon, amountColor, signPositive) = when (tx.type) {
        TransactionType.PAYMENT_RECEIVED,
        TransactionType.SETTLEMENT,
        TransactionType.INCOME,
        TransactionType.OVERPAYMENT_EXCESS -> Penta(
            JeebakTheme.colors.successContainer,
            JeebakTheme.colors.onSuccessContainer,
            Icons.Rounded.Payments,
            JeebakTheme.colors.success,
            true
        )
        TransactionType.PAYMENT_MADE,
        TransactionType.ADJUSTMENT_REDUCTION,
        TransactionType.INTERNAL_TRANSFER -> Penta(
            JeebakTheme.colors.infoContainer,
            JeebakTheme.colors.onInfoContainer,
            Icons.Rounded.Payments,
            MaterialTheme.colorScheme.primary,
            false
        )
        TransactionType.DEBT_CREATED,
        TransactionType.DEBT_INCREASE,
        TransactionType.ADJUSTMENT_INCREASE,
        TransactionType.EXPENSE -> Penta(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.Receipt,
            MaterialTheme.colorScheme.onSurface,
            false
        )
        TransactionType.REVERSAL -> Penta(
            JeebakTheme.colors.warningContainer,
            JeebakTheme.colors.onWarningContainer,
            Icons.Rounded.Undo,
            JeebakTheme.colors.warning,
            false
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = bg, shape = CircleShape) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.transactionTypeLabel(tx.type)} — $personName",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.formatDate(tx.occurredAtMillis)} · ${strings.paymentMethodLabel(tx.paymentMethod)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            MoneyAmountText(
                minorUnits = tx.amountMinor,
                currencySymbol = strings.currencySymbolFor(tx.currencyCode),
                hideBalance = hideBalances,
                style = MaterialTheme.typography.labelLarge,
                color = if (tx.reversed) MaterialTheme.colorScheme.onSurfaceVariant else amountColor,
                showExplicitPositiveSign = signPositive,
                minorUnitDigits = tx.currencyPrecision
            )
            if (tx.reversed) {
                Text(
                    text = strings.reversedBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
private data class Penta<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

@Composable
private fun QuickToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        color = JeebakTheme.colors.surfaceContainerLowest,
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
