package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerFilter
import com.example.ui.i18n.JeebakStrings
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.SyncUiState

enum class BottomNavTab {
    HOME,
    PEOPLE,
    TRANSACTIONS,
    REPORTS,
    MORE
}

/**
 * Geometric 3-bar JEEBAK brand mark matching Stitch `welcome_c202e6a1.html`.
 */
@Composable
fun JeebakLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val indigo = JeebakTheme.colors.brandIndigo
    val teal = JeebakTheme.colors.brandTeal
    val saffron = JeebakTheme.colors.accent

    Canvas(modifier = modifier.size(size)) {
        val scale = this.size.width / 64f
        drawRoundRect(
            color = indigo,
            topLeft = Offset(8f * scale, 10f * scale),
            size = Size(22f * scale, 36f * scale),
            cornerRadius = CornerRadius(6f * scale, 6f * scale)
        )
        drawRoundRect(
            color = teal,
            topLeft = Offset(34f * scale, 18f * scale),
            size = Size(22f * scale, 36f * scale),
            cornerRadius = CornerRadius(6f * scale, 6f * scale)
        )
        drawRoundRect(
            color = saffron,
            topLeft = Offset(18f * scale, 29f * scale),
            size = Size(28f * scale, 6f * scale),
            cornerRadius = CornerRadius(3f * scale, 3f * scale)
        )
    }
}

