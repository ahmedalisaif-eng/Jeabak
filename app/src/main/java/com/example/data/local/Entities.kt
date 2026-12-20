package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.finance.CurrencyMath
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PaymentRecord
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.domain.model.SettlementKind
import com.example.domain.model.SettlementRecord
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType

@Entity(
    tableName = "people",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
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
        Index(value = ["userId"]),
        Index(value = ["userId", "ledgerType"]),
        Index(value = ["ledgerId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["ledgerId", "normalizedIdentityKey"], unique = true),
        Index(value = ["demoData"])
    ]
)
data class PersonEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val ledgerType: String,
    val currencyCode: String,
    val name: String,
    val normalizedIdentityKey: String,
    val phone: String?,
    val relationshipType: String,
    val creditLimitMinor: Long?,
    val notes: String?,
    val archived: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): PersonItem = PersonItem(
        id = id,
        userId = userId,
        ledgerType = LedgerType.fromRaw(ledgerType),
        name = name,
        phone = phone,
        relationshipType = RelationshipType.fromRaw(relationshipType),
        creditLimitMinor = creditLimitMinor,
        notes = notes,
        archived = archived,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING),
        ledgerId = ledgerId,
        currencyCode = currencyCode,
        demoData = demoData
    )
}

@Entity(
    tableName = "debts",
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
        Index(value = ["userId"]),
        Index(value = ["personId"]),
        Index(value = ["ledgerId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["userId", "ledgerType"]),
        Index(value = ["ledgerId", "status", "dueDateMillis"]),
        Index(value = ["demoData"])
    ]
)
data class DebtEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val ledgerType: String,
    val personId: String,
    val direction: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val title: String,
    val principalMinor: Long,
    val remainingMinor: Long,
    val status: String,
    val dueDateMillis: Long?,
    val notes: String?,
    val hasInstallments: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): DebtItem = DebtItem(
        id = id,
        userId = userId,
        ledgerType = LedgerType.fromRaw(ledgerType),
        personId = personId,
        direction = DebtDirection.fromRaw(direction),
        title = title,
        principalMinor = principalMinor,
        remainingMinor = remainingMinor,
        status = DebtStatus.fromRaw(status),
        dueDateMillis = dueDateMillis,
        notes = notes,
        hasInstallments = hasInstallments,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING),
        ledgerId = ledgerId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        demoData = demoData
    )
}

@Entity(
    tableName = "transactions",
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
        Index(value = ["userId"]),
        Index(value = ["ledgerId"]),
        Index(value = ["personId"]),
        Index(value = ["debtId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["ledgerId", "referenceCode"], unique = true),
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["occurredAtMillis"]),
        Index(value = ["demoData"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val ledgerType: String,
    val personId: String,
    val debtId: String,
    val type: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val paymentMethod: String,
    val balanceAfterMinor: Long,
    val referenceCode: String,
    val idempotencyKey: String,
    val notes: String?,
    val occurredAtMillis: Long,
    val reversed: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): TransactionItem = TransactionItem(
        id = id,
        userId = userId,
        ledgerType = LedgerType.fromRaw(ledgerType),
        personId = personId,
        debtId = debtId,
        type = TransactionType.fromRaw(type),
        amountMinor = amountMinor,
        paymentMethod = PaymentMethod.fromRaw(paymentMethod),
        balanceAfterMinor = balanceAfterMinor,
        referenceCode = referenceCode,
        notes = notes,
        occurredAtMillis = occurredAtMillis,
        reversed = reversed,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING),
        ledgerId = ledgerId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        idempotencyKey = idempotencyKey,
        demoData = demoData
    )
}

@Entity(
    tableName = "payments",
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
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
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
        Index(value = ["debtId"]),
        Index(value = ["personId"]),
        Index(value = ["transactionId"], unique = true),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val debtId: String,
    val personId: String,
    val transactionId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val amountMinor: Long,
    val paymentMethod: String,
    val paidAtMillis: Long,
    val notes: String?,
    val reversed: Boolean,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): PaymentRecord = PaymentRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        debtId = debtId,
        personId = personId,
        transactionId = transactionId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        amountMinor = amountMinor,
        paymentMethod = PaymentMethod.fromRaw(paymentMethod),
        paidAtMillis = paidAtMillis,
        notes = notes,
        reversed = reversed,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

@Entity(
    tableName = "settlements",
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
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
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
        Index(value = ["debtId"]),
        Index(value = ["personId"]),
        Index(value = ["transactionId"], unique = true),
        Index(value = ["currencyCode"]),
        Index(value = ["demoData"])
    ]
)
data class SettlementEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String,
    val debtId: String,
    val personId: String,
    val transactionId: String,
    val currencyCode: String,
    val currencyPrecision: Int,
    val kind: String,
    val settledAmountMinor: Long,
    val waivedAmountMinor: Long,
    val settledAtMillis: Long,
    val notes: String?,
    val demoData: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): SettlementRecord = SettlementRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        debtId = debtId,
        personId = personId,
        transactionId = transactionId,
        currencyCode = currencyCode,
        currencyPrecision = currencyPrecision,
        kind = SettlementKind.fromRaw(kind),
        settledAmountMinor = settledAmountMinor,
        waivedAmountMinor = waivedAmountMinor,
        settledAtMillis = settledAtMillis,
        notes = notes,
        demoData = demoData,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

