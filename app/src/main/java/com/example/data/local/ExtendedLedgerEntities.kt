package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.CreditLimitRecord
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.InstallmentScheduleStatus
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.PaymentPromiseRecord
import com.example.domain.model.PromiseStatus
import com.example.domain.model.ReminderRecord
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SyncStatus

@Entity(
    tableName = "installment_schedules",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId"]),
        Index(value = ["ledgerId"]),
        Index(value = ["debtId"], unique = true),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class InstallmentScheduleEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val debtId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val totalPrincipalMinor: Long,
    val installmentCount: Int,
    val frequency: String,
    val startDateMillis: Long,
    val status: String,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): InstallmentScheduleRecord = InstallmentScheduleRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        debtId = debtId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        totalPrincipalMinor = totalPrincipalMinor,
        installmentCount = installmentCount,
        frequency = InstallmentFrequency.fromRaw(frequency),
        startDateMillis = startDateMillis,
        status = InstallmentScheduleStatus.fromRaw(status),
        notes = notes,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "installments",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = InstallmentScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PaymentEntity::class,
            parentColumns = ["id"],
            childColumns = ["paymentId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "dueDateMillis"]),
        Index(value = ["ledgerId"]),
        Index(value = ["scheduleId", "installmentNumber"], unique = true),
        Index(value = ["debtId"]),
        Index(value = ["paymentId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class InstallmentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val scheduleId: String,
    val debtId: String,
    val installmentNumber: Int,
    val currencyCode: String,
    val currencyPrecision: Int,
    val dueAmountMinor: Long,
    val paidAmountMinor: Long,
    val dueDateMillis: Long,
    val paidAtMillis: Long?,
    val status: String,
    val paymentId: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): InstallmentRecord = InstallmentRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        scheduleId = scheduleId,
        debtId = debtId,
        installmentNumber = installmentNumber,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        dueAmountMinor = dueAmountMinor,
        paidAmountMinor = paidAmountMinor,
        dueDateMillis = dueDateMillis,
        paidAtMillis = paidAtMillis,
        status = InstallmentStatus.fromRaw(status),
        paymentId = paymentId,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "credit_limits",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId"]),
        Index(value = ["ledgerId", "personId", "currencyCode"], unique = true),
        Index(value = ["personId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class CreditLimitEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val personId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val limitMinor: Long,
    val warningThresholdPercent: Int,
    val criticalThresholdPercent: Int,
    val blockOnExceed: Boolean = false,
    val notes: String?,
    val active: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): CreditLimitRecord = CreditLimitRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        personId = personId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        limitMinor = limitMinor,
        warningThresholdPercent = warningThresholdPercent,
        criticalThresholdPercent = criticalThresholdPercent,
        blockOnExceed = blockOnExceed,
        notes = notes,
        active = active,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "payment_promises",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["fulfilledTransactionId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "status", "promisedDateMillis"]),
        Index(value = ["ledgerId"]),
        Index(value = ["personId"]),
        Index(value = ["debtId"]),
        Index(value = ["fulfilledTransactionId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class PaymentPromiseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val personId: String,
    val debtId: String?,
    val currencyCode: String,
    val currencyPrecision: Int,
    val promisedAmountMinor: Long,
    val promisedDateMillis: Long,
    val status: String,
    val fulfilledTransactionId: String?,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): PaymentPromiseRecord = PaymentPromiseRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        personId = personId,
        debtId = debtId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        promisedAmountMinor = promisedAmountMinor,
        promisedDateMillis = promisedDateMillis,
        status = PromiseStatus.fromRaw(status),
        fulfilledTransactionId = fulfilledTransactionId,
        notes = notes,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ledgerId", "status", "scheduledAtMillis"]),
        Index(value = ["ledgerId"]),
        Index(value = ["targetType", "targetId"]),
        Index(value = ["demoData"])
    ]
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val targetType: String,
    val targetId: String,
    val title: String,
    val message: String?,
    val scheduledAtMillis: Long,
    val snoozedUntilMillis: Long?,
    val repeatRule: String = ReminderRepeatRule.NONE.name,
    val workRequestId: String? = null,
    val status: String,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): ReminderRecord = ReminderRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        targetType = ReminderTargetType.fromRaw(targetType),
        targetId = targetId,
        title = title,
        message = message,
        scheduledAtMillis = scheduledAtMillis,
        snoozedUntilMillis = snoozedUntilMillis,
        repeatRule = ReminderRepeatRule.fromRaw(repeatRule),
        workRequestId = workRequestId,
        status = ReminderStatus.fromRaw(status),
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId", "ownerType", "ownerId"]),
        Index(value = ["ledgerId"]),
        Index(value = ["demoData"])
    ]
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val ownerType: String,
    val ownerId: String,
    val fileName: String,
    val mimeType: String,
    val localUri: String,
    val sizeBytes: Long,
    val checksumSha256: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): AttachmentRecord = AttachmentRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        ownerType = AttachmentOwnerType.fromRaw(ownerType),
        ownerId = ownerId,
        fileName = fileName,
        mimeType = mimeType,
        localUri = localUri,
        sizeBytes = sizeBytes,
        checksumSha256 = checksumSha256,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

fun InstallmentScheduleRecord.toEntity(): InstallmentScheduleEntity = InstallmentScheduleEntity(
    id, userId, ledgerId, debtId, currencyCode.uppercase(), currencyPrecision,
    totalPrincipalMinor, installmentCount, frequency.name, startDateMillis,
    status.name, notes, demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)

fun InstallmentRecord.toEntity(): InstallmentEntity = InstallmentEntity(
    id, userId, ledgerId, scheduleId, debtId, installmentNumber, currencyCode.uppercase(),
    currencyPrecision, dueAmountMinor, paidAmountMinor, dueDateMillis, paidAtMillis,
    status.name, paymentId, demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)

fun CreditLimitRecord.toEntity(): CreditLimitEntity = CreditLimitEntity(
    id, userId, ledgerId, personId, currencyCode.uppercase(), currencyPrecision,
    limitMinor, warningThresholdPercent, criticalThresholdPercent, blockOnExceed, notes, active,
    demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)

fun PaymentPromiseRecord.toEntity(): PaymentPromiseEntity = PaymentPromiseEntity(
    id, userId, ledgerId, personId, debtId, currencyCode.uppercase(), currencyPrecision,
    promisedAmountMinor, promisedDateMillis, status.name, fulfilledTransactionId, notes,
    demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)

fun ReminderRecord.toEntity(): ReminderEntity = ReminderEntity(
    id, userId, ledgerId, targetType.name, targetId, title, message,
    scheduledAtMillis, snoozedUntilMillis, repeatRule.name, workRequestId, status.name, demoData,
    createdAtMillis, updatedAtMillis, syncStatus.name
)

fun AttachmentRecord.toEntity(): AttachmentEntity = AttachmentEntity(
    id, userId, ledgerId, ownerType.name, ownerId, fileName, mimeType,
    localUri, sizeBytes, checksumSha256, demoData, createdAtMillis, updatedAtMillis, syncStatus.name
)
