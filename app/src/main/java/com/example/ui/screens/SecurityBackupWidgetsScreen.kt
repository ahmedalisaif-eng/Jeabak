package com.example.ui.screens

import android.appwidget.AppWidgetProvider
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupCryptoEngine
import com.example.data.backup.JeebakBackupManager
import com.example.data.backup.ParsedBackupBundle
import com.example.data.preferences.UserPreferences
import com.example.domain.security.AppLockTimeout
import com.example.domain.security.PinSecurityPolicy
import com.example.domain.security.PinValidationResult
import com.example.security.BiometricAvailability
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.p9
import com.example.ui.theme.JeebakTheme
import com.example.widgets.CreditLimitsWidgetProvider
import com.example.widgets.DailyAllowanceWidgetProvider
import com.example.widgets.FinancialSummaryWidgetProvider
import com.example.widgets.QuickAddWidgetProvider
import com.example.widgets.UpcomingRemindersWidgetProvider
import com.example.widgets.WidgetPinHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecurityBackupWidgetsScreen(
    userId: String,
    preferences: UserPreferences,
    hasPinConfigured: Boolean,
    biometricAvailability: BiometricAvailability,
    backupManager: JeebakBackupManager,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onSavePin: (CharArray) -> Result<Unit>,
    onRemovePin: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetPrivacyModeEnabled: (Boolean) -> Unit,
    onSetLockScreenHideWidgets: (Boolean) -> Unit,
    onSetAppLockTimeout: (AppLockTimeout) -> Unit,
    onLockNow: () -> Unit,
    onBackupStatusChanged: (Long, String, Long) -> Unit,
    onRefreshWidgets: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p9 = strings.p9
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showPinDialog by remember { mutableStateOf(false) }
    var includeAttachments by remember { mutableStateOf(true) }
    var pendingBackupPassphrase by remember { mutableStateOf<CharArray?>(null) }
    var showBackupPassphraseDialog by remember { mutableStateOf(false) }
    var showRestorePassphraseDialog by remember { mutableStateOf(false) }
    var pendingRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestoreBundle by remember { mutableStateOf<ParsedBackupBundle?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    val dateFormatter = remember(strings.isArabic) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", if (strings.isArabic) Locale("ar") else Locale.US)
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pass = pendingBackupPassphrase
        pendingBackupPassphrase = null
        if (uri == null) {
            pass?.fill('\u0000')
            return@rememberLauncherForActivityResult
        }
        isWorking = true
        scope.launch {
            val res = backupManager.writeBackupToSafUri(
                destinationUri = uri,
                userId = userId,
                preferences = preferences,
                passphrase = pass,
                includeAttachments = includeAttachments
            )
            pass?.fill('\u0000')
            isWorking = false
            res.fold(
                onSuccess = { writeRes ->
                    val now = System.currentTimeMillis()
                    onBackupStatusChanged(now, "SUCCESS", writeRes.fileSizeBytes)
                    onNotify(p9.backupSuccessFeedback)
                },
                onFailure = { err ->
                    onBackupStatusChanged(System.currentTimeMillis(), "FAILED", 0L)
                    onNotify(p9.backupErrorPrefix(err.message ?: "Error"))
                }
            )
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isWorking = true
        scope.launch {
            val readRes = backupManager.readBytesFromSafUri(uri)
            isWorking = false
            readRes.fold(
                onSuccess = { bytes ->
                    if (BackupCryptoEngine.isEncryptedBackup(bytes)) {
                        pendingRestoreBytes = bytes
                        showRestorePassphraseDialog = true
                    } else {
                        isWorking = true
                        val parsed = backupManager.inspectAndValidateBackup(bytes, null)
                        isWorking = false
                        parsed.fold(
                            onSuccess = { bundle -> pendingRestoreBundle = bundle },
                            onFailure = { err -> onNotify(p9.backupErrorPrefix(err.message ?: "Invalid file")) }
                        )
                    }
                },
                onFailure = { err ->
                    onNotify(p9.backupErrorPrefix(err.message ?: "Read failed"))
                }
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = p9.screenTitle,
            subtitle = p9.screenSubtitle,
            strings = strings,
            onBack = onBack
        )

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(p9.tabSecurity) },
                modifier = Modifier.testTag("security_tab_security")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(p9.tabBackup) },
                modifier = Modifier.testTag("security_tab_backup")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(p9.tabWidgets) },
                modifier = Modifier.testTag("security_tab_widgets")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item(key = "sec_pin_card") {
                        TonalCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Pin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p9.pinLockTitle, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = if (hasPinConfigured) p9.pinLockSubtitleOn else p9.pinLockSubtitleOff,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { showPinDialog = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("security_set_pin_button")
                                    ) {
                                        Text(if (hasPinConfigured) p9.changePinAction else p9.setPinAction)
                                    }
                                    if (hasPinConfigured) {
                                        OutlinedButton(
                                            onClick = {
                                                onRemovePin()
                                                onNotify(p9.pinRemovedFeedback)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("security_remove_pin_button")
                                        ) {
                                            Text(p9.removePinAction)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "sec_controls_card") {
                        TonalCard {
                            Column {
                                SecuritySwitchRow(
                                    icon = Icons.Rounded.Fingerprint,
                                    title = p9.biometricTitle,
                                    subtitle = when (biometricAvailability) {
                                        BiometricAvailability.AVAILABLE -> p9.biometricSubtitleAvailable
                                        BiometricAvailability.NOT_ENROLLED -> p9.biometricSubtitleNotEnrolled
                                        BiometricAvailability.UNAVAILABLE -> p9.biometricSubtitleUnavailable
                                    },
                                    checked = preferences.biometricEnabled,
                                    enabled = biometricAvailability == BiometricAvailability.AVAILABLE,
                                    onCheckedChange = onSetBiometricEnabled,
                                    testTag = "security_biometric_switch"
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SecuritySwitchRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = p9.privacyModeTitle,
                                    subtitle = p9.privacyModeSubtitle,
                                    checked = preferences.privacyModeEnabled,
                                    enabled = true,
                                    onCheckedChange = onSetPrivacyModeEnabled,
                                    testTag = "security_privacy_mode_switch"
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(p9.autoLockTitle, style = MaterialTheme.typography.titleSmall)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AppLockTimeout.entries.forEach { t ->
                                            FilterChip(
                                                selected = preferences.appLockTimeout == t,
                                                onClick = { onSetAppLockTimeout(t) },
                                                label = { Text(p9.timeoutLabel(t)) },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("timeout_chip_${t.name}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasPinConfigured || preferences.biometricEnabled) {
                        item(key = "sec_lock_now") {
                            OutlinedButton(
                                onClick = onLockNow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("security_lock_now_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(p9.lockNowButton)
                            }
                        }
                    }

                    item(key = "sec_notice") {
                        TonalCard(containerColor = JeebakTheme.colors.surfaceContainerLow) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = p9.secureStorageNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "backup_status_card") {
                        TonalCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text(p9.backupStatusTitle, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Surface(
                                        color = when (preferences.lastBackupStatus) {
                                            "SUCCESS", "RESTORED" -> JeebakTheme.colors.successContainer
                                            "FAILED" -> MaterialTheme.colorScheme.errorContainer
                                            else -> MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = p9.backupStatusBadge(preferences.lastBackupStatus),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                val formattedSize = formatBytes(preferences.lastBackupSizeBytes)
                                Text(
                                    text = if (preferences.lastBackupAtMillis > 0L) {
                                        p9.backupLastAtLabel(dateFormatter.format(Date(preferences.lastBackupAtMillis)), formattedSize)
                                    } else {
                                        p9.backupNeverLabel
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item(key = "backup_actions_card") {
                        TonalCard {
                            Column {
                                SecuritySwitchRow(
                                    icon = Icons.Rounded.Backup,
                                    title = p9.includeAttachmentsTitle,
                                    subtitle = p9.includeAttachmentsSubtitle,
                                    checked = includeAttachments,
                                    enabled = !isWorking,
                                    onCheckedChange = { includeAttachments = it },
                                    testTag = "backup_include_attachments_switch"
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { showBackupPassphraseDialog = true },
                                        enabled = !isWorking,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("backup_create_button")
                                    ) {
                                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text(p9.createBackupButton)
                                    }
                                    OutlinedButton(
                                        onClick = { openBackupLauncher.launch(arrayOf("*/*")) },
                                        enabled = !isWorking,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("backup_restore_button")
                                    ) {
                                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text(p9.restoreBackupButton)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "backup_notice") {
                        TonalCard(containerColor = JeebakTheme.colors.surfaceContainerLow) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(p9.encryptionNoteTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = p9.encryptionNoteBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                2 -> {
                    item(key = "widget_privacy_card") {
                        TonalCard {
                            Column {
                                SecuritySwitchRow(
                                    icon = Icons.Rounded.Shield,
                                    title = p9.widgetPrivacyTitle,
                                    subtitle = p9.widgetPrivacySubtitle,
                                    checked = preferences.lockScreenHideWidgets,
                                    enabled = true,
                                    onCheckedChange = onSetLockScreenHideWidgets,
                                    testTag = "widget_lockscreen_privacy_switch"
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onRefreshWidgets()
                                            onNotify(p9.widgetsRefreshedFeedback)
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("widgets_refresh_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(p9.refreshWidgetsButton)
                                    }
                                }
                            }
                        }
                    }

                    val widgetCards = listOf(
                        WidgetInfoRow(Icons.Rounded.AccountBalanceWallet, p9.widgetSummaryTitle, p9.widgetSummaryDesc, FinancialSummaryWidgetProvider::class.java, "pin_widget_summary"),
                        WidgetInfoRow(Icons.Rounded.NotificationsActive, p9.widgetRemindersTitle, p9.widgetRemindersDesc, UpcomingRemindersWidgetProvider::class.java, "pin_widget_reminders"),
                        WidgetInfoRow(Icons.Rounded.AddCircleOutline, p9.widgetQuickAddTitle, p9.widgetQuickAddDesc, QuickAddWidgetProvider::class.java, "pin_widget_quick_add"),
                        WidgetInfoRow(Icons.Rounded.Shield, p9.widgetCreditTitle, p9.widgetCreditDesc, CreditLimitsWidgetProvider::class.java, "pin_widget_credit"),
                        WidgetInfoRow(Icons.Rounded.CalendarToday, p9.widgetAllowanceTitle, p9.widgetAllowanceDesc, DailyAllowanceWidgetProvider::class.java, "pin_widget_allowance")
                    )

                    items(widgetCards.size, key = { widgetCards[it].testTag }) { idx ->
                        val item = widgetCards[idx]
                        TonalCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val ok = WidgetPinHelper.requestPin(context, item.providerClass)
                                        if (!ok) onNotify(p9.pinWidgetUnsupportedFeedback)
                                    },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag(item.testTag)
                                ) {
                                    Text(p9.pinWidgetButton, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(p9.pinDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                        label = { Text(p9.pinNewLabel) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("pin_dialog_new_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text(p9.pinConfirmLabel) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("pin_dialog_confirm_input")
                    )
                    if (errMsg != null) {
                        Text(errMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (val v = PinSecurityPolicy.validateNewPin(newPin)) {
                            is PinValidationResult.Invalid -> errMsg = p9.pinValidationMessage(v.error)
                            PinValidationResult.Valid -> {
                                if (newPin != confirmPin) {
                                    errMsg = p9.pinMismatchError
                                } else {
                                    val saved = onSavePin(newPin.toCharArray())
                                    newPin = ""
                                    confirmPin = ""
                                    saved.fold(
                                        onSuccess = {
                                            showPinDialog = false
                                            onNotify(p9.pinSavedFeedback)
                                        },
                                        onFailure = { e -> errMsg = e.message }
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("pin_dialog_save_button")
                ) {
                    Text(p9.saveLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(p9.cancelLabel) }
            }
        )
    }

    if (showBackupPassphraseDialog) {
        var passphrase by remember { mutableStateOf("") }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showBackupPassphraseDialog = false },
            title = { Text(p9.backupPassphraseTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p9.backupPassphraseBody, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(p9.backupPassphraseLabel) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_input")
                    )
                    Text(
                        text = p9.backupPassphraseOptionalHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (errMsg != null) {
                        Text(errMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (passphrase.length < BackupCryptoEngine.MIN_PASSPHRASE_LENGTH) {
                            errMsg = p9.backupPassphraseTooShort
                        } else {
                            pendingBackupPassphrase = passphrase.toCharArray()
                            passphrase = ""
                            showBackupPassphraseDialog = false
                            val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            createBackupLauncher.launch("jeebak_backup_$ts.jeebak")
                        }
                    },
                    modifier = Modifier.testTag("backup_passphrase_continue_button")
                ) {
                    Text(p9.continueLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupPassphraseDialog = false }) { Text(p9.cancelLabel) }
            }
        )
    }

    if (showRestorePassphraseDialog && pendingRestoreBytes != null) {
        var passphrase by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showRestorePassphraseDialog = false
                pendingRestoreBytes = null
            },
            title = { Text(p9.restorePassphraseTitle) },
            text = {
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(p9.backupPassphraseLabel) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("restore_passphrase_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val bytes = pendingRestoreBytes ?: return@TextButton
                        val passChars = passphrase.toCharArray()
                        passphrase = ""
                        showRestorePassphraseDialog = false
                        pendingRestoreBytes = null
                        isWorking = true
                        scope.launch {
                            val parsed = backupManager.inspectAndValidateBackup(bytes, passChars)
                            passChars.fill('\u0000')
                            isWorking = false
                            parsed.fold(
                                onSuccess = { bundle -> pendingRestoreBundle = bundle },
                                onFailure = { err -> onNotify(p9.backupErrorPrefix(err.message ?: "Decryption failed")) }
                            )
                        }
                    },
                    modifier = Modifier.testTag("restore_passphrase_submit_button")
                ) {
                    Text(p9.continueLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestorePassphraseDialog = false
                    pendingRestoreBytes = null
                }) { Text(p9.cancelLabel) }
            }
        )
    }

    pendingRestoreBundle?.let { bundle ->
        val preview = bundle.preview
        AlertDialog(
            onDismissRequest = { pendingRestoreBundle = null },
            title = { Text(p9.restoreConfirmTitle) },
            text = {
                Text(
                    p9.restoreConfirmBody(
                        preview.ledgerCount,
                        preview.personCount,
                        preview.debtCount,
                        preview.transactionCount,
                        preview.attachmentCount,
                        preview.wasEncrypted
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestoreBundle = null
                        isWorking = true
                        scope.launch {
                            val restored = backupManager.restoreFromBackup(bundle, userId, restoreSettings = true)
                            isWorking = false
                            restored.fold(
                                onSuccess = {
                                    onBackupStatusChanged(System.currentTimeMillis(), "RESTORED", preferences.lastBackupSizeBytes)
                                    onRefreshWidgets()
                                    onNotify(p9.restoreSuccessFeedback)
                                },
                                onFailure = { err ->
                                    onNotify(p9.backupErrorPrefix(err.message ?: "Restore failed"))
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("restore_confirm_overwrite_button")
                ) {
                    Text(p9.restoreOverwriteAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreBundle = null }) { Text(p9.cancelLabel) }
            }
        )
    }
}

private data class WidgetInfoRow(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val providerClass: Class<out AppWidgetProvider>,
    val testTag: String
)

@Composable
private fun SecuritySwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024L
    if (kb < 1024L) return "${kb.coerceAtLeast(1L)} KB"
    val mbWhole = kb / 1024L
    val mbTenths = ((kb % 1024L) * 10L) / 1024L
    return "$mbWhole.$mbTenths MB"
}