@Composable
fun JeebakTopBrandBar(
    userName: String,
    ledgerFilter: LedgerFilter,
    hideBalances: Boolean,
    syncUiState: SyncUiState,
    strings: JeebakStrings,
    onSelectFilter: (LedgerFilter) -> Unit,
    onToggleVisibility: () -> Unit,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            JeebakLogoMark(size = 34.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.greetingPrefix} $userName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .minimumInteractiveComponentSize()
                            .clickable { filterMenuOpen = true }
                            .padding(vertical = 4.dp)
                            .testTag("ledger_filter_button")
                    ) {
                        Text(
                            text = strings.ledgerFilterLabel(ledgerFilter),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = filterMenuOpen,
                        onDismissRequest = { filterMenuOpen = false }
                    ) {
                        LedgerFilter.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = strings.ledgerFilterLabel(option),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (option == ledgerFilter) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSelectFilter(option)
                                    filterMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleVisibility,
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .background(JeebakTheme.colors.surfaceContainerLowest, CircleShape)
                    .testTag("toggle_balance_visibility_button")
            ) {
                Icon(
                    imageVector = if (hideBalances) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = strings.toggleVisibilityDesc,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onSyncClick,
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .background(JeebakTheme.colors.surfaceContainerLowest, CircleShape)
                    .testTag("sync_status_button")
            ) {
                val (syncIcon, syncTint) = when (syncUiState) {
                    is SyncUiState.LocalOnly -> Icons.Rounded.CloudSync to MaterialTheme.colorScheme.secondary
                    is SyncUiState.Synced -> Icons.Rounded.CloudDone to JeebakTheme.colors.success
                    is SyncUiState.Syncing -> Icons.Rounded.CloudSync to MaterialTheme.colorScheme.primary
                    is SyncUiState.Pending -> Icons.Rounded.CloudSync to JeebakTheme.colors.warning
                    is SyncUiState.Failed -> Icons.Rounded.CloudSync to MaterialTheme.colorScheme.error
                }
                Icon(
                    imageVector = syncIcon,
                    contentDescription = strings.cloudSyncTitle,
                    tint = syncTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    strings: JeebakStrings,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .background(JeebakTheme.colors.surfaceContainerLowest, CircleShape)
                        .testTag("header_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backDesc,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = trailing
            )
        }
    }
}

@Composable
fun JeebakBottomNavBar(
    currentTab: BottomNavTab,
    strings: JeebakStrings,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = JeebakTheme.colors.surfaceContainerLowest,
        tonalElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val items = listOf(
                    Triple(BottomNavTab.HOME, strings.navHome, Icons.Rounded.Home to Icons.Outlined.Home),
                    Triple(BottomNavTab.PEOPLE, strings.navPeople, Icons.Rounded.Group to Icons.Outlined.Group),
                    Triple(
                        BottomNavTab.TRANSACTIONS,
                        strings.navTransactions,
                        Icons.AutoMirrored.Rounded.ReceiptLong to Icons.AutoMirrored.Rounded.ReceiptLong
                    ),
                    Triple(BottomNavTab.REPORTS, strings.navReports, Icons.Rounded.BarChart to Icons.Outlined.BarChart),
                    Triple(BottomNavTab.MORE, strings.navMore, Icons.Rounded.Menu to Icons.Outlined.Menu)
                )
                items.forEach { (tab, label, icons) ->
                    val selected = tab == currentTab
                    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .clickable { onSelectTab(tab) }
                            .testTag("bottom_nav_${tab.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) icons.first else icons.second,
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DirectionBadge(
    direction: DebtDirection,
    strings: JeebakStrings,
    modifier: Modifier = Modifier
) {
    val isReceivable = direction == DebtDirection.RECEIVABLE
    val bg = if (isReceivable) JeebakTheme.colors.successContainer else MaterialTheme.colorScheme.errorContainer
    val fg = if (isReceivable) JeebakTheme.colors.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer
    val icon = if (isReceivable) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward

    Surface(
        color = bg,
        shape = CircleShape,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = strings.directionLabel(direction),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
fun DebtStatusBadge(
    status: DebtStatus,
    strings: JeebakStrings,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (status) {
        DebtStatus.SETTLED -> Triple(
            JeebakTheme.colors.successContainer,
            JeebakTheme.colors.onSuccessContainer,
            Icons.Rounded.CheckCircle
        )
        DebtStatus.OVERDUE -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.Schedule
        )
        DebtStatus.PARTIAL -> Triple(
            JeebakTheme.colors.infoContainer,
            JeebakTheme.colors.onInfoContainer,
            Icons.Rounded.Schedule
        )
        DebtStatus.ACTIVE -> Triple(
            JeebakTheme.colors.surfaceContainer,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.Schedule
        )
    }

    Surface(
        color = bg,
        shape = CircleShape,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = strings.debtStatusLabel(status),
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

@Composable
fun MoneyAmountText(
    minorUnits: Long,
    currencySymbol: String,
    hideBalance: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    showExplicitPositiveSign: Boolean = false,
    includeCurrency: Boolean = true,
    minorUnitDigits: Int = 2
) {
    val display = if (hideBalance) {
        if (includeCurrency) "•••• $currencySymbol" else "••••"
    } else {
        com.example.domain.finance.CurrencyMath.formatMinorUnits(
            minorUnits = minorUnits,
            minorUnitDigits = minorUnitDigits,
            currencyLabel = currencySymbol,
            showExplicitPositiveSign = showExplicitPositiveSign,
            includeCurrency = includeCurrency
        )
    }
    Text(
        text = display,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
fun TonalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = JeebakTheme.colors.surfaceContainerLowest,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = containerColor,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            modifier = modifier.fillMaxWidth(),
            content = content
        )
    } else {
        Surface(
            color = containerColor,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            modifier = modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
fun CreditLimitProgressStrip(
    usedMinor: Long,
    limitMinor: Long,
    utilizationPercent: Int,
    status: CreditLimitStatus,
    hideBalance: Boolean,
    strings: JeebakStrings,
    modifier: Modifier = Modifier
) {
    val barColor = when (status) {
        CreditLimitStatus.REACHED, CreditLimitStatus.CRITICAL -> MaterialTheme.colorScheme.error
        CreditLimitStatus.WARNING -> JeebakTheme.colors.warning
        else -> MaterialTheme.colorScheme.secondary
    }
    val fraction = (utilizationPercent.coerceIn(0, 100)) / 100f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.creditLimitApprovedTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = strings.limitUsedPercent(utilizationPercent),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = barColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(JeebakTheme.colors.surfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val usedText = if (hideBalance) "•••• ${strings.currencySymbol}" else FinancialCalculator.formatMinorUnits(usedMinor, strings.currencySymbol)
            val limitText = if (hideBalance) "•••• ${strings.currencySymbol}" else FinancialCalculator.formatMinorUnits(limitMinor, strings.currencySymbol)
            Text(
                text = strings.limitUsedAmount(usedText),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = strings.limitCeilingAmount(limitText),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyLedgerState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    TonalCard(
        containerColor = JeebakTheme.colors.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = JeebakTheme.colors.infoContainer,
                shape = CircleShape
            ) {
                Box(
                    modifier = Modifier.size(52.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = JeebakTheme.colors.onInfoContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
