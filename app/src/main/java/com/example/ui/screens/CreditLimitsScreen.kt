package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.finance.CurrencyMath
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.PersonBalanceSummary
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakProgressBar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p5
import com.example.ui.theme.JeebakTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditLimitsScreen(
    personSummaries: List<PersonBalanceSummary>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onAddPerson: () -> Unit,
    evaluations: List<CreditLimitEvaluation> = emptyList(),
    historyLogs: List<AuditLogRecord> = emptyList(),
    currencies: List<CurrencyRecord> = CurrencyMath.defaultCurrencies().filter { it.enabled },
    onUpsertCreditLimit: (
        personId: String,
        currencyCode: String,
        limitMinor: Long,
        warningThresholdPercent: Int,
        criticalThresholdPercent: Int,
        blockOnExceed: Boolean,
        notes: String?
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val ext = strings.ext
    val p5 = strings.p5
    val peopleById = remember(personSummaries) { personSummaries.associateBy { it.person.id } }
    val sortedEvaluations = remember(evaluations) {
        evaluations.sortedByDescending { it.usagePercent }
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var editingEvaluation by remember { mutableStateOf<CreditLimitEvaluation?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }

    val reachedCount = remember(sortedEvaluations) {
        sortedEvaluations.count { it.status == CreditLimitStatus.REACHED }
    }
    val criticalCount = remember(sortedEvaluations) {
        sortedEvaluations.count {
            it.status == CreditLimitStatus.CRITICAL || it.status == CreditLimitStatus.WARNING
        }
    }
    val safeCount = remember(sortedEvaluations) {
        sortedEvaluations.count { it.status == CreditLimitStatus.SAFE || it.status == CreditLimitStatus.NONE }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = ext.creditLimitsTitle,
            subtitle = ext.creditLimitsSubtitle,
            strings = strings,
            onBack = onBack,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showHistorySheet = true },
                        modifier = Modifier.testTag("credit_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = p5.creditHistoryAction,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = {
                            editingEvaluation = null
                            showEditDialog = true
                        },
                        enabled = personSummaries.isNotEmpty(),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_credit_limit_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                JeebakInfoBanner(text = p5.creditNoMixCurrencyNote)
            }

            // 3-Bucket Alert Summary matching Stitch `credit_limits`
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("credit_limits_summary_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BucketTile(
                        count = reachedCount,
                        label = ext.bucketReachedLabel,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    BucketTile(
                        count = criticalCount,
                        label = ext.bucketCriticalLabel,
                        containerColor = JeebakTheme.colors.warningContainer,
                        contentColor = JeebakTheme.colors.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                    BucketTile(
                        count = safeCount,
                        label = ext.bucketSafeLabel,
                        containerColor = JeebakTheme.colors.successContainer,
                        contentColor = JeebakTheme.colors.onSuccessContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (sortedEvaluations.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.Shield,
                        title = ext.creditLimitsEmptyTitle,
                        subtitle = ext.creditLimitsEmptySubtitle,
                        actionLabel = if (personSummaries.isEmpty()) ext.setCreditLimitAction else p5.addCreditLimitAction,
                        onAction = {
                            if (personSummaries.isEmpty()) onAddPerson()
                            else {
                                editingEvaluation = null
                                showEditDialog = true
                            }
                        }
                    )
                }
            } else {
                items(sortedEvaluations, key = { it.limit.id }) { eval ->
                    val limit = eval.limit
                    val person = peopleById[limit.personId]?.person
                    val curSymbol = strings.currencySymbolFor(limit.currencyCode)
                    val (borderColor, badgeBg, badgeFg, barColor, statusDesc) = when (eval.status) {
                        CreditLimitStatus.REACHED -> Quint(
                            MaterialTheme.colorScheme.error,
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                            MaterialTheme.colorScheme.error,
                            ext.statusReachedDesc
                        )
                        CreditLimitStatus.CRITICAL -> Quint(
                            MaterialTheme.colorScheme.outlineVariant,
                            JeebakTheme.colors.warningContainer,
                            JeebakTheme.colors.onWarningContainer,
                            JeebakTheme.colors.accent,
                            ext.statusCriticalDesc(
                                if (hideBalances) "•••• $curSymbol"
                                else CurrencyMath.formatMinorUnits(eval.remainingMinor, limit.currencyPrecision, curSymbol)
                            )
                        )
                        CreditLimitStatus.WARNING -> Quint(
                            MaterialTheme.colorScheme.outlineVariant,
                            JeebakTheme.colors.warningContainer,
                            JeebakTheme.colors.onWarningContainer,
                            JeebakTheme.colors.warning,
                            ext.statusWarningDesc
                        )
                        else -> Quint(
                            MaterialTheme.colorScheme.outlineVariant,
                            JeebakTheme.colors.successContainer,
                            JeebakTheme.colors.onSuccessContainer,
                            MaterialTheme.colorScheme.secondary,
                            ext.statusSafeDesc
                        )
                    }

                    TonalCard(
                        borderColor = borderColor,
                        onClick = {
                            editingEvaluation = eval
                            showEditDialog = true
                        },
                        modifier = Modifier.testTag("credit_limit_card_${limit.personId}_${limit.currencyCode}")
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
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = person?.name ?: limit.personId,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = JeebakTheme.colors.infoContainer,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = limit.currencyCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = JeebakTheme.colors.onInfoContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = statusDesc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (eval.status) {
                                            CreditLimitStatus.REACHED -> MaterialTheme.colorScheme.error
                                            CreditLimitStatus.CRITICAL, CreditLimitStatus.WARNING -> JeebakTheme.colors.warning
                                            else -> MaterialTheme.colorScheme.secondary
                                        }
                                    )
                                }
                                Surface(color = badgeBg, shape = CircleShape) {
                                    Text(
                                        text = "${eval.usagePercent}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            JeebakProgressBar(
                                progress = eval.usagePercent.coerceIn(0, 100) / 100f,
                                color = barColor
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val usedStr = if (hideBalances) "•••• $curSymbol"
                                    else CurrencyMath.formatMinorUnits(eval.usedMinor, limit.currencyPrecision, curSymbol)
                                val limitStr = if (hideBalances) "•••• $curSymbol"
                                    else CurrencyMath.formatMinorUnits(limit.limitMinor, limit.currencyPrecision, curSymbol)
                                Text(
                                    text = strings.limitUsedAmount(usedStr),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = strings.limitCeilingAmount(limitStr),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (limit.blockOnExceed) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = CircleShape
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Block,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = p5.creditBlockedBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(1.dp))
                                }
                                TextButton(onClick = { onOpenPerson(limit.personId) }) {
                                    Text(strings.navPeople, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && personSummaries.isNotEmpty()) {
        val initLimit = editingEvaluation?.limit
        var selectedPersonId by remember(initLimit?.id) {
            mutableStateOf(initLimit?.personId ?: personSummaries.first().person.id)
        }
        var selectedCurrencyCode by remember(initLimit?.id) {
            mutableStateOf(initLimit?.currencyCode ?: currencies.firstOrNull()?.code ?: "SAR")
        }
        val selectedPrecision = currencies.firstOrNull { it.code == selectedCurrencyCode }?.minorUnitDigits ?: 2
        var limitInput by remember(initLimit?.id) {
            mutableStateOf(
                initLimit?.let {
                    CurrencyMath.formatMinorUnits(it.limitMinor, it.currencyPrecision, "", false).trim()
                } ?: ""
            )
        }
        var warnInput by remember(initLimit?.id) { mutableStateOf((initLimit?.warningThresholdPercent ?: 75).toString()) }
        var critInput by remember(initLimit?.id) { mutableStateOf((initLimit?.criticalThresholdPercent ?: 90).toString()) }
        var blockOnExceed by remember(initLimit?.id) { mutableStateOf(initLimit?.blockOnExceed ?: false) }
        var notesInput by remember(initLimit?.id) { mutableStateOf(initLimit?.notes.orEmpty()) }
        var err by remember(initLimit?.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(p5.editCreditLimitTitle) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(p5.selectPersonLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        personSummaries.forEach { ps ->
                            FilterChip(
                                selected = selectedPersonId == ps.person.id,
                                onClick = { selectedPersonId = ps.person.id },
                                label = { Text(ps.person.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        currencies.forEach { cur ->
                            FilterChip(
                                selected = selectedCurrencyCode == cur.code,
                                onClick = { selectedCurrencyCode = cur.code },
                                label = { Text(cur.code) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = { limitInput = it; err = null },
                        label = { Text("${p5.limitAmountLabel} ($selectedCurrencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("credit_limit_amount_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = warnInput,
                            onValueChange = { warnInput = it },
                            label = { Text(p5.warningThresholdLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = critInput,
                            onValueChange = { critInput = it },
                            label = { Text(p5.criticalThresholdLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p5.blockOnExceedLabel, style = MaterialTheme.typography.titleSmall)
                            Text(p5.blockOnExceedHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = blockOnExceed,
                            onCheckedChange = { blockOnExceed = it },
                            modifier = Modifier.testTag("credit_block_switch")
                        )
                    }

                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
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
                        val parsed = CurrencyMath.parseDecimalToMinorUnits(limitInput, selectedPrecision)
                        val warn = warnInput.trim().toIntOrNull() ?: 75
                        val crit = critInput.trim().toIntOrNull() ?: 90
                        if (parsed == null || parsed <= 0L || warn !in 1..99 || crit !in warn..100) {
                            err = p5.errGenericPhase5
                            return@TextButton
                        }
                        onUpsertCreditLimit(
                            selectedPersonId,
                            selectedCurrencyCode,
                            parsed,
                            warn,
                            crit,
                            blockOnExceed,
                            notesInput.trim().ifEmpty { null }
                        )
                        showEditDialog = false
                    },
                    modifier = Modifier.testTag("save_credit_limit_button")
                ) {
                    Text(p5.saveAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(p5.cancelAction)
                }
            }
        )
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = JeebakTheme.colors.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(p5.creditHistoryTitle, style = MaterialTheme.typography.headlineSmall)
                if (historyLogs.isEmpty()) {
                    Text(
                        text = p5.creditHistoryEmpty,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    historyLogs.take(25).forEachIndexed { idx, log ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = log.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${log.action.name} • ${strings.formatDate(log.createdAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < historyLogs.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BucketTile(
    count: Int,
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class Quint<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
