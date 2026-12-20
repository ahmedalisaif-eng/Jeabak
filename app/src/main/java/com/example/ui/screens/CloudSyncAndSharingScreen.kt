package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.example.data.preferences.UserPreferences
import com.example.domain.sync.SharedAuditEntry
import com.example.domain.sync.SharedLedgerMember
import com.example.domain.sync.SharedLedgerRole
import com.example.domain.sync.SharedLedgerSummary
import com.example.domain.sync.SharedMemberStatus
import com.example.domain.sync.SyncConflictRecord
import com.example.domain.sync.SyncQueueItem
import com.example.domain.sync.SyncQueueStatus
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.p8
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.SyncUiState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudSyncAndSharingScreen(
    isSignedInWithGoogle: Boolean,
    userName: String,
    userEmail: String?,
    preferences: UserPreferences,
    syncUiState: SyncUiState,
    queueItems: List<SyncQueueItem>,
    conflicts: List<SyncConflictRecord>,
    sharedLedgers: List<SharedLedgerSummary>,
    selectedLedgerMembers: List<SharedLedgerMember>,
    selectedLedgerAudit: List<SharedAuditEntry>,
    strings: JeebakStrings,
    onBack: () -> Unit,
    onConnectGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onToggleCloudSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRetryFailed: () -> Unit,
    onToggleSharedLedgers: (Boolean) -> Unit,
    onCreateSharedLedger: (name: String, currencyCode: String) -> Unit,
    onSelectSharedLedger: (SharedLedgerSummary) -> Unit,
    onInviteMember: (ledgerId: String, ownerUserId: String, email: String, role: SharedLedgerRole) -> Unit,
    onRevokeMember: (ledgerId: String, memberUid: String) -> Unit,
    onToggleAiConsent: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    authBusy: Boolean = false,
    authErrorMessage: String? = null,
    onDismissAuthError: () -> Unit = {}
) {
    val p8 = strings.p8
    var showCreateLedgerDialog by remember { mutableStateOf(false) }
    var inviteTargetLedger by remember { mutableStateOf<SharedLedgerSummary?>(null) }
    var activeSharedLedgerId by remember { mutableStateOf<String?>(null) }
    val dateFmt = remember(strings.isArabic) {
        DateFormat.getDateTimeInstance(
            DateFormat.SHORT,
            DateFormat.SHORT,
            if (strings.isArabic) Locale("ar") else Locale.ENGLISH
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = p8.screenTitle,
            subtitle = p8.screenSubtitle,
            strings = strings,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // A. Google Auth & Session / Local-Only Mode
            item {
                TonalCard(modifier = Modifier.testTag("cloud_auth_card")) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isSignedInWithGoogle) Icons.Rounded.AccountCircle else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (isSignedInWithGoogle) JeebakTheme.colors.success else MaterialTheme.colorScheme.secondary
                            )
                            Text(p8.authSectionTitle, style = MaterialTheme.typography.headlineSmall)
                        }

                        if (isSignedInWithGoogle) {
                            Text(
                                text = "${p8.signedInLabel}: ${userName.ifBlank { userEmail ?: "" }}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (!userEmail.isNullOrBlank()) {
                                Text(
                                    text = userEmail,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onSyncNow,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(p8.reconnectSessionButton)
                                }
                                TextButton(
                                    onClick = onSignOut,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(strings.signOutAction, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        } else {
                            JeebakInfoBanner(
                                text = p8.localOnlyModeBody,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (!authErrorMessage.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.medium,
                                    onClick = onDismissAuthError,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cloud_auth_error_banner")
                                ) {
                                    Text(
                                        text = authErrorMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                            Button(
                                onClick = onConnectGoogle,
                                enabled = !authBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("cloud_connect_google_button")
                            ) {
                                if (authBusy) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Text(strings.authLoadingLabel)
                                } else {
                                    Text(p8.connectGoogleButton)
                                }
                            }
                        }
                    }
                }
            }

            // B. Room <-> Firestore Queued Sync Status
            item {
                TonalCard(modifier = Modifier.testTag("cloud_sync_queue_card")) {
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val icon = when (syncUiState) {
                                    SyncUiState.LocalOnly -> Icons.Rounded.CloudOff
                                    SyncUiState.Synced -> Icons.Rounded.CloudDone
                                    SyncUiState.Syncing -> Icons.Rounded.CloudSync
                                    is SyncUiState.Pending -> Icons.Rounded.CloudSync
                                    is SyncUiState.Failed -> Icons.Rounded.ErrorOutline
                                }
                                val tint = when (syncUiState) {
                                    SyncUiState.Synced -> JeebakTheme.colors.success
                                    is SyncUiState.Failed -> MaterialTheme.colorScheme.error
                                    is SyncUiState.Pending -> JeebakTheme.colors.warning
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Icon(icon, contentDescription = null, tint = tint)
                                Column {
                                    Text(p8.syncSectionTitle, style = MaterialTheme.typography.titleMedium)
                                    val statusText = when (syncUiState) {
                                        SyncUiState.LocalOnly -> p8.statusLocalOnly
                                        SyncUiState.Synced -> p8.statusSynced
                                        SyncUiState.Syncing -> p8.statusSyncing
                                        is SyncUiState.Pending -> p8.statusPending(syncUiState.pendingCount)
                                        is SyncUiState.Failed -> p8.statusFailed(syncUiState.pendingCount, syncUiState.failedCount)
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint
                                    )
                                }
                            }
                            if (isSignedInWithGoogle) {
                                Switch(
                                    checked = preferences.cloudSyncEnabled,
                                    onCheckedChange = onToggleCloudSync,
                                    modifier = Modifier.testTag("cloud_sync_enable_switch")
                                )
                            }
                        }

                        val lastSyncLabel = if (preferences.lastSyncedAtMillis > 0L) {
                            p8.lastSyncedAt(dateFmt.format(Date(preferences.lastSyncedAtMillis)))
                        } else {
                            p8.lastSyncedNever
                        }
                        Text(
                            text = lastSyncLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (syncUiState is SyncUiState.Failed && !syncUiState.errorMessage.isNullOrBlank()) {
                            JeebakInfoBanner(
                                text = syncUiState.errorMessage,
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }

                        if (isSignedInWithGoogle && preferences.cloudSyncEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onSyncNow,
                                    enabled = syncUiState !is SyncUiState.Syncing,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("cloud_sync_now_button")
                                ) {
                                    Text(p8.syncNowButton)
                                }
                                if (queueItems.any { it.status == SyncQueueStatus.FAILED }) {
                                    OutlinedButton(
                                        onClick = onRetryFailed,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("cloud_retry_failed_button")
                                    ) {
                                        Text(p8.retryFailedButton)
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(p8.queueSummaryTitle, style = MaterialTheme.typography.labelLarge)
                        if (queueItems.isEmpty()) {
                            Text(
                                text = p8.queueEmptyLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            queueItems.take(8).forEach { q ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${q.entityType.name} • ${q.operation.name} (${q.entityId.take(10)})",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        q.lastError?.let { err ->
                                            Text(
                                                text = err,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    Surface(
                                        color = if (q.status == SyncQueueStatus.FAILED) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${q.status.name} #${q.attempts}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // E. Conflict Resolution Log
            item {
                TonalCard(modifier = Modifier.testTag("cloud_conflicts_card")) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.SyncProblem, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text(p8.conflictsTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        if (conflicts.isEmpty()) {
                            Text(
                                text = p8.noConflictsLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            conflicts.take(6).forEach { c ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${c.entityType.name} ${c.entityId.take(10)} — ${p8.resolutionLabel(c.resolution)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "L: ${c.localSummary} | R: ${c.remoteSummary}",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // C. Optional Shared Ledgers (OFF by default)
            item {
                TonalCard(modifier = Modifier.testTag("cloud_shared_ledgers_card")) {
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(p8.sharedSectionTitle, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = p8.sharedToggleSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = preferences.sharedLedgersEnabled,
                                onCheckedChange = onToggleSharedLedgers,
                                enabled = isSignedInWithGoogle,
                                modifier = Modifier.testTag("shared_ledgers_toggle_switch")
                            )
                        }

                        if (!isSignedInWithGoogle) {
                            JeebakInfoBanner(
                                text = p8.sharedRequiresGoogleNotice,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (preferences.sharedLedgersEnabled) {
                            Button(
                                onClick = { showCreateLedgerDialog = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("create_shared_ledger_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(p8.createSharedLedgerButton)
                            }

                            if (sharedLedgers.isEmpty()) {
                                Text(
                                    text = p8.noSharedLedgersLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                sharedLedgers.forEach { ledger ->
                                    val isExpanded = activeSharedLedgerId == ledger.id
                                    Surface(
                                        onClick = {
                                            activeSharedLedgerId = if (isExpanded) null else ledger.id
                                            if (!isExpanded) onSelectSharedLedger(ledger)
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(ledger.name, style = MaterialTheme.typography.titleSmall)
                                                    Text(
                                                        text = "${ledger.currencyCode} • ${ledger.memberUids.size} members",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { inviteTargetLedger = ledger },
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(4.dp))
                                                    Text(p8.inviteMemberButton, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            if (isExpanded) {
                                                selectedLedgerMembers.filter { it.ledgerId == ledger.id }.forEach { member ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = "${member.displayName.ifBlank { member.memberEmail }} (${p8.roleLabel(member.role)})",
                                                                style = MaterialTheme.typography.bodySmall
                                                            )
                                                            if (member.status == SharedMemberStatus.REVOKED) {
                                                                Text(p8.revokedBadge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                                            }
                                                        }
                                                        if (member.role != SharedLedgerRole.OWNER && member.status == SharedMemberStatus.ACTIVE) {
                                                            TextButton(onClick = { onRevokeMember(ledger.id, member.memberUserId) }) {
                                                                Text(p8.revokeButton, color = MaterialTheme.colorScheme.error)
                                                            }
                                                        }
                                                    }
                                                }
                                                val logs = selectedLedgerAudit.filter { it.ledgerId == ledger.id }
                                                if (logs.isNotEmpty()) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Text(p8.auditLogTitle, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                    }
                                                    logs.take(5).forEach { log ->
                                                        Text(
                                                            text = "• ${log.action}: ${log.summary}",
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
                    }
                }
            }

            // F & G. Privacy & Free-Tier Cost Control
            item {
                TonalCard(modifier = Modifier.testTag("cloud_privacy_cost_card")) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(p8.privacySectionTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(p8.attachmentsLocalOnlyNote, style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p8.aiConsentTitle, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = p8.aiConsentSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.aiDataConsentGranted,
                                onCheckedChange = onToggleAiConsent,
                                modifier = Modifier.testTag("ai_consent_switch")
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Savings, contentDescription = null, tint = JeebakTheme.colors.success, modifier = Modifier.size(18.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(p8.freeTierCostTitle, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = p8.freeTierCostBody,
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

    if (showCreateLedgerDialog) {
        var name by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(preferences.currencyCode) }
        AlertDialog(
            onDismissRequest = { showCreateLedgerDialog = false },
            title = { Text(p8.createSharedLedgerButton) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(p8.ledgerNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SAR", "USD", "AED", "EGP").forEach { code ->
                            FilterChip(
                                selected = currency == code,
                                onClick = { currency = code },
                                label = { Text(code) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateSharedLedger(name.trim(), currency)
                            showCreateLedgerDialog = false
                        }
                    }
                ) { Text(p8.saveLabel) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateLedgerDialog = false }) { Text(p8.cancelLabel) }
            }
        )
    }

    inviteTargetLedger?.let { ledger ->
        var email by remember { mutableStateOf("") }
        var selectedRole by remember { mutableStateOf(SharedLedgerRole.VIEWER) }
        AlertDialog(
            onDismissRequest = { inviteTargetLedger = null },
            title = { Text(p8.inviteMemberButton) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(p8.inviteEmailLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SharedLedgerRole.invitableRoles.forEach { role ->
                            FilterChip(
                                selected = selectedRole == role,
                                onClick = { selectedRole = role },
                                label = { Text(p8.roleLabel(role)) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (email.contains("@")) {
                            onInviteMember(ledger.id, ledger.ownerUserId, email.trim(), selectedRole)
                            inviteTargetLedger = null
                        }
                    }
                ) { Text(p8.saveLabel) }
            },
            dismissButton = {
                TextButton(onClick = { inviteTargetLedger = null }) { Text(p8.cancelLabel) }
            }
        )
    }
}
