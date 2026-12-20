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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.PersonBalanceSummary
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.ext
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.PeopleFilterChip

@Composable
fun PeopleListScreen(
    summaries: List<PersonBalanceSummary>,
    totalPeopleCount: Int,
    archivedPeopleCount: Int = 0,
    searchQuery: String,
    selectedChip: PeopleFilterChip,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onSearchChange: (String) -> Unit,
    onSelectChip: (PeopleFilterChip) -> Unit,
    onAddPerson: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onRestorePerson: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.peopleTitle,
            subtitle = strings.peopleCountSubtitle(totalPeopleCount),
            strings = strings,
            trailing = {
                Button(
                    onClick = onAddPerson,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_person_header_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = strings.addPersonButton,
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
                    placeholder = strings.searchPeoplePlaceholder,
                    clearContentDescription = strings.ext.clearSearchDesc,
                    onQueryChange = onSearchChange,
                    modifier = Modifier.testTag("people_search_input")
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
                        PeopleFilterChip.ALL to "${strings.filterAll} ($totalPeopleCount)",
                        PeopleFilterChip.RECEIVABLE to strings.receivableLabel,
                        PeopleFilterChip.PAYABLE to strings.payableLabel,
                        PeopleFilterChip.NEAR_LIMIT to strings.filterNearLimit,
                        PeopleFilterChip.ARCHIVED to "${strings.p4.archivedTabLabel} ($archivedPeopleCount)"
                    )
                    chips.forEach { (chip, label) ->
                        val selected = chip == selectedChip
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectChip(chip) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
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

            if (summaries.isEmpty()) {
                item {
                    val isArchivedTab = selectedChip == PeopleFilterChip.ARCHIVED
                    val isFiltering = searchQuery.isNotBlank() ||
                        (selectedChip != PeopleFilterChip.ALL && !isArchivedTab)
                    when {
                        isArchivedTab && searchQuery.isBlank() -> {
                            EmptyLedgerState(
                                icon = Icons.Rounded.Group,
                                title = strings.p4.noArchivedPeopleTitle,
                                subtitle = strings.p4.noArchivedPeopleSubtitle,
                                actionLabel = strings.filterAll,
                                onAction = { onSelectChip(PeopleFilterChip.ALL) }
                            )
                        }
                        isFiltering && totalPeopleCount > 0 -> {
                            val ext = strings.ext
                            com.example.ui.components.NoSearchResultsState(
                                title = ext.noSearchResultsTitle,
                                subtitle = ext.noSearchResultsSubtitle,
                                clearLabel = ext.clearFiltersAction,
                                onClear = {
                                    onSearchChange("")
                                    onSelectChip(PeopleFilterChip.ALL)
                                }
                            )
                        }
                        else -> {
                            EmptyLedgerState(
                                icon = Icons.Rounded.Group,
                                title = strings.emptyPeopleTitle,
                                subtitle = strings.emptyPeopleSubtitle,
                                actionLabel = strings.addPersonButton,
                                onAction = onAddPerson
                            )
                        }
                    }
                }
            } else {
                items(summaries, key = { it.person.id }) { summary ->
                    PersonSummaryCard(
                        summary = summary,
                        hideBalances = hideBalances,
                        strings = strings,
                        onClick = { onOpenPerson(summary.person.id) },
                        onRestore = if (summary.person.archived) ({ onRestorePerson(summary.person.id) }) else null
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonSummaryCard(
    summary: PersonBalanceSummary,
    hideBalances: Boolean,
    strings: JeebakStrings,
    onClick: () -> Unit,
    onRestore: (() -> Unit)? = null
) {
    val person = summary.person
    val symbol = strings.currencySymbolFor(person.currencyCode)
    val initial = person.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "؟"
    val isMutual = summary.receivableMinor > 0L && summary.payableMinor > 0L

    val (avatarBg, avatarFg) = when {
        summary.netBalanceMinor > 0L -> JeebakTheme.colors.infoContainer to JeebakTheme.colors.onInfoContainer
        summary.netBalanceMinor < 0L -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }

    TonalCard(
        onClick = onClick,
        modifier = Modifier.testTag("person_card_${person.id}")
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
                    Surface(color = avatarBg, shape = CircleShape) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleMedium,
                                color = avatarFg
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = person.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(strings.relationshipLabel(person.relationshipType))
                            append(" · ")
                            append(strings.ledgerTypeLabel(person.ledgerType))
                            if (!person.phone.isNullOrBlank()) {
                                append(" · ")
                                append(person.phone)
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    val balanceColor = when {
                        summary.netBalanceMinor > 0L -> JeebakTheme.colors.success
                        summary.netBalanceMinor < 0L -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    MoneyAmountText(
                        minorUnits = summary.netBalanceMinor,
                        currencySymbol = symbol,
                        hideBalance = hideBalances,
                        style = MaterialTheme.typography.headlineSmall,
                        color = balanceColor,
                        showExplicitPositiveSign = isMutual
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        when {
                            summary.netBalanceMinor > 0L -> {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = JeebakTheme.colors.success,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isMutual) strings.netReceivableTag else strings.receivableLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JeebakTheme.colors.success
                                )
                            }
                            summary.netBalanceMinor < 0L -> {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isMutual) strings.netPayableTag else strings.payableLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            else -> {
                                Text(
                                    text = strings.settledAccountTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isMutual || person.creditLimitMinor != null) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isMutual) {
                        MoneyAmountText(
                            minorUnits = summary.receivableMinor,
                            currencySymbol = symbol,
                            hideBalance = hideBalances,
                            style = MaterialTheme.typography.labelSmall,
                            color = JeebakTheme.colors.success
                        )
                        MoneyAmountText(
                            minorUnits = summary.payableMinor,
                            currencySymbol = symbol,
                            hideBalance = hideBalances,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (person.creditLimitMinor != null) {
                        val limitColor = when (summary.creditLimitStatus) {
                            CreditLimitStatus.REACHED, CreditLimitStatus.CRITICAL -> MaterialTheme.colorScheme.error
                            CreditLimitStatus.WARNING -> JeebakTheme.colors.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val limitText = FinancialCalculator.formatMinorUnits(
                            person.creditLimitMinor,
                            symbol
                        )
                        Text(
                            text = strings.limitUsedSummary(summary.creditUtilizationPercent, limitText),
                            style = MaterialTheme.typography.labelSmall,
                            color = limitColor
                        )
                    }
                }
            }
            if (onRestore != null) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.p4.archivedBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.TextButton(
                        onClick = onRestore,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("restore_person_${person.id}")
                    ) {
                        Text(strings.p4.restorePersonAction, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
