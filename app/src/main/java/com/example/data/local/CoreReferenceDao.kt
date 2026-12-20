package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CoreReferenceDao {

    // --- Currencies ---
    @Query("SELECT * FROM currencies ORDER BY sortOrder ASC, code ASC")
    fun observeAllCurrencies(): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currencies WHERE enabled = 1 ORDER BY sortOrder ASC, code ASC")
    fun observeEnabledCurrencies(): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currencies WHERE code = :code LIMIT 1")
    suspend fun getCurrency(code: String): CurrencyEntity?

    @Upsert
    suspend fun upsertCurrency(currency: CurrencyEntity)

    @Upsert
    suspend fun upsertCurrencies(currencies: List<CurrencyEntity>)

    // --- User Profiles ---
    @Query("SELECT * FROM user_profiles WHERE userId = :userId LIMIT 1")
    fun observeUserProfile(userId: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE userId = :userId LIMIT 1")
    suspend fun getUserProfile(userId: String): UserProfileEntity?

    @Upsert
    suspend fun upsertUserProfile(profile: UserProfileEntity)

    // --- Ledgers ---
    @Query("SELECT * FROM ledgers WHERE userId = :userId AND archived = 0 AND demoLedger = 0 ORDER BY createdAtMillis ASC")
    fun observeProductionLedgers(userId: String): Flow<List<LedgerEntity>>

    @Query("SELECT * FROM ledgers WHERE userId = :userId AND archived = 0 ORDER BY demoLedger ASC, createdAtMillis ASC")
    fun observeAllLedgers(userId: String): Flow<List<LedgerEntity>>

    @Query("SELECT * FROM ledgers WHERE id = :ledgerId AND userId = :userId LIMIT 1")
    suspend fun getLedgerById(userId: String, ledgerId: String): LedgerEntity?

    @Query("SELECT * FROM ledgers WHERE userId = :userId AND demoLedger = 1 LIMIT 1")
    suspend fun getDemoLedger(userId: String): LedgerEntity?

    @Upsert
    suspend fun upsertLedger(ledger: LedgerEntity)

    @Upsert
    suspend fun upsertLedgers(ledgers: List<LedgerEntity>)

    @Query("DELETE FROM ledgers WHERE userId = :userId AND id = :ledgerId AND demoLedger = 1")
    suspend fun deleteDemoLedgerRow(userId: String, ledgerId: String): Int

    // --- Exchange Rates (exact BigDecimal strings) ---
    @Query(
        """
        SELECT * FROM exchange_rates
        WHERE userId = :userId AND baseCurrencyCode = :baseCode AND quoteCurrencyCode = :quoteCode
        ORDER BY effectiveAtMillis DESC, createdAtMillis DESC
        """
    )
    fun observeExchangeRates(userId: String, baseCode: String, quoteCode: String): Flow<List<ExchangeRateEntity>>

    @Query(
        """
        SELECT * FROM exchange_rates
        WHERE userId = :userId AND baseCurrencyCode = :baseCode AND quoteCurrencyCode = :quoteCode
        ORDER BY effectiveAtMillis DESC, createdAtMillis DESC
        LIMIT 1
        """
    )
    suspend fun getLatestExchangeRate(userId: String, baseCode: String, quoteCode: String): ExchangeRateEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExchangeRate(rate: ExchangeRateEntity)

    // --- Audit Logs (append-only) ---
    @Query("SELECT * FROM audit_logs WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT :limit")
    fun observeAuditLogs(userId: String, limit: Int): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY createdAtMillis DESC LIMIT :limit")
    fun observeAuditLogsForLedger(userId: String, ledgerId: String, limit: Int): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoAuditLogs(userId: String): Int
}
