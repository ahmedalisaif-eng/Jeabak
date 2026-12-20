package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Permanent offline-capable normalized Room database for JEEBAK (v2, 22 entities).
 * Non-destructive migrations only: fallbackToDestructiveMigration is strictly forbidden.
 */
@Database(
    entities = [
        CurrencyEntity::class,
        UserProfileEntity::class,
        LedgerEntity::class,
        PersonEntity::class,
        DebtEntity::class,
        TransactionEntity::class,
        PaymentEntity::class,
        SettlementEntity::class,
        InstallmentScheduleEntity::class,
        InstallmentEntity::class,
        CreditLimitEntity::class,
        PaymentPromiseEntity::class,
        ReminderEntity::class,
        AttachmentEntity::class,
        IncomeRecordEntity::class,
        ExpenseRecordEntity::class,
        BudgetEntity::class,
        FinancialPlanEntity::class,
        FinancialPlanItemEntity::class,
        SavingsGoalEntity::class,
        ExchangeRateEntity::class,
        AuditLogEntity::class,
        SyncQueueItemEntity::class,
        SyncConflictEntity::class,
        SharedLedgerMemberEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(DatabaseConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun coreReferenceDao(): CoreReferenceDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun extendedLedgerDao(): ExtendedLedgerDao
    abstract fun planningDao(): PlanningDao
    abstract fun syncAndSharingDao(): SyncAndSharingDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val DATABASE_NAME = "jeebak_ledger.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val integrityCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                DatabaseMigrations.seedDefaultCurrencies(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        DatabaseMigrations.MIGRATION_1_2,
                        DatabaseMigrations.MIGRATION_2_3,
                        DatabaseMigrations.MIGRATION_3_4
                    )
                    .addCallback(integrityCallback)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
