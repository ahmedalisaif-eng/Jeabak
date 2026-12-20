package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import com.example.data.preferences.UserPreferences
import com.example.domain.model.ThemeMode
import com.example.domain.model.UsageMode
import com.example.notifications.JeebakNotificationChannels
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.ext
import com.example.ui.i18n.p5
import com.example.ui.i18n.p8
import com.example.ui.i18n.p9
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.SyncUiState

@Composable
fun SettingsScreen(
    userName: String,
    userEmail: String?,
    preferences: UserPreferences,
    syncUiState: SyncUiState,
    strings: JeebakStrings,
    onToggleLanguage: () -> Unit,
    onSelectUsageMode: (UsageMode) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleHideBalances: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onOpenCreditLimits: () -> Unit = {},
    onOpenInstallments: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenPlanning: () -> Unit = {},
    onOpenStatementPreview: () -> Unit = {},
    onOpenDebtsOverview: () -> Unit = {},
    onOpenDesignSystem: () -> Unit = {},
    onSetNotificationsEnabled: (Boolean) -> Unit = {},
    onSetRemindDaysBefore: (Int) -> Unit = {},
    onSetInstallmentAlertsEnabled: (Boolean) -> Unit = {},
    onSetPromiseAlertsEnabled: (Boolean) -> Unit = {},
    onSetCreditAlertsEnabled: (Boolean) -> Unit = {},
    onOpenCloudSync: () -> Unit = {},
    onOpenSecurityBackup: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var usageMenuOpen by remember { mutableStateOf(false) }
    var themeMenuOpen by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val initials = remember(userName) {
        userName.trim()
            .split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "ج" }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = strings.settingsTitle,
            strings = strings,
            trailing = {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = strings.versionTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Firebase User Profile Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondary,
                            shape = CircleShape
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userName.ifBlank { strings.defaultUserName },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = userEmail ?: strings.usageModeLabel(preferences.usageMode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.inversePrimary
                            )
                        }
                    }
                }
            }

            // Financial Tools & Brand System Hub
            item {
                val ext = strings.ext
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = ext.toolsSectionTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TonalCard {
                        Column {
                            ToolNavRow(Icons.Rounded.AccountBalance, ext.toolDebtsOverview, ext.toolDebtsOverviewSub, onOpenDebtsOverview, "tool_debts_row")
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(Icons.Rounded.Shield, ext.toolCreditLimits, ext.toolCreditLimitsSub, onOpenCreditLimits, "tool_credit_limits_row")
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(Icons.Rounded.CalendarMonth, ext.toolInstallments, ext.toolInstallmentsSub, onOpenInstallments, "tool_installments_row")
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(Icons.Rounded.NotificationsActive, ext.toolReminders, ext.toolRemindersSub, onOpenReminders, "tool_reminders_row")
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(Icons.Rounded.Savings, ext.toolPlanning, ext.toolPlanningSub, onOpenPlanning, "tool_planning_row")
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(Icons.Rounded.Description, ext.toolStatementPreview, ext.toolStatementPreviewSub, onOpenStatementPreview, "tool_statement_row")
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(Icons.Rounded.Palette, ext.toolDesignSystem, ext.toolDesignSystemSub, onOpenDesignSystem, "tool_design_system_row")
                        }
                    }
                }
            }

            // General Preferences
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.preferencesSectionTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TonalCard {
                        Column {
                            PreferenceRow(
                                icon = Icons.Rounded.Payments,
                                title = strings.defaultCurrencyTitle,
                                trailingText = strings.currencyFullName
                            )
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Box {
                                PreferenceRow(
                                    icon = Icons.Rounded.BusinessCenter,
                                    title = strings.usageModeTitle,
                                    trailingText = strings.usageModeLabel(preferences.usageMode),
                                    onClick = { usageMenuOpen = true },
                                    modifier = Modifier.testTag("settings_usage_mode_row")
                                )
                                DropdownMenu(
                                    expanded = usageMenuOpen,
                                    onDismissRequest = { usageMenuOpen = false }
                                ) {
                                    UsageMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(strings.usageModeLabel(mode)) },
                                            onClick = {
                                                onSelectUsageMode(mode)
                                                usageMenuOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            PreferenceRow(
                                icon = Icons.Rounded.Translate,
                                title = strings.languageDirectionTitle,
                                trailingText = strings.languageDirectionValue,
                                onClick = onToggleLanguage,
                                modifier = Modifier.testTag("settings_language_row")
                            )
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Box {
                                PreferenceRow(
                                    icon = Icons.Rounded.DarkMode,
                                    title = strings.themeModeTitle,
                                    trailingText = strings.themeModeLabel(preferences.themeMode),
                                    onClick = { themeMenuOpen = true },
                                    modifier = Modifier.testTag("settings_theme_row")
                                )
                                DropdownMenu(
                                    expanded = themeMenuOpen,
                                    onDismissRequest = { themeMenuOpen = false }
                                ) {
                                    ThemeMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(strings.themeModeLabel(mode)) },
                                            onClick = {
                                                onSelectThemeMode(mode)
                                                themeMenuOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = strings.hideBalancesTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = strings.hideBalancesSubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = preferences.hideBalances,
                                    onCheckedChange = { onToggleHideBalances() },
                                    modifier = Modifier.testTag("settings_hide_balances_switch")
                                )
                            }
                        }
                    }
                }
            }

            // Notifications & Reminders Preferences (Phase 5)
            item {
                val context = LocalContext.current
                val p5 = strings.p5
                var hasPerm by remember {
                    mutableStateOf(JeebakNotificationChannels.hasNotificationPermission(context))
                }
                val permLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted -> hasPerm = granted }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = p5.settingsNotificationsTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TonalCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (hasPerm) p5.permissionGrantedLabel else p5.permissionNeededTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (hasPerm) JeebakTheme.colors.success else JeebakTheme.colors.warning,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!hasPerm) {
                                        TextButton(
                                            onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                            modifier = Modifier.testTag("settings_grant_notif_button")
                                        ) {
                                            Text(p5.grantPermissionAction)
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = p5.settingsMasterNotifications,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Switch(
                                    checked = preferences.notificationsEnabled,
                                    onCheckedChange = onSetNotificationsEnabled,
                                    modifier = Modifier.testTag("settings_notifications_master_switch")
                                )
                            }

                            if (preferences.notificationsEnabled) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${p5.settingsLeadDaysTitle}: ${p5.settingsLeadDaysValue(preferences.remindUpcomingDaysBefore)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(0, 1, 2, 3, 7).forEach { days ->
                                            FilterChip(
                                                selected = preferences.remindUpcomingDaysBefore == days,
                                                onClick = { onSetRemindDaysBefore(days) },
                                                label = { Text(if (days == 0) "0" else "${days}d") },
                                                modifier = Modifier.height(48.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                NotificationToggleRow(
                                    label = p5.settingsInstallmentAlerts,
                                    checked = preferences.installmentAlertsEnabled,
                                    onCheckedChange = onSetInstallmentAlertsEnabled
                                )
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                NotificationToggleRow(
                                    label = p5.settingsPromiseAlerts,
                                    checked = preferences.promiseAlertsEnabled,
                                    onCheckedChange = onSetPromiseAlertsEnabled
                                )
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                NotificationToggleRow(
                                    label = p5.settingsCreditAlerts,
                                    checked = preferences.creditAlertsEnabled,
                                    onCheckedChange = onSetCreditAlertsEnabled
                                )
                            }
                        }
                    }
                }
            }

            // Cloud Sync & Account
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.cloudSyncSectionTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TonalCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val syncIcon = if (syncUiState is SyncUiState.Synced) {
                                        Icons.Rounded.CloudDone
                                    } else {
                                        Icons.Rounded.CloudSync
                                    }
                                    val syncTint = when (syncUiState) {
                                        is SyncUiState.LocalOnly -> MaterialTheme.colorScheme.secondary
                                        is SyncUiState.Synced -> JeebakTheme.colors.success
                                        is SyncUiState.Syncing -> MaterialTheme.colorScheme.primary
                                        is SyncUiState.Pending -> JeebakTheme.colors.warning
                                        is SyncUiState.Failed -> MaterialTheme.colorScheme.error
                                    }
                                    Icon(
                                        imageVector = syncIcon,
                                        contentDescription = null,
                                        tint = syncTint
                                    )
                                    Column {
                                        Text(
                                            text = strings.cloudSyncTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val statusLabel = when (syncUiState) {
                                            SyncUiState.LocalOnly -> strings.p8.statusLocalOnly
                                            SyncUiState.Synced -> strings.syncStatusSynced
                                            SyncUiState.Syncing -> strings.syncStatusSyncing
                                            is SyncUiState.Pending -> strings.syncStatusPending(syncUiState.pendingCount)
                                            is SyncUiState.Failed -> strings.p8.statusFailed(syncUiState.pendingCount, syncUiState.failedCount)
                                        }
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = onSyncNow,
                                    enabled = syncUiState !is SyncUiState.Syncing && syncUiState !is SyncUiState.LocalOnly,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("settings_sync_now_button")
                                ) {
                                    Text(strings.syncNowAction, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(
                                icon = Icons.Rounded.CloudSync,
                                title = strings.p8.settingsRowTitle,
                                subtitle = strings.p8.settingsRowSubtitle,
                                onClick = onOpenCloudSync,
                                testTag = "settings_open_cloud_sync_row"
                            )
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ToolNavRow(
                                icon = Icons.Rounded.Shield,
                                title = strings.p9.settingsRowTitle,
                                subtitle = strings.p9.settingsRowSubtitle,
                                onClick = onOpenSecurityBackup,
                                testTag = "settings_open_security_backup_row"
                            )
                        }
                    }
                }
            }

            // Phase Scope Notice
            item {
                TonalCard(containerColor = JeebakTheme.colors.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.roadmapNoteTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.roadmapNoteBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Sign Out
            item {
                Button(
                    onClick = { showSignOutDialog = true },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(strings.signOutAction, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(strings.signOutConfirmTitle, style = MaterialTheme.typography.headlineSmall) },
            text = { Text(strings.signOutConfirmBody, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text(strings.signOutAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }
}

@Composable
private fun PreferenceRow(
    icon: ImageVector,
    title: String,
    trailingText: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = trailingText,
            style = MaterialTheme.typography.labelMedium,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ToolNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NotificationToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
