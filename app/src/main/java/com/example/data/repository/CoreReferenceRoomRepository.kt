package com.example.data.repository

import com.example.data.local.AuditLogEntity
import com.example.data.local.CoreReferenceDao
import com.example.data.local.ExchangeRateEntity
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.UserProfileEntity
import com.example.data.local.toEntity
import com.example.domain.finance.CurrencyMath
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
import com.example.domain.repository.AuditRepository
import com.example.domain.repository.CoreReferenceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

class CoreReferenceRoomRepository(
    private val dao: CoreReferenceDao
) : CoreReferenceRepository, AuditRepository {

    override fun observeCurrencies(enabledOnly: Boolean): Flow<List<CurrencyRecord>> =
        (if (enabledOnly) dao.observeEnabledCurrencies() else dao.observeAllCurrencies())
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getCurrency(code: String): CurrencyRecord? =
        dao.getCurrency(code.uppercase())?.toDomain()

    override suspend fun upsertCurrency(currency: CurrencyRecord): Result<Unit> {
        val code = currency.code.trim().uppercase()
        if (code.length !in 3..5 || currency.minorUnitDigits !in 0..4) {
            return Result.failure(IllegalArgumentException("Invalid currency definition"))
        }
        dao.upsertCurrency(currency.copy(code = code).toEntity())
        return Result.success(Unit)
    }

    override suspend fun ensureDefaultCurrenciesSeeded() {
        dao.upsertCurrencies(CurrencyMath.defaultCurrencies().map { it.toEntity() })
    }

    override fun observeUserProfile(userId: String): Flow<UserProfileRecord?> =
        dao.observeUserProfile(userId).map { it?.toDomain() }

    override suspend fun upsertUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        defaultCurrencyCode: String,
        usageMode: UsageMode,
        languageTag: String,
        activeLedgerId: String?
    ): Result<UserProfileRecord> {
        val normalizedCurrency = defaultCurrencyCode.trim().uppercase()
        if (userId.isBlank()) {
            return Result.failure(IllegalArgumentException("userId cannot be blank"))
        }
        if (dao.getCurrency(normalizedCurrency) == null) {
            ensureDefaultCurrenciesSeeded()
        }
        if (dao.getCurrency(normalizedCurrency) == null) {
            return Result.failure(IllegalArgumentException("Unknown currency: $normalizedCurrency"))
        }
        val existing = dao.getUserProfile(userId)
        val now = System.currentTimeMillis()
        val entity = UserProfileEntity(
            userId = userId,
            displayName = displayName.trim().ifBlank { "JEEBAK User" }.take(80),
            email = email?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
            defaultCurrencyCode = normalizedCurrency,
            usageMode = usageMode.name,
            languageTag = if (languageTag == "en") "en" else "ar",
            activeLedgerId = activeLedgerId ?: existing?.activeLedgerId ?: LedgerIds.defaultLedgerId(userId, LedgerType.PERSONAL),
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        dao.upsertUserProfile(entity)
        return Result.success(entity.toDomain())
    }

    override fun observeLedgers(userId: String, includeDemo: Boolean): Flow<List<LedgerRecord>> =
        (if (includeDemo) dao.observeAllLedgers(userId) else dao.observeProductionLedgers(userId))
            .map { list -> list.map { it.toDomain() } }

    override suspend fun ensureDefaultLedgers(userId: String, defaultCurrencyCode: String): List<LedgerRecord> {
        val currency = defaultCurrencyCode.trim().uppercase()
        if (dao.getCurrency(currency) == null) {
            ensureDefaultCurrenciesSeeded()
        }
        val now = System.currentTimeMillis()
        val personalId = LedgerIds.defaultLedgerId(userId, LedgerType.PERSONAL)
        val businessId = LedgerIds.defaultLedgerId(userId, LedgerType.BUSINESS)
        val toInsert = mutableListOf<LedgerEntity>()
        if (dao.getLedgerById(userId, personalId) == null) {
            toInsert.add(
                LedgerEntity(
                    id = personalId,
                    userId = userId,
                    name = "Personal Ledger",
                    type = LedgerType.PERSONAL.name,
                    defaultCurrencyCode = currency,
                    demoLedger = false,
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        }
        if (dao.getLedgerById(userId, businessId) == null) {
            toInsert.add(
                LedgerEntity(
                    id = businessId,
                    userId = userId,
                    name = "Business Ledger",
                    type = LedgerType.BUSINESS.name,
                    defaultCurrencyCode = currency,
                    demoLedger = false,
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertLedgers(toInsert)
        }
        return listOfNotNull(
            dao.getLedgerById(userId, personalId)?.toDomain(),
            dao.getLedgerById(userId, businessId)?.toDomain()
        )
    }

    override suspend fun createLedger(
        userId: String,
        name: String,
        type: LedgerType,
        defaultCurrencyCode: String,
        demoLedger: Boolean
    ): Result<LedgerRecord> {
        val cleanName = name.trim()
        val currency = defaultCurrencyCode.trim().uppercase()
        if (cleanName.isEmpty() || cleanName.length > 80) {
            return Result.failure(IllegalArgumentException("Invalid ledger name"))
        }
        if (dao.getCurrency(currency) == null) {
            return Result.failure(IllegalArgumentException("Unknown currency: $currency"))
        }
        val now = System.currentTimeMillis()
        val entity = LedgerEntity(
            id = if (demoLedger) LedgerIds.demoLedgerId(userId) else "ledger_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userId = userId,
            name = cleanName,
            type = type.name,
            defaultCurrencyCode = currency,
            demoLedger = demoLedger,
            archived = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        dao.upsertLedger(entity)
        return Result.success(entity.toDomain())
    }

    override fun observeExchangeRates(
        userId: String,
        baseCode: String,
        quoteCode: String
    ): Flow<List<ExchangeRateRecord>> =
        dao.observeExchangeRates(userId, baseCode.uppercase(), quoteCode.uppercase())
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getLatestExchangeRate(
        userId: String,
        baseCode: String,
        quoteCode: String
    ): ExchangeRateRecord? =
        dao.getLatestExchangeRate(userId, baseCode.uppercase(), quoteCode.uppercase())?.toDomain()

    override suspend fun addExchangeRate(
        userId: String,
        ledgerId: String?,
        baseCurrencyCode: String,
        quoteCurrencyCode: String,
        rate: BigDecimal,
        roundingMode: RoundingMode,
        source: ExchangeRateSource,
        effectiveAtMillis: Long,
        notes: String?
    ): Result<ExchangeRateRecord> {
        val base = baseCurrencyCode.trim().uppercase()
        val quote = quoteCurrencyCode.trim().uppercase()
        if (base == quote) {
            return Result.failure(IllegalArgumentException("Base and quote currencies must differ"))
        }
        if (rate.signum() <= 0) {
            return Result.failure(IllegalArgumentException("Exchange rate must be strictly positive"))
        }
        if (dao.getCurrency(base) == null || dao.getCurrency(quote) == null) {
            return Result.failure(IllegalArgumentException("Unknown currency pair $base/$quote"))
        }
        val entity = ExchangeRateEntity(
            id = "fx_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            userId = userId,
            ledgerId = ledgerId,
            baseCurrencyCode = base,
            quoteCurrencyCode = quote,
            rate = rate,
            roundingMode = roundingMode,
            source = source.name,
            effectiveAtMillis = effectiveAtMillis,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(240),
            createdAtMillis = System.currentTimeMillis()
        )
        dao.insertExchangeRate(entity)
        return Result.success(entity.toDomain())
    }

    override fun observeAuditLogs(
        userId: String,
        ledgerId: String?,
        limit: Int
    ): Flow<List<AuditLogRecord>> {
        val safeLimit = limit.coerceIn(1, 500)
        val flow = if (ledgerId != null) {
            dao.observeAuditLogsForLedger(userId, ledgerId, safeLimit)
        } else {
            dao.observeAuditLogs(userId, safeLimit)
        }
        return flow.map { list -> list.map { it.toDomain() } }
    }

    override suspend fun logEvent(
        userId: String,
        ledgerId: String?,
        entityType: String,
        entityId: String,
        action: AuditAction,
        summary: String,
        demoData: Boolean
    ) {
        dao.insertAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                userId = userId,
                ledgerId = ledgerId,
                entityType = entityType,
                entityId = entityId,
                action = action.name,
                summary = summary.take(240),
                createdAtMillis = System.currentTimeMillis(),
                demoData = demoData
            )
        )
    }
}
