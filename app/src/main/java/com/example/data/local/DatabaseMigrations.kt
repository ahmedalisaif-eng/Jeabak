package com.example.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.finance.CurrencyMath

/**
 * Non-destructive versioned database migrations for JEEBAK (jeebak_ledger.db).
 * Production builds MUST never use fallbackToDestructiveMigration().
 */
object DatabaseMigrations {

    fun seedDefaultCurrencies(db: SupportSQLiteDatabase) {
        val stmt = db.compileStatement(
            """
            INSERT OR IGNORE INTO `currencies`
            (`code`, `nameAr`, `nameEn`, `symbolAr`, `symbolEn`, `minorUnitDigits`, `enabled`, `sortOrder`)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        )
        try {
            for (currency in CurrencyMath.defaultCurrencies()) {
                stmt.clearBindings()
                stmt.bindString(1, currency.code)
                stmt.bindString(2, currency.nameAr)
                stmt.bindString(3, currency.nameEn)
                stmt.bindString(4, currency.symbolAr)
                stmt.bindString(5, currency.symbolEn)
                stmt.bindLong(6, currency.minorUnitDigits.toLong())
                stmt.bindLong(7, if (currency.enabled) 1L else 0L)
                stmt.bindLong(8, currency.sortOrder.toLong())
                stmt.executeInsert()
            }
        } finally {
            stmt.close()
        }
    }

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("PRAGMA foreign_keys = OFF")
            try {
                // 1. Core reference tables
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `currencies` (
                        `code` TEXT NOT NULL,
                        `nameAr` TEXT NOT NULL,
                        `nameEn` TEXT NOT NULL,
                        `symbolAr` TEXT NOT NULL,
                        `symbolEn` TEXT NOT NULL,
                        `minorUnitDigits` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`code`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_currencies_enabled_sortOrder` ON `currencies` (`enabled`, `sortOrder`)")
                seedDefaultCurrencies(db)

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_profiles` (
                        `userId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `email` TEXT,
                        `defaultCurrencyCode` TEXT NOT NULL,
                        `usageMode` TEXT NOT NULL,
                        `languageTag` TEXT NOT NULL,
                        `activeLedgerId` TEXT,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`userId`),
                        FOREIGN KEY(`defaultCurrencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_profiles_defaultCurrencyCode` ON `user_profiles` (`defaultCurrencyCode`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ledgers` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `defaultCurrencyCode` TEXT NOT NULL,
                        `demoLedger` INTEGER NOT NULL,
                        `archived` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`defaultCurrencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledgers_userId` ON `ledgers` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledgers_userId_demoLedger_archived` ON `ledgers` (`userId`, `demoLedger`, `archived`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledgers_defaultCurrencyCode` ON `ledgers` (`defaultCurrencyCode`)")

                // 2. Backfill user_profiles & default Personal/Business ledgers for all existing v1 users
                val now = System.currentTimeMillis()
                val existingUserIds = linkedSetOf<String>()
                for (table in listOf("people", "debts", "transactions")) {
                    db.query("SELECT DISTINCT `userId` FROM `$table`").use { cursor ->
                        while (cursor.moveToNext()) {
                            cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { existingUserIds.add(it) }
                        }
                    }
                }
                for (uid in existingUserIds) {
                    val personalLedgerId = "ledger_${uid}_personal"
                    val businessLedgerId = "ledger_${uid}_business"
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `user_profiles`
                        (`userId`, `displayName`, `email`, `defaultCurrencyCode`, `usageMode`, `languageTag`, `activeLedgerId`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                        VALUES (?, ?, NULL, 'SAR', 'BOTH', 'ar', ?, ?, ?, 'PENDING')
                        """.trimIndent(),
                        arrayOf<Any>(uid, "JEEBAK User", personalLedgerId, now, now)
                    )
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `ledgers`
                        (`id`, `userId`, `name`, `type`, `defaultCurrencyCode`, `demoLedger`, `archived`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                        VALUES (?, ?, 'Personal Ledger', 'PERSONAL', 'SAR', 0, 0, ?, ?, 'PENDING')
                        """.trimIndent(),
                        arrayOf<Any>(personalLedgerId, uid, now, now)
                    )
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `ledgers`
                        (`id`, `userId`, `name`, `type`, `defaultCurrencyCode`, `demoLedger`, `archived`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                        VALUES (?, ?, 'Business Ledger', 'BUSINESS', 'SAR', 0, 0, ?, ?, 'PENDING')
                        """.trimIndent(),
                        arrayOf<Any>(businessLedgerId, uid, now, now)
                    )
                }

