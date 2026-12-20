package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.export.JeebakExportActions
import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.ReportsAndStatementEngine
import com.example.domain.finance.ReportCategory
import com.example.domain.finance.ReportsSpreadsheetExporter
import com.example.domain.finance.StatementPeriodPreset
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DashboardSummary
import com.example.domain.model.DebtItem
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.LedgerFilter
import com.example.domain.model.PersonBalanceSummary
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.ReportPeriod
import com.example.ui.i18n.ext
import com.example.ui.i18n.p6
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.MonthlyFlowBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsOverviewScreen(
    selectedPeriod: ReportPeriod,
    summary: DashboardSummary,
    monthlyBars: List<MonthlyFlowBar>,
    personSummaries: List<PersonBalanceSummary>,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onSelectPeriod: (ReportPeriod) -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenDebtsOverview: () -> Unit,
    onOpenStatementPreview: () -> Unit = {},
    onOpenCreditLimits: () -> Unit = {},
    // Optional real-DB inputs for Phase 6 full reporting & CSV export
    ledgerFilter: LedgerFilter = LedgerFilter.ALL,
    people: List<PersonItem> = emptyList(),
    debts: List<DebtItem> = emptyList(),
    transactions: List<TransactionItem> = emptyList(),
    installmentSchedules: List<InstallmentScheduleRecord> = emptyList(),
    installments: List<InstallmentRecord> = emptyList(),
    creditLimitEvaluations: List<CreditLimitEvaluation> = emptyList(),
    currencies: List<CurrencyRecord> = emptyList(),
    onOpenStatementForPerson: (String) -> Unit = { _ -> onOpenStatementPreview() },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val p6 = strings.p6
    val ext = strings.ext

    val availableCurrencies = remember(currencies, debts, transactions) {
        val usedCodes = (debts.map { it.currencyCode } + transactions.map { it.currencyCode } + listOf("SAR"))
            .map { it.uppercase(Locale.US) }
            .distinct()
        val enabledCodes = currencies.filter { it.enabled }.map { it.code.uppercase(Locale.US) }
        (usedCodes + enabledCodes).distinct()
    }

    var selectedCategoryName by rememberSaveable { mutableStateOf(ReportCategory.SUMMARY.name) }
    val selectedCategory = remember(selectedCategoryName) {
        ReportCategory.entries.firstOrNull { it.name == selectedCategoryName } ?: ReportCategory.SUMMARY
    }

    var selectedCurrency by rememberSaveable { mutableStateOf(availableCurrencies.firstOrNull() ?: "SAR") }
    if (selectedCurrency !in availableCurrencies && availableCurrencies.isNotEmpty()) {
        selectedCurrency = availableCurrencies.first()
    }

    var exportFeedback by remember { mutableStateOf<String?>(null) }

    val nowMillis = remember { System.currentTimeMillis() }
    val periodRange = remember(selectedPeriod, nowMillis) {
        val preset = when (selectedPeriod) {
            ReportPeriod.THIS_MONTH -> StatementPeriodPreset.THIS_MONTH
            ReportPeriod.LAST_THREE_MONTHS -> StatementPeriodPreset.LAST_90_DAYS
            ReportPeriod.THIS_YEAR -> StatementPeriodPreset.THIS_YEAR
            ReportPeriod.ALL_TIME -> StatementPeriodPreset.ALL_TIME
        }
        ReportsAndStatementEngine.resolvePeriodRange(preset, nowMillis)
    }

    val currencyRecord = remember(currencies, selectedCurrency) {
        currencies.firstOrNull { it.code.equals(selectedCurrency, ignoreCase = true) }
    }

    val snapshot = remember(
        selectedCategory,
        ledgerFilter,
        selectedCurrency,
        currencyRecord,
        people,
        debts,
        transactions,
        installmentSchedules,
        installments,
        creditLimitEvaluations,
        periodRange,
        strings.isArabic,
        nowMillis
    ) {
        ReportsAndStatementEngine.buildReportSnapshot(
            category = selectedCategory,
            ledgerFilter = ledgerFilter,
            currencyCode = selectedCurrency,
            currency = currencyRecord,
            people = people,
            debts = debts,
            transactions = transactions,
            installmentSchedules = installmentSchedules,
            installments = installments,
            creditLimitEvaluations = creditLimitEvaluations,
            periodRange = periodRange,
            isArabic = strings.isArabic,
            nowMillis = nowMillis
        )
    }

    val peopleById = remember(people) { people.associateBy { it.id } }

    // SAF zero-permission CSV export launcher
    val csvCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { destinationUri ->
        if (destinationUri != null) {
            val csv = ReportsSpreadsheetExporter.toCsv(snapshot, peopleById, strings.isArabic)
            val result = JeebakExportActions.writeTextToSafUri(context, csv, destinationUri)
            exportFeedback = if (result.isSuccess) p6.exportSuccessCsvSaved else p6.exportErrorGeneric
        }
    }

    val useScopedSnapshot = debts.isNotEmpty() || transactions.isNotEmpty() || installmentSchedules.isNotEmpty() || creditLimitEvaluations.isNotEmpty()
    val effectiveSymbol = if (useScopedSnapshot) snapshot.currencySymbol else strings.currencySymbol
    val effectiveReceivable = if (useScopedSnapshot) snapshot.totalReceivableMinor else summary.totalReceivableMinor
    val effectivePayable = if (useScopedSnapshot) snapshot.totalPayableMinor else summary.totalPayableMinor
    val effectiveNet = if (useScopedSnapshot) snapshot.netPositionMinor else summary.netPositionMinor
    val effectiveCollected = if (useScopedSnapshot) snapshot.totalCollectedMinor else summary.totalCollectedMinor
    val effectiveCollectionRate = if (useScopedSnapshot) snapshot.collectionRatePercent else summary.collectionRatePercent
    val effectiveActiveCount = if (useScopedSnapshot) snapshot.activeDebtCount else summary.activeDebtCount
    val effectiveOverdueCount = if (useScopedSnapshot) snapshot.overdueDebtCount else summary.overdueDebtCount

    val topOpenAccounts = if (useScopedSnapshot) {
        snapshot.peopleBalances.take(5)
    } else {
        personSummaries
            .filter { it.receivableMinor > 0L || it.payableMinor > 0L }
            .sortedByDescending { kotlin.math.abs(it.netBalanceMinor) }
            .take(5)
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.reportsTitle,
            subtitle = strings.reportsSubtitle,
            strings = strings
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Period Filter Pills
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val periods = listOf(
                        ReportPeriod.THIS_MONTH to strings.periodThisMonth,
                        ReportPeriod.LAST_THREE_MONTHS to strings.periodThreeMonths,
                        ReportPeriod.THIS_YEAR to strings.periodThisYear,
                        ReportPeriod.ALL_TIME to strings.periodAllTime
                    )
                    periods.forEach { (period, label) ->
                        val selected = period == selectedPeriod
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = JeebakTheme.colors.surfaceContainerLowest,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            // Currency Filter Chips (strict single-currency isolation!)
            if (availableCurrencies.size > 1) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p6.currencyFilterLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        availableCurrencies.forEach { code ->
                            FilterChip(
                                selected = code == selectedCurrency,
                                onClick = { selectedCurrency = code },
                                label = { Text(code, style = MaterialTheme.typography.labelMedium) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("reports_currency_chip_$code")
                            )
                        }
                    }
                }
            }

            // Report Category Chips (all 9 real-DB report categories)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportCategory.entries.forEach { cat ->
                        val selected = cat == selectedCategory
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategoryName = cat.name },
                            label = { Text(p6.categoryLabel(cat), style = MaterialTheme.typography.labelMedium) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                                containerColor = JeebakTheme.colors.surfaceContainerLow,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("reports_category_${cat.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            // Quick Actions: PDF Statement / CSV Export / Credit Limits
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JeebakSecondaryButton(
                        text = ext.viewStatementAction,
                        icon = Icons.Rounded.Description,
                        onClick = onOpenStatementPreview,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_open_statement_button")
                    )
                    JeebakSecondaryButton(
                        text = p6.exportCsvAction,
                        icon = Icons.Rounded.TableChart,
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
                            val fileName = "jeebak_${selectedCategory.name.lowercase(Locale.US)}_${selectedCurrency}_$stamp.csv"
                            csvCreateLauncher.launch(fileName)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_export_csv_button")
                    )
                }
            }

            exportFeedback?.let { msg ->
                item {
                    JeebakInfoBanner(text = msg)
                }
            }

            item {
                Text(
                    text = p6.singleCurrencyReportNote(selectedCurrency),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectedCategory == ReportCategory.SUMMARY) {
                // KPI Summary 2x2 Grid
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = strings.kpiNetPosition,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inversePrimary
                                    )
                                    MoneyAmountText(
                                        minorUnits = effectiveNet,
                                        currencySymbol = effectiveSymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        showExplicitPositiveSign = true
                                    )
                                    Text(
                                        text = strings.activeDebtsCountLabel(effectiveActiveCount, effectiveOverdueCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inversePrimary
                                    )
                                }
                            }

                            TonalCard(modifier = Modifier.weight(1f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = strings.kpiCollectionRate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "$effectiveCollectionRate%",
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    val collectedText = if (hideBalances) {
                                        "•••• $effectiveSymbol"
                                    } else {
                                        CurrencyMath.formatMinorUnits(
                                            minorUnits = effectiveCollected,
                                            minorUnitDigits = snapshot.currencyPrecision,
                                            currencyLabel = effectiveSymbol
                                        )
                                    }
                                    Text(
                                        text = strings.kpiCollectedTotal(collectedText),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TonalCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedCategoryName = ReportCategory.RECEIVABLE.name }
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = strings.kpiActiveReceivable,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MoneyAmountText(
                                        minorUnits = effectiveReceivable,
                                        currencySymbol = effectiveSymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = strings.receivableWithWho(
                                            if (useScopedSnapshot) snapshot.receivableDebts.map { it.personId }.distinct().size
                                            else summary.receivableCounterpartyCount
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            TonalCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedCategoryName = ReportCategory.PAYABLE.name }
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = strings.kpiActivePayable,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MoneyAmountText(
                                        minorUnits = effectivePayable,
                                        currencySymbol = effectiveSymbol,
                                        hideBalance = hideBalances,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = strings.payableWithWho(
                                            if (useScopedSnapshot) snapshot.payableDebts.map { it.personId }.distinct().size
                                            else summary.payableCounterpartyCount
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Monthly Comparison Bar Chart (Compose Canvas using real MonthlyFlowBar data)
                item {
                    TonalCard(modifier = Modifier.testTag("reports_monthly_chart_card")) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.monthlyFlowTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LegendDot(color = MaterialTheme.colorScheme.secondary, label = strings.shortReceivable)
                                    LegendDot(color = MaterialTheme.colorScheme.primary, label = strings.shortPayable)
                                }
                            }

                            if (monthlyBars.isEmpty()) {
                                Text(
                                    text = strings.noChartDataYet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            } else {
                                val recColor = MaterialTheme.colorScheme.secondary
                                val payColor = MaterialTheme.colorScheme.primary
                                val baselineColor = MaterialTheme.colorScheme.outlineVariant

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    ) {
                                        val count = monthlyBars.size
                                        val slotWidth = size.width / count
                                        val barWidth = (slotWidth * 0.22f).coerceIn(10.dp.toPx(), 22.dp.toPx())
                                        val gap = 6.dp.toPx()
                                        val maxBarHeight = size.height - 6.dp.toPx()

                                        monthlyBars.forEachIndexed { idx, bar ->
                                            val centerX = slotWidth * idx + slotWidth / 2f
                                            val recH = (bar.receivableHeightPercent / 100f) * maxBarHeight
                                            val payH = (bar.payableHeightPercent / 100f) * maxBarHeight

                                            if (recH > 0f) {
                                                drawRoundRect(
                                                    color = recColor,
                                                    topLeft = Offset(centerX - barWidth - gap / 2f, size.height - recH),
                                                    size = Size(barWidth, recH),
                                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                                )
                                            }
                                            if (payH > 0f) {
                                                drawRoundRect(
                                                    color = payColor,
                                                    topLeft = Offset(centerX + gap / 2f, size.height - payH),
                                                    size = Size(barWidth, payH),
                                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                                )
                                            }
                                        }

                                        drawLine(
                                            color = baselineColor,
                                            start = Offset(0f, size.height),
                                            end = Offset(size.width, size.height),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                    }

                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        monthlyBars.forEach { bar ->
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = strings.formatShortMonth(bar.sampleTimestampMillis),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Open Balances Breakdown
                item {
                    TonalCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.topBalancesTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = onOpenDebtsOverview,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(strings.viewAllDebtsLink, style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            if (topOpenAccounts.isEmpty()) {
                                Text(
                                    text = strings.emptyPeopleSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                topOpenAccounts.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenPerson(item.person.id) }
                                            .padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.person.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            val detail = if (item.person.creditLimitMinor != null) {
                                                strings.limitUsedPercent(item.creditUtilizationPercent)
                                            } else {
                                                strings.relationshipLabel(item.person.relationshipType)
                                            }
                                            Text(
                                                text = detail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        MoneyAmountText(
                                            minorUnits = item.netBalanceMinor,
                                            currencySymbol = effectiveSymbol,
                                            hideBalance = hideBalances,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (item.netBalanceMinor >= 0L) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            showExplicitPositiveSign = true
                                        )
                                    }
                                    if (idx < topOpenAccounts.lastIndex) {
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

                // Credit limits shortcut button
                item {
                    JeebakSecondaryButton(
                        text = ext.toolCreditLimits,
                        icon = Icons.Rounded.Shield,
                        onClick = onOpenCreditLimits,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_open_credit_limits_button")
                    )
                }
            } else {
                // Detailed real-DB report list for the chosen category
                reportCategoryDetails(
                    category = selectedCategory,
                    snapshot = snapshot,
                    peopleById = peopleById,
                    hideBalances = hideBalances,
                    strings = strings,
                    onOpenPerson = onOpenPerson,
                    onOpenStatementForPerson = onOpenStatementForPerson
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
