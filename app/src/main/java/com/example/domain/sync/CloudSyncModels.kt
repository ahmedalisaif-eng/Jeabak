package com.example.domain.sync

import com.example.domain.model.DebtItem
import com.example.domain.model.PersonItem
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import java.util.UUID

/**
 * Shared ledger RBAC roles.
 * Shared ledgers are strictly OFF by default until explicitly enabled by the user.
 */
enum class SharedLedgerRole(val level: Int) {
    OWNER(4),
    MANAGER(3),
    EDITOR(2),
    VIEWER(1);

    fun canRead(): Boolean = true
    fun canEditRecords(): Boolean = this == OWNER || this == MANAGER || this == EDITOR
    fun canReverseTransaction(): Boolean = this == OWNER || this == MANAGER
    fun canManageMembers(): Boolean = this == OWNER || this == MANAGER
    fun canChangeMemberRole(targetRole: SharedLedgerRole): Boolean = when (this) {
        OWNER -> targetRole != OWNER
        MANAGER -> targetRole == EDITOR || targetRole == VIEWER
        else -> false
    }
    fun canDeleteOrArchiveLedger(): Boolean = this == OWNER

    companion object {
        fun fromRaw(raw: String?): SharedLedgerRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VIEWER

        /** Roles that may be granted via invite (never OWNER to prevent takeover). */
        val invitableRoles: List<SharedLedgerRole> = listOf(MANAGER, EDITOR, VIEWER)
    }
}

enum class SharedMemberStatus {
    ACTIVE, INVITED, REVOKED;

    companion object {
        fun fromRaw(raw: String?): SharedMemberStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REVOKED
    }
}

enum class SharedInviteStatus {
    PENDING, ACCEPTED, REVOKED;

    companion object {
        fun fromRaw(raw: String?): SharedInviteStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REVOKED
    }
}

enum class SyncEntityType {
    PERSON, DEBT, TRANSACTION, USER_PROFILE;

    companion object {
        fun fromRaw(raw: String?): SyncEntityType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TRANSACTION
    }
}

enum class SyncOperation {
    CREATE, UPDATE, REVERSE, UPSERT_PROFILE;

    companion object {
        fun fromRaw(raw: String?): SyncOperation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UPDATE
    }
}

enum class SyncQueueStatus {
    PENDING, IN_FLIGHT, SYNCED, FAILED, CONFLICT;

