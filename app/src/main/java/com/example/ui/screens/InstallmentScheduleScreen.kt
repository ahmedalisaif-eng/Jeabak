package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.DebtItem
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.InstallmentScheduleStatus
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PersonItem
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakPrimaryButton
import com.example.ui.components.JeebakProgressBar
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p5
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle
import java.util.Calendar

private const val DEFAULT_INSTALLMENT_COUNT = 4
private const val DAY_MILLIS = 86_400_000L

@Composable
fun InstallmentScheduleScreen(
    initialDebtId: String?,
    debts: List<DebtItem>,
    people: List<PersonItem>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onRecordPayment: (String) -> Unit,
    onAddDebt: () -> Unit,
    schedules: List<InstallmentScheduleRecord> = emptyList(),
    installments: List<InstallmentRecord> = emptyList(),
    onCreateFixedSchedule: (
        debtId: String,
        count: Int,
        frequency: InstallmentFrequency,
        startDateMillis: Long,
        customIntervalDays: Int,
        notes: String?
    ) -> Unit = { _, _, _, _, _, _ -> },
    onCreateCustomSchedule: (
        debtId: String,
        customItems: List<Pair<Long, Long>>,
        frequency: InstallmentFrequency,
        notes: String?
    ) -> Unit = { _, _, _, _ -> },
    onPayInstallment: (
        installment: InstallmentRecord,
        paymentMinor: Long,
        method: PaymentMethod,
        notes: String?
    ) -> Unit = { _, _, _, _ -> },
    onEarlyRepaySchedule: (InstallmentScheduleRecord, PaymentMethod) -> Unit = { _, _ -> },
    onRescheduleRemaining: (
        scheduleId: String,
        newCount: Int,
        newStartDateMillis: Long,
        newFrequency: InstallmentFrequency,
        customIntervalDays: Int,
        notes: String?
    ) -> Unit = { _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val ext = strings.ext
    val p5 = strings.p5
    val peopleById = remember(people) { people.associateBy { it.id } }
    val debtsById = remember(debts) { debts.associateBy { it.id } }
    val scheduledDebtIds = remember(schedules) { schedules.map { it.debtId }.toSet() }
    val eligibleDebts = remember(debts, scheduledDebtIds) {
        debts.filter { it.remainingMinor > 0L && it.id !in scheduledDebtIds }
    }

    var selectedScheduleId by remember(initialDebtId, schedules) {
        mutableStateOf(
            when {
                !initialDebtId.isNullOrBlank() -> schedules.firstOrNull { it.debtId == initialDebtId }?.id
                    ?: schedules.firstOrNull()?.id
                else -> schedules.firstOrNull()?.id
            }
        )
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var payTarget by remember { mutableStateOf<InstallmentRecord?>(null) }
    var showEarlyRepayConfirm by remember { mutableStateOf(false) }
    var showRescheduleDialog by remember { mutableStateOf(false) }

    val activeSchedule = remember(selectedScheduleId, schedules) {
        schedules.firstOrNull { it.id == selectedScheduleId } ?: schedules.firstOrNull()
    }
    val activeDebt = activeSchedule?.let { debtsById[it.debtId] }
    val activePerson = activeDebt?.let { peopleById[it.personId] }
    val scheduleItems = remember(activeSchedule, installments) {
        if (activeSchedule == null) emptyList()
        else installments.filter { it.scheduleId == activeSchedule.id }.sortedBy { it.installmentNumber }
    }

    val currencyCode = activeSchedule?.currencyCode ?: activeDebt?.currencyCode ?: "SAR"
    val currencyPrecision = activeSchedule?.currencyPrecision ?: activeDebt?.currencyPrecision ?: 2
    val currencySymbol = strings.currencySymbolFor(currencyCode)
    val nowMillis = remember { System.currentTimeMillis() }

    val totalDueMinor = scheduleItems.sumOf { it.dueAmountMinor }
    val totalPaidMinor = scheduleItems.sumOf { it.paidAmountMinor }
    val remainingMinor = (totalDueMinor - totalPaidMinor).coerceAtLeast(0L)
    val paidCount = scheduleItems.count { it.status == InstallmentStatus.PAID || it.status == InstallmentStatus.WAIVED }
    val progressPercent = if (totalDueMinor > 0L) {
        FinancialCalculator.computeUtilizationPercent(totalPaidMinor, totalDueMinor)
    } else 0

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = ext.installmentsTitle,
            subtitle = activeSchedule?.let {
                ext.installmentsCountMeta(
                    activePerson?.name ?: activeDebt?.title.orEmpty(),
                    it.installmentCount
                )
            },
            strings = strings,
            onBack = onBack,
            trailing = {
                Button(
                    onClick = { showCreateDialog = true },
                    enabled = eligibleDebts.isNotEmpty(),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_schedule_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(p5.createScheduleAction, style = MaterialTheme.typography.labelMedium)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                JeebakInfoBanner(text = p5.installmentsNeverAutoPaidNote)
            }

            if (activeSchedule == null) {
                if (eligibleDebts.isNotEmpty()) {
                    val previewDebt = eligibleDebts.firstOrNull { it.id == initialDebtId } ?: eligibleDebts.first()
                    val previewPerson = peopleById[previewDebt.personId]
                    val previewSplits = FinancialCalculator.splitInstallments(previewDebt.remainingMinor, DEFAULT_INSTALLMENT_COUNT)
                    val pCurSymbol = strings.currencySymbolFor(previewDebt.currencyCode)
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("installments_hero_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = ext.installmentsCountMeta(previewPerson?.name ?: previewDebt.title, DEFAULT_INSTALLMENT_COUNT),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                MoneyAmountText(
                                    minorUnits = previewDebt.remainingMinor,
                                    currencySymbol = pCurSymbol,
                                    hideBalance = hideBalances,
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Text(
                                    text = "${ext.installmentNumberLabel(1)}: ${
                                        if (hideBalances) "••••"
                                        else CurrencyMath.formatMinorUnits(previewSplits.first(), previewDebt.currencyPrecision, pCurSymbol)
                                    }",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                JeebakPrimaryButton(
                                    text = p5.createScheduleAction,
                                    onClick = { showCreateDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                } else {
                    item {
                        EmptyLedgerState(
                            icon = Icons.Rounded.CalendarMonth,
                            title = p5.noEligibleDebtsTitle,
                            subtitle = p5.noEligibleDebtsBody,
                            actionLabel = strings.newDebtButton,
                            onAction = onAddDebt
                        )
                    }
                }
            } else {
                // Schedule selector chips when multiple schedules exist
                if (schedules.size > 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            schedules.forEach { sch ->
                                val d = debtsById[sch.debtId]
                                val p = d?.let { peopleById[it.personId] }
                                FilterChip(
                                    selected = sch.id == activeSchedule.id,
                                    onClick = { selectedScheduleId = sch.id },
                                    label = {
                                        Text(
                                            text = p?.name ?: d?.title ?: "#${sch.id.takeLast(4)}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }
                }

                // Hero Progress Card (Stitch identity preserved)
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("installments_hero_card")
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
                                    text = ext.installmentsProgressTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                Surface(
                                    color = if (activeSchedule.status == InstallmentScheduleStatus.COMPLETED) {
                                        JeebakTheme.colors.success
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = ext.installmentsPaidPill(paidCount, scheduleItems.size),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MoneyAmountText(
                                        minorUnits = remainingMinor,
                                        currencySymbol = currencySymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.displayLarge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        includeCurrency = false
                                    )
                                    Text(
                                        text = "$currencySymbol ${p5.remainingLabel}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.inversePrimary,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                                Text(
                                    text = "$progressPercent%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                            }

                            JeebakProgressBar(
                                progress = progressPercent / 100f,
                                color = JeebakTheme.colors.accent,
                                trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = frequencyLabel(activeSchedule.frequency, p5),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                Text(
                                    text = "#${activeSchedule.debtId.takeLast(6).uppercase()}",
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                            }
                        }
                    }
                }

                // Schedule Management Actions
                if (remainingMinor > 0L && activeSchedule.status == InstallmentScheduleStatus.ACTIVE) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JeebakPrimaryButton(
                                text = p5.earlyRepaymentAction,
                                onClick = { showEarlyRepayConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("early_repay_button")
                            )
                            JeebakSecondaryButton(
                                text = p5.rescheduleAction,
                                onClick = { showRescheduleDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reschedule_installments_button")
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = ext.scheduledInstallmentsTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                itemsIndexed(scheduleItems, key = { _, it -> it.id }) { _, item ->
                    val effectiveStatus = ExtendedLedgerRoomRepository.effectiveInstallmentStatus(item, nowMillis)
                    val remainingItemMinor = (item.dueAmountMinor - item.paidAmountMinor).coerceAtLeast(0L)

                    val style = when (effectiveStatus) {
                        InstallmentStatus.PAID, InstallmentStatus.WAIVED -> InstallmentStyle(
                            JeebakTheme.colors.successContainer,
                            JeebakTheme.colors.onSuccessContainer,
                            Icons.Rounded.CheckCircle,
                            p5.statusPaid,
                            JeebakTheme.colors.success
                        )
                        InstallmentStatus.OVERDUE -> InstallmentStyle(
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                            Icons.Rounded.WarningAmber,
                            p5.statusOverdue,
                            MaterialTheme.colorScheme.error
                        )
                        InstallmentStatus.PARTIAL -> InstallmentStyle(
                            JeebakTheme.colors.warningContainer,
                            JeebakTheme.colors.onWarningContainer,
                            Icons.Rounded.Schedule,
                            p5.statusPartial,
                            JeebakTheme.colors.warning
                        )
                        InstallmentStatus.PENDING -> InstallmentStyle(
                            JeebakTheme.colors.surfaceContainerLow,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            Icons.Rounded.Event,
                            p5.statusPending,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TonalCard(
                        borderColor = if (effectiveStatus == InstallmentStatus.OVERDUE) {
                            MaterialTheme.colorScheme.error
                        } else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.testTag("installment_card_${item.installmentNumber}")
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
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = style.bg, shape = CircleShape) {
                                        Box(
                                            modifier = Modifier.size(38.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = style.icon,
                                                contentDescription = null,
                                                tint = style.fg,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = ext.installmentNumberLabel(item.installmentNumber),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${p5.dueDateLabel}: ${strings.formatDate(item.dueDateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = style.statusColor
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MoneyAmountText(
                                        minorUnits = item.dueAmountMinor,
                                        currencySymbol = currencySymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (effectiveStatus == InstallmentStatus.PAID) {
                                            JeebakTheme.colors.success
                                        } else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = style.statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = style.statusColor
                                    )
                                }
                            }

                            if (item.paidAmountMinor > 0L && effectiveStatus != InstallmentStatus.PAID) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${p5.paidLabel}: ${
                                            if (hideBalances) "••••"
                                            else CurrencyMath.formatMinorUnits(item.paidAmountMinor, currencyPrecision, currencySymbol)
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JeebakTheme.colors.success
                                    )
                                    Text(
                                        text = "${p5.remainingLabel}: ${
                                            if (hideBalances) "••••"
                                            else CurrencyMath.formatMinorUnits(remainingItemMinor, currencyPrecision, currencySymbol)
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (remainingItemMinor > 0L && effectiveStatus != InstallmentStatus.PAID && effectiveStatus != InstallmentStatus.WAIVED) {
                                OutlinedButton(
                                    onClick = { payTarget = item },
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("pay_installment_btn_${item.installmentNumber}")
                                ) {
                                    Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(p5.payInstallmentAction)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog && eligibleDebts.isNotEmpty()) {
        CreateInstallmentScheduleDialog(
            eligibleDebts = eligibleDebts,
            peopleById = peopleById,
            strings = strings,
            onDismiss = { showCreateDialog = false },
            onCreateFixed = { debtId, count, freq, startMillis, customDays, notes ->
                onCreateFixedSchedule(debtId, count, freq, startMillis, customDays, notes)
                showCreateDialog = false
            },
            onCreateCustom = { debtId, items, freq, notes ->
                onCreateCustomSchedule(debtId, items, freq, notes)
                showCreateDialog = false
            }
        )
    }

    payTarget?.let { target ->
        val remMinor = (target.dueAmountMinor - target.paidAmountMinor).coerceAtLeast(0L)
        var amountInput by remember(target.id) {
            mutableStateOf(
                CurrencyMath.formatMinorUnits(remMinor, target.currencyPrecision, "", false).trim()
            )
        }
        var noteInput by remember(target.id) { mutableStateOf("") }
        var err by remember(target.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { payTarget = null },
            title = { Text(p5.payInstallmentDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${ext.installmentNumberLabel(target.installmentNumber)} • ${p5.remainingLabel}: ${
                            CurrencyMath.formatMinorUnits(remMinor, target.currencyPrecision, strings.currencySymbolFor(target.currencyCode))
                        }",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it; err = null },
                        label = { Text(p5.paidLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = err != null,
                        modifier = Modifier.fillMaxWidth().testTag("installment_payment_amount_input")
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text(p5.notesOptionalLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (err != null) {
                        Text(err.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = CurrencyMath.parseDecimalToMinorUnits(amountInput, target.currencyPrecision)
                        if (parsed == null || parsed <= 0L || parsed > remMinor) {
                            err = strings.errorInvalidAmount
                            return@TextButton
                        }
                        onPayInstallment(target, parsed, PaymentMethod.BANK_TRANSFER, noteInput.trim().ifEmpty { null })
                        payTarget = null
                    },
                    modifier = Modifier.testTag("confirm_installment_payment_button")
                ) {
                    Text(p5.confirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { payTarget = null }) {
                    Text(p5.cancelAction)
                }
            }
        )
    }

    if (showEarlyRepayConfirm && activeSchedule != null && activeDebt != null) {
        val formatted = CurrencyMath.formatMinorUnits(
            activeDebt.remainingMinor,
            activeSchedule.currencyPrecision,
            currencySymbol
        )
        AlertDialog(
            onDismissRequest = { showEarlyRepayConfirm = false },
            title = { Text(p5.earlyRepaymentConfirmTitle) },
            text = { Text(p5.earlyRepaymentConfirmBody(formatted)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEarlyRepaySchedule(activeSchedule, PaymentMethod.BANK_TRANSFER)
                        showEarlyRepayConfirm = false
                    },
                    modifier = Modifier.testTag("confirm_early_repay_button")
                ) {
                    Text(p5.confirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEarlyRepayConfirm = false }) {
                    Text(p5.cancelAction)
                }
            }
        )
    }

    if (showRescheduleDialog && activeSchedule != null) {
        var newCountInput by remember { mutableStateOf("3") }
        var newFreq by remember { mutableStateOf(activeSchedule.frequency) }
        var intervalInput by remember { mutableStateOf("30") }
        var startDaysOffset by remember { mutableStateOf("30") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRescheduleDialog = false },
            icon = { Icon(Icons.Rounded.EditCalendar, contentDescription = null) },
            title = { Text(p5.rescheduleDialogTitle) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newCountInput,
                        onValueChange = { newCountInput = it; err = null },
                        label = { Text(p5.installmentCountLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(p5.frequencyLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InstallmentFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = newFreq == freq,
                                onClick = { newFreq = freq },
                                label = { Text(frequencyLabel(freq, p5)) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    if (newFreq == InstallmentFrequency.CUSTOM) {
                        OutlinedTextField(
                            value = intervalInput,
                            onValueChange = { intervalInput = it },
                            label = { Text(p5.customIntervalDaysLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = startDaysOffset,
                        onValueChange = { startDaysOffset = it },
                        label = { Text(p5.promisedDateOffsetLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (err != null) {
                        Text(err.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cnt = newCountInput.trim().toIntOrNull()
                        if (cnt == null || cnt !in 1..120) {
                            err = p5.errGenericPhase5
                            return@TextButton
                        }
                        val offsetDays = startDaysOffset.trim().toLongOrNull()?.coerceIn(0L, 365L) ?: 30L
                        val customDays = intervalInput.trim().toIntOrNull()?.coerceIn(1, 365) ?: 30
                        onRescheduleRemaining(
                            activeSchedule.id,
                            cnt,
                            System.currentTimeMillis() + offsetDays * DAY_MILLIS,
                            newFreq,
                            customDays,
                            null
                        )
                        showRescheduleDialog = false
                    }
                ) {
                    Text(p5.saveAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRescheduleDialog = false }) {
                    Text(p5.cancelAction)
                }
            }
        )
    }
}

@Composable
private fun CreateInstallmentScheduleDialog(
    eligibleDebts: List<DebtItem>,
    peopleById: Map<String, PersonItem>,
    strings: JeebakStrings,
    onDismiss: () -> Unit,
    onCreateFixed: (String, Int, InstallmentFrequency, Long, Int, String?) -> Unit,
    onCreateCustom: (String, List<Pair<Long, Long>>, InstallmentFrequency, String?) -> Unit
) {
    val p5 = strings.p5
    var selectedDebt by remember { mutableStateOf(eligibleDebts.first()) }
    var customMode by remember { mutableStateOf(false) }
    var countInput by remember { mutableIntStateOf(DEFAULT_INSTALLMENT_COUNT) }
    var frequency by remember { mutableStateOf(InstallmentFrequency.MONTHLY) }
    var intervalDaysInput by remember { mutableStateOf("30") }
    var notesInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val customAmounts = remember(selectedDebt.id) {
        val half = selectedDebt.remainingMinor / 2L
        val second = selectedDebt.remainingMinor - half
        mutableStateListOf(
            CurrencyMath.formatMinorUnits(half, selectedDebt.currencyPrecision, "", false).trim(),
            CurrencyMath.formatMinorUnits(second, selectedDebt.currencyPrecision, "", false).trim()
        )
    }

    val remFormatted = CurrencyMath.formatMinorUnits(
        selectedDebt.remainingMinor,
        selectedDebt.currencyPrecision,
        strings.currencySymbolFor(selectedDebt.currencyCode)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p5.createScheduleAction) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(p5.selectDebtLabel, style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    eligibleDebts.forEach { d ->
                        val pName = peopleById[d.personId]?.name ?: d.title
                        FilterChip(
                            selected = d.id == selectedDebt.id,
                            onClick = { selectedDebt = d; errorMsg = null },
                            label = { Text("$pName • ${d.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !customMode,
                        onClick = { customMode = false; errorMsg = null },
                        label = { Text(p5.scheduleModeFixed) },
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = customMode,
                        onClick = { customMode = true; errorMsg = null },
                        label = { Text(p5.scheduleModeCustom) },
                        modifier = Modifier.height(48.dp)
                    )
                }

                if (!customMode) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 3, 4, 6, 12).forEach { c ->
                            FilterChip(
                                selected = countInput == c,
                                onClick = { countInput = c },
                                label = { Text("$c") },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Text(p5.frequencyLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InstallmentFrequency.entries.forEach { f ->
                            FilterChip(
                                selected = frequency == f,
                                onClick = { frequency = f },
                                label = { Text(frequencyLabel(f, p5)) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    if (frequency == InstallmentFrequency.CUSTOM) {
                        OutlinedTextField(
                            value = intervalDaysInput,
                            onValueChange = { intervalDaysInput = it },
                            label = { Text(p5.customIntervalDaysLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text(p5.customAmountsHelper(remFormatted), style = MaterialTheme.typography.labelSmall)
                    customAmounts.forEachIndexed { idx, value ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = { customAmounts[idx] = it; errorMsg = null },
                            label = { Text("#${idx + 1}") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedButton(
                        onClick = { customAmounts.add("") },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(p5.addCustomRowAction)
                    }
                }

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text(p5.notesOptionalLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cal = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }
                    val cleanNotes = notesInput.trim().ifEmpty { null }
                    if (!customMode) {
                        val interval = intervalDaysInput.trim().toIntOrNull()?.coerceIn(1, 365) ?: 30
                        onCreateFixed(selectedDebt.id, countInput, frequency, cal.timeInMillis, interval, cleanNotes)
                    } else {
                        val parsed = customAmounts.map {
                            CurrencyMath.parseDecimalToMinorUnits(it, selectedDebt.currencyPrecision) ?: 0L
                        }
                        if (parsed.size < 2 || parsed.any { it <= 0L }) {
                            errorMsg = strings.errorInvalidAmount
                            return@TextButton
                        }
                        val sum = parsed.sum()
                        if (sum != selectedDebt.remainingMinor) {
                            val sumFmt = CurrencyMath.formatMinorUnits(sum, selectedDebt.currencyPrecision, strings.currencySymbolFor(selectedDebt.currencyCode))
                            errorMsg = p5.customAmountsMismatch(sumFmt, remFormatted)
                            return@TextButton
                        }
                        val pairs = parsed.mapIndexed { idx, amt ->
                            val c = Calendar.getInstance().apply { add(Calendar.MONTH, idx + 1) }
                            amt to c.timeInMillis
                        }
                        onCreateCustom(selectedDebt.id, pairs, InstallmentFrequency.CUSTOM, cleanNotes)
                    }
                },
                modifier = Modifier.testTag("confirm_create_schedule_button")
            ) {
                Text(p5.saveAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(p5.cancelAction)
            }
        }
    )
}

private fun frequencyLabel(
    frequency: InstallmentFrequency,
    p5: com.example.ui.i18n.JeebakPhase5Strings
): String = when (frequency) {
    InstallmentFrequency.WEEKLY -> p5.freqWeekly
    InstallmentFrequency.BIWEEKLY -> p5.freqBiweekly
    InstallmentFrequency.MONTHLY -> p5.freqMonthly
    InstallmentFrequency.QUARTERLY -> p5.freqQuarterly
    InstallmentFrequency.CUSTOM -> p5.freqCustom
}

private data class InstallmentStyle(
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val statusText: String,
    val statusColor: androidx.compose.ui.graphics.Color
)
