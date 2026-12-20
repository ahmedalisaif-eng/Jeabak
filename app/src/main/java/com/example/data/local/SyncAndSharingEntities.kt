package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.sync.ConflictResolution
import com.example.domain.sync.SharedLedgerMember
import com.example.domain.sync.SharedLedgerRole
import com.example.domain.sync.SharedMemberStatus
import com.example.domain.sync.SyncConflictRecord
import com.example.domain.sync.SyncEntityType
import com.example.domain.sync.SyncOperation
import com.example.domain.sync.SyncQueueItem
import com.example.domain.sync.SyncQueueStatus

@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["userId", "status", "nextRetryAtMillis"]),
        Index(value = ["entityType", "entityId"])
    ]
)
data class SyncQueueItemEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String?,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val dedupeKey: String,
    val status: String,
    val attempts: Int,
    val maxAttempts: Int,
    val nextRetryAtMillis: Long,
    val lastError: String?,
    val originDeviceId: String,
    val createdByUserId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): SyncQueueItem = SyncQueueItem(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        entityType = SyncEntityType.fromRaw(entityType),
        entityId = entityId,
        operation = SyncOperation.fromRaw(operation),
        dedupeKey = dedupeKey,
        status = SyncQueueStatus.fromRaw(status),
        attempts = attempts,
        maxAttempts = maxAttempts,
        nextRetryAtMillis = nextRetryAtMillis,
        lastError = lastError,
        originDeviceId = originDeviceId,
        createdByUserId = createdByUserId,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(
    tableName = "sync_conflicts",
    indices = [
        Index(value = ["userId", "detectedAtMillis"]),
        Index(value = ["entityType", "entityId"])
    ]
)
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val entityType: String,
    val entityId: String,
    val localSummary: String,
    val remoteSummary: String,
    val localUpdatedAtMillis: Long,
    val remoteUpdatedAtMillis: Long,
    val originUserId: String,
    val resolution: String,
    val detectedAtMillis: Long,
    val resolvedAtMillis: Long?
) {
    fun toDomain(): SyncConflictRecord = SyncConflictRecord(
        id = id,
        userId = userId,
        entityType = SyncEntityType.fromRaw(entityType),
        entityId = entityId,
        localSummary = localSummary,
        remoteSummary = remoteSummary,
        localUpdatedAtMillis = localUpdatedAtMillis,
        remoteUpdatedAtMillis = remoteUpdatedAtMillis,
        originUserId = originUserId,
        resolution = ConflictResolution.fromRaw(resolution),
        detectedAtMillis = detectedAtMillis,
        resolvedAtMillis = resolvedAtMillis
    )
}

@Entity(
    tableName = "shared_ledger_members",
    indices = [
        Index(value = ["ledgerId", "memberUserId"], unique = true),
        Index(value = ["ownerUserId"]),
        Index(value = ["status"])
    ]
)
data class SharedLedgerMemberEntity(
    @PrimaryKey val id: String,
    val ledgerId: String,
    val ownerUserId: String,
    val memberUserId: String,
    val memberEmail: String,
    val displayName: String,
    val role: String,
    val status: String,
    val invitedByUserId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val revokedAtMillis: Long?
) {
    fun toDomain(): SharedLedgerMember = SharedLedgerMember(
        id = id,
        ledgerId = ledgerId,
        ownerUserId = ownerUserId,
        memberUserId = memberUserId,
        memberEmail = memberEmail,
        displayName = displayName,
        role = SharedLedgerRole.fromRaw(role),
        status = SharedMemberStatus.fromRaw(status),
        invitedByUserId = invitedByUserId,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        revokedAtMillis = revokedAtMillis
    )
}

fun SyncQueueItem.toEntity(): SyncQueueItemEntity = SyncQueueItemEntity(
    id = id,
    userId = userId,
    ledgerId = ledgerId,
    entityType = entityType.name,
    entityId = entityId,
    operation = operation.name,
    dedupeKey = dedupeKey,
    status = status.name,
    attempts = attempts,
    maxAttempts = maxAttempts,
    nextRetryAtMillis = nextRetryAtMillis,
    lastError = lastError,
    originDeviceId = originDeviceId,
    createdByUserId = createdByUserId,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun SyncConflictRecord.toEntity(): SyncConflictEntity = SyncConflictEntity(
    id = id,
    userId = userId,
    entityType = entityType.name,
    entityId = entityId,
    localSummary = localSummary,
    remoteSummary = remoteSummary,
    localUpdatedAtMillis = localUpdatedAtMillis,
    remoteUpdatedAtMillis = remoteUpdatedAtMillis,
    originUserId = originUserId,
    resolution = resolution.name,
    detectedAtMillis = detectedAtMillis,
    resolvedAtMillis = resolvedAtMillis
)

fun SharedLedgerMember.toEntity(): SharedLedgerMemberEntity = SharedLedgerMemberEntity(
    id = id,
    ledgerId = ledgerId,
    ownerUserId = ownerUserId,
    memberUserId = memberUserId,
    memberEmail = memberEmail,
    displayName = displayName,
    role = role.name,
    status = status.name,
    invitedByUserId = invitedByUserId,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    revokedAtMillis = revokedAtMillis
)