fun PersonItem.toEntity(
    overrideLedgerId: String? = null,
    overrideIdentityKey: String? = null
): PersonEntity = PersonEntity(
    id = id,
    userId = userId,
    ledgerId = overrideLedgerId ?: ledgerId ?: LedgerIds.defaultLedgerId(userId, ledgerType),
    ledgerType = ledgerType.name,
    currencyCode = currencyCode.uppercase(),
    name = name,
    normalizedIdentityKey = overrideIdentityKey ?: CurrencyMath.normalizePersonIdentityKey(name, phone),
    phone = phone,
    relationshipType = relationshipType.name,
    creditLimitMinor = creditLimitMinor,
    notes = notes,
    archived = archived,
    demoData = demoData,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)

fun DebtItem.toEntity(overrideLedgerId: String? = null): DebtEntity = DebtEntity(
    id = id,
    userId = userId,
    ledgerId = overrideLedgerId ?: ledgerId ?: LedgerIds.defaultLedgerId(userId, ledgerType),
    ledgerType = ledgerType.name,
    personId = personId,
    direction = direction.name,
    currencyCode = currencyCode.uppercase(),
    currencyPrecision = currencyPrecision,
    title = title,
    principalMinor = principalMinor,
    remainingMinor = remainingMinor,
    status = status.name,
    dueDateMillis = dueDateMillis,
    notes = notes,
    hasInstallments = hasInstallments,
    demoData = demoData,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)

fun TransactionItem.toEntity(overrideLedgerId: String? = null): TransactionEntity = TransactionEntity(
    id = id,
    userId = userId,
    ledgerId = overrideLedgerId ?: ledgerId ?: LedgerIds.defaultLedgerId(userId, ledgerType),
    ledgerType = ledgerType.name,
    personId = personId,
    debtId = debtId,
    type = type.name,
    currencyCode = currencyCode.uppercase(),
    currencyPrecision = currencyPrecision,
    amountMinor = amountMinor,
    paymentMethod = paymentMethod.name,
    balanceAfterMinor = balanceAfterMinor,
    referenceCode = referenceCode,
    idempotencyKey = idempotencyKey ?: "tx_$id",
    notes = notes,
    occurredAtMillis = occurredAtMillis,
    reversed = reversed,
    demoData = demoData,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)

fun PaymentRecord.toEntity(): PaymentEntity = PaymentEntity(
    id = id,
    userId = userId,
    ledgerId = ledgerId,
    debtId = debtId,
    personId = personId,
    transactionId = transactionId,
    currencyCode = currencyCode.uppercase(),
    currencyPrecision = currencyPrecision,
    amountMinor = amountMinor,
    paymentMethod = paymentMethod.name,
    paidAtMillis = paidAtMillis,
    notes = notes,
    reversed = reversed,
    demoData = demoData,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)

fun SettlementRecord.toEntity(): SettlementEntity = SettlementEntity(
    id = id,
    userId = userId,
    ledgerId = ledgerId,
    debtId = debtId,
    personId = personId,
    transactionId = transactionId,
    currencyCode = currencyCode.uppercase(),
    currencyPrecision = currencyPrecision,
    kind = kind.name,
    settledAmountMinor = settledAmountMinor,
    waivedAmountMinor = waivedAmountMinor,
    settledAtMillis = settledAtMillis,
    notes = notes,
    demoData = demoData,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)