    companion object {
        fun fromRaw(raw: String?): SyncQueueStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class ConflictResolution {
    PENDING, LOCAL_WON, REMOTE_WON, MERGED_IMMUTABLE, DUPLICATE_IGNORED;

    companion object {
        fun fromRaw(raw: String?): ConflictResolution =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

/**
 * Privacy & free-tier cost guardrails for JEEBAK Phase 8.
 */
object CloudPrivacyPolicy {
    const val LOCAL_ONLY_USER_ID = "local_device_owner"
    const val LOCAL_ONLY_DISPLAY_NAME = "Local Ledger"

    /** Private attachments are strictly local-only and NEVER auto-uploaded. */
    const val AUTO_UPLOAD_ATTACHMENTS_ALLOWED = false

    /** Shared ledgers are strictly OFF by default until explicitly enabled. */
    const val DEFAULT_SHARED_LEDGERS_ENABLED = false

    /** Financial records are never sent to Gemini/external AI without explicit user consent. */
    const val DEFAULT_AI_DATA_CONSENT = false

    /** Bounded per-sync-tick batch size to stay well within Spark/free-tier quotas. */
    const val MAX_OPS_PER_SYNC_BATCH = 25

    /** Hard cap on shared ledger member UIDs for rule-side cost-free list evaluation. */
    const val MAX_SHARED_MEMBERS = 20
}

object SyncRetryPolicy {
    const val MAX_ATTEMPTS = 5
    private val BACKOFF_MILLIS = longArrayOf(
        5_000L,      // 5s
        15_000L,     // 15s
        45_000L,     // 45s
        120_000L,    // 2m
        300_000L     // 5m
    )

    fun nextRetryDelayMillis(attemptsAfterFailure: Int): Long {
        val idx = (attemptsAfterFailure - 1).coerceIn(0, BACKOFF_MILLIS.lastIndex)
        return BACKOFF_MILLIS[idx]
    }

    fun shouldGiveUp(attemptsAfterFailure: Int): Boolean =
        attemptsAfterFailure >= MAX_ATTEMPTS

    fun stableDedupeKey(
        userId: String,
        entityType: SyncEntityType,
        entityId: String,
        operation: SyncOperation,
        versionToken: Long
    ): String = "${userId}:${entityType.name}:${entityId}:${operation.name}:${versionToken}"
}

data class SyncQueueItem(
    val id: String,
    val userId: String,
    val ledgerId: String?,
    val entityType: SyncEntityType,
    val entityId: String,
    val operation: SyncOperation,
    val dedupeKey: String,
    val status: SyncQueueStatus,
    val attempts: Int,
    val maxAttempts: Int,
    val nextRetryAtMillis: Long,
    val lastError: String?,
    val originDeviceId: String,
    val createdByUserId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class SyncConflictRecord(
    val id: String,
    val userId: String,
    val entityType: SyncEntityType,
    val entityId: String,
    val localSummary: String,
    val remoteSummary: String,
    val localUpdatedAtMillis: Long,
    val remoteUpdatedAtMillis: Long,
    val originUserId: String,
    val resolution: ConflictResolution,
    val detectedAtMillis: Long,
    val resolvedAtMillis: Long?
)

data class SharedLedgerSummary(
    val id: String,
    val ownerUserId: String,
    val name: String,
    val currencyCode: String,
    val memberUids: List<String>,
    val roles: Map<String, SharedLedgerRole>,
    val archived: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun roleFor(uid: String): SharedLedgerRole? =
        if (uid == ownerUserId) SharedLedgerRole.OWNER else roles[uid]
}

data class SharedLedgerMember(
    val id: String,
    val ledgerId: String,
    val ownerUserId: String,
    val memberUserId: String,
    val memberEmail: String,
    val displayName: String,
    val role: SharedLedgerRole,
    val status: SharedMemberStatus,
    val invitedByUserId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val revokedAtMillis: Long? = null
)

data class SharedLedgerInvite(
    val id: String,
    val ledgerId: String,
    val ownerUserId: String,
    val inviteEmail: String,
    val role: SharedLedgerRole,
    val status: SharedInviteStatus,
    val invitedByUserId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class SharedAuditEntry(
    val id: String,
    val ledgerId: String,
    val actorUserId: String,
    val action: String,
    val targetId: String,
    val summary: String,
    val createdAtMillis: Long
)

data class ConflictResolutionOutcome<T>(
    val winner: T,
    val resolution: ConflictResolution,
    val conflictRecord: SyncConflictRecord? = null,
    val shouldPushWinnerToCloud: Boolean = false
)

/**
 * Deterministic, pure-Kotlin conflict resolution engine.
 * Invariants:
 * - Financial transactions are immutable: amount, type, debtId, personId, referenceCode, and creator never change.
 * - Transaction reversals are strictly monotonic (false -> true only).
 * - Duplicate transaction IDs are idempotently reconciled without double counting.
 * - Person & Debt merges preserve original createdAtMillis and creator userId.
 */
object ConflictResolutionEngine {

    fun resolveTransaction(
        local: TransactionItem,
        remote: TransactionItem,
        nowMillis: Long = System.currentTimeMillis()
    ): ConflictResolutionOutcome<TransactionItem> {
        require(local.id == remote.id) { "Cannot reconcile transactions with different IDs." }

        val coreIdentical = local.userId == remote.userId &&
            local.personId == remote.personId &&
            local.debtId == remote.debtId &&
            local.type == remote.type &&
            local.amountMinor == remote.amountMinor &&
            local.referenceCode == remote.referenceCode

        // Monotonic reversal: once reversed on either side, stays reversed.
        val mergedReversed = local.reversed || remote.reversed
        val preservedCreated = minOf(local.createdAtMillis, remote.createdAtMillis)
        val mergedNotes = when {
            local.notes == remote.notes -> local.notes
            local.reversed && !remote.reversed -> local.notes ?: remote.notes
            remote.reversed && !local.reversed -> remote.notes ?: local.notes
            else -> if (local.updatedAtMillis >= remote.updatedAtMillis) local.notes ?: remote.notes else remote.notes ?: local.notes
        }

        val winner = remote.copy(
            userId = local.userId,
            personId = local.personId,
            debtId = local.debtId,
            type = local.type,
            amountMinor = local.amountMinor,
            paymentMethod = local.paymentMethod,
            referenceCode = local.referenceCode,
            balanceAfterMinor = if (coreIdentical) local.balanceAfterMinor else local.balanceAfterMinor,
            occurredAtMillis = local.occurredAtMillis,
            reversed = mergedReversed,
            notes = mergedNotes,
            createdAtMillis = preservedCreated,
            updatedAtMillis = maxOf(local.updatedAtMillis, remote.updatedAtMillis),
            syncStatus = if (local.reversed && !remote.reversed) SyncStatus.PENDING else SyncStatus.SYNCED
        )

        val conflict = if (!coreIdentical || (local.reversed != remote.reversed)) {
            SyncConflictRecord(
                id = "cnf_${UUID.randomUUID().toString().take(12)}",
                userId = local.userId,
                entityType = SyncEntityType.TRANSACTION,
                entityId = local.id,
                localSummary = "ref=${local.referenceCode}, amt=${local.amountMinor}, rev=${local.reversed}",
                remoteSummary = "ref=${remote.referenceCode}, amt=${remote.amountMinor}, rev=${remote.reversed}",
                localUpdatedAtMillis = local.updatedAtMillis,
                remoteUpdatedAtMillis = remote.updatedAtMillis,
                originUserId = local.userId,
                resolution = if (coreIdentical) ConflictResolution.MERGED_IMMUTABLE else ConflictResolution.LOCAL_WON,
                detectedAtMillis = nowMillis,
                resolvedAtMillis = nowMillis
            )
        } else null

        val resolution = when {
            !coreIdentical -> ConflictResolution.LOCAL_WON
            local.reversed != remote.reversed -> ConflictResolution.MERGED_IMMUTABLE
            else -> ConflictResolution.DUPLICATE_IGNORED
        }

        return ConflictResolutionOutcome(
            winner = winner,
            resolution = resolution,
            conflictRecord = conflict,
            shouldPushWinnerToCloud = local.reversed && !remote.reversed
        )
    }

    fun resolvePerson(
        local: PersonItem,
        remote: PersonItem,
        nowMillis: Long = System.currentTimeMillis()
    ): ConflictResolutionOutcome<PersonItem> {
        require(local.id == remote.id) { "Cannot reconcile people with different IDs." }
        val preservedCreated = minOf(local.createdAtMillis, remote.createdAtMillis)
        val sameContent = local.name == remote.name &&
            local.phone == remote.phone &&
            local.relationshipType == remote.relationshipType &&
            local.creditLimitMinor == remote.creditLimitMinor &&
            local.archived == remote.archived &&
            local.notes == remote.notes

        if (sameContent) {
            return ConflictResolutionOutcome(
                winner = local.copy(createdAtMillis = preservedCreated, syncStatus = SyncStatus.SYNCED),
                resolution = ConflictResolution.DUPLICATE_IGNORED
            )
        }

        val localWins = local.updatedAtMillis > remote.updatedAtMillis ||
            (local.updatedAtMillis == remote.updatedAtMillis && local.archived && !remote.archived)

        val winner = if (localWins) {
            local.copy(userId = local.userId, createdAtMillis = preservedCreated, syncStatus = SyncStatus.PENDING)
        } else {
            remote.copy(
                userId = local.userId,
                ledgerId = local.ledgerId,
                currencyCode = local.currencyCode,
                createdAtMillis = preservedCreated,
                syncStatus = SyncStatus.SYNCED
            )
        }

        val resolution = if (localWins) ConflictResolution.LOCAL_WON else ConflictResolution.REMOTE_WON
        return ConflictResolutionOutcome(
            winner = winner,
            resolution = resolution,
            conflictRecord = SyncConflictRecord(
                id = "cnf_${UUID.randomUUID().toString().take(12)}",
                userId = local.userId,
                entityType = SyncEntityType.PERSON,
                entityId = local.id,
                localSummary = "${local.name} (archived=${local.archived})",
                remoteSummary = "${remote.name} (archived=${remote.archived})",
                localUpdatedAtMillis = local.updatedAtMillis,
                remoteUpdatedAtMillis = remote.updatedAtMillis,
                originUserId = local.userId,
                resolution = resolution,
                detectedAtMillis = nowMillis,
                resolvedAtMillis = nowMillis
            ),
            shouldPushWinnerToCloud = localWins
        )
    }

    fun resolveDebt(
        local: DebtItem,
        remote: DebtItem,
        nowMillis: Long = System.currentTimeMillis()
    ): ConflictResolutionOutcome<DebtItem> {
        require(local.id == remote.id) { "Cannot reconcile debts with different IDs." }
        val preservedCreated = minOf(local.createdAtMillis, remote.createdAtMillis)
        val sameContent = local.title == remote.title &&
            local.principalMinor == remote.principalMinor &&
            local.remainingMinor == remote.remainingMinor &&
            local.status == remote.status &&
            local.dueDateMillis == remote.dueDateMillis &&
            local.notes == remote.notes

        if (sameContent) {
            return ConflictResolutionOutcome(
                winner = local.copy(createdAtMillis = preservedCreated, syncStatus = SyncStatus.SYNCED),
                resolution = ConflictResolution.DUPLICATE_IGNORED
            )
        }

        // Preserve immutable creator, personId, direction, and ledger/currency scoping.
        val localWins = when {
            local.updatedAtMillis != remote.updatedAtMillis -> local.updatedAtMillis > remote.updatedAtMillis
            else -> local.remainingMinor <= remote.remainingMinor // Prefer more progressed balance deterministically
        }

        val chosen = if (localWins) local else remote
        val safePrincipal = maxOf(local.principalMinor, remote.principalMinor).coerceAtLeast(1L)
        val safeRemaining = chosen.remainingMinor.coerceIn(0L, safePrincipal)
        val winner = chosen.copy(
            userId = local.userId,
            personId = local.personId,
            direction = local.direction,
            ledgerId = local.ledgerId,
            currencyCode = local.currencyCode,
            currencyPrecision = local.currencyPrecision,
            principalMinor = safePrincipal,
            remainingMinor = safeRemaining,
            createdAtMillis = preservedCreated,
            syncStatus = if (localWins) SyncStatus.PENDING else SyncStatus.SYNCED
        )
        val resolution = if (localWins) ConflictResolution.LOCAL_WON else ConflictResolution.REMOTE_WON
        return ConflictResolutionOutcome(
            winner = winner,
            resolution = resolution,
            conflictRecord = SyncConflictRecord(
                id = "cnf_${UUID.randomUUID().toString().take(12)}",
                userId = local.userId,
                entityType = SyncEntityType.DEBT,
                entityId = local.id,
                localSummary = "rem=${local.remainingMinor}, status=${local.status.name}",
                remoteSummary = "rem=${remote.remainingMinor}, status=${remote.status.name}",
                localUpdatedAtMillis = local.updatedAtMillis,
                remoteUpdatedAtMillis = remote.updatedAtMillis,
                originUserId = local.userId,
                resolution = resolution,
                detectedAtMillis = nowMillis,
                resolvedAtMillis = nowMillis
            ),
            shouldPushWinnerToCloud = localWins
        )
    }
}
