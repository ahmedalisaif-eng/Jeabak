package com.example.ui.screens

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Surface
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.TransactionsDateFilter
import com.example.ui.viewmodel.TransactionsFilterChip
import com.example.ui.viewmodel.TransactionsSortOrder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsListScreen(
    transactions: List<TransactionItem>,
    people: List<PersonItem>,
    searchQuery: String,
    selectedChip: TransactionsFilterChip,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onSearchChange: (String) -> Unit,
    onSelectChip: (TransactionsFilterChip) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onAddDebt: () -> Unit,
    modifier: Modifier = Modifier,
    dateFilter: TransactionsDateFilter = TransactionsDateFilter.ALL,
    selectedPersonId: String? = null,
    selectedCurrency: String? = null,
    sortOrder: TransactionsSortOrder = TransactionsSortOrder.NEWEST,
    availableCurrencies: List<String> = emptyList(),
    onSelectDateFilter: (TransactionsDateFilter) -> Unit = {},
    onSelectPersonFilter: (String?) -> Unit = {},
    onSelectCurrencyFilter: (String?) -> Unit = {},
    onSelectSortOrder: (TransactionsSortOrder) -> Unit = {},
    onClearAllFilters: (() -> Unit)? = null
) {
    val p4 = strings.p4
    val peopleById = remember(people) { people.associateBy { it.id } }
    val currencyOptions = remember(availableCurrencies, transactions) {
        (availableCurrencies + transactions.map { it.currencyCode.uppercase() })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val (todayList, earlierList) = remember(transactions) {
        transactions.partition { DateUtils.isToday(it.occurredAtMillis) }
    }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var personMenuExpanded by remember { mutableStateOf(false) }

    val activeAdvancedCount = listOfNotNull(
        dateFilter.takeIf { it != TransactionsDateFilter.ALL },
        selectedPersonId,
        selectedCurrency,
        sortOrder.takeIf { it != TransactionsSortOrder.NEWEST }
    ).size

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.transactionsTitle,
            subtitle = strings.transactionsCountSubtitle(transactions.size),
            strings = strings,
            trailing = {
                OutlinedButton(
                    onClick = { showAdvancedFilters = !showAdvancedFilters },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(
                        1.dp,
                        if (activeAdvancedCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tx_filters_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = if (activeAdvancedCount > 0) {
                            "${p4.filtersToggleLabel} ($activeAdvancedCount)"
                        } else {
                            p4.filtersToggleLabel
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                com.example.ui.components.JeebakSearchBar(
                    query = searchQuery,
                    placeholder = strings.searchTransactionsPlaceholder,
                    clearContentDescription = strings.ext.clearSearchDesc,
                    onQueryChange = onSearchChange,
                    modifier = Modifier.testTag("transactions_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        TransactionsFilterChip.ALL to strings.filterAll,
                        TransactionsFilterChip.PAYMENTS to strings.filterPayments,
                        TransactionsFilterChip.DEBTS to strings.filterNewDebts,
                        TransactionsFilterChip.SETTLEMENTS to strings.filterSettlements,
                        TransactionsFilterChip.ADJUSTMENTS to p4.filterAdjustments,
                        TransactionsFilterChip.OVERPAYMENTS to p4.filterOverpayments,
                        TransactionsFilterChip.REVERSALS to strings.filterReversals
                    )
                    chips.forEach { (chip, label) ->
                        val selected = chip == selectedChip
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectChip(chip) },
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

            item {
                AnimatedVisibility(visible = showAdvancedFilters) {
                    TonalCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Date filter row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    TransactionsDateFilter.ALL to p4.dateFilterAll,
                                    TransactionsDateFilter.TODAY to p4.dateFilterToday,
                                    TransactionsDateFilter.LAST_7_DAYS to p4.dateFilter7Days,
                                    TransactionsDateFilter.LAST_30_DAYS to p4.dateFilter30Days
                                ).forEach { (df, label) ->
                                    FilterChip(
                                        selected = dateFilter == df,
                                        onClick = { onSelectDateFilter(df) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        shape = CircleShape,
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }

                            // Sort row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    TransactionsSortOrder.NEWEST to p4.sortNewest,
                                    TransactionsSortOrder.OLDEST to p4.sortOldest,
                                    TransactionsSortOrder.HIGHEST_AMOUNT to p4.sortHighestAmount,
                                    TransactionsSortOrder.LOWEST_AMOUNT to p4.sortLowestAmount
                                ).forEach { (order, label) ->
                                    FilterChip(
                                        selected = sortOrder == order,
                                        onClick = { onSelectSortOrder(order) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        shape = CircleShape,
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }

                            // Counterparty filter dropdown
                            if (people.isNotEmpty()) {
                                val selectedPersonName = selectedPersonId?.let { peopleById[it]?.name } ?: p4.allPeopleOption
                                ExposedDropdownMenuBox(
                                    expanded = personMenuExpanded,
                                    onExpandedChange = { personMenuExpanded = it }
                                ) {
                                    OutlinedTextField(
                                        value = selectedPersonName,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text(p4.filterByPersonLabel) },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = personMenuExpanded)
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                                            unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                                        ),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                    )
                                    ExposedDropdownMenu(
                                        expanded = personMenuExpanded,
                                        onDismissRequest = { personMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(p4.allPeopleOption) },
                                            onClick = {
                                                onSelectPersonFilter(null)
                                                personMenuExpanded = false
                                            }
                                        )
                                        people.forEach { p ->
                                            DropdownMenuItem(
                                                text = { Text(p.name) },
                                                onClick = {
                                                    onSelectPersonFilter(p.id)
                                                    personMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Currency filter row
                            if (currencyOptions.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedCurrency == null,
                                        onClick = { onSelectCurrencyFilter(null) },
                                        label = { Text(p4.allCurrenciesOption, style = MaterialTheme.typography.labelSmall) },
                                        shape = CircleShape,
                                        modifier = Modifier.height(48.dp)
                                    )
                                    currencyOptions.forEach { code ->
                                        FilterChip(
                                            selected = selectedCurrency.equals(code, ignoreCase = true),
                                            onClick = { onSelectCurrencyFilter(code) },
                                            label = {
                                                Text(
                                                    "${strings.currencySymbolFor(code)} ($code)",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            shape = CircleShape,
                                            modifier = Modifier.height(48.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (transactions.isEmpty()) {
                item {
                    val isFiltering = searchQuery.isNotBlank() ||
                        selectedChip != TransactionsFilterChip.ALL ||
                        activeAdvancedCount > 0
                    if (isFiltering) {
                        val ext = strings.ext
                        com.example.ui.components.NoSearchResultsState(
                            title = ext.noSearchResultsTitle,
                            subtitle = ext.noSearchResultsSubtitle,
                            clearLabel = ext.clearFiltersAction,
                            onClear = {
                                if (onClearAllFilters != null) {
                                    onClearAllFilters()
                                } else {
                                    onSearchChange("")
                                    onSelectChip(TransactionsFilterChip.ALL)
                                }
                            }
                        )
                    } else {
                        EmptyLedgerState(
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            title = strings.emptyTransactionsTitle,
                            subtitle = strings.emptyTransactionsSubtitle,
                            actionLabel = strings.newDebtButton,
                            onAction = onAddDebt
                        )
                    }
                }
            } else {
                if (todayList.isNotEmpty()) {
                    item(key = "header_today") {
                        Text(
                            text = strings.todayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    itemsIndexed(
                        items = todayList,
                        key = { _, tx -> "today_${tx.id}" },
                        contentType = { _, _ -> "transaction_row" }
                    ) { idx, tx ->
                        val pName = peopleById[tx.personId]?.name ?: strings.defaultUserName
                        val isFirst = idx == 0
                        val isLast = idx == todayList.lastIndex
                        val rowShape = when {
                            isFirst && isLast -> MaterialTheme.shapes.large
                            isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                            isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Surface(
                            color = JeebakTheme.colors.surfaceContainerLowest,
                            shape = rowShape,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (isLast) 8.dp else 0.dp)
                        ) {
                            Column {
                                TransactionRowItem(
                                    tx = tx,
                                    personName = pName,
                                    hideBalances = hideBalances,
                                    strings = strings,
                                    onClick = { onOpenTransaction(tx.id) }
                                )
                                if (!isLast) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (earlierList.isNotEmpty()) {
                    item(key = "header_earlier") {
                        Text(
                            text = strings.earlierLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (todayList.isNotEmpty()) 4.dp else 0.dp, bottom = 4.dp)
                        )
                    }
                    itemsIndexed(
                        items = earlierList,
                        key = { _, tx -> "earlier_${tx.id}" },
                        contentType = { _, _ -> "transaction_row" }
                    ) { idx, tx ->
                        val pName = peopleById[tx.personId]?.name ?: strings.defaultUserName
                        val isFirst = idx == 0
                        val isLast = idx == earlierList.lastIndex
                        val rowShape = when {
                            isFirst && isLast -> MaterialTheme.shapes.large
                            isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                            isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Surface(
                            color = JeebakTheme.colors.surfaceContainerLowest,
                            shape = rowShape,
                            tonalElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                TransactionRowItem(
                                    tx = tx,
                                    personName = pName,
                                    hideBalances = hideBalances,
                                    strings = strings,
                                    onClick = { onOpenTransaction(tx.id) }
                                )
                                if (!isLast) {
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
}
