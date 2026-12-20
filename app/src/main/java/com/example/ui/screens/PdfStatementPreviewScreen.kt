package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.export.JeebakExportActions
import com.example.data.export.JeebakPdfStatementGenerator
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.ReportsAndStatementEngine
import com.example.domain.finance.StatementPeriodPreset
import com.example.domain.finance.StatementSpreadsheetExporter
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DebtItem
import com.example.domain.model.LedgerFilter
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.JeebakBrandEmblem
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakLogoVariant
import com.example.ui.components.JeebakPrimaryButton
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.ext
import com.example.ui.i18n.p6
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real-DB Account Statement Preview & Native A4 PDF Exporter.
 * Uses ReportsAndStatementEngine for exact opening/running/closing balances strictly scoped
 * by currency and period, and JeebakPdfStatementGenerator for vector A4 RTL/LTR PDF output.
 */
@Composable
fun PdfStatementPreviewScreen(
    accountOwnerName: String,
    selectedPerson: PersonItem?,
    transactions: List<TransactionItem>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onOpenPerson: ((String) -> Unit)? = null,
    // Optional Phase 6 full-featured statement parameters
    allPeople: List<PersonItem> = emptyList(),
    debts: List<DebtItem> = emptyList(),
    currencies: List<CurrencyRecord> = emptyList(),
    ledgerFilter: LedgerFilter = LedgerFilter.ALL,
    modifier: Modifier = Modifier
) {
    val ext = strings.ext
    val p6 = strings.p6
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val nowMillis = remember { System.currentTimeMillis() }

    val availableCurrencies = remember(currencies, debts, transactions, selectedPerson) {
        val codes = (transactions.map { it.currencyCode } + debts.map { it.currencyCode } + listOfNotNull(selectedPerson?.currencyCode) + listOf("SAR"))
            .map { it.uppercase(Locale.US) }
            .distinct()
        codes
    }

    var activePersonId by rememberSaveable(selectedPerson?.id) {
        mutableStateOf(selectedPerson?.id ?: "")
    }
    val activePerson = remember(activePersonId, selectedPerson, allPeople) {
        if (activePersonId.isBlank()) null
        else allPeople.firstOrNull { it.id == activePersonId } ?: selectedPerson?.takeIf { it.id == activePersonId }
    }

    var activeCurrency by rememberSaveable {
        mutableStateOf(
            selectedPerson?.currencyCode?.uppercase(Locale.US)
                ?: availableCurrencies.firstOrNull()
                ?: "SAR"
        )
    }
    if (activeCurrency !in availableCurrencies && availableCurrencies.isNotEmpty()) {
        activeCurrency = availableCurrencies.first()
    }

    var selectedPresetName by rememberSaveable { mutableStateOf(StatementPeriodPreset.ALL_TIME.name) }
    val selectedPreset = remember(selectedPresetName) {
        StatementPeriodPreset.entries.firstOrNull { it.name == selectedPresetName } ?: StatementPeriodPreset.ALL_TIME
    }

    var businessName by rememberSaveable(accountOwnerName) { mutableStateOf(accountOwnerName) }
    var notesText by rememberSaveable { mutableStateOf("") }
    var isExporting by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val periodRange = remember(selectedPreset, nowMillis) {
        ReportsAndStatementEngine.resolvePeriodRange(selectedPreset, nowMillis)
    }
    val currencyRecord = remember(currencies, activeCurrency) {
        currencies.firstOrNull { it.code.equals(activeCurrency, ignoreCase = true) }
    }
    val ledgerLabel = when (ledgerFilter) {
        LedgerFilter.ALL -> p6.statementLedgerAll
        LedgerFilter.PERSONAL -> p6.statementLedgerPersonal
        LedgerFilter.BUSINESS -> p6.statementLedgerBusiness
    }

    val statementDoc = remember(
        businessName,
        ledgerLabel,
        activePerson,
        debts,
        transactions,
        activeCurrency,
        currencyRecord,
        periodRange,
        selectedPreset,
        nowMillis,
        strings.isArabic,
        notesText
    ) {
        ReportsAndStatementEngine.buildAccountStatement(
            businessName = businessName.ifBlank { accountOwnerName },
            ledgerLabel = ledgerLabel,
            person = activePerson,
            debts = debts,
            transactions = transactions,
            currencyCode = activeCurrency,
            currency = currencyRecord,
            periodStartMillis = periodRange.startMillis,
            periodEndMillis = periodRange.endMillis,
            periodLabel = p6.periodPresetLabel(selectedPreset),
            issueDateMillis = nowMillis,
            isArabic = strings.isArabic,
            notes = notesText.takeIf { it.isNotBlank() },
            descriptionProvider = { tx ->
                tx.notes?.takeIf { it.isNotBlank() } ?: strings.transactionTypeLabel(tx.type)
            }
        )
    }

    val mathVerified = remember(statementDoc) {
        ReportsAndStatementEngine.verifyStatementMath(statementDoc)
    }

    // SAF Save PDF launcher (zero storage permissions!)
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            isExporting = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val generated = JeebakPdfStatementGenerator.generate(context, statementDoc, hideBalances)
                        JeebakExportActions.copyFileToSafUri(context, generated.file, destUri).getOrThrow()
                        generated
                    }
                }
                isExporting = false
                feedbackMessage = if (res.isSuccess) p6.exportSuccessSaved else p6.exportErrorGeneric
            }
        }
    }

    // SAF Save CSV launcher (spreadsheet-ready UTF-8 BOM CSV)
    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { destUri ->
        if (destUri != null) {
            val csv = StatementSpreadsheetExporter.toCsv(statementDoc)
            val res = JeebakExportActions.writeTextToSafUri(context, csv, destUri)
            feedbackMessage = if (res.isSuccess) p6.exportSuccessCsvSaved else p6.exportErrorGeneric
        }
    }

    val hasAnyScopedData = statementDoc.lines.isNotEmpty() || statementDoc.openingBalanceMinor != 0L
    val shortDateFmt = remember { SimpleDateFormat("MM/dd", Locale.US) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = ext.statementTitle,
            subtitle = statementDoc.statementNumber,
            strings = strings,
            onBack = onBack,
            trailing = {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = p6.statementA4Badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Controls: Period, Currency, Person, Business Name & Notes (only shown if we have data or people)
            if (allPeople.isNotEmpty() || availableCurrencies.size > 1 || hasAnyScopedData) {
                item {
                    TonalCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Period selector
                            Text(
                                text = p6.statementPeriodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatementPeriodPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = preset == selectedPreset,
                                        onClick = { selectedPresetName = preset.name },
                                        label = { Text(p6.periodPresetLabel(preset), style = MaterialTheme.typography.labelSmall) },
                                        shape = CircleShape,
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }

                            // Currency selector
                            if (availableCurrencies.size > 1) {
                                Text(
                                    text = p6.currencyFilterLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    availableCurrencies.forEach { code ->
                                        FilterChip(
                                            selected = code == activeCurrency,
                                            onClick = { activeCurrency = code },
                                            label = { Text(code, style = MaterialTheme.typography.labelSmall) },
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("statement_currency_chip_$code")
                                        )
                                    }
                                }
                            }

                            // Person selector
                            if (allPeople.isNotEmpty()) {
                                Text(
                                    text = p6.statementPersonSelector,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = activePersonId.isBlank(),
                                        onClick = { activePersonId = "" },
                                        label = { Text(p6.statementAllPeopleOption, style = MaterialTheme.typography.labelSmall) },
                                        shape = CircleShape,
                                        modifier = Modifier.height(48.dp)
                                    )
                                    allPeople.forEach { person ->
                                        FilterChip(
                                            selected = activePersonId == person.id,
                                            onClick = { activePersonId = person.id },
                                            label = { Text(person.name, style = MaterialTheme.typography.labelSmall) },
                                            shape = CircleShape,
                                            modifier = Modifier.height(48.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = businessName,
                                onValueChange = { businessName = it },
                                label = { Text(p6.statementBusinessNameLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = notesText,
                                onValueChange = { notesText = it },
                                label = { Text(p6.statementNotesLabel) },
                                placeholder = { Text(p6.statementNotesPlaceholder) },
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (!hasAnyScopedData) {
                item {
                    EmptyLedgerState(
                        icon = Icons.Rounded.Description,
                        title = ext.statementEmptyTitle,
                        subtitle = ext.statementEmptySubtitle
                    )
                }
            } else {
                // Live A4 Document Preview Card (mirrors JeebakPdfStatementGenerator exactly!)
                item {
                    TonalCard(modifier = Modifier.testTag("statement_document_card")) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Brand Header (APPROVED v1.0 3-bar emblem!)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    JeebakBrandEmblem(
                                        variant = JeebakLogoVariant.PRIMARY,
                                        size = 34.dp
                                    )
                                    Column {
                                        Text(
                                            text = "${strings.brandAr} | ${strings.brandEn}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = ext.statementBrandSub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = statementDoc.statementNumber,
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = strings.formatDate(statementDoc.issueDateMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${p6.currencyFilterLabel}: ${statementDoc.currencyCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }

                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            // Parties & Ledger Metadata
                            Surface(
                                color = JeebakTheme.colors.surfaceContainerLow,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p6.statementBusinessNameLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = statementDoc.businessName,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = statementDoc.ledgerLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ext.statementCounterpartyLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = statementDoc.counterpartyName,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        statementDoc.counterpartyPhone?.let { phone ->
                                            Text(
                                                text = phone,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            // 4-Box KPI Strip: Opening / Additions / Payments / Closing
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatementBalanceBox(
                                    label = ext.statementOpeningLabel,
                                    value = fmtDocMoney(statementDoc.openingBalanceMinor, statementDoc.currencyPrecision, statementDoc.currencyCode, hideBalances),
                                    highlighted = false,
                                    modifier = Modifier.weight(1f)
                                )
                                StatementBalanceBox(
                                    label = p6.statementAdditionsLabel,
                                    value = fmtDocMoney(statementDoc.totalAdditionsMinor, statementDoc.currencyPrecision, statementDoc.currencyCode, hideBalances),
                                    highlighted = false,
                                    valueColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatementBalanceBox(
                                    label = ext.statementPaymentsLabel,
                                    value = fmtDocMoney(statementDoc.totalPaymentsMinor, statementDoc.currencyPrecision, statementDoc.currencyCode, hideBalances),
                                    highlighted = false,
                                    valueColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatementBalanceBox(
                                    label = ext.statementClosingLabel,
                                    value = fmtDocMoney(statementDoc.closingBalanceMinor, statementDoc.currencyPrecision, statementDoc.currencyCode, hideBalances),
                                    highlighted = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Statement Table
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(JeebakTheme.colors.surfaceContainerLow)
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ext.statementColDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.75f))
                                    Text(ext.statementColDesc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.45f))
                                    Text(ext.statementColDebit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                                    Text(ext.statementColCredit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                                    Text(ext.statementColBalance, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.95f))
                                }
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                                if (statementDoc.lines.isEmpty()) {
                                    Text(
                                        text = p6.statementNoTxInPeriod,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                } else {
                                    statementDoc.lines.forEachIndexed { idx, line ->
                                        val strike = if (line.reversed) TextDecoration.LineThrough else TextDecoration.None
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    if (line.reversed) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                                                    else androidx.compose.ui.graphics.Color.Transparent
                                                )
                                                .padding(horizontal = 6.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = shortDateFmt.format(Date(line.occurredAtMillis)),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(0.75f)
                                            )
                                            Text(
                                                text = if (line.reversed) "[${p6.statementReversedBadge}] ${line.description}" else line.description,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (line.reversed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1.45f)
                                            )
                                            Text(
                                                text = if (hideBalances || line.debitMinor == 0L) "—"
                                                    else CurrencyMath.formatMinorUnits(line.debitMinor, statementDoc.currencyPrecision, "", includeCurrency = false),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", textDecoration = strike),
                                                color = MaterialTheme.colorScheme.primary,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.weight(0.85f)
                                            )
                                            Text(
                                                text = if (hideBalances || line.creditMinor == 0L) "—"
                                                    else CurrencyMath.formatMinorUnits(line.creditMinor, statementDoc.currencyPrecision, "", includeCurrency = false),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", textDecoration = strike),
                                                color = MaterialTheme.colorScheme.secondary,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.weight(0.85f)
                                            )
                                            Text(
                                                text = if (hideBalances) "••••"
                                                    else CurrencyMath.formatMinorUnits(line.runningBalanceMinor, statementDoc.currencyPrecision, "", includeCurrency = false),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.weight(0.95f)
                                            )
                                        }
                                        if (idx < statementDoc.lines.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            if (statementDoc.reversedCount > 0) {
                                Text(
                                    text = p6.statementReversedNote(statementDoc.reversedCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = ext.statementFooterIssued,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = p6.statementPageXofY(1, ((statementDoc.lines.size / 22) + 1).coerceAtLeast(1)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Math Verification Status Banner
                item {
                    TonalCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (mathVerified) Icons.Rounded.Verified else Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = if (mathVerified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (mathVerified) p6.statementMathVerified else p6.statementMathCheckWarning,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (activePerson != null && onOpenPerson != null) {
                                TextButton(onClick = { onOpenPerson(activePerson.id) }) {
                                    Text(ext.statementOpenProfileAction, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                feedbackMessage?.let { msg ->
                    item {
                        JeebakInfoBanner(text = msg)
                    }
                }

                // Primary Action: Share REAL A4 PDF via FileProvider
                item {
                    JeebakPrimaryButton(
                        text = if (isExporting) p6.generatePdfBusy else p6.sharePdfAction,
                        icon = Icons.Rounded.Share,
                        enabled = !isExporting,
                        onClick = {
                            isExporting = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        JeebakPdfStatementGenerator.generate(context, statementDoc, hideBalances)
                                    }
                                }
                                isExporting = false
                                res.onSuccess { generated ->
                                    JeebakExportActions.shareFileUri(
                                        context = context,
                                        contentUri = generated.contentUri,
                                        mimeType = "application/pdf",
                                        subject = "${strings.brandEn} ${statementDoc.statementNumber}",
                                        chooserTitle = p6.sharePdfAction
                                    )
                                }.onFailure {
                                    feedbackMessage = p6.exportErrorGeneric
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("statement_share_button")
                    )
                }

                // Secondary Actions: Save PDF (SAF), Print (PrintManager), Export CSV (SAF)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JeebakSecondaryButton(
                            text = p6.savePdfAction,
                            icon = Icons.Rounded.Download,
                            onClick = {
                                savePdfLauncher.launch("${statementDoc.statementNumber}.pdf")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("statement_save_pdf_button")
                        )
                        JeebakSecondaryButton(
                            text = p6.printPdfAction,
                            icon = Icons.Rounded.Print,
                            onClick = {
                                isExporting = true
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching {
                                            JeebakPdfStatementGenerator.generate(context, statementDoc, hideBalances)
                                        }
                                    }
                                    isExporting = false
                                    res.onSuccess { generated ->
                                        val printResult = JeebakExportActions.printPdfFile(
                                            context = context,
                                            pdfFile = generated.file,
                                            jobName = "${p6.printJobTitle} ${statementDoc.statementNumber}",
                                            pageCount = generated.pageCount
                                        )
                                        if (printResult.isFailure) {
                                            feedbackMessage = p6.exportErrorGeneric
                                        }
                                    }.onFailure {
                                        feedbackMessage = p6.exportErrorGeneric
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("statement_print_button")
                        )
                    }
                }

                item {
                    JeebakSecondaryButton(
                        text = p6.exportCsvAction,
                        icon = Icons.Rounded.TableChart,
                        onClick = {
                            saveCsvLauncher.launch("${statementDoc.statementNumber}.csv")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("statement_export_csv_button")
                    )
                }

                item {
                    JeebakInfoBanner(text = ext.statementCurrencyNote)
                }
            }
        }
    }
}

private fun fmtDocMoney(
    minor: Long,
    precision: Int,
    currencyCode: String,
    hideBalances: Boolean
): String {
    if (hideBalances) return "••••"
    return CurrencyMath.formatMinorUnits(
        minorUnits = minor,
        minorUnitDigits = precision,
        currencyLabel = currencyCode
    )
}

@Composable
private fun StatementBalanceBox(
    label: String,
    value: String,
    highlighted: Boolean,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else JeebakTheme.colors.surfaceContainerLowest,
        shape = MaterialTheme.shapes.medium,
        border = if (highlighted) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MonoCodeStyle,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
