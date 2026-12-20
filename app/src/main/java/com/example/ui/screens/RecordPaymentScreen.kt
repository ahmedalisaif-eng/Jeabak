package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PersonItem
import com.example.ui.components.DraftAttachment
import com.example.ui.components.DraftAttachmentsCard
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme
import java.math.BigDecimal
import java.math.RoundingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentScreen(
    debt: DebtItem,
    person: PersonItem?,
    strings: JeebakStrings,
    onClose: () -> Unit,
    onConfirmPayment: (
        debtId: String,
        paymentMinor: Long,
        paymentMethod: PaymentMethod,
        occurredAtMillis: Long,
        notes: String?
    ) -> Unit,
    modifier: Modifier = Modifier,
    externalError: String? = null,
    onConfirmPaymentExtended: (
        (
            debtId: String,
            paymentMinor: Long,
            paymentMethod: PaymentMethod,
            occurredAtMillis: Long,
            referenceNote: String?,
            notes: String?,
            allowOverpayment: Boolean,
            overpaymentConfirmed: Boolean,
            pendingAttachments: List<DraftAttachment>
        ) -> Unit
    )? = null
) {
    val p4 = strings.p4
    val precision = debt.currencyPrecision.coerceIn(0, 4)
    val currencySymbol = strings.currencySymbolFor(debt.currencyCode)

    fun formatEditable(minorUnits: Long): String {
        val factor = CurrencyMath.factorForPrecision(precision)
        val decimal = BigDecimal(minorUnits).divide(factor, precision, RoundingMode.UNNECESSARY)
        return decimal.stripTrailingZeros().toPlainString()
    }

    var fullSettlementSelected by remember { mutableStateOf(false) }
    var amountInput by remember(debt.id) {
        mutableStateOf(
            formatEditable(
                FinancialCalculator.previewPercentagePayment(debt.remainingMinor, 50)
                    .takeIf { it > 0L } ?: debt.remainingMinor
            )
        )
    }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var occurredAtMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var referenceNote by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf<List<DraftAttachment>>(emptyList()) }
    var localErrorText by remember { mutableStateOf<String?>(null) }
    var showOverpaymentDialog by remember { mutableStateOf(false) }

    val parsedPaymentMinor = remember(amountInput, precision) {
        CurrencyMath.parseDecimalToMinorUnits(amountInput, precision) ?: 0L
    }
    val isOverpayment = parsedPaymentMinor > debt.remainingMinor && debt.remainingMinor > 0L
    val overpaymentExcessMinor = if (isOverpayment) parsedPaymentMinor - debt.remainingMinor else 0L
    val preview = remember(debt.remainingMinor, parsedPaymentMinor) {
        FinancialCalculator.previewPayment(debt.remainingMinor, parsedPaymentMinor)
    }
    val activeError = localErrorText ?: externalError

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(JeebakTheme.colors.surfaceContainerLowest)
                        .testTag("record_payment_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.cancelAction,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = strings.recordPaymentHeader,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!activeError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("record_payment_error_banner")
                ) {
                    Text(
                        text = activeError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Target Debt Context Strip
            TonalCard(containerColor = JeebakTheme.colors.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = person?.name ?: debt.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val remainingFormatted = CurrencyMath.formatMinorUnits(
                            minorUnits = debt.remainingMinor,
                            minorUnitDigits = precision,
                            currencyLabel = currencySymbol
                        )
                        Text(
                            text = strings.currentRemainingLabel(remainingFormatted),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = if (debt.direction == DebtDirection.RECEIVABLE) {
                            JeebakTheme.colors.successContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        shape = CircleShape
                    ) {
                        Text(
                            text = if (debt.direction == DebtDirection.RECEIVABLE) {
                                strings.collectionTag
                            } else {
                                strings.repaymentTag
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (debt.direction == DebtDirection.RECEIVABLE) {
                                JeebakTheme.colors.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Partial vs Full Settlement Toggle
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
                    Surface(
                        color = if (!fullSettlementSelected) JeebakTheme.colors.surfaceContainerLowest else JeebakTheme.colors.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable {
                                fullSettlementSelected = false
                                localErrorText = null
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.partialPaymentTab,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!fullSettlementSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        color = if (fullSettlementSelected) JeebakTheme.colors.surfaceContainerLowest else JeebakTheme.colors.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable {
                                fullSettlementSelected = true
                                amountInput = formatEditable(debt.remainingMinor)
                                localErrorText = null
                            }
                            .testTag("full_settlement_tab")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.fullSettlementTab,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (fullSettlementSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Amount Input Card + Quick Percentage Chips
            TonalCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.paymentAmountLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = {
                                amountInput = it
                                fullSettlementSelected = false
                                localErrorText = null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = JeebakTheme.colors.surfaceContainerLowest,
                                unfocusedBorderColor = JeebakTheme.colors.surfaceContainerLowest,
                                focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                                unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("payment_amount_input")
                        )
                        Surface(
                            color = JeebakTheme.colors.surfaceContainerLow,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = currencySymbol,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val p25 = FinancialCalculator.previewPercentagePayment(debt.remainingMinor, 25)
                        val p50 = FinancialCalculator.previewPercentagePayment(debt.remainingMinor, 50)
                        listOf(
                            Triple("25%", p25, false),
                            Triple("50%", p50, false),
                            Triple(strings.fullRemainingChip, debt.remainingMinor, true)
                        ).forEach { (label, minor, isFull) ->
                            Surface(
                                onClick = {
                                    amountInput = formatEditable(minor)
                                    fullSettlementSelected = isFull
                                    localErrorText = null
                                },
                                color = JeebakTheme.colors.surfaceContainerLow,
                                shape = CircleShape,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isFull) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Overpayment Warning Banner
            if (isOverpayment) {
                val excessFormatted = CurrencyMath.formatMinorUnits(
                    minorUnits = overpaymentExcessMinor,
                    minorUnitDigits = precision,
                    currencyLabel = currencySymbol
                )
                Surface(
                    color = JeebakTheme.colors.warningContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overpayment_preview_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = JeebakTheme.colors.onWarningContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = p4.overpaymentPreviewBanner(excessFormatted),
                            style = MaterialTheme.typography.bodyMedium,
                            color = JeebakTheme.colors.onWarningContainer
                        )
                    }
                }
            }

            // Payment Method Selector (2x2 grid including OTHER)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = p4.paymentMethodOptionalHint,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val methodsRows = listOf(
                    listOf(PaymentMethod.BANK_TRANSFER, PaymentMethod.CASH),
                    listOf(PaymentMethod.MADA_CARD, PaymentMethod.OTHER)
                )
                methodsRows.forEach { rowMethods ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowMethods.forEach { method ->
                            val selected = method == paymentMethod
                            Surface(
                                onClick = { paymentMethod = method },
                                color = if (selected) JeebakTheme.colors.infoContainer else JeebakTheme.colors.surfaceContainerLowest,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("payment_method_${method.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.paymentMethodLabel(method),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) JeebakTheme.colors.onInfoContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Payment Date
            TonalCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = strings.paymentDateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = strings.formatDate(occurredAtMillis),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(strings.chooseDateAction, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Optional Reference Number
            OutlinedTextField(
                value = referenceNote,
                onValueChange = { referenceNote = it },
                label = { Text(p4.paymentReferenceLabel) },
                placeholder = { Text(p4.paymentReferencePlaceholder) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_reference_input")
            )

            // Optional Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(strings.notesOptionalLabel) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_notes_input")
            )

            // Optional Attachments (Zero-permission OpenDocument picker)
            DraftAttachmentsCard(
                drafts = pendingAttachments,
                strings = strings,
                onAddDraft = { draft ->
                    if (pendingAttachments.none { it.uriString == draft.uriString }) {
                        pendingAttachments = pendingAttachments + draft
                    }
                },
                onRemoveDraft = { draft ->
                    pendingAttachments = pendingAttachments.filterNot { it.uriString == draft.uriString }
                }
            )

            // Live Remaining Balance Preview Bar
            val previewValid = preview.isValid || isOverpayment
            Surface(
                color = when {
                    isOverpayment -> JeebakTheme.colors.warningContainer
                    preview.isValid -> JeebakTheme.colors.successContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.remainingAfterPaymentLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isOverpayment -> JeebakTheme.colors.onWarningContainer
                            preview.isValid -> JeebakTheme.colors.onSuccessContainer
                            else -> MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                    Text(
                        text = when {
                            isOverpayment -> CurrencyMath.formatMinorUnits(0L, precision, currencySymbol)
                            previewValid -> CurrencyMath.formatMinorUnits(preview.remainingAfterMinor, precision, currencySymbol)
                            else -> "—"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = when {
                            isOverpayment -> JeebakTheme.colors.onWarningContainer
                            preview.isValid -> JeebakTheme.colors.onSuccessContainer
                            else -> MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            }
        }

        // Bottom Submit CTA
        Button(
            onClick = {
                val parsed = CurrencyMath.parseDecimalToMinorUnits(amountInput, precision)
                if (parsed == null) {
                    localErrorText = p4.errNegativeAmount
                    return@Button
                }
                if (parsed <= 0L) {
                    localErrorText = p4.errZeroAmount
                    return@Button
                }
                if (debt.remainingMinor <= 0L) {
                    localErrorText = p4.errDebtAlreadySettled
                    return@Button
                }
                if (isOverpayment) {
                    if (onConfirmPaymentExtended != null) {
                        localErrorText = null
                        showOverpaymentDialog = true
                    } else {
                        localErrorText = strings.errorPaymentExceeds
                    }
                    return@Button
                }
                localErrorText = null
                if (onConfirmPaymentExtended != null) {
                    onConfirmPaymentExtended(
                        debt.id,
                        parsed,
                        paymentMethod,
                        occurredAtMillis,
                        referenceNote.trim().ifEmpty { null },
                        notes.trim().ifEmpty { null },
                        false,
                        false,
                        pendingAttachments
                    )
                } else {
                    onConfirmPayment(
                        debt.id,
                        parsed,
                        paymentMethod,
                        occurredAtMillis,
                        notes.trim().ifEmpty { null }
                    )
                }
            },
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp)
                .testTag("confirm_payment_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = strings.confirmPaymentCta,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showOverpaymentDialog && isOverpayment) {
        val appliedStr = CurrencyMath.formatMinorUnits(debt.remainingMinor, precision, currencySymbol)
        val excessStr = CurrencyMath.formatMinorUnits(overpaymentExcessMinor, precision, currencySymbol)
        AlertDialog(
            onDismissRequest = { showOverpaymentDialog = false },
            title = {
                Text(p4.overpaymentWarningTitle, style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Text(p4.overpaymentWarningBody(appliedStr, excessStr), style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverpaymentDialog = false
                        onConfirmPaymentExtended?.invoke(
                            debt.id,
                            parsedPaymentMinor,
                            paymentMethod,
                            occurredAtMillis,
                            referenceNote.trim().ifEmpty { null },
                            notes.trim().ifEmpty { null },
                            true,
                            true,
                            pendingAttachments
                        )
                    },
                    modifier = Modifier.testTag("confirm_overpayment_dialog_button")
                ) {
                    Text(p4.overpaymentConfirmCta, color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverpaymentDialog = false }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = occurredAtMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { occurredAtMillis = it }
                        showDatePicker = false
                    }
                ) {
                    Text(strings.confirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(strings.cancelAction)
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
