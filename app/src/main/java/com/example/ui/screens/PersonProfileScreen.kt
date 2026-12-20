package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.DebtItem
import com.example.domain.model.PersonBalanceSummary
import com.example.domain.model.TransactionItem
import com.example.ui.components.CreditLimitProgressStrip
import com.example.ui.components.DebtStatusBadge
import com.example.ui.components.DirectionBadge
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.example.domain.finance.FinancialDomainEngine
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme

@Composable
fun PersonProfileScreen(
    summary: PersonBalanceSummary,
    personDebts: List<DebtItem>,
    personTransactions: List<TransactionItem>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onEditPerson: () -> Unit,
    onAddDebtForPerson: () -> Unit,
    onRecordPaymentForDebt: (String) -> Unit,
    onOpenDebt: (String) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenStatement: () -> Unit = {},
    onArchivePerson: (() -> Unit)? = null,
    onRestorePerson: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val person = summary.person
    val personCurrencySymbol = strings.currencySymbolFor(person.currencyCode)
    var selectedTab by remember { mutableIntStateOf(0) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    val firstOpenDebt = remember(personDebts) { personDebts.firstOrNull { it.remainingMinor > 0L } }
    val isMutual = summary.receivableMinor > 0L && summary.payableMinor > 0L
    val multiCurrency = remember(personDebts, personTransactions) {
        FinancialDomainEngine.computeMultiCurrencyBalances(personDebts, personTransactions).byCurrency
    }
    val activeDebtCount = remember(personDebts) { personDebts.count { it.remainingMinor > 0L } }

    Column(modifier = modifier.fillMaxSize()) {
        val subtitle = buildString {
            append(strings.relationshipLabel(person.relationshipType))
            append(" · ")
            append(strings.ledgerTypeLabel(person.ledgerType))
            if (!person.phone.isNullOrBlank()) {
                append(" · ")
                append(person.phone)
            }
        }
        ScreenHeader(
            title = person.name,
            subtitle = subtitle,
            strings = strings,
            onBack = onBack,
            trailing = {
                OutlinedButton(
                    onClick = onEditPerson,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = JeebakTheme.colors.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("edit_person_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(strings.editAction, style = MaterialTheme.typography.labelMedium)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mutual Net Position Hero Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.netPositionWith(person.name),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.inversePrimary
                            )
                            if (isMutual) {
                                Surface(
                                    color = JeebakTheme.colors.successContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = strings.mutualBalanceTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JeebakTheme.colors.onSuccessContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MoneyAmountText(
                                minorUnits = summary.netBalanceMinor,
                                currencySymbol = personCurrencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                showExplicitPositiveSign = true,
                                includeCurrency = false
                            )
                            Text(
                                text = personCurrencySymbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.inversePrimary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.3f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = JeebakTheme.colors.surfaceContainerLowest,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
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
                                        minorUnits = summary.receivableMinor,
                                        currencySymbol = personCurrencySymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Surface(
                                color = JeebakTheme.colors.surfaceContainerLowest,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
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
                                        minorUnits = summary.payableMinor,
                                        currencySymbol = personCurrencySymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Multi-currency breakdown when this contact holds debts in more than one currency
            if (multiCurrency.size > 1) {
                item {
                    TonalCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.p4.multiCurrencyBalancesTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            multiCurrency.values.forEach { metrics ->
                                val sym = strings.currencySymbolFor(metrics.currencyCode)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = metrics.currencyCode,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (hideBalances) {
                                            "•••• $sym"
                                        } else {
                                            com.example.domain.finance.CurrencyMath.formatMinorUnits(
                                                metrics.netPositionMinor,
                                                metrics.currencyPrecision,
                                                sym,
                                                showExplicitPositiveSign = true
                                            )
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (metrics.netPositionMinor >= 0L) JeebakTheme.colors.success else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Credit Limit Bar if configured
            if (person.creditLimitMinor != null && person.creditLimitMinor > 0L) {
                item {
                    TonalCard {
                        CreditLimitProgressStrip(
                            usedMinor = summary.receivableMinor,
                            limitMinor = person.creditLimitMinor,
                            utilizationPercent = summary.creditUtilizationPercent,
                            status = summary.creditLimitStatus,
                            hideBalance = hideBalances,
                            strings = strings,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            // Quick Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onAddDebtForPerson,
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("profile_record_debt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(strings.recordDebtAction, style = MaterialTheme.typography.labelLarge)
                        }

                        if (firstOpenDebt != null) {
                            OutlinedButton(
                                onClick = { onRecordPaymentForDebt(firstOpenDebt.id) },
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = JeebakTheme.colors.surfaceContainerLowest,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_record_payment_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Payments,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(strings.recordPaymentAction, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JeebakSecondaryButton(
                            text = strings.ext.viewStatementAction,
                            icon = Icons.Rounded.Description,
                            onClick = onOpenStatement,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_open_statement_button")
                        )
                        if (person.archived && onRestorePerson != null) {
                            JeebakSecondaryButton(
                                text = strings.p4.restorePersonAction,
                                icon = Icons.Rounded.Unarchive,
                                onClick = onRestorePerson,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_restore_person_button")
                            )
                        } else if (!person.archived && onArchivePerson != null) {
                            JeebakSecondaryButton(
                                text = strings.p4.archivePersonAction,
                                icon = Icons.Rounded.Archive,
                                onClick = { showArchiveDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_archive_person_button")
                            )
                        }
                    }
                }
            }

            // Segmented Tabs
            item {
                Surface(
                    color = JeebakTheme.colors.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tabs = listOf(
                            "${strings.tabDebts} (${personDebts.size})",
                            "${strings.tabTransactions} (${personTransactions.size})",
                            strings.tabInfo
                        )
                        tabs.forEachIndexed { idx, label ->
                            val selected = selectedTab == idx
                            Surface(
                                color = if (selected) JeebakTheme.colors.surfaceContainerLowest else JeebakTheme.colors.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { selectedTab = idx }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (personDebts.isEmpty()) {
                        item {
                            TonalCard(containerColor = JeebakTheme.colors.surfaceContainerLow) {
                                Text(
                                    text = strings.noOpenDebtsForPerson,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        item {
                            TonalCard {
                                Column {
                                    val now = System.currentTimeMillis()
                                    personDebts.forEachIndexed { idx, debt ->
                                        val effectiveStatus = FinancialCalculator.computeDebtStatus(
                                            principalMinor = debt.principalMinor,
                                            remainingMinor = debt.remainingMinor,
                                            dueDateMillis = debt.dueDateMillis,
                                            nowMillis = now
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenDebt(debt.id) }
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    DirectionBadge(debt.direction, strings)
                                                    DebtStatusBadge(effectiveStatus, strings)
                                                }
                                                Text(
                                                    text = debt.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = strings.formatDate(debt.createdAtMillis),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            MoneyAmountText(
                                                minorUnits = debt.remainingMinor,
                                                currencySymbol = strings.currencySymbolFor(debt.currencyCode),
                                                hideBalance = hideBalances,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (idx < personDebts.lastIndex) {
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
                1 -> {
                    if (personTransactions.isEmpty()) {
                        item {
                            TonalCard(containerColor = JeebakTheme.colors.surfaceContainerLow) {
                                Text(
                                    text = strings.noTransactionsForPerson,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        item {
                            TonalCard {
                                Column {
                                    personTransactions.forEachIndexed { idx, tx ->
                                        TransactionRowItem(
                                            tx = tx,
                                            personName = person.name,
                                            hideBalances = hideBalances,
                                            strings = strings,
                                            onClick = { onOpenTransaction(tx.id) }
                                        )
                                        if (idx < personTransactions.lastIndex) {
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
                else -> {
                    item {
                        TonalCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.p4.debtCountSummary(activeDebtCount, personDebts.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = strings.notesOptionalLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = person.notes ?: strings.noNotesRecorded,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showArchiveDialog && onArchivePerson != null) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text(strings.p4.archiveConfirmTitle, style = MaterialTheme.typography.headlineSmall) },
            text = { Text(strings.p4.archiveConfirmBody, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showArchiveDialog = false
                        onArchivePerson()
                    },
                    modifier = Modifier.testTag("confirm_archive_person_dialog_button")
                ) {
                    Text(strings.p4.archivePersonAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }
}
