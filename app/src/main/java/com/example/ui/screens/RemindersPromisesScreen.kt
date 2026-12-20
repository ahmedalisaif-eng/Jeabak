package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.CurrencyMath
import com.example.domain.model.DebtItem
import com.example.domain.model.PaymentPromiseRecord
import com.example.domain.model.PersonItem
import com.example.domain.model.PromiseStatus
import com.example.domain.model.ReminderRecord
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.notifications.JeebakNotificationChannels
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakPrimaryButton
import com.example.ui.components.JeebakSegmentedTabs
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p5
import com.example.ui.theme.JeebakTheme

private const val HOUR_MILLIS = 3_600_000L
private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersPromisesScreen(
    debts: List<DebtItem>,
    people: List<PersonItem>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onRecordPayment: (String) -> Unit,
    promises: List<PaymentPromiseRecord> = emptyList(),
    reminders: List<ReminderRecord> = emptyList(),
    onCreatePromise: (
        personId: String,
        debtId: String?,
        currencyCode: String,
        promisedAmountMinor: Long,
        promisedDateMillis: Long,
        notes: String?,
        alsoScheduleReminder: Boolean,
        reminderTitle: String
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onUpdatePromiseStatus: (promiseId: String, status: PromiseStatus, newDateMillis: Long?) -> Unit = { _, _, _ -> },
    onScheduleReminder: (
        ledgerId: String,
        targetType: ReminderTargetType,
        targetId: String,
        title: String,
        message: String?,
        scheduledAtMillis: Long,
        repeatRule: ReminderRepeatRule
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onSnoozeReminder: (ReminderRecord, Long) -> Unit = { _, _ -> },
    onCancelReminder: (ReminderRecord) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = strings.ext
    val p5 = strings.p5
    val peopleById = remember(people) { people.associateBy { it.id } }
    val openDebts = remember(debts) { debts.filter { it.remainingMinor > 0L } }

    var hasNotifPermission by remember {
        mutableStateOf(JeebakNotificationChannels.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddSheet by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = ext.remindersTitle,
            subtitle = ext.remindersCountSubtitle(promises.size + reminders.size),
            strings = strings,
            onBack = onBack,
            trailing = {
                Button(
                    onClick = { showAddSheet = true },
                    enabled = people.isNotEmpty() || selectedTab == 1,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_reminder_button")
                ) {
                    Icon(Icons.Rounded.AddAlarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(ext.addReminderButton, style = MaterialTheme.typography.labelMedium)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    TonalCard(
                        containerColor = JeebakTheme.colors.warningContainer,
                        borderColor = JeebakTheme.colors.warning,
                        modifier = Modifier.testTag("notification_permission_banner")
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
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = JeebakTheme.colors.onWarningContainer
                                )
                                Column {
                                    Text(
                                        text = p5.permissionNeededTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = JeebakTheme.colors.onWarningContainer
                                    )
                                    Text(
                                        text = p5.permissionNeededBody,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JeebakTheme.colors.onWarningContainer
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier.testTag("grant_notification_permission_button")
                            ) {
                                Text(p5.grantPermissionAction)
                            }
                        }
                    }
                }
            }

            item {
                JeebakInfoBanner(text = ext.promiseBannerText)
            }

            item {
                JeebakSegmentedTabs(
                    tabs = listOf(
                        "${p5.promisesTab} (${promises.size})",
                        "${p5.remindersTab} (${reminders.size})"
                    ),
                    selectedIndex = selectedTab,
                    onSelectTab = { selectedTab = it }
                )
            }

            if (selectedTab == 0) {
                if (promises.isEmpty()) {
                    item {
                        EmptyLedgerState(
                            icon = Icons.Rounded.Handshake,
                            title = p5.noPromisesTitle,
                            subtitle = p5.noPromisesBody,
                            actionLabel = p5.newPromiseAction,
                            onAction = { if (people.isNotEmpty()) showAddSheet = true }
                        )
                    }
                } else {
                    items(promises, key = { it.id }) { promise ->
                        val personName = peopleById[promise.personId]?.name ?: promise.personId
                        val curSymbol = strings.currencySymbolFor(promise.currencyCode)
                        val (badgeBg, badgeFg, statusText) = when (promise.status) {
                            PromiseStatus.KEPT -> Triple(
                                JeebakTheme.colors.successContainer,
                                JeebakTheme.colors.onSuccessContainer,
                                p5.promiseStatusKept
                            )
                            PromiseStatus.BROKEN -> Triple(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                                p5.promiseStatusBroken
                            )
                            PromiseStatus.SNOOZED -> Triple(
                                JeebakTheme.colors.infoContainer,
                                JeebakTheme.colors.onInfoContainer,
                                p5.promiseStatusSnoozed
                            )
                            PromiseStatus.CANCELLED -> Triple(
                                JeebakTheme.colors.surfaceContainerLow,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                p5.promiseStatusCancelled
                            )
                            PromiseStatus.PENDING -> Triple(
                                JeebakTheme.colors.warningContainer,
                                JeebakTheme.colors.onWarningContainer,
                                p5.promiseStatusPending
                            )
                        }

                        TonalCard(modifier = Modifier.testTag("promise_card_${promise.id}")) {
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
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(color = badgeBg, shape = CircleShape) {
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeFg,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = personName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = ext.agreedDateLabel(strings.formatDate(promise.promisedDateMillis)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!promise.notes.isNullOrBlank()) {
                                            Text(
                                                text = promise.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    MoneyAmountText(
                                        minorUnits = promise.promisedAmountMinor,
                                        currencySymbol = curSymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                if (promise.status == PromiseStatus.PENDING || promise.status == PromiseStatus.SNOOZED) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (promise.debtId != null) {
                                            OutlinedButton(
                                                onClick = { onRecordPayment(promise.debtId) },
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text(ext.convertToPaymentCta)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onUpdatePromiseStatus(promise.id, PromiseStatus.KEPT, null) },
                                            modifier = Modifier.height(48.dp).testTag("promise_kept_btn_${promise.id}")
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(p5.markKeptAction)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onUpdatePromiseStatus(
                                                    promise.id,
                                                    PromiseStatus.SNOOZED,
                                                    promise.promisedDateMillis + 2 * DAY_MILLIS
                                                )
                                            },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(p5.snoozeAction)
                                        }
                                        TextButton(
                                            onClick = { onUpdatePromiseStatus(promise.id, PromiseStatus.BROKEN, null) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(p5.markBrokenAction, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (reminders.isEmpty()) {
                    item {
                        EmptyLedgerState(
                            icon = Icons.Rounded.NotificationsActive,
                            title = p5.noRemindersTitle,
                            subtitle = p5.noRemindersBody,
                            actionLabel = p5.newReminderAction,
                            onAction = { showAddSheet = true }
                        )
                    }
                } else {
                    items(reminders, key = { it.id }) { rem ->
                        val activeSchedule = rem.status == ReminderStatus.SCHEDULED || rem.status == ReminderStatus.SNOOZED
                        val statusText = when (rem.status) {
                            ReminderStatus.SCHEDULED -> p5.reminderStatusScheduled
                            ReminderStatus.TRIGGERED -> p5.reminderStatusTriggered
                            ReminderStatus.SNOOZED -> p5.reminderStatusSnoozed
                            ReminderStatus.DISMISSED -> p5.reminderStatusDismissed
                            ReminderStatus.COMPLETED -> p5.promiseStatusKept
                        }
                        val targetLabel = when (rem.targetType) {
                            ReminderTargetType.INSTALLMENT -> p5.targetInstallment
                            ReminderTargetType.PAYMENT_PROMISE -> p5.targetPromise
                            ReminderTargetType.CREDIT_LIMIT -> p5.targetCreditLimit
                            else -> p5.targetDebt
                        }
                        val displayTime = rem.snoozedUntilMillis ?: rem.scheduledAtMillis

                        TonalCard(modifier = Modifier.testTag("reminder_card_${rem.id}")) {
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
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(color = JeebakTheme.colors.infoContainer, shape = CircleShape) {
                                                Text(
                                                    text = targetLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = JeebakTheme.colors.onInfoContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (rem.repeatRule != ReminderRepeatRule.NONE) {
                                                Surface(color = JeebakTheme.colors.surfaceContainerLow, shape = CircleShape) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(12.dp))
                                                        Text(
                                                            text = repeatLabel(rem.repeatRule, p5),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = rem.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!rem.message.isNullOrBlank()) {
                                            Text(
                                                text = rem.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "$statusText • ${strings.formatDate(displayTime)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (activeSchedule) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onSnoozeReminder(rem, System.currentTimeMillis() + HOUR_MILLIS) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(p5.snooze1Hour)
                                        }
                                        OutlinedButton(
                                            onClick = { onSnoozeReminder(rem, System.currentTimeMillis() + DAY_MILLIS) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(p5.snooze1Day)
                                        }
                                        OutlinedButton(
                                            onClick = { onSnoozeReminder(rem, System.currentTimeMillis() + 3 * DAY_MILLIS) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(p5.snooze3Days)
                                        }
                                        TextButton(
                                            onClick = { onCancelReminder(rem) },
                                            modifier = Modifier.height(48.dp).testTag("cancel_reminder_btn_${rem.id}")
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(p5.cancelAction, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        var isPromise by remember { mutableStateOf(selectedTab == 0 && people.isNotEmpty()) }
        var selectedPerson by remember { mutableStateOf(people.firstOrNull()) }
        val personDebts = remember(selectedPerson, openDebts) {
            openDebts.filter { it.personId == selectedPerson?.id }
        }
        var selectedDebt by remember(selectedPerson) { mutableStateOf(personDebts.firstOrNull()) }
        var amountInput by remember(selectedDebt) {
            mutableStateOf(
                selectedDebt?.let {
                    CurrencyMath.formatMinorUnits(it.remainingMinor, it.currencyPrecision, "", false).trim()
                } ?: ""
            )
        }
        var titleInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("") }
        var daysOffset by remember { mutableIntStateOf(3) }
        var alsoRemind by remember { mutableStateOf(true) }
        var targetType by remember { mutableStateOf(ReminderTargetType.DEBT) }
        var repeatRule by remember { mutableStateOf(ReminderRepeatRule.NONE) }
        var validationError by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = JeebakTheme.colors.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isPromise) p5.newPromiseAction else p5.newReminderAction,
                    style = MaterialTheme.typography.headlineSmall
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isPromise,
                        enabled = people.isNotEmpty(),
                        onClick = { isPromise = true; validationError = null },
                        label = { Text(p5.promisesTab) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = !isPromise,
                        onClick = { isPromise = false; validationError = null },
                        label = { Text(p5.remindersTab) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                }

                if (isPromise && people.isNotEmpty()) {
                    Text(p5.selectPersonLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        people.forEach { person ->
                            FilterChip(
                                selected = selectedPerson?.id == person.id,
                                onClick = { selectedPerson = person },
                                label = { Text(person.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it; validationError = null },
                        label = { Text("${p5.promisedAmountLabel} (${selectedDebt?.currencyCode ?: selectedPerson?.currencyCode ?: "SAR"})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("promise_amount_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(p5.alsoCreateReminderLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = alsoRemind, onCheckedChange = { alsoRemind = it })
                    }
                } else {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it; validationError = null },
                        label = { Text(p5.reminderTitleLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reminder_title_input")
                    )
                    Text(p5.reminderTargetTypeLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ReminderTargetType.DEBT to p5.targetDebt,
                            ReminderTargetType.INSTALLMENT to p5.targetInstallment,
                            ReminderTargetType.PAYMENT_PROMISE to p5.targetPromise,
                            ReminderTargetType.CREDIT_LIMIT to p5.targetCreditLimit
                        ).forEach { (type, label) ->
                            FilterChip(
                                selected = targetType == type,
                                onClick = { targetType = type },
                                label = { Text(label) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Text(p5.repeatRuleLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReminderRepeatRule.entries.forEach { rule ->
                            FilterChip(
                                selected = repeatRule == rule,
                                onClick = { repeatRule = rule },
                                label = { Text(repeatLabel(rule, p5)) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }

                Text(p5.promisedDateOffsetLabel, style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0, 1, 3, 7, 14, 30).forEach { days ->
                        FilterChip(
                            selected = daysOffset == days,
                            onClick = { daysOffset = days },
                            label = { Text(p5.daysOffsetLabel(days)) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text(p5.notesOptionalLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                JeebakPrimaryButton(
                    text = p5.saveAction,
                    onClick = {
                        val scheduledAt = System.currentTimeMillis() + daysOffset * DAY_MILLIS
                        val cleanNotes = noteInput.trim().ifEmpty { null }
                        if (isPromise) {
                            val person = selectedPerson ?: return@JeebakPrimaryButton
                            val curCode = selectedDebt?.currencyCode ?: person.currencyCode
                            val curPrec = selectedDebt?.currencyPrecision ?: 2
                            val parsed = CurrencyMath.parseDecimalToMinorUnits(amountInput, curPrec)
                            if (parsed == null || parsed <= 0L) {
                                validationError = strings.errorInvalidAmount
                                return@JeebakPrimaryButton
                            }
                            val remTitle = "${p5.promisesTab}: ${person.name}"
                            onCreatePromise(
                                person.id,
                                selectedDebt?.id,
                                curCode,
                                parsed,
                                scheduledAt,
                                cleanNotes,
                                alsoRemind,
                                remTitle
                            )
                            selectedTab = 0
                        } else {
                            val cleanTitle = titleInput.trim()
                            if (cleanTitle.isEmpty()) {
                                validationError = strings.errorInvalidTitle
                                return@JeebakPrimaryButton
                            }
                            val ledgerId = people.firstOrNull()?.ledgerId ?: debts.firstOrNull()?.ledgerId
                            if (ledgerId == null) {
                                validationError = p5.errGenericPhase5
                                return@JeebakPrimaryButton
                            }
                            onScheduleReminder(
                                ledgerId,
                                targetType,
                                selectedDebt?.id ?: selectedPerson?.id ?: ledgerId,
                                cleanTitle,
                                cleanNotes,
                                scheduledAt,
                                repeatRule
                            )
                            selectedTab = 1
                        }
                        showAddSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_promise_or_reminder_button")
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun repeatLabel(
    rule: ReminderRepeatRule,
    p5: com.example.ui.i18n.JeebakPhase5Strings
): String = when (rule) {
    ReminderRepeatRule.NONE -> p5.repeatNone
    ReminderRepeatRule.DAILY -> p5.repeatDaily
    ReminderRepeatRule.WEEKLY -> p5.repeatWeekly
    ReminderRepeatRule.MONTHLY -> p5.repeatMonthly
}
