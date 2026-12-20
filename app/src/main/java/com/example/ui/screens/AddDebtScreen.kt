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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.material3.Checkbox
import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DebtDirection
import com.example.domain.model.LedgerType
import com.example.domain.model.PersonBalanceSummary
import com.example.ui.components.DraftAttachment
import com.example.ui.components.DraftAttachmentsCard
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.p4
import com.example.ui.i18n.p5
import com.example.ui.theme.JeebakTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDebtScreen(
    preselectedPersonId: String?,
    personSummaries: List<PersonBalanceSummary>,
    defaultLedgerType: LedgerType,
    strings: JeebakStrings,
    onClose: () -> Unit,
    onAddNewPerson: () -> Unit,
    onSaveDebt: (
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        principalMinor: Long,
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean
    ) -> Unit,
    currencies: List<CurrencyRecord> = CurrencyMath.defaultCurrencies().filter { it.enabled },
    externalError: String? = null,
    onSaveDebtExtended: ((
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        currencyCode: String,
        principalMinor: Long,
        occurredAtMillis: Long,
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean,
        pendingAttachments: List<DraftAttachment>
    ) -> Unit)? = null,
    evaluateCreditLimit: ((personId: String, currencyCode: String, incomingMinor: Long) -> CreditLimitEvaluation?)? = null,
    onSaveDebtWithOverride: ((
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        currencyCode: String,
        principalMinor: Long,
        occurredAtMillis: Long,
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean,
        pendingAttachments: List<DraftAttachment>,
        creditOverrideReason: String?
    ) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var direction by remember { mutableStateOf(DebtDirection.RECEIVABLE) }
    var amountInput by remember { mutableStateOf("") }
    var selectedPersonId by remember(preselectedPersonId, personSummaries) {
        mutableStateOf(
            preselectedPersonId
                ?.takeIf { id -> personSummaries.any { it.person.id == id } }
                ?: personSummaries.firstOrNull()?.person?.id
        )
    }
    var personPickerOpen by remember { mutableStateOf(false) }

    val selectedSummary = remember(selectedPersonId, personSummaries) {
        personSummaries.firstOrNull { it.person.id == selectedPersonId }
    }
    var ledgerType by remember(selectedSummary, defaultLedgerType) {
        mutableStateOf(selectedSummary?.person?.ledgerType ?: defaultLedgerType)
    }
    var selectedCurrencyCode by remember(selectedSummary) {
        mutableStateOf(selectedSummary?.person?.currencyCode ?: "SAR")
    }
    var currencyMenuOpen by remember { mutableStateOf(false) }
    val selectedCurrencyObj = remember(selectedCurrencyCode, currencies) {
        currencies.firstOrNull { it.code.equals(selectedCurrencyCode, ignoreCase = true) }
    }
    val currencySymbol = strings.currencySymbolFor(selectedCurrencyCode)
    val currencyPrecision = selectedCurrencyObj?.minorUnitDigits ?: 2

    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var occurredAtMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showCreatedDatePicker by remember { mutableStateOf(false) }
    var dueDateMillis by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var previewInstallments by remember { mutableStateOf(false) }
    var installmentCount by remember { mutableIntStateOf(3) }
    var draftAttachments by remember { mutableStateOf<List<DraftAttachment>>(emptyList()) }
    var errorText by remember(externalError) { mutableStateOf<String?>(externalError) }

    val parsedAmountMinor = remember(amountInput, currencyPrecision) {
        CurrencyMath.parseDecimalToMinorUnits(amountInput, currencyPrecision)
    }

    var overrideConfirmed by remember(selectedPersonId, selectedCurrencyCode) { mutableStateOf(false) }
    var overrideReason by remember(selectedPersonId, selectedCurrencyCode) { mutableStateOf("") }
    val creditEvaluation = remember(selectedPersonId, selectedCurrencyCode, parsedAmountMinor, direction, evaluateCreditLimit) {
        val pId = selectedPersonId
        if (direction == DebtDirection.RECEIVABLE && pId != null && evaluateCreditLimit != null) {
            evaluateCreditLimit(pId, selectedCurrencyCode, parsedAmountMinor ?: 0L)
        } else null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Task Flow Header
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
                        .testTag("add_debt_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.cancelAction,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = strings.addDebtHeader,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = strings.ledgerTypeLabel(ledgerType),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!errorText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Direction Selector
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
                    val isRec = direction == DebtDirection.RECEIVABLE
                    Surface(
                        color = if (isRec) JeebakTheme.colors.successContainer else JeebakTheme.colors.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { direction = DebtDirection.RECEIVABLE }
                            .testTag("debt_direction_receivable")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                tint = if (isRec) JeebakTheme.colors.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = strings.directionReceivableOption,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRec) JeebakTheme.colors.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val isPay = direction == DebtDirection.PAYABLE
                    Surface(
                        color = if (isPay) MaterialTheme.colorScheme.errorContainer else JeebakTheme.colors.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { direction = DebtDirection.PAYABLE }
                            .testTag("debt_direction_payable")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = if (isPay) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = strings.directionPayableOption,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isPay) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Amount Hero Input Card
            TonalCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.amountFieldLabel,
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
                                errorText = null
                            },
                            placeholder = {
                                Text(
                                    text = "0.00",
                                    style = MaterialTheme.typography.displayLarge
                                )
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
                                .testTag("debt_amount_input")
                        )
                        Surface(
                            onClick = { currencyMenuOpen = true },
                            color = JeebakTheme.colors.surfaceContainerLow,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("debt_currency_picker")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$selectedCurrencyCode · $currencySymbol",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = strings.p4.currencyLabel,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = currencyMenuOpen,
                                onDismissRequest = { currencyMenuOpen = false }
                            ) {
                                currencies.forEach { cur ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${cur.code} · ${if (strings.isArabic) cur.nameAr else cur.nameEn} (${strings.currencySymbolFor(cur.code)})"
                                            )
                                        },
                                        onClick = {
                                            selectedCurrencyCode = cur.code
                                            currencyMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Person Picker + Inline Add Person
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.selectPersonLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = onAddNewPerson,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(strings.addNewPersonInline, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Surface(
                    onClick = { personPickerOpen = true },
                    color = JeebakTheme.colors.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("debt_person_picker")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedSummary?.person?.name ?: strings.selectPersonPlaceholder,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selectedSummary != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = personPickerOpen,
                        onDismissRequest = { personPickerOpen = false }
                    ) {
                        personSummaries.forEach { summary ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${summary.person.name} (${strings.ledgerTypeLabel(summary.person.ledgerType)})",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                onClick = {
                                    selectedPersonId = summary.person.id
                                    ledgerType = summary.person.ledgerType
                                    personPickerOpen = false
                                    errorText = null
                                }
                            )
                        }
                    }
                }
            }

            // Live Credit Limit Impact Notice (when Receivable + person has credit limit)
            val limitMinor = selectedSummary?.person?.creditLimitMinor
            if (direction == DebtDirection.RECEIVABLE &&
                selectedSummary?.person?.currencyCode.equals(selectedCurrencyCode, ignoreCase = true) &&
                limitMinor != null && limitMinor > 0L && parsedAmountMinor != null && parsedAmountMinor > 0L
            ) {
                val projectedMinor = selectedSummary!!.receivableMinor + parsedAmountMinor
                val projectedPct = FinancialCalculator.computeUtilizationPercent(projectedMinor, limitMinor)
                if (projectedPct >= 75) {
                    val containerColor = if (projectedPct >= 100) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        JeebakTheme.colors.warningContainer
                    }
                    val contentColor = if (projectedPct >= 100) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        JeebakTheme.colors.onWarningContainer
                    }
                    Surface(
                        color = containerColor,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.creditWarningPreview(
                                    selectedSummary.person.name,
                                    CurrencyMath.formatMinorUnits(projectedMinor, currencyPrecision, currencySymbol),
                                    CurrencyMath.formatMinorUnits(limitMinor, currencyPrecision, currencySymbol),
                                    projectedPct
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = contentColor
                            )
                        }
                    }
                }
            }

            // Debt Title
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    errorText = null
                },
                label = { Text(strings.debtTitleLabel) },
                placeholder = { Text(strings.debtTitlePlaceholder) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("debt_title_input")
            )

            // Creation / Entry Date Picker Row
            TonalCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.p4.creationDateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = strings.formatDate(occurredAtMillis),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = { showCreatedDatePicker = true },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("debt_created_date_button")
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

            // Due Date Picker Row
            TonalCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dueDateOptionalLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dueDateMillis?.let { strings.formatDate(it) } ?: strings.noDueDate,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (dueDateMillis != null) {
                            TextButton(
                                onClick = { dueDateMillis = null },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(strings.clearDateAction)
                            }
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
            }

            // Optional Exact Installment Split Preview Card
            TonalCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.installmentPreviewToggle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.installmentPreviewSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = previewInstallments,
                            onCheckedChange = { previewInstallments = it }
                        )
                    }
                    if (previewInstallments && parsedAmountMinor != null && parsedAmountMinor > 0L) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3, 4, 6).forEach { count ->
                                val selected = count == installmentCount
                                Surface(
                                    onClick = { installmentCount = count },
                                    color = if (selected) MaterialTheme.colorScheme.primary else JeebakTheme.colors.surfaceContainerLow,
                                    shape = CircleShape,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        val parts = FinancialCalculator.splitInstallments(parsedAmountMinor, installmentCount)
                        val firstStr = CurrencyMath.formatMinorUnits(parts.first(), currencyPrecision, currencySymbol)
                        Text(
                            text = "${strings.installmentCountLabel(installmentCount)} · ${strings.installmentFirstLabel(firstStr)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Optional Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(strings.notesOptionalLabel) },
                placeholder = { Text(strings.notesPlaceholder) },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("debt_notes_input")
            )

            // Credit Limit Warning / Blocking Override Card (Phase 5)
            if (creditEvaluation != null &&
                (creditEvaluation.exceedsLimit ||
                    creditEvaluation.status == CreditLimitStatus.WARNING ||
                    creditEvaluation.status == CreditLimitStatus.CRITICAL ||
                    creditEvaluation.status == CreditLimitStatus.REACHED)
            ) {
                val p5 = strings.p5
                val projStr = CurrencyMath.formatMinorUnits(
                    creditEvaluation.projectedUsedMinor,
                    creditEvaluation.limit.currencyPrecision,
                    ""
                ).trim()
                val limStr = CurrencyMath.formatMinorUnits(
                    creditEvaluation.limit.limitMinor,
                    creditEvaluation.limit.currencyPrecision,
                    ""
                ).trim()
                val isBlocked = creditEvaluation.blockedByPolicy
                TonalCard(
                    containerColor = if (isBlocked) MaterialTheme.colorScheme.errorContainer else JeebakTheme.colors.warningContainer,
                    borderColor = if (isBlocked) MaterialTheme.colorScheme.error else JeebakTheme.colors.warning,
                    modifier = Modifier.testTag("credit_limit_warning_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (creditEvaluation.exceedsLimit) {
                                p5.creditOverrideBanner(creditEvaluation.limit.currencyCode, projStr, limStr)
                            } else {
                                p5.creditWarningBanner(creditEvaluation.projectedUsagePercent, creditEvaluation.limit.currencyCode)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isBlocked) MaterialTheme.colorScheme.onErrorContainer else JeebakTheme.colors.onWarningContainer
                        )
                        if (isBlocked) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = overrideConfirmed,
                                    onCheckedChange = { overrideConfirmed = it; errorText = null },
                                    modifier = Modifier.testTag("credit_override_checkbox")
                                )
                                Text(
                                    text = p5.creditOverrideCheckbox,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (overrideConfirmed) {
                                OutlinedTextField(
                                    value = overrideReason,
                                    onValueChange = { overrideReason = it; errorText = null },
                                    label = { Text(p5.creditOverrideReasonLabel) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("credit_override_reason_input")
                                )
                            }
                        }
                    }
                }
            }

            // Zero-Permission Attachments Picker
            DraftAttachmentsCard(
                drafts = draftAttachments,
                strings = strings,
                onAddDraft = { draft ->
                    if (draftAttachments.none { it.uriString == draft.uriString }) {
                        draftAttachments = draftAttachments + draft
                    }
                },
                onRemoveDraft = { draft ->
                    draftAttachments = draftAttachments.filterNot { it.uriString == draft.uriString }
                }
            )
        }

        // Bottom CTA
        Button(
            onClick = {
                val pId = selectedPersonId
                if (pId == null) {
                    errorText = strings.errorSelectPerson
                    return@Button
                }
                if (parsedAmountMinor == null || parsedAmountMinor <= 0L) {
                    errorText = strings.errorInvalidAmount
                    return@Button
                }
                val cleanTitle = title.trim()
                if (cleanTitle.isEmpty()) {
                    errorText = strings.errorInvalidTitle
                    return@Button
                }
                if (creditEvaluation?.blockedByPolicy == true) {
                    if (!overrideConfirmed || overrideReason.trim().isEmpty()) {
                        errorText = strings.p5.creditOverrideReasonRequired
                        return@Button
                    }
                }
                val cleanNotes = notes.trim().ifEmpty { null }
                val cleanOverride = if (overrideConfirmed && overrideReason.isNotBlank()) overrideReason.trim() else null
                if (onSaveDebtWithOverride != null) {
                    onSaveDebtWithOverride(
                        pId,
                        ledgerType,
                        direction,
                        cleanTitle,
                        selectedCurrencyCode,
                        parsedAmountMinor,
                        occurredAtMillis,
                        dueDateMillis,
                        cleanNotes,
                        previewInstallments,
                        draftAttachments,
                        cleanOverride
                    )
                } else if (onSaveDebtExtended != null) {
                    onSaveDebtExtended(
                        pId,
                        ledgerType,
                        direction,
                        cleanTitle,
                        selectedCurrencyCode,
                        parsedAmountMinor,
                        occurredAtMillis,
                        dueDateMillis,
                        cleanNotes,
                        previewInstallments,
                        draftAttachments
                    )
                } else {
                    onSaveDebt(
                        pId,
                        ledgerType,
                        direction,
                        cleanTitle,
                        parsedAmountMinor,
                        dueDateMillis,
                        cleanNotes,
                        previewInstallments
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
                .testTag("save_debt_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = strings.saveDebtCta,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueDateMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueDateMillis = datePickerState.selectedDateMillis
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
            DatePicker(state = datePickerState)
        }
    }

    if (showCreatedDatePicker) {
        val createdState = rememberDatePickerState(initialSelectedDateMillis = occurredAtMillis)
        DatePickerDialog(
            onDismissRequest = { showCreatedDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        createdState.selectedDateMillis?.let { occurredAtMillis = it }
                        showCreatedDatePicker = false
                    }
                ) {
                    Text(strings.confirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatedDatePicker = false }) {
                    Text(strings.cancelAction)
                }
            }
        ) {
            DatePicker(state = createdState)
        }
    }
}