                // 3. Rebuild `people` with ledgerId FK, currencyCode FK, unique normalizedIdentityKey, demoData
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `people_new` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `ledgerId` TEXT NOT NULL,
                        `ledgerType` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `normalizedIdentityKey` TEXT NOT NULL,
                        `phone` TEXT,
                        `relationshipType` TEXT NOT NULL,
                        `creditLimitMinor` INTEGER,
                        `notes` TEXT,
                        `archived` INTEGER NOT NULL,
                        `demoData` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )

                val usedKeysByLedger = mutableMapOf<String, MutableSet<String>>()
                val insertPersonStmt = db.compileStatement(
                    """
                    INSERT INTO `people_new`
                    (`id`, `userId`, `ledgerId`, `ledgerType`, `currencyCode`, `name`, `normalizedIdentityKey`, `phone`, `relationshipType`, `creditLimitMinor`, `notes`, `archived`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                    VALUES (?, ?, ?, ?, 'SAR', ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """.trimIndent()
                )
                try {
                    db.query("SELECT `id`, `userId`, `ledgerType`, `name`, `phone`, `relationshipType`, `creditLimitMinor`, `notes`, `archived`, `createdAtMillis`, `updatedAtMillis`, `syncStatus` FROM `people` ORDER BY `createdAtMillis` ASC, `id` ASC").use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0)
                            val userId = c.getString(1)
                            val ledgerType = c.getString(2)
                            val ledgerId = "ledger_${userId}_${ledgerType.lowercase()}"
                            val name = c.getString(3)
                            val phone = if (c.isNull(4)) null else c.getString(4)
                            val relationshipType = c.getString(5)
                            val creditLimitMinor = if (c.isNull(6)) null else c.getLong(6)
                            val notes = if (c.isNull(7)) null else c.getString(7)
                            val archived = c.getLong(8)
                            val createdAt = c.getLong(9)
                            val updatedAt = c.getLong(10)
                            val syncStatus = c.getString(11)

                            val baseKey = CurrencyMath.normalizePersonIdentityKey(name, phone)
                            val seen = usedKeysByLedger.getOrPut(ledgerId) { mutableSetOf() }
                            val uniqueKey = if (seen.add(baseKey)) {
                                baseKey
                            } else {
                                val fallback = "${baseKey}#${id.take(8)}"
                                seen.add(fallback)
                                fallback
                            }

                            insertPersonStmt.clearBindings()
                            insertPersonStmt.bindString(1, id)
                            insertPersonStmt.bindString(2, userId)
                            insertPersonStmt.bindString(3, ledgerId)
                            insertPersonStmt.bindString(4, ledgerType)
                            insertPersonStmt.bindString(5, name)
                            insertPersonStmt.bindString(6, uniqueKey)
                            if (phone == null) insertPersonStmt.bindNull(7) else insertPersonStmt.bindString(7, phone)
                            insertPersonStmt.bindString(8, relationshipType)
                            if (creditLimitMinor == null) insertPersonStmt.bindNull(9) else insertPersonStmt.bindLong(9, creditLimitMinor)
                            if (notes == null) insertPersonStmt.bindNull(10) else insertPersonStmt.bindString(10, notes)
                            insertPersonStmt.bindLong(11, archived)
                            insertPersonStmt.bindLong(12, createdAt)
                            insertPersonStmt.bindLong(13, updatedAt)
                            insertPersonStmt.bindString(14, syncStatus)
                            insertPersonStmt.executeInsert()
                        }
                    }
                } finally {
                    insertPersonStmt.close()
                }
                db.execSQL("DROP TABLE `people`")
                db.execSQL("ALTER TABLE `people_new` RENAME TO `people`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId` ON `people` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId_ledgerType` ON `people` (`userId`, `ledgerType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_ledgerId` ON `people` (`ledgerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_currencyCode` ON `people` (`currencyCode`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_people_ledgerId_normalizedIdentityKey` ON `people` (`ledgerId`, `normalizedIdentityKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_demoData` ON `people` (`demoData`)")

                // 4. Rebuild `debts` with ledgerId FK, currencyCode FK, currencyPrecision, demoData, RESTRICT FKs
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debts_new` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `ledgerId` TEXT NOT NULL,
                        `ledgerType` TEXT NOT NULL,
                        `personId` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `currencyPrecision` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `principalMinor` INTEGER NOT NULL,
                        `remainingMinor` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `dueDateMillis` INTEGER,
                        `notes` TEXT,
                        `hasInstallments` INTEGER NOT NULL,
                        `demoData` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `debts_new`
                    (`id`, `userId`, `ledgerId`, `ledgerType`, `personId`, `direction`, `currencyCode`, `currencyPrecision`, `title`, `principalMinor`, `remainingMinor`, `status`, `dueDateMillis`, `notes`, `hasInstallments`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                    SELECT
                        `id`, `userId`,
                        'ledger_' || `userId` || '_' || lower(`ledgerType`),
                        `ledgerType`, `personId`, `direction`,
                        'SAR', 2,
                        `title`, `principalMinor`, `remainingMinor`, `status`, `dueDateMillis`, `notes`, `hasInstallments`,
                        0, `createdAtMillis`, `updatedAtMillis`, `syncStatus`
                    FROM `debts`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `debts`")
                db.execSQL("ALTER TABLE `debts_new` RENAME TO `debts`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_userId` ON `debts` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_personId` ON `debts` (`personId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_ledgerId` ON `debts` (`ledgerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_currencyCode` ON `debts` (`currencyCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_userId_ledgerType` ON `debts` (`userId`, `ledgerType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_ledgerId_status_dueDateMillis` ON `debts` (`ledgerId`, `status`, `dueDateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_demoData` ON `debts` (`demoData`)")

                // 5. Rebuild `transactions` with ledgerId, currencyCode, currencyPrecision, unique referenceCode & idempotencyKey
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions_new` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `ledgerId` TEXT NOT NULL,
                        `ledgerType` TEXT NOT NULL,
                        `personId` TEXT NOT NULL,
                        `debtId` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `currencyPrecision` INTEGER NOT NULL,
                        `amountMinor` INTEGER NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `balanceAfterMinor` INTEGER NOT NULL,
                        `referenceCode` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL,
                        `notes` TEXT,
                        `occurredAtMillis` INTEGER NOT NULL,
                        `reversed` INTEGER NOT NULL,
                        `demoData` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                val usedRefsByLedger = mutableMapOf<String, MutableSet<String>>()
                val insertTxStmt = db.compileStatement(
                    """
                    INSERT INTO `transactions_new`
                    (`id`, `userId`, `ledgerId`, `ledgerType`, `personId`, `debtId`, `type`, `currencyCode`, `currencyPrecision`, `amountMinor`, `paymentMethod`, `balanceAfterMinor`, `referenceCode`, `idempotencyKey`, `notes`, `occurredAtMillis`, `reversed`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'SAR', 2, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """.trimIndent()
                )
                try {
                    db.query("SELECT `id`, `userId`, `ledgerType`, `personId`, `debtId`, `type`, `amountMinor`, `paymentMethod`, `balanceAfterMinor`, `referenceCode`, `notes`, `occurredAtMillis`, `reversed`, `createdAtMillis`, `updatedAtMillis`, `syncStatus` FROM `transactions` ORDER BY `createdAtMillis` ASC, `id` ASC").use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0)
                            val userId = c.getString(1)
                            val ledgerType = c.getString(2)
                            val ledgerId = "ledger_${userId}_${ledgerType.lowercase()}"
                            val rawRef = c.getString(9).ifBlank { "TX-${id.take(6)}" }
                            val seenRefs = usedRefsByLedger.getOrPut(ledgerId) { mutableSetOf() }
                            val uniqueRef = if (seenRefs.add(rawRef)) {
                                rawRef
                            } else {
                                val fallback = "$rawRef-${id.take(4)}"
                                seenRefs.add(fallback)
                                fallback
                            }
                            insertTxStmt.clearBindings()
                            insertTxStmt.bindString(1, id)
                            insertTxStmt.bindString(2, userId)
                            insertTxStmt.bindString(3, ledgerId)
                            insertTxStmt.bindString(4, ledgerType)
                            insertTxStmt.bindString(5, c.getString(3))
                            insertTxStmt.bindString(6, c.getString(4))
                            insertTxStmt.bindString(7, c.getString(5))
                            insertTxStmt.bindLong(8, c.getLong(6))
                            insertTxStmt.bindString(9, c.getString(7))
                            insertTxStmt.bindLong(10, c.getLong(8))
                            insertTxStmt.bindString(11, uniqueRef)
                            insertTxStmt.bindString(12, "tx_$id")
                            if (c.isNull(10)) insertTxStmt.bindNull(13) else insertTxStmt.bindString(13, c.getString(10))
                            insertTxStmt.bindLong(14, c.getLong(11))
                            insertTxStmt.bindLong(15, c.getLong(12))
                            insertTxStmt.bindLong(16, c.getLong(13))
                            insertTxStmt.bindLong(17, c.getLong(14))
                            insertTxStmt.bindString(18, c.getString(15))
                            insertTxStmt.executeInsert()
                        }
                    }
                } finally {
                    insertTxStmt.close()
                }
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_new` RENAME TO `transactions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_userId` ON `transactions` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_ledgerId` ON `transactions` (`ledgerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_personId` ON `transactions` (`personId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_debtId` ON `transactions` (`debtId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_currencyCode` ON `transactions` (`currencyCode`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_ledgerId_referenceCode` ON `transactions` (`ledgerId`, `referenceCode`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_idempotencyKey` ON `transactions` (`idempotencyKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_occurredAtMillis` ON `transactions` (`occurredAtMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_demoData` ON `transactions` (`demoData`)")

                // 6. Create new normalized financial & planning tables
                createNewV2Tables(db)

                // 7. Backfill normalized `payments`, `settlements`, and `credit_limits` from v1 data
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `payments`
                    (`id`, `userId`, `ledgerId`, `debtId`, `personId`, `transactionId`, `currencyCode`, `currencyPrecision`, `amountMinor`, `paymentMethod`, `paidAtMillis`, `notes`, `reversed`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                    SELECT
                        'pay_' || `id`, `userId`, `ledgerId`, `debtId`, `personId`, `id`,
                        `currencyCode`, `currencyPrecision`, `amountMinor`, `paymentMethod`,
                        `occurredAtMillis`, `notes`, `reversed`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`
                    FROM `transactions`
                    WHERE `type` IN ('PAYMENT_RECEIVED', 'PAYMENT_MADE', 'SETTLEMENT')
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `settlements`
                    (`id`, `userId`, `ledgerId`, `debtId`, `personId`, `transactionId`, `currencyCode`, `currencyPrecision`, `kind`, `settledAmountMinor`, `waivedAmountMinor`, `settledAtMillis`, `notes`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                    SELECT
                        'stl_' || `id`, `userId`, `ledgerId`, `debtId`, `personId`, `id`,
                        `currencyCode`, `currencyPrecision`, 'FULL_PAYMENT', `amountMinor`, 0,
                        `occurredAtMillis`, `notes`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`
                    FROM `transactions`
                    WHERE `type` = 'SETTLEMENT'
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `credit_limits`
                    (`id`, `userId`, `ledgerId`, `personId`, `currencyCode`, `currencyPrecision`, `limitMinor`, `warningThresholdPercent`, `criticalThresholdPercent`, `notes`, `active`, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`)
                    SELECT
                        'cl_' || `id`, `userId`, `ledgerId`, `id`, `currencyCode`, 2,
                        `creditLimitMinor`, 75, 90, NULL, 1, `demoData`, `createdAtMillis`, `updatedAtMillis`, `syncStatus`
                    FROM `people`
                    WHERE `creditLimitMinor` IS NOT NULL AND `creditLimitMinor` > 0
                    """.trimIndent()
                )

                // 8. Record non-destructive migration event in AuditLog
                for (uid in existingUserIds) {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `audit_logs`
                        (`id`, `userId`, `ledgerId`, `entityType`, `entityId`, `action`, `summary`, `createdAtMillis`, `demoData`)
                        VALUES (?, ?, NULL, 'DATABASE', 'jeebak_ledger.db', 'MIGRATE', 'Migrated schema from v1 to normalized v2 without data loss', ?, 0)
                        """.trimIndent(),
                        arrayOf<Any>("mig_1_2_$uid", uid, now)
                    )
                }
            } finally {
                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }

        private fun createNewV2Tables(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `payments` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `debtId` TEXT NOT NULL,
                    `personId` TEXT NOT NULL,
                    `transactionId` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `amountMinor` INTEGER NOT NULL,
                    `paymentMethod` TEXT NOT NULL,
                    `paidAtMillis` INTEGER NOT NULL,
                    `notes` TEXT,
                    `reversed` INTEGER NOT NULL,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_userId_ledgerId` ON `payments` (`userId`, `ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_ledgerId` ON `payments` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_debtId` ON `payments` (`debtId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_personId` ON `payments` (`personId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_transactionId` ON `payments` (`transactionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_currencyCode` ON `payments` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_demoData` ON `payments` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `settlements` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `debtId` TEXT NOT NULL,
                    `personId` TEXT NOT NULL,
                    `transactionId` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `kind` TEXT NOT NULL,
                    `settledAmountMinor` INTEGER NOT NULL,
                    `waivedAmountMinor` INTEGER NOT NULL,
                    `settledAtMillis` INTEGER NOT NULL,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_userId_ledgerId` ON `settlements` (`userId`, `ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_ledgerId` ON `settlements` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_debtId` ON `settlements` (`debtId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_personId` ON `settlements` (`personId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_settlements_transactionId` ON `settlements` (`transactionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_currencyCode` ON `settlements` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_demoData` ON `settlements` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `installment_schedules` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `debtId` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `totalPrincipalMinor` INTEGER NOT NULL,
                    `installmentCount` INTEGER NOT NULL,
                    `frequency` TEXT NOT NULL,
                    `startDateMillis` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installment_schedules_userId_ledgerId` ON `installment_schedules` (`userId`, `ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installment_schedules_ledgerId` ON `installment_schedules` (`ledgerId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_installment_schedules_debtId` ON `installment_schedules` (`debtId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installment_schedules_currencyCode` ON `installment_schedules` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installment_schedules_demoData` ON `installment_schedules` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `installments` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `scheduleId` TEXT NOT NULL,
                    `debtId` TEXT NOT NULL,
                    `installmentNumber` INTEGER NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `dueAmountMinor` INTEGER NOT NULL,
                    `paidAmountMinor` INTEGER NOT NULL,
                    `dueDateMillis` INTEGER NOT NULL,
                    `paidAtMillis` INTEGER,
                    `status` TEXT NOT NULL,
                    `paymentId` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`scheduleId`) REFERENCES `installment_schedules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`paymentId`) REFERENCES `payments`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_userId_ledgerId_dueDateMillis` ON `installments` (`userId`, `ledgerId`, `dueDateMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_ledgerId` ON `installments` (`ledgerId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_installments_scheduleId_installmentNumber` ON `installments` (`scheduleId`, `installmentNumber`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_debtId` ON `installments` (`debtId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_paymentId` ON `installments` (`paymentId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_currencyCode` ON `installments` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_demoData` ON `installments` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `credit_limits` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `personId` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `limitMinor` INTEGER NOT NULL,
                    `warningThresholdPercent` INTEGER NOT NULL,
                    `criticalThresholdPercent` INTEGER NOT NULL,
                    `notes` TEXT,
                    `active` INTEGER NOT NULL,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_limits_userId_ledgerId` ON `credit_limits` (`userId`, `ledgerId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_credit_limits_ledgerId_personId_currencyCode` ON `credit_limits` (`ledgerId`, `personId`, `currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_limits_personId` ON `credit_limits` (`personId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_limits_currencyCode` ON `credit_limits` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_limits_demoData` ON `credit_limits` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `payment_promises` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `personId` TEXT NOT NULL,
                    `debtId` TEXT,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `promisedAmountMinor` INTEGER NOT NULL,
                    `promisedDateMillis` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `fulfilledTransactionId` TEXT,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                    FOREIGN KEY(`fulfilledTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_userId_ledgerId_status_promisedDateMillis` ON `payment_promises` (`userId`, `ledgerId`, `status`, `promisedDateMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_ledgerId` ON `payment_promises` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_personId` ON `payment_promises` (`personId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_debtId` ON `payment_promises` (`debtId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_fulfilledTransactionId` ON `payment_promises` (`fulfilledTransactionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_currencyCode` ON `payment_promises` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_promises_demoData` ON `payment_promises` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reminders` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `targetType` TEXT NOT NULL,
                    `targetId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `message` TEXT,
                    `scheduledAtMillis` INTEGER NOT NULL,
                    `snoozedUntilMillis` INTEGER,
                    `status` TEXT NOT NULL,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_userId_ledgerId_status_scheduledAtMillis` ON `reminders` (`userId`, `ledgerId`, `status`, `scheduledAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_ledgerId` ON `reminders` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_targetType_targetId` ON `reminders` (`targetType`, `targetId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_demoData` ON `reminders` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `attachments` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `ownerType` TEXT NOT NULL,
                    `ownerId` TEXT NOT NULL,
                    `fileName` TEXT NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `localUri` TEXT NOT NULL,
                    `sizeBytes` INTEGER NOT NULL,
                    `checksumSha256` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_userId_ownerType_ownerId` ON `attachments` (`userId`, `ownerType`, `ownerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_ledgerId` ON `attachments` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_demoData` ON `attachments` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `income_records` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `sourceName` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `amountMinor` INTEGER NOT NULL,
                    `receivedAtMillis` INTEGER NOT NULL,
                    `recurring` INTEGER NOT NULL,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_records_userId_ledgerId_receivedAtMillis` ON `income_records` (`userId`, `ledgerId`, `receivedAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_records_ledgerId` ON `income_records` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_records_currencyCode` ON `income_records` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_records_demoData` ON `income_records` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expense_records` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `amountMinor` INTEGER NOT NULL,
                    `paymentMethod` TEXT NOT NULL,
                    `spentAtMillis` INTEGER NOT NULL,
                    `recurring` INTEGER NOT NULL,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_records_userId_ledgerId_spentAtMillis` ON `expense_records` (`userId`, `ledgerId`, `spentAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_records_ledgerId` ON `expense_records` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_records_currencyCode` ON `expense_records` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_records_demoData` ON `expense_records` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `budgets` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `periodType` TEXT NOT NULL,
                    `periodKey` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `allocatedMinor` INTEGER NOT NULL,
                    `warningThresholdPercent` INTEGER NOT NULL,
                    `active` INTEGER NOT NULL,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_userId_ledgerId` ON `budgets` (`userId`, `ledgerId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_ledgerId_category_periodKey_currencyCode` ON `budgets` (`ledgerId`, `category`, `periodKey`, `currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_currencyCode` ON `budgets` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_demoData` ON `budgets` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `financial_plans` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `periodStartMillis` INTEGER NOT NULL,
                    `periodEndMillis` INTEGER NOT NULL,
                    `plannedIncomeMinor` INTEGER NOT NULL,
                    `emergencyReserveMinor` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plans_userId_ledgerId_status` ON `financial_plans` (`userId`, `ledgerId`, `status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plans_ledgerId` ON `financial_plans` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plans_currencyCode` ON `financial_plans` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plans_demoData` ON `financial_plans` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `financial_plan_items` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `planId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `targetAmountMinor` INTEGER NOT NULL,
                    `allocatedAmountMinor` INTEGER NOT NULL,
                    `priorityOrder` INTEGER NOT NULL,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`planId`) REFERENCES `financial_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plan_items_userId_planId_priorityOrder` ON `financial_plan_items` (`userId`, `planId`, `priorityOrder`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plan_items_ledgerId` ON `financial_plan_items` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plan_items_planId` ON `financial_plan_items` (`planId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plan_items_currencyCode` ON `financial_plan_items` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_plan_items_demoData` ON `financial_plan_items` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `savings_goals` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `currencyCode` TEXT NOT NULL,
                    `currencyPrecision` INTEGER NOT NULL,
                    `targetAmountMinor` INTEGER NOT NULL,
                    `savedAmountMinor` INTEGER NOT NULL,
                    `targetDateMillis` INTEGER,
                    `status` TEXT NOT NULL,
                    `notes` TEXT,
                    `demoData` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`currencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_userId_ledgerId_status` ON `savings_goals` (`userId`, `ledgerId`, `status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_ledgerId` ON `savings_goals` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_currencyCode` ON `savings_goals` (`currencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_demoData` ON `savings_goals` (`demoData`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `exchange_rates` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT,
                    `baseCurrencyCode` TEXT NOT NULL,
                    `quoteCurrencyCode` TEXT NOT NULL,
                    `rate` TEXT NOT NULL,
                    `roundingMode` TEXT NOT NULL,
                    `source` TEXT NOT NULL,
                    `effectiveAtMillis` INTEGER NOT NULL,
                    `notes` TEXT,
                    `createdAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`baseCurrencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`quoteCurrencyCode`) REFERENCES `currencies`(`code`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exchange_rates_userId_baseCurrencyCode_quoteCurrencyCode_effectiveAtMillis` ON `exchange_rates` (`userId`, `baseCurrencyCode`, `quoteCurrencyCode`, `effectiveAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exchange_rates_baseCurrencyCode` ON `exchange_rates` (`baseCurrencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exchange_rates_quoteCurrencyCode` ON `exchange_rates` (`quoteCurrencyCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exchange_rates_ledgerId` ON `exchange_rates` (`ledgerId`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `audit_logs` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT,
                    `entityType` TEXT NOT NULL,
                    `entityId` TEXT NOT NULL,
                    `action` TEXT NOT NULL,
                    `summary` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `demoData` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`ledgerId`) REFERENCES `ledgers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_userId_createdAtMillis` ON `audit_logs` (`userId`, `createdAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_ledgerId` ON `audit_logs` (`ledgerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_entityType_entityId` ON `audit_logs` (`entityType`, `entityId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_demoData` ON `audit_logs` (`demoData`)")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `credit_limits` ADD COLUMN `blockOnExceed` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `reminders` ADD COLUMN `repeatRule` TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE `reminders` ADD COLUMN `workRequestId` TEXT")
            val now = System.currentTimeMillis()
            val users = mutableListOf<String>()
            db.query("SELECT DISTINCT `userId` FROM `user_profiles`").use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { users.add(it) }
                }
            }
            for (uid in users) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `audit_logs`
                    (`id`, `userId`, `ledgerId`, `entityType`, `entityId`, `action`, `summary`, `createdAtMillis`, `demoData`)
                    VALUES (?, ?, NULL, 'DATABASE', 'jeebak_ledger.db', 'MIGRATE', 'Migrated schema from v2 to v3 (credit blocking & reminder scheduling)', ?, 0)
                    """.trimIndent(),
                    arrayOf<Any>("mig_2_3_$uid", uid, now)
                )
            }
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sync_queue` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ledgerId` TEXT,
                    `entityType` TEXT NOT NULL,
                    `entityId` TEXT NOT NULL,
                    `operation` TEXT NOT NULL,
                    `dedupeKey` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `attempts` INTEGER NOT NULL,
                    `maxAttempts` INTEGER NOT NULL,
                    `nextRetryAtMillis` INTEGER NOT NULL,
                    `lastError` TEXT,
                    `originDeviceId` TEXT NOT NULL,
                    `createdByUserId` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_queue_dedupeKey` ON `sync_queue` (`dedupeKey`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_userId_status_nextRetryAtMillis` ON `sync_queue` (`userId`, `status`, `nextRetryAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_entityType_entityId` ON `sync_queue` (`entityType`, `entityId`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sync_conflicts` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `entityType` TEXT NOT NULL,
                    `entityId` TEXT NOT NULL,
                    `localSummary` TEXT NOT NULL,
                    `remoteSummary` TEXT NOT NULL,
                    `localUpdatedAtMillis` INTEGER NOT NULL,
                    `remoteUpdatedAtMillis` INTEGER NOT NULL,
                    `originUserId` TEXT NOT NULL,
                    `resolution` TEXT NOT NULL,
                    `detectedAtMillis` INTEGER NOT NULL,
                    `resolvedAtMillis` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_conflicts_userId_detectedAtMillis` ON `sync_conflicts` (`userId`, `detectedAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_conflicts_entityType_entityId` ON `sync_conflicts` (`entityType`, `entityId`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `shared_ledger_members` (
                    `id` TEXT NOT NULL,
                    `ledgerId` TEXT NOT NULL,
                    `ownerUserId` TEXT NOT NULL,
                    `memberUserId` TEXT NOT NULL,
                    `memberEmail` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `role` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `invitedByUserId` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `revokedAtMillis` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_shared_ledger_members_ledgerId_memberUserId` ON `shared_ledger_members` (`ledgerId`, `memberUserId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_shared_ledger_members_ownerUserId` ON `shared_ledger_members` (`ownerUserId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_shared_ledger_members_status` ON `shared_ledger_members` (`status`)")
        }
    }
}
