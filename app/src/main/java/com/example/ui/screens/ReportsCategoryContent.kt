package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.CurrencyReportSnapshot
import com.example.domain.finance.ReportCategory
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DebtItem
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.p5
import com.example.ui.i18n.p6
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle

fun LazyListScope.reportCategoryDetails(
    category: ReportCategory,
    snapshot: CurrencyReportSnapshot,
    peopleById: Map<String, PersonItem>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onOpenPerson: (String) -> Unit,
    onOpenStatementForPerson: (String) -> Unit
) {
    val p6 = strings.p6
    when (category) {
        ReportCategory.RECEIVABLE,
        ReportCategory.PAYABLE,
        ReportCategory.OVERDUE -> {
            val rows = when (category) {
                ReportCategory.RECEIVABLE -> snapshot.receivableDebts
                ReportCategory.PAYABLE -> snapshot.payableDebts
                else -> snapshot.overdueDebts
            }
            if (category == ReportCategory.OVERDUE) {
                item {
                    SummaryStripCard(
                        label = p6.overdueTotalLabel,
                        value = formatSnap(snapshot.totalOverdueMinor, snapshot, hideBalances),
                        sub = "${snapshot.overdueDebtCount}",
                        isError = snapshot.totalOverdueMinor > 0L
                    )
                }
            }
            if (rows.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.ReceiptLong,
                        title = p6.noRecordsInCategory,
                        subtitle = p6.singleCurrencyReportNote(snapshot.currencyCode)
                    )
                }
            } else {
                items(rows, key = { it.id }) { debt ->
                    DebtReportRowCard(
                        debt = debt,
                        personName = peopleById[debt.personId]?.name ?: "",
                        hideBalances = hideBalances,
                        strings = strings,
                        onOpenPerson = { onOpenPerson(debt.personId) }
                    )
                }
            }
        }

        ReportCategory.PEOPLE_BALANCES -> {
            if (snapshot.peopleBalances.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.Description,
                        title = p6.noRecordsInCategory,
                        subtitle = p6.singleCurrencyReportNote(snapshot.currencyCode)
                    )
                }
            } else {
                items(snapshot.peopleBalances, key = { it.person.id }) { bal ->
                    TonalCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPerson(bal.person.id) }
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
                                        text = bal.person.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = strings.relationshipLabel(bal.person.relationshipType),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = formatSnap(bal.netBalanceMinor, snapshot, hideBalances, showPlus = true),
                                    style = MonoCodeStyle,
                                    color = if (bal.netBalanceMinor >= 0L) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${p6.catReceivable}: ${formatSnap(bal.receivableMinor, snapshot, hideBalances)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = "${p6.catPayable}: ${formatSnap(bal.payableMinor, snapshot, hideBalances)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                TextButton(
                                    onClick = { onOpenStatementForPerson(bal.person.id) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(p6.openStatementAction, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        ReportCategory.TRANSACTIONS,
        ReportCategory.PAYMENTS -> {
            if (category == ReportCategory.PAYMENTS) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryStripCard(
                            label = p6.paymentsReceivedLabel,
                            value = formatSnap(snapshot.totalPaymentsReceivedMinor, snapshot, hideBalances),
                            sub = snapshot.currencyCode,
                            isError = false,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStripCard(
                            label = p6.paymentsMadeLabel,
                            value = formatSnap(snapshot.totalPaymentsMadeMinor, snapshot, hideBalances),
                            sub = snapshot.currencyCode,
                            isError = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            val rows = if (category == ReportCategory.PAYMENTS) snapshot.payments else snapshot.transactions
            if (rows.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.ReceiptLong,
                        title = p6.noRecordsInCategory,
                        subtitle = p6.singleCurrencyReportNote(snapshot.currencyCode)
                    )
                }
            } else {
                items(rows, key = { it.id }) { tx ->
                    TransactionReportRowCard(
                        tx = tx,
                        personName = peopleById[tx.personId]?.name.orEmpty(),
                        snapshot = snapshot,
                        hideBalances = hideBalances,
                        strings = strings
                    )
                }
            }
        }

        ReportCategory.INSTALLMENTS -> {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryStripCard(
                        label = p6.installmentsDueLabel,
                        value = formatSnap(snapshot.totalInstallmentDueMinor, snapshot, hideBalances),
                        sub = snapshot.currencyCode,
                        isError = false,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStripCard(
                        label = p6.installmentsPaidLabel,
                        value = formatSnap(snapshot.totalInstallmentPaidMinor, snapshot, hideBalances),
                        sub = "${p6.installmentsOverdueLabel}: ${snapshot.overdueInstallmentCount}",
                        isError = snapshot.overdueInstallmentCount > 0,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (snapshot.installments.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.ReceiptLong,
                        title = p6.noRecordsInCategory,
                        subtitle = p6.singleCurrencyReportNote(snapshot.currencyCode)
                    )
                }
            } else {
                items(snapshot.installments, key = { it.id }) { inst ->
                    val remaining = (inst.dueAmountMinor - inst.paidAmountMinor).coerceAtLeast(0L)
                    val statusLabel = when (inst.status) {
                        InstallmentStatus.PAID -> strings.p5.statusPaid
                        InstallmentStatus.PARTIAL -> strings.p5.statusPartial
                        InstallmentStatus.OVERDUE -> strings.p5.statusOverdue
                        InstallmentStatus.PENDING -> strings.p5.statusPending
                        InstallmentStatus.WAIVED -> strings.p5.cancelAction
                    }
                    TonalCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "#${inst.installmentNumber} • $statusLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (inst.status == InstallmentStatus.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${strings.p5.dueDateLabel}: ${strings.formatDate(inst.dueDateMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatSnap(inst.dueAmountMinor, snapshot, hideBalances),
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${p6.remainingLabel}: ${formatSnap(remaining, snapshot, hideBalances)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (remaining > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }

        ReportCategory.CREDIT_LIMITS -> {
            if (snapshot.creditLimits.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.Description,
                        title = p6.noRecordsInCategory,
                        subtitle = p6.singleCurrencyReportNote(snapshot.currencyCode)
                    )
                }
            } else {
                items(snapshot.creditLimits, key = { it.limit.id }) { eval ->
                    val name = peopleById[eval.limit.personId]?.name ?: eval.limit.personId
                    val barColor = when (eval.status) {
                        CreditLimitStatus.REACHED, CreditLimitStatus.CRITICAL -> MaterialTheme.colorScheme.error
                        CreditLimitStatus.WARNING -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    TonalCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPerson(eval.limit.personId) }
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
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = p6.usagePercentLabel(eval.usagePercent),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = barColor
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (eval.usagePercent / 100f).coerceIn(0f, 1f) },
                                color = barColor,
                                trackColor = JeebakTheme.colors.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${formatSnap(eval.usedMinor, snapshot, hideBalances)} / ${formatSnap(eval.limit.limitMinor, snapshot, hideBalances)}",
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (eval.blockedByPolicy) {
                                    Text(
                                        text = strings.p5.creditBlockedBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ReportCategory.SUMMARY -> Unit
    }
}

@Composable
private fun SummaryStripCard(
    label: String,
    value: String,
    sub: String,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    TonalCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoCodeStyle,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DebtReportRowCard(
    debt: DebtItem,
    personName: String,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onOpenPerson: () -> Unit
) {
    TonalCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenPerson() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = debt.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        personName.takeIf { it.isNotBlank() },
                        strings.debtStatusLabel(debt.status),
                        debt.dueDateMillis?.let { strings.formatDate(it) }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (hideBalances) "••••" else CurrencyMath.formatMinorUnits(
                        minorUnits = debt.remainingMinor,
                        minorUnitDigits = debt.currencyPrecision,
                        currencyLabel = debt.currencyCode
                    ),
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${strings.p6.principalLabel}: ${
                        if (hideBalances) "••••" else CurrencyMath.formatMinorUnits(
                            minorUnits = debt.principalMinor,
                            minorUnitDigits = debt.currencyPrecision,
                            currencyLabel = "",
                            includeCurrency = false
                        )
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TransactionReportRowCard(
    tx: TransactionItem,
    personName: String,
    snapshot: CurrencyReportSnapshot,
    hideBalances: Boolean,
    strings: JeebakStrings
) {
    TonalCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.transactionTypeLabel(tx.type),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tx.reversed) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = strings.p6.statementReversedBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = listOfNotNull(
                        personName.takeIf { it.isNotBlank() },
                        tx.referenceCode,
                        strings.formatDate(tx.occurredAtMillis)
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatSnap(tx.amountMinor, snapshot, hideBalances),
                style = MonoCodeStyle,
                color = if (tx.reversed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatSnap(
    minor: Long,
    snapshot: CurrencyReportSnapshot,
    hideBalances: Boolean,
    showPlus: Boolean = false
): String {
    if (hideBalances) return "•••• ${snapshot.currencySymbol}"
    return CurrencyMath.formatMinorUnits(
        minorUnits = minor,
        minorUnitDigits = snapshot.currencyPrecision,
        currencyLabel = snapshot.currencySymbol,
        showExplicitPositiveSign = showPlus
    )
}
