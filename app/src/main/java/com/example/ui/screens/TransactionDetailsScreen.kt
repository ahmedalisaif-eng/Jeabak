package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.finance.CurrencyMath
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.DebtItem
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import com.example.ui.components.DraftAttachment
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SavedAttachmentsCard
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle

@Composable
fun TransactionDetailsScreen(
    transaction: TransactionItem,
    person: PersonItem?,
    debt: DebtItem?,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenDebt: (String) -> Unit,
    onReverseTransaction: (String) -> Unit,
    modifier: Modifier = Modifier,
    attachments: List<AttachmentRecord> = emptyList(),
    onReverseTransactionWithReason: ((String, String) -> Unit)? = null,
    onAddAttachment: ((DraftAttachment) -> Unit)? = null,
    onDeleteAttachment: ((String) -> Unit)? = null,
    onAttachmentOpenError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val p4 = strings.p4
    val txCurrencySymbol = strings.currencySymbolFor(transaction.currencyCode)
    val txPrecision = transaction.currencyPrecision.coerceIn(0, 4)
    var showReverseDialog by remember { mutableStateOf(false) }
    var reverseReason by remember { mutableStateOf("") }
    var reverseReasonError by remember { mutableStateOf<String?>(null) }

    val canReverse = !transaction.reversed && transaction.type != TransactionType.REVERSAL
    val isPositiveFlow = transaction.type == TransactionType.PAYMENT_RECEIVED ||
        transaction.type == TransactionType.SETTLEMENT ||
        transaction.type == TransactionType.OVERPAYMENT_EXCESS

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.transactionDetailsTitle,
            subtitle = "#${transaction.referenceCode}",
            strings = strings,
            onBack = onBack,
            trailing = {
                OutlinedButton(
                    onClick = {
                        val amountFormatted = CurrencyMath.formatMinorUnits(
                            minorUnits = transaction.amountMinor,
                            minorUnitDigits = txPrecision,
                            currencyLabel = txCurrencySymbol
                        )
                        val shareBody = buildString {
                            append("${strings.brandEn} | ${strings.brandAr}\n")
                            append("${strings.transactionTypeLabel(transaction.type)}: $amountFormatted\n")
                            append("${strings.referenceCodeRowLabel}: #${transaction.referenceCode}\n")
                            if (person != null) append("${strings.counterpartyLabel}: ${person.name}\n")
                            if (debt != null) append("${strings.linkedDebtLabel}: ${debt.title}\n")
                            append(strings.formatDateTime(transaction.occurredAtMillis))
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareBody)
                        }
                        context.startActivity(Intent.createChooser(intent, strings.shareReceiptAction))
                    },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = JeebakTheme.colors.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tx_share_receipt_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(strings.shareReceiptAction, style = MaterialTheme.typography.labelMedium)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Amount Card
            item {
                TonalCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val (bg, fg) = if (transaction.reversed) {
                            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        } else if (isPositiveFlow) {
                            JeebakTheme.colors.successContainer to JeebakTheme.colors.onSuccessContainer
                        } else {
                            JeebakTheme.colors.infoContainer to JeebakTheme.colors.onInfoContainer
                        }
                        Surface(color = bg, shape = CircleShape) {
                            Box(
                                modifier = Modifier.size(52.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (transaction.reversed) Icons.Rounded.Undo else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Text(
                            text = "${strings.transactionTypeLabel(transaction.type)} · ${
                                if (transaction.reversed) strings.reversedBadge else strings.activeEntryBadge
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (transaction.reversed) MaterialTheme.colorScheme.error else JeebakTheme.colors.success,
                            textAlign = TextAlign.Center
                        )

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MoneyAmountText(
                                minorUnits = transaction.amountMinor,
                                currencySymbol = txCurrencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                showExplicitPositiveSign = isPositiveFlow,
                                includeCurrency = false,
                                minorUnitDigits = txPrecision
                            )
                            Text(
                                text = txCurrencySymbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        Text(
                            text = strings.formatDateTime(transaction.occurredAtMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Structured Ledger Details Card
            item {
                TonalCard {
                    Column {
                        DetailRow(
                            label = strings.counterpartyLabel,
                            value = person?.name ?: strings.defaultUserName,
                            valueColor = if (person != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            onClick = person?.let { { onOpenPerson(it.id) } }
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        DetailRow(
                            label = strings.paymentMethodRowLabel,
                            value = strings.paymentMethodLabel(transaction.paymentMethod)
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        DetailRow(
                            label = strings.linkedDebtLabel,
                            value = debt?.title ?: transaction.debtId,
                            valueColor = if (debt != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            onClick = debt?.let { { onOpenDebt(it.id) } }
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.balanceAfterRowLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            MoneyAmountText(
                                minorUnits = transaction.balanceAfterMinor,
                                currencySymbol = txCurrencySymbol,
                                hideBalance = hideBalances,
                                style = MaterialTheme.typography.titleMedium,
                                minorUnitDigits = txPrecision
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.referenceCodeRowLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "#${transaction.referenceCode}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (!transaction.notes.isNullOrBlank()) {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = strings.notesOptionalLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = transaction.notes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (onAddAttachment != null || attachments.isNotEmpty()) {
                item {
                    SavedAttachmentsCard(
                        attachments = attachments,
                        strings = strings,
                        onAddAttachment = { draft -> onAddAttachment?.invoke(draft) },
                        onDeleteAttachment = { attId -> onDeleteAttachment?.invoke(attId) },
                        onOpenError = onAttachmentOpenError
                    )
                }
            }

            if (canReverse) {
                item {
                    Button(
                        onClick = {
                            reverseReason = ""
                            reverseReasonError = null
                            showReverseDialog = true
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("reverse_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Undo,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(strings.reverseTransactionAction, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (showReverseDialog) {
        AlertDialog(
            onDismissRequest = { showReverseDialog = false },
            title = { Text(strings.reverseConfirmTitle, style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.reverseConfirmBody, style = MaterialTheme.typography.bodyMedium)
                    if (onReverseTransactionWithReason != null) {
                        OutlinedTextField(
                            value = reverseReason,
                            onValueChange = {
                                reverseReason = it
                                reverseReasonError = null
                            },
                            label = { Text(p4.reversalReasonLabel) },
                            placeholder = { Text(p4.reversalReasonPlaceholder) },
                            isError = reverseReasonError != null,
                            supportingText = reverseReasonError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reverse_reason_input")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onReverseTransactionWithReason != null) {
                            val cleanReason = reverseReason.trim()
                            if (cleanReason.isEmpty()) {
                                reverseReasonError = p4.reversalReasonRequired
                                return@TextButton
                            }
                            showReverseDialog = false
                            onReverseTransactionWithReason(transaction.id, cleanReason)
                        } else {
                            showReverseDialog = false
                            onReverseTransaction(transaction.id)
                        }
                    },
                    modifier = Modifier.testTag("confirm_reverse_dialog_button")
                ) {
                    Text(strings.confirmAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReverseDialog = false }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor
        )
    }
}
