package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.ExchangeRateRecord
import com.example.domain.model.ExchangeRateSource
import com.example.domain.model.LedgerRecord
import com.example.domain.model.LedgerType
import com.example.domain.model.SyncStatus
import com.example.domain.model.UsageMode
import com.example.domain.model.UserProfileRecord
import java.math.BigDecimal
import java.math.RoundingMode

@Entity(
    tableName = "currencies",
    indices = [
        Index(value = ["enabled", "sortOrder"])
    ]
)
data class CurrencyEntity(
    @PrimaryKey val code: String,
    val nameAr: String,
    val nameEn: String,
    val symbolAr: String,
    val symbolEn: String,
    val minorUnitDigits: Int,
    val enabled: Boolean,
    val sortOrder: Int
) {
    fun toDomain(): CurrencyRecord = CurrencyRecord(
        code = code,
        nameAr = nameAr,
        nameEn = nameEn,
        symbolAr = symbolAr,
        symbolEn = symbolEn,
        minorUnitDigits = minorUnitDigits,
        enabled = enabled,
        sortOrder = sortOrder
    )
}

fun CurrencyRecord.toEntity(): CurrencyEntity = CurrencyEntity(
    code = code.uppercase(),
    nameAr = nameAr,
    nameEn = nameEn,
    symbolAr = symbolAr,
    symbolEn = symbolEn,
    minorUnitDigits = minorUnitDigits,
    enabled = enabled,
    sortOrder = sortOrder
)

@Entity(
    tableName = "user_profiles",
    foreignKeys = [
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["defaultCurrencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["defaultCurrencyCode"])
    ]
)
data class UserProfileEntity(
    @PrimaryKey val userId: String,
    val displayName: String,
    val email: String?,
    val defaultCurrencyCode: String,
    val usageMode: String,
    val languageTag: String,
    val activeLedgerId: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): UserProfileRecord = UserProfileRecord(
        userId = userId,
        displayName = displayName,
        email = email,
        defaultCurrencyCode = defaultCurrencyCode,
        usageMode = UsageMode.fromRaw(usageMode),
        languageTag = languageTag,
        activeLedgerId = activeLedgerId,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

fun UserProfileRecord.toEntity(): UserProfileEntity = UserProfileEntity(
    userId = userId,
    displayName = displayName,
    email = email,
    defaultCurrencyCode = defaultCurrencyCode.uppercase(),
    usageMode = usageMode.name,
    languageTag = languageTag,
    activeLedgerId = activeLedgerId,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)

@Entity(
    tableName = "ledgers",
    foreignKeys = [
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["defaultCurrencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId"]),
        Index(value = ["userId", "demoLedger", "archived"]),
        Index(value = ["defaultCurrencyCode"])
    ]
)
data class LedgerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val type: String,
    val defaultCurrencyCode: String,
    val demoLedger: Boolean,
    val archived: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String
) {
    fun toDomain(): LedgerRecord = LedgerRecord(
        id = id,
        userId = userId,
        name = name,
        type = LedgerType.fromRaw(type),
        defaultCurrencyCode = defaultCurrencyCode,
        demoLedger = demoLedger,
        archived = archived,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.PENDING)
    )
}

fun LedgerRecord.toEntity(): LedgerEntity = LedgerEntity(
    id = id,
    userId = userId,
    name = name,
    type = type.name,
    defaultCurrencyCode = defaultCurrencyCode.uppercase(),
    demoLedger = demoLedger,
    archived = archived,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus.name
)

@Entity(
    tableName = "exchange_rates",
    foreignKeys = [
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["baseCurrencyCode"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["quoteCurrencyCode"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["userId", "baseCurrencyCode", "quoteCurrencyCode", "effectiveAtMillis"]),
        Index(value = ["baseCurrencyCode"]),
        Index(value = ["quoteCurrencyCode"]),
        Index(value = ["ledgerId"])
    ]
)
data class ExchangeRateEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String?,
    val baseCurrencyCode: String,
    val quoteCurrencyCode: String,
    val rate: BigDecimal,
    val roundingMode: RoundingMode,
    val source: String,
    val effectiveAtMillis: Long,
    val notes: String?,
    val createdAtMillis: Long
) {
    fun toDomain(): ExchangeRateRecord = ExchangeRateRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        baseCurrencyCode = baseCurrencyCode,
        quoteCurrencyCode = quoteCurrencyCode,
        rate = rate,
        roundingMode = roundingMode,
        source = ExchangeRateSource.fromRaw(source),
        effectiveAtMillis = effectiveAtMillis,
        notes = notes,
        createdAtMillis = createdAtMillis
    )
}

fun ExchangeRateRecord.toEntity(): ExchangeRateEntity = ExchangeRateEntity(
    id = id,
    userId = userId,
    ledgerId = ledgerId,
    baseCurrencyCode = baseCurrencyCode.uppercase(),
    quoteCurrencyCode = quoteCurrencyCode.uppercase(),
    rate = rate,
    roundingMode = roundingMode,
    source = source.name,
    effectiveAtMillis = effectiveAtMillis,
    notes = notes,
    createdAtMillis = createdAtMillis
)

@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = LedgerEntity::class,
            parentColumns = ["id"],
            childColumns = ["ledgerId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["userId", "createdAtMillis"]),
        Index(value = ["ledgerId"]),
        Index(value = ["entityType", "entityId"]),
        Index(value = ["demoData"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ledgerId: String?,
    val entityType: String,
    val entityId: String,
    val action: String,
    val summary: String,
    val createdAtMillis: Long,
    val demoData: Boolean
) {
    fun toDomain(): AuditLogRecord = AuditLogRecord(
        id = id,
        userId = userId,
        ledgerId = ledgerId,
        entityType = entityType,
        entityId = entityId,
        action = AuditAction.fromRaw(action),
        summary = summary,
        createdAtMillis = createdAtMillis,
        demoData = demoData
    )
}

fun AuditLogRecord.toEntity(): AuditLogEntity = AuditLogEntity(
    id = id,
    userId = userId,
    ledgerId = ledgerId,
    entityType = entityType,
    entityId = entityId,
    action = action.name,
    summary = summary,
    createdAtMillis = createdAtMillis,
    demoData = demoData
)
