package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.FinancialDomainEngine
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.ui.components.DirectionBadge
import com.example.ui.components.DraftAttachment
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SavedAttachmentsCard
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.formatMinorWithCurrency
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtDetailsScreen(
    debt: DebtItem,
    person: PersonItem?,
    transactions: List<TransactionItem>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onRecordPayment: (String) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenInstallments: (String) -> Unit = {},
    attachments: List<AttachmentRecord> = emptyList(),
    onUpdateDebtFields: ((debtId: String, title: String, dueDateMillis: Long?, notes: String?) -> Unit)? = null,
    onAddAttachment: ((DraftAttachment) -> Unit)? = null,
    onDeleteAttachment: ((String) -> Unit)? = null,
    onAttachmentOpenError: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val now = remember { System.currentTimeMillis() }
    val currencySymbol = strings.currencySymbolFor(debt.currencyCode)
    val effectiveStatus = FinancialCalculator.computeDebtStatus(
        principalMinor = debt.principalMinor,
        remainingMinor = debt.remainingMinor,
        dueDateMillis = debt.dueDateMillis,
        nowMillis = now
    )
    val paidMinor = (debt.principalMinor - debt.remainingMinor).coerceAtLeast(0L)
    val breakdown = remember(debt, transactions) {
        FinancialDomainEngine.computeDebtBreakdown(debt, transactions, now)
    }
    var showEditDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.debtDetailsTitle,
            subtitle = debt.title,
            strings = strings,
            onBack = onBack,
            trailing = if (onUpdateDebtFields != null) {
                {
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("edit_debt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(strings.p4.editDebtAction, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else null
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Debt Summary Hero Card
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
                            DirectionBadge(debt.direction, strings)
                            Text(
                                text = strings.debtStatusLabel(effectiveStatus),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.inversePrimary
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.remainingAmountLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.inversePrimary
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MoneyAmountText(
                                    minorUnits = debt.remainingMinor,
                                    currencySymbol = currencySymbol,
                                    hideBalance = hideBalances,
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    includeCurrency = false
                                )
                                Text(
                                    text = "${debt.currencyCode} · $currencySymbol",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.inversePrimary,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.3f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.originalPrincipalLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                MoneyAmountText(
                                    minorUnits = debt.principalMinor,
                                    currencySymbol = currencySymbol,
                                    hideBalance = hideBalances,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.paidSoFarLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                MoneyAmountText(
                                    minorUnits = paidMinor,
                                    currencySymbol = currencySymbol,
                                    hideBalance = hideBalances,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Linked Person & Metadata Card
            item {
                TonalCard(
                    onClick = person?.let { { onOpenPerson(it.id) } }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (person != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = JeebakTheme.colors.infoContainer,
                                        shape = CircleShape
                                    ) {
                                        Box(
                                            modifier = Modifier.size(40.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = person.name.firstOrNull()?.toString() ?: "؟",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = JeebakTheme.colors.onInfoContainer
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = person.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${strings.relationshipLabel(person.relationshipType)} · ${strings.ledgerTypeLabel(debt.ledgerType)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.createdDateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = strings.formatDate(debt.createdAtMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.dueDateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = debt.dueDateMillis?.let { strings.formatDate(it) } ?: strings.noDueDate,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (effectiveStatus == DebtStatus.OVERDUE) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }

                        if (!debt.notes.isNullOrBlank()) {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = strings.notesOptionalLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = debt.notes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Exact Balance Breakdown Card from FinancialDomainEngine
            item {
                val p4 = strings.p4
                TonalCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = p4.debtBreakdownTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val fmt: (Long) -> String = { amount ->
                            if (hideBalances) "•••• $currencySymbol"
                            else strings.formatMinorWithCurrency(amount, debt.currencyCode, debt.currencyPrecision)
                        }
                        BreakdownMetricRow(p4.breakdownOriginalLabel, fmt(breakdown.originalPrincipalMinor))
                        if (breakdown.approvedIncreasesMinor > 0L) {
                            BreakdownMetricRow(p4.breakdownIncreasesLabel, fmt(breakdown.approvedIncreasesMinor))
                        }
                        BreakdownMetricRow(p4.breakdownPaymentsLabel, fmt(breakdown.approvedPaymentsMinor))
                        if (breakdown.approvedReductionsMinor > 0L) {
                            BreakdownMetricRow(p4.breakdownReductionsLabel, fmt(breakdown.approvedReductionsMinor))
                        }
                        if (breakdown.overpaymentExcessMinor > 0L) {
                            BreakdownMetricRow(p4.breakdownOverpaymentLabel, fmt(breakdown.overpaymentExcessMinor))
                        }
                        BreakdownMetricRow(p4.breakdownPeakLabel, fmt(breakdown.highestHistoricalOutstandingMinor))
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        BreakdownMetricRow(
                            label = p4.breakdownOutstandingLabel,
                            value = fmt(breakdown.outstandingMinor),
                            emphasize = true
                        )
                    }
                }
            }

            // Record Payment & Installments Schedule CTAs (only when remaining > 0)
            if (debt.remainingMinor > 0L) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onRecordPayment(debt.id) },
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("debt_details_record_payment_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Payments,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(strings.recordPaymentAction, style = MaterialTheme.typography.labelLarge)
                        }
                        JeebakSecondaryButton(
                            text = strings.ext.viewInstallmentsAction,
                            icon = Icons.Rounded.CalendarMonth,
                            onClick = { onOpenInstallments(debt.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debt_details_installments_button")
                        )
                    }
                }
            }

            // Attachments Section
            if (onAddAttachment != null && onDeleteAttachment != null) {
                item {
                    SavedAttachmentsCard(
                        attachments = attachments,
                        strings = strings,
                        onAddAttachment = onAddAttachment,
                        onDeleteAttachment = onDeleteAttachment,
                        onOpenError = onAttachmentOpenError
                    )
                }
            }

            // Payment History Timeline
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.paymentsOnDebtTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TonalCard {
                        Column {
                            transactions.forEachIndexed { idx, tx ->
                                TransactionRowItem(
                                    tx = tx,
                                    personName = person?.name ?: strings.defaultUserName,
                                    hideBalances = hideBalances,
                                    strings = strings,
                                    onClick = { onOpenTransaction(tx.id) }
                                )
                                if (idx < transactions.lastIndex) {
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

    if (showEditDialog && onUpdateDebtFields != null) {
        var editedTitle by remember(debt.id) { mutableStateOf(debt.title) }
        var editedNotes by remember(debt.id) { mutableStateOf(debt.notes.orEmpty()) }
        var editedDue by remember(debt.id) { mutableStateOf(debt.dueDateMillis) }
        var showDuePicker by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(strings.p4.editDebtDialogTitle, style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.p4.editDebtNoteHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it },
                        label = { Text(strings.debtTitleLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_debt_title_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = editedDue?.let { strings.formatDate(it) } ?: strings.noDueDate,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row {
                            if (editedDue != null) {
                                TextButton(onClick = { editedDue = null }) {
                                    Text(strings.clearDateAction)
                                }
                            }
                            TextButton(onClick = { showDuePicker = true }) {
                                Text(strings.chooseDateAction)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = editedNotes,
                        onValueChange = { editedNotes = it },
                        label = { Text(strings.notesOptionalLabel) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_debt_notes_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleanTitle = editedTitle.trim()
                        if (cleanTitle.isNotEmpty()) {
                            onUpdateDebtFields(debt.id, cleanTitle, editedDue, editedNotes.trim().ifEmpty { null })
                            showEditDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_edit_debt_dialog_button")
                ) {
                    Text(strings.confirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(strings.cancelAction)
                }
            }
        )

        if (showDuePicker) {
            val state = rememberDatePickerState(initialSelectedDateMillis = editedDue ?: System.currentTimeMillis())
            DatePickerDialog(
                onDismissRequest = { showDuePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            editedDue = state.selectedDateMillis
                            showDuePicker = false
                        }
                    ) { Text(strings.confirmAction) }
                },
                dismissButton = {
                    TextButton(onClick = { showDuePicker = false }) { Text(strings.cancelAction) }
                }
            ) {
                DatePicker(state = state)
            }
        }
    }
}

@Composable
private fun BreakdownMetricRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (emphasize) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = (if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
                .copy(fontFeatureSettings = "tnum"),
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
