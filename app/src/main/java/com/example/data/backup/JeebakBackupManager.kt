package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.AttachmentEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CreditLimitEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.DebtEntity
import com.example.data.local.ExchangeRateEntity
import com.example.data.local.ExpenseRecordEntity
import com.example.data.local.FinancialPlanEntity
import com.example.data.local.FinancialPlanItemEntity
import com.example.data.local.IncomeRecordEntity
import com.example.data.local.InstallmentEntity
import com.example.data.local.InstallmentScheduleEntity
import com.example.data.local.LedgerEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentPromiseEntity
import com.example.data.local.PersonEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.SettlementEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.UserProfileEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.storage.SafeAttachmentStorage
import com.example.domain.model.LedgerFilter
import com.example.domain.model.ThemeMode
import com.example.domain.model.UsageMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

data class BackupPreviewSummary(
    val schemaVersion: Int,
    val createdAtMillis: Long,
    val wasEncrypted: Boolean,
    val sha256Checksum: String,
    val ledgerCount: Int,
    val personCount: Int,
    val debtCount: Int,
    val transactionCount: Int,
    val paymentCount: Int,
    val reminderCount: Int,
    val attachmentCount: Int,
    val embeddedAttachmentFilesCount: Int,
    val includesSettings: Boolean
)

data class BackupWriteResult(
    val fileSizeBytes: Long,
    val sha256Checksum: String,
    val summary: BackupPreviewSummary
)

data class ParsedBackupBundle(
    val preview: BackupPreviewSummary,
    internal val rootJson: JSONObject
)

/**
 * Full-fidelity local backup & restore engine for JEEBAK.
 * Covers ledgers, people, debts, transactions, payments, settlements, installments, credit limits,
 * promises, reminders, attachments (optional embedded private copies), planning, exchange rates,
 * audit logs, and non-sensitive user preferences.
 *
 * Security guarantees:
 * - Never exports PIN verifiers, biometric keys, or authentication tokens.
 * - Defaults to AES-256-GCM + PBKDF2-HMAC-SHA256 authenticated encryption via BackupCryptoEngine.
 * - Validates schema version, monetary bounds, and attachment path safety before any overwrite.
 * - Restores strictly inside a single atomic Room transaction.
 */
class JeebakBackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val prefsRepo: UserPreferencesRepository
) {
    companion object {
        const val SCHEMA_VERSION = 2
        const val MAX_EMBEDDED_ATTACHMENT_TOTAL_BYTES = 20L * 1024L * 1024L // 20 MB cap
        private const val ATTACHMENTS_DIR = "attachments"
    }

    suspend fun createBackupBytes(
        userId: String,
        preferences: UserPreferences,
        passphrase: CharArray?,
        includeAttachments: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Pair<ByteArray, BackupWriteResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val payloadObj = buildPayloadJson(userId, preferences, includeAttachments, nowMillis)
            val payloadString = payloadObj.toString()
            val (encoded, checksum) = BackupCryptoEngine.encode(payloadString, passphrase)
            val summary = buildPreviewFromJson(
                root = payloadObj,
                wasEncrypted = passphrase != null && passphrase.isNotEmpty(),
                checksum = checksum
            )
            encoded to BackupWriteResult(
                fileSizeBytes = encoded.size.toLong(),
                sha256Checksum = checksum,
                summary = summary
            )
        }
    }

    suspend fun writeBackupToSafUri(
        destinationUri: Uri,
        userId: String,
        preferences: UserPreferences,
        passphrase: CharArray?,
        includeAttachments: Boolean = true
    ): Result<BackupWriteResult> = withContext(Dispatchers.IO) {
        val created = createBackupBytes(userId, preferences, passphrase, includeAttachments)
        created.fold(
            onFailure = { Result.failure(it) },
            onSuccess = { (bytes, result) ->
                runCatching {
                    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Unable to open destination file for backup.")
                    result
                }
            }
        )
    }

    suspend fun readBytesFromSafUri(sourceUri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val maxRead = BackupCryptoEngine.MAX_COMPRESSED_BYTES + 1024
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val bos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > maxRead) {
                        throw BackupCryptoException(
                            BackupCryptoError.PAYLOAD_TOO_LARGE,
                            "Selected backup file exceeds maximum supported size."
                        )
                    }
                    bos.write(buf, 0, read)
                }
                bos.toByteArray()
            } ?: error("Unable to read selected backup file.")
        }
    }

    suspend fun inspectAndValidateBackup(
        fileBytes: ByteArray,
        passphrase: CharArray?
    ): Result<ParsedBackupBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val envelope = BackupCryptoEngine.decode(fileBytes, passphrase)
            val root = JSONObject(envelope.payloadJson)
            val schemaVersion = root.optInt("schemaVersion", -1)
            if (schemaVersion !in 1..SCHEMA_VERSION) {
                throw IllegalArgumentException("Unsupported backup schema version: $schemaVersion")
            }
            validateMonetarySanity(root)
            val preview = buildPreviewFromJson(
                root = root,
                wasEncrypted = envelope.wasEncrypted,
                checksum = envelope.sha256Checksum
            )
            ParsedBackupBundle(preview = preview, rootJson = root)
        }
    }

    suspend fun restoreFromBackup(
        bundle: ParsedBackupBundle,
        targetUserId: String,
        restoreSettings: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<BackupPreviewSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val root = bundle.rootJson
            val tables = root.getJSONObject("tables")

            // Decode & write embedded attachment files safely first, mapping old attachmentId -> new safe URI
            val restoredAttachmentUris = mutableMapOf<String, String>()
            val embeddedMap = root.optJSONObject("embeddedAttachments")
            if (embeddedMap != null) {
                val attachmentsDir = File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
                val canonicalDir = attachmentsDir.canonicalFile
                val keys = embeddedMap.keys()
                while (keys.hasNext()) {
                    val attId = keys.next()
                    val obj = embeddedMap.optJSONObject(attId) ?: continue
                    val mime = obj.optString("mimeType").trim().lowercase()
                    if (!SafeAttachmentStorage.isMimeTypeAllowed(mime)) continue
                    val b64 = obj.optString("dataBase64")
                    if (b64.isBlank()) continue
                    val bytes = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull() ?: continue
                    if (bytes.isEmpty() || bytes.size > 15 * 1024 * 1024) continue
                    val ext = SafeAttachmentStorage.extensionForMime(mime)
                    val targetFile = File(attachmentsDir, "restored_${UUID.randomUUID().toString().replace("-", "").take(16)}.$ext")
                    if (!targetFile.canonicalFile.path.startsWith(canonicalDir.path + File.separator)) continue
                    FileOutputStream(targetFile).use { it.write(bytes) }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
                    restoredAttachmentUris[attId] = uri.toString()
                }
            }

            // Parse all entities cleanly before touching the database
            val currencies = parseCurrencies(tables.optJSONArray("currencies"))
            val profile = tables.optJSONObject("userProfile")?.let { parseUserProfile(it, targetUserId) }
            val ledgers = parseLedgers(tables.optJSONArray("ledgers"), targetUserId)
            val people = parsePeople(tables.optJSONArray("people"), targetUserId)
            val debts = parseDebts(tables.optJSONArray("debts"), targetUserId)
            val transactions = parseTransactions(tables.optJSONArray("transactions"), targetUserId)
            val payments = parsePayments(tables.optJSONArray("payments"), targetUserId)
            val settlements = parseSettlements(tables.optJSONArray("settlements"), targetUserId)
            val schedules = parseSchedules(tables.optJSONArray("installmentSchedules"), targetUserId)
            val installments = parseInstallments(tables.optJSONArray("installments"), targetUserId)
            val creditLimits = parseCreditLimits(tables.optJSONArray("creditLimits"), targetUserId)
            val promises = parsePromises(tables.optJSONArray("paymentPromises"), targetUserId)
            val reminders = parseReminders(tables.optJSONArray("reminders"), targetUserId)
            val attachments = parseAttachments(tables.optJSONArray("attachments"), targetUserId, restoredAttachmentUris)
            val incomeRecords = parseIncome(tables.optJSONArray("incomeRecords"), targetUserId)
            val expenseRecords = parseExpenses(tables.optJSONArray("expenseRecords"), targetUserId)
            val budgets = parseBudgets(tables.optJSONArray("budgets"), targetUserId)
            val plans = parsePlans(tables.optJSONArray("financialPlans"), targetUserId)
            val planItems = parsePlanItems(tables.optJSONArray("financialPlanItems"), targetUserId)
            val goals = parseGoals(tables.optJSONArray("savingsGoals"), targetUserId)
            val rates = parseExchangeRates(tables.optJSONArray("exchangeRates"), targetUserId)
            val auditLogs = parseAuditLogs(tables.optJSONArray("auditLogs"), targetUserId)

            val backupDao = db.backupDao()
            db.withTransaction {
                // Child-before-parent delete satisfies all ON DELETE RESTRICT foreign keys
                backupDao.deleteProductionInstallments(targetUserId)
                backupDao.deleteProductionSchedules(targetUserId)
                backupDao.deleteProductionPromises(targetUserId)
                backupDao.deleteProductionReminders(targetUserId)
                backupDao.deleteProductionAttachments(targetUserId)
                backupDao.deleteProductionCreditLimits(targetUserId)
                backupDao.deleteProductionSettlements(targetUserId)
                backupDao.deleteProductionPayments(targetUserId)
                backupDao.deleteProductionTransactions(targetUserId)
                backupDao.deleteProductionDebts(targetUserId)
                backupDao.deleteProductionPeople(targetUserId)
                backupDao.deleteProductionPlanItems(targetUserId)
                backupDao.deleteProductionPlans(targetUserId)
                backupDao.deleteProductionSavingsGoals(targetUserId)
                backupDao.deleteProductionBudgets(targetUserId)
                backupDao.deleteProductionExpenses(targetUserId)
                backupDao.deleteProductionIncome(targetUserId)
                backupDao.deleteProductionExchangeRates(targetUserId)
                backupDao.deleteProductionAuditLogs(targetUserId)
                backupDao.deleteProductionLedgers(targetUserId)

                // Parent-before-child insert
                if (currencies.isNotEmpty()) backupDao.upsertCurrencies(currencies)
                profile?.let { backupDao.upsertUserProfile(it) }
                if (ledgers.isNotEmpty()) backupDao.upsertLedgers(ledgers)
                if (people.isNotEmpty()) backupDao.upsertPeople(people)
                if (debts.isNotEmpty()) backupDao.upsertDebts(debts)
                if (transactions.isNotEmpty()) backupDao.upsertTransactions(transactions)
                if (payments.isNotEmpty()) backupDao.upsertPayments(payments)
                if (settlements.isNotEmpty()) backupDao.upsertSettlements(settlements)
                if (schedules.isNotEmpty()) backupDao.upsertSchedules(schedules)
                if (installments.isNotEmpty()) backupDao.upsertInstallments(installments)
                if (creditLimits.isNotEmpty()) backupDao.upsertCreditLimits(creditLimits)
                if (promises.isNotEmpty()) backupDao.upsertPromises(promises)
                if (reminders.isNotEmpty()) backupDao.upsertReminders(reminders)
                if (attachments.isNotEmpty()) backupDao.upsertAttachments(attachments)
                if (incomeRecords.isNotEmpty()) backupDao.upsertIncomeRecords(incomeRecords)
                if (expenseRecords.isNotEmpty()) backupDao.upsertExpenseRecords(expenseRecords)
                if (budgets.isNotEmpty()) backupDao.upsertBudgets(budgets)
                if (plans.isNotEmpty()) backupDao.upsertPlans(plans)
                if (planItems.isNotEmpty()) backupDao.upsertPlanItems(planItems)
                if (goals.isNotEmpty()) backupDao.upsertSavingsGoals(goals)
                if (rates.isNotEmpty()) backupDao.upsertExchangeRates(rates)
                if (auditLogs.isNotEmpty()) backupDao.upsertAuditLogs(auditLogs)

                // Append immutable restore audit trail entry
                backupDao.upsertAuditLogs(
                    listOf(
                        AuditLogEntity(
                            id = "aud_restore_${UUID.randomUUID().toString().take(12)}",
                            userId = targetUserId,
                            ledgerId = ledgers.firstOrNull()?.id,
                            entityType = "BACKUP",
                            entityId = bundle.preview.sha256Checksum.take(16),
                            action = "RESTORE",
                            summary = "Restored backup (${bundle.preview.personCount} people, ${bundle.preview.debtCount} debts, ${bundle.preview.transactionCount} txs)",
                            createdAtMillis = nowMillis,
                            demoData = false
                        )
                    )
                )
            }

            // Restore non-sensitive preferences only (NEVER PIN/biometric/auth credentials)
            if (restoreSettings) {
                root.optJSONObject("settings")?.let { s ->
                    s.optString("languageTag").takeIf { it == "ar" || it == "en" }?.let { prefsRepo.setLanguageTag(it) }
                    s.optString("themeMode").takeIf { it.isNotBlank() }?.let { prefsRepo.setThemeMode(ThemeMode.fromRaw(it)) }
                    s.optString("usageMode").takeIf { it.isNotBlank() }?.let { prefsRepo.setUsageMode(UsageMode.fromRaw(it)) }
                    if (s.has("hideBalances")) prefsRepo.setHideBalances(s.optBoolean("hideBalances", false))
                    s.optString("ledgerFilter").takeIf { it.isNotBlank() }?.let {
                        runCatching { prefsRepo.setLedgerFilter(LedgerFilter.valueOf(it)) }
                    }
                    if (s.has("notificationsEnabled")) prefsRepo.setNotificationsEnabled(s.optBoolean("notificationsEnabled", true))
                    if (s.has("remindUpcomingDaysBefore")) prefsRepo.setRemindUpcomingDaysBefore(s.optInt("remindUpcomingDaysBefore", 2))
                    if (s.has("installmentAlertsEnabled")) prefsRepo.setInstallmentAlertsEnabled(s.optBoolean("installmentAlertsEnabled", true))
                    if (s.has("promiseAlertsEnabled")) prefsRepo.setPromiseAlertsEnabled(s.optBoolean("promiseAlertsEnabled", true))
                    if (s.has("creditAlertsEnabled")) prefsRepo.setCreditAlertsEnabled(s.optBoolean("creditAlertsEnabled", true))
                    if (s.has("lockScreenHideWidgets")) prefsRepo.setLockScreenHideWidgets(s.optBoolean("lockScreenHideWidgets", true))
                }
            }

            bundle.preview
        }
    }

    private suspend fun buildPayloadJson(
        userId: String,
        preferences: UserPreferences,
        includeAttachments: Boolean,
        nowMillis: Long
    ): JSONObject {
        val backupDao = db.backupDao()
        val ledgerDao = db.ledgerDao()

        val currencies = backupDao.getAllCurrenciesOnce()
        val profile = backupDao.getUserProfileOnce(userId)
        val ledgers = backupDao.getLedgersOnce(userId)
        val people = ledgerDao.getAllPeopleOnce(userId)
        val debts = ledgerDao.getAllDebtsOnce(userId)
        val transactions = ledgerDao.getAllTransactionsOnce(userId)
        val payments = backupDao.getPaymentsOnce(userId)
        val settlements = backupDao.getSettlementsOnce(userId)
        val schedules = backupDao.getSchedulesOnce(userId)
        val installments = backupDao.getInstallmentsOnce(userId)
        val creditLimits = backupDao.getCreditLimitsOnce(userId)
        val promises = backupDao.getPromisesOnce(userId)
        val reminders = backupDao.getRemindersOnce(userId)
        val attachments = backupDao.getAttachmentsOnce(userId)
        val incomeRecords = backupDao.getIncomeRecordsOnce(userId)
        val expenseRecords = backupDao.getExpenseRecordsOnce(userId)
        val budgets = backupDao.getBudgetsOnce(userId)
        val plans = backupDao.getPlansOnce(userId)
        val planItems = backupDao.getPlanItemsOnce(userId)
        val goals = backupDao.getSavingsGoalsOnce(userId)
        val rates = backupDao.getExchangeRatesOnce(userId)
        val auditLogs = backupDao.getAuditLogsOnce(userId)

        val tables = JSONObject().apply {
            put("currencies", JSONArray().apply {
                currencies.forEach { c ->
                    put(JSONObject().apply {
                        put("code", c.code); put("nameAr", c.nameAr); put("nameEn", c.nameEn)
                        put("symbolAr", c.symbolAr); put("symbolEn", c.symbolEn)
                        put("minorUnitDigits", c.minorUnitDigits); put("enabled", c.enabled); put("sortOrder", c.sortOrder)
                    })
                }
            })
            profile?.let { p ->
                put("userProfile", JSONObject().apply {
                    put("displayName", p.displayName); put("email", p.email)
                    put("defaultCurrencyCode", p.defaultCurrencyCode); put("usageMode", p.usageMode)
                    put("languageTag", p.languageTag); put("activeLedgerId", p.activeLedgerId)
                    put("createdAtMillis", p.createdAtMillis); put("updatedAtMillis", p.updatedAtMillis)
                    put("syncStatus", p.syncStatus)
                })
            }
            put("ledgers", JSONArray().apply {
                ledgers.forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id); put("name", l.name); put("type", l.type)
                        put("defaultCurrencyCode", l.defaultCurrencyCode); put("archived", l.archived)
                        put("createdAtMillis", l.createdAtMillis); put("updatedAtMillis", l.updatedAtMillis)
                        put("syncStatus", l.syncStatus)
                    })
                }
            })
            put("people", JSONArray().apply {
                people.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("ledgerId", p.ledgerId); put("ledgerType", p.ledgerType)
                        put("currencyCode", p.currencyCode); put("name", p.name)
                        put("normalizedIdentityKey", p.normalizedIdentityKey); put("phone", p.phone)
                        put("relationshipType", p.relationshipType); put("creditLimitMinor", p.creditLimitMinor)
                        put("notes", p.notes); put("archived", p.archived)
                        put("createdAtMillis", p.createdAtMillis); put("updatedAtMillis", p.updatedAtMillis)
                        put("syncStatus", p.syncStatus)
                    })
                }
            })
            put("debts", JSONArray().apply {
                debts.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id); put("ledgerId", d.ledgerId); put("ledgerType", d.ledgerType)
                        put("personId", d.personId); put("direction", d.direction)
                        put("currencyCode", d.currencyCode); put("currencyPrecision", d.currencyPrecision)
                        put("title", d.title); put("principalMinor", d.principalMinor); put("remainingMinor", d.remainingMinor)
                        put("status", d.status); put("dueDateMillis", d.dueDateMillis); put("notes", d.notes)
                        put("hasInstallments", d.hasInstallments)
                        put("createdAtMillis", d.createdAtMillis); put("updatedAtMillis", d.updatedAtMillis)
                        put("syncStatus", d.syncStatus)
                    })
                }
            })
            put("transactions", JSONArray().apply {
                transactions.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id); put("ledgerId", t.ledgerId); put("ledgerType", t.ledgerType)
                        put("personId", t.personId); put("debtId", t.debtId); put("type", t.type)
                        put("currencyCode", t.currencyCode); put("currencyPrecision", t.currencyPrecision)
                        put("amountMinor", t.amountMinor); put("paymentMethod", t.paymentMethod)
                        put("balanceAfterMinor", t.balanceAfterMinor); put("referenceCode", t.referenceCode)
                        put("idempotencyKey", t.idempotencyKey); put("notes", t.notes)
                        put("occurredAtMillis", t.occurredAtMillis); put("reversed", t.reversed)
                        put("createdAtMillis", t.createdAtMillis); put("updatedAtMillis", t.updatedAtMillis)
                        put("syncStatus", t.syncStatus)
                    })
                }
            })
            put("payments", JSONArray().apply {
                payments.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("ledgerId", p.ledgerId); put("debtId", p.debtId)
                        put("personId", p.personId); put("transactionId", p.transactionId)
                        put("currencyCode", p.currencyCode); put("currencyPrecision", p.currencyPrecision)
                        put("amountMinor", p.amountMinor); put("paymentMethod", p.paymentMethod)
                        put("paidAtMillis", p.paidAtMillis); put("notes", p.notes); put("reversed", p.reversed)
                        put("createdAtMillis", p.createdAtMillis); put("updatedAtMillis", p.updatedAtMillis)
                        put("syncStatus", p.syncStatus)
                    })
                }
            })
            put("settlements", JSONArray().apply {
                settlements.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("ledgerId", s.ledgerId); put("debtId", s.debtId)
                        put("personId", s.personId); put("transactionId", s.transactionId)
                        put("currencyCode", s.currencyCode); put("currencyPrecision", s.currencyPrecision)
                        put("kind", s.kind); put("settledAmountMinor", s.settledAmountMinor)
                        put("waivedAmountMinor", s.waivedAmountMinor); put("settledAtMillis", s.settledAtMillis)
                        put("notes", s.notes); put("createdAtMillis", s.createdAtMillis)
                        put("updatedAtMillis", s.updatedAtMillis); put("syncStatus", s.syncStatus)
                    })
                }
            })
            put("installmentSchedules", JSONArray().apply {
                schedules.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("ledgerId", s.ledgerId); put("debtId", s.debtId)
                        put("currencyCode", s.currencyCode); put("currencyPrecision", s.currencyPrecision)
                        put("totalPrincipalMinor", s.totalPrincipalMinor); put("installmentCount", s.installmentCount)
                        put("frequency", s.frequency); put("startDateMillis", s.startDateMillis)
                        put("status", s.status); put("notes", s.notes)
                        put("createdAtMillis", s.createdAtMillis); put("updatedAtMillis", s.updatedAtMillis)
                        put("syncStatus", s.syncStatus)
                    })
                }
            })
            put("installments", JSONArray().apply {
                installments.forEach { i ->
                    put(JSONObject().apply {
                        put("id", i.id); put("ledgerId", i.ledgerId); put("scheduleId", i.scheduleId)
                        put("debtId", i.debtId); put("installmentNumber", i.installmentNumber)
                        put("currencyCode", i.currencyCode); put("currencyPrecision", i.currencyPrecision)
                        put("dueAmountMinor", i.dueAmountMinor); put("paidAmountMinor", i.paidAmountMinor)
                        put("dueDateMillis", i.dueDateMillis); put("paidAtMillis", i.paidAtMillis)
                        put("status", i.status); put("paymentId", i.paymentId)
                        put("createdAtMillis", i.createdAtMillis); put("updatedAtMillis", i.updatedAtMillis)
                        put("syncStatus", i.syncStatus)
                    })
                }
            })
            put("creditLimits", JSONArray().apply {
                creditLimits.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("ledgerId", c.ledgerId); put("personId", c.personId)
                        put("currencyCode", c.currencyCode); put("currencyPrecision", c.currencyPrecision)
                        put("limitMinor", c.limitMinor); put("warningThresholdPercent", c.warningThresholdPercent)
                        put("criticalThresholdPercent", c.criticalThresholdPercent); put("blockOnExceed", c.blockOnExceed)
                        put("notes", c.notes); put("active", c.active)
                        put("createdAtMillis", c.createdAtMillis); put("updatedAtMillis", c.updatedAtMillis)
                        put("syncStatus", c.syncStatus)
                    })
                }
            })
            put("paymentPromises", JSONArray().apply {
                promises.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("ledgerId", p.ledgerId); put("personId", p.personId)
                        put("debtId", p.debtId); put("currencyCode", p.currencyCode)
                        put("currencyPrecision", p.currencyPrecision); put("promisedAmountMinor", p.promisedAmountMinor)
                        put("promisedDateMillis", p.promisedDateMillis); put("status", p.status)
                        put("fulfilledTransactionId", p.fulfilledTransactionId); put("notes", p.notes)
                        put("createdAtMillis", p.createdAtMillis); put("updatedAtMillis", p.updatedAtMillis)
                        put("syncStatus", p.syncStatus)
                    })
                }
            })
            put("reminders", JSONArray().apply {
                reminders.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id); put("ledgerId", r.ledgerId); put("targetType", r.targetType)
                        put("targetId", r.targetId); put("title", r.title); put("message", r.message)
                        put("scheduledAtMillis", r.scheduledAtMillis); put("snoozedUntilMillis", r.snoozedUntilMillis)
                        put("repeatRule", r.repeatRule); put("status", r.status)
                        put("createdAtMillis", r.createdAtMillis); put("updatedAtMillis", r.updatedAtMillis)
                        put("syncStatus", r.syncStatus)
                    })
                }
            })
            put("attachments", JSONArray().apply {
                attachments.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("ledgerId", a.ledgerId); put("ownerType", a.ownerType)
                        put("ownerId", a.ownerId); put("fileName", a.fileName); put("mimeType", a.mimeType)
                        put("localUri", a.localUri); put("sizeBytes", a.sizeBytes); put("checksumSha256", a.checksumSha256)
                        put("createdAtMillis", a.createdAtMillis); put("updatedAtMillis", a.updatedAtMillis)
                        put("syncStatus", a.syncStatus)
                    })
                }
            })
            put("incomeRecords", JSONArray().apply {
                incomeRecords.forEach { i ->
                    put(JSONObject().apply {
                        put("id", i.id); put("ledgerId", i.ledgerId); put("sourceName", i.sourceName)
                        put("category", i.category); put("currencyCode", i.currencyCode)
                        put("currencyPrecision", i.currencyPrecision); put("amountMinor", i.amountMinor)
                        put("receivedAtMillis", i.receivedAtMillis); put("recurring", i.recurring)
                        put("notes", i.notes); put("createdAtMillis", i.createdAtMillis)
                        put("updatedAtMillis", i.updatedAtMillis); put("syncStatus", i.syncStatus)
                    })
                }
            })
            put("expenseRecords", JSONArray().apply {
                expenseRecords.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id); put("ledgerId", e.ledgerId); put("title", e.title)
                        put("category", e.category); put("currencyCode", e.currencyCode)
                        put("currencyPrecision", e.currencyPrecision); put("amountMinor", e.amountMinor)
                        put("paymentMethod", e.paymentMethod); put("spentAtMillis", e.spentAtMillis)
                        put("recurring", e.recurring); put("notes", e.notes)
                        put("createdAtMillis", e.createdAtMillis); put("updatedAtMillis", e.updatedAtMillis)
                        put("syncStatus", e.syncStatus)
                    })
                }
            })
            put("budgets", JSONArray().apply {
                budgets.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id); put("ledgerId", b.ledgerId); put("category", b.category)
                        put("periodType", b.periodType); put("periodKey", b.periodKey)
                        put("currencyCode", b.currencyCode); put("currencyPrecision", b.currencyPrecision)
                        put("allocatedMinor", b.allocatedMinor); put("warningThresholdPercent", b.warningThresholdPercent)
                        put("active", b.active); put("createdAtMillis", b.createdAtMillis)
                        put("updatedAtMillis", b.updatedAtMillis); put("syncStatus", b.syncStatus)
                    })
                }
            })
            put("financialPlans", JSONArray().apply {
                plans.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("ledgerId", p.ledgerId); put("name", p.name)
                        put("currencyCode", p.currencyCode); put("currencyPrecision", p.currencyPrecision)
                        put("periodStartMillis", p.periodStartMillis); put("periodEndMillis", p.periodEndMillis)
                        put("plannedIncomeMinor", p.plannedIncomeMinor); put("emergencyReserveMinor", p.emergencyReserveMinor)
                        put("status", p.status); put("notes", p.notes)
                        put("createdAtMillis", p.createdAtMillis); put("updatedAtMillis", p.updatedAtMillis)
                        put("syncStatus", p.syncStatus)
                    })
                }
            })
            put("financialPlanItems", JSONArray().apply {
                planItems.forEach { i ->
                    put(JSONObject().apply {
                        put("id", i.id); put("ledgerId", i.ledgerId); put("planId", i.planId)
                        put("title", i.title); put("category", i.category); put("currencyCode", i.currencyCode)
                        put("currencyPrecision", i.currencyPrecision); put("targetAmountMinor", i.targetAmountMinor)
                        put("allocatedAmountMinor", i.allocatedAmountMinor); put("priorityOrder", i.priorityOrder)
                        put("createdAtMillis", i.createdAtMillis); put("updatedAtMillis", i.updatedAtMillis)
                        put("syncStatus", i.syncStatus)
                    })
                }
            })
            put("savingsGoals", JSONArray().apply {
                goals.forEach { g ->
                    put(JSONObject().apply {
                        put("id", g.id); put("ledgerId", g.ledgerId); put("name", g.name)
                        put("currencyCode", g.currencyCode); put("currencyPrecision", g.currencyPrecision)
                        put("targetAmountMinor", g.targetAmountMinor); put("savedAmountMinor", g.savedAmountMinor)
                        put("targetDateMillis", g.targetDateMillis); put("status", g.status)
                        put("notes", g.notes); put("createdAtMillis", g.createdAtMillis)
                        put("updatedAtMillis", g.updatedAtMillis); put("syncStatus", g.syncStatus)
                    })
                }
            })
            put("exchangeRates", JSONArray().apply {
                rates.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id); put("ledgerId", r.ledgerId)
                        put("baseCurrencyCode", r.baseCurrencyCode); put("quoteCurrencyCode", r.quoteCurrencyCode)
                        put("rate", r.rate.toPlainString()); put("roundingMode", r.roundingMode.name)
                        put("source", r.source); put("effectiveAtMillis", r.effectiveAtMillis)
                        put("notes", r.notes); put("createdAtMillis", r.createdAtMillis)
                    })
                }
            })
            put("auditLogs", JSONArray().apply {
                auditLogs.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("ledgerId", a.ledgerId); put("entityType", a.entityType)
                        put("entityId", a.entityId); put("action", a.action); put("summary", a.summary)
                        put("createdAtMillis", a.createdAtMillis)
                    })
                }
            })
        }

        // Non-sensitive preferences ONLY (no PIN hashes, no biometric keys, no auth tokens)
        val settingsObj = JSONObject().apply {
            put("languageTag", preferences.languageTag)
            put("hideBalances", preferences.hideBalances)
            put("ledgerFilter", preferences.ledgerFilter.name)
            put("themeMode", preferences.themeMode.name)
            put("usageMode", preferences.usageMode.name)
            put("notificationsEnabled", preferences.notificationsEnabled)
            put("remindUpcomingDaysBefore", preferences.remindUpcomingDaysBefore)
            put("installmentAlertsEnabled", preferences.installmentAlertsEnabled)
            put("promiseAlertsEnabled", preferences.promiseAlertsEnabled)
            put("creditAlertsEnabled", preferences.creditAlertsEnabled)
            put("lockScreenHideWidgets", preferences.lockScreenHideWidgets)
        }

        // Optional embedded private attachments (bounded total size)
        val embeddedAttachments = JSONObject()
        if (includeAttachments) {
            var totalEmbedded = 0L
            for (att in attachments) {
                if (!SafeAttachmentStorage.isMimeTypeAllowed(att.mimeType)) continue
                val parsed = runCatching { Uri.parse(att.localUri) }.getOrNull() ?: continue
                if (parsed.authority != "${context.packageName}.fileprovider") continue
                val bytes = runCatching {
                    context.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
                }.getOrNull() ?: continue
                if (bytes.isEmpty() || totalEmbedded + bytes.size > MAX_EMBEDDED_ATTACHMENT_TOTAL_BYTES) continue
                totalEmbedded += bytes.size
                embeddedAttachments.put(
                    att.id,
                    JSONObject().apply {
                        put("mimeType", att.mimeType)
                        put("fileName", SafeAttachmentStorage.sanitizeDisplayName(att.fileName, att.mimeType))
                        put("dataBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    }
                )
            }
        }

        return JSONObject().apply {
            put("app", "JEEBAK")
            put("schemaVersion", SCHEMA_VERSION)
            put("createdAtMillis", nowMillis)
            put("tables", tables)
            put("settings", settingsObj)
            put("embeddedAttachments", embeddedAttachments)
        }
    }

    private fun validateMonetarySanity(root: JSONObject) {
        val tables = root.optJSONObject("tables")
            ?: throw IllegalArgumentException("Backup is missing 'tables' section.")
        val debts = tables.optJSONArray("debts") ?: JSONArray()
        for (i in 0 until debts.length()) {
            val d = debts.getJSONObject(i)
            val principal = d.getLong("principalMinor")
            val remaining = d.getLong("remainingMinor")
            require(principal > 0L) { "Invalid debt principal amount detected in backup." }
            require(remaining in 0L..principal) { "Invalid debt remaining balance detected in backup." }
        }
        val txs = tables.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txs.length()) {
            val t = txs.getJSONObject(i)
            require(t.getLong("amountMinor") >= 0L) { "Negative transaction amount detected in backup." }
        }
        val payments = tables.optJSONArray("payments") ?: JSONArray()
        for (i in 0 until payments.length()) {
            val p = payments.getJSONObject(i)
            require(p.getLong("amountMinor") > 0L) { "Invalid payment amount detected in backup." }
        }
    }

    private fun buildPreviewFromJson(
        root: JSONObject,
        wasEncrypted: Boolean,
        checksum: String
    ): BackupPreviewSummary {
        val tables = root.optJSONObject("tables") ?: JSONObject()
        return BackupPreviewSummary(
            schemaVersion = root.optInt("schemaVersion", 1),
            createdAtMillis = root.optLong("createdAtMillis", 0L),
            wasEncrypted = wasEncrypted,
            sha256Checksum = checksum,
            ledgerCount = tables.optJSONArray("ledgers")?.length() ?: 0,
            personCount = tables.optJSONArray("people")?.length() ?: 0,
            debtCount = tables.optJSONArray("debts")?.length() ?: 0,
            transactionCount = tables.optJSONArray("transactions")?.length() ?: 0,
            paymentCount = tables.optJSONArray("payments")?.length() ?: 0,
            reminderCount = tables.optJSONArray("reminders")?.length() ?: 0,
            attachmentCount = tables.optJSONArray("attachments")?.length() ?: 0,
            embeddedAttachmentFilesCount = root.optJSONObject("embeddedAttachments")?.length() ?: 0,
            includesSettings = root.has("settings")
        )
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key) || !has(key)) null else optString(key).takeIf { it != "null" }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key) || !has(key)) null else optLong(key)

    private fun parseCurrencies(arr: JSONArray?): List<CurrencyEntity> = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            CurrencyEntity(
                o.getString("code"), o.getString("nameAr"), o.getString("nameEn"),
                o.getString("symbolAr"), o.getString("symbolEn"),
                o.getInt("minorUnitDigits"), o.optBoolean("enabled", true), o.optInt("sortOrder", 0)
            )
        }
    }.orEmpty()

    private fun parseUserProfile(o: JSONObject, userId: String) = UserProfileEntity(
        userId = userId,
        displayName = o.getString("displayName"),
        email = o.optNullableString("email"),
        defaultCurrencyCode = o.getString("defaultCurrencyCode"),
        usageMode = o.getString("usageMode"),
        languageTag = o.getString("languageTag"),
        activeLedgerId = o.optNullableString("activeLedgerId"),
        createdAtMillis = o.getLong("createdAtMillis"),
        updatedAtMillis = o.getLong("updatedAtMillis"),
        syncStatus = "PENDING"
    )

    private fun parseLedgers(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            LedgerEntity(
                o.getString("id"), userId, o.getString("name"), o.getString("type"),
                o.getString("defaultCurrencyCode"), false, o.optBoolean("archived", false),
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parsePeople(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            PersonEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("ledgerType"),
                o.getString("currencyCode"), o.getString("name"), o.getString("normalizedIdentityKey"),
                o.optNullableString("phone"), o.getString("relationshipType"),
                o.optNullableLong("creditLimitMinor"), o.optNullableString("notes"),
                o.optBoolean("archived", false), false, o.getLong("createdAtMillis"),
                o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseDebts(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            DebtEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("ledgerType"),
                o.getString("personId"), o.getString("direction"), o.getString("currencyCode"),
                o.getInt("currencyPrecision"), o.getString("title"),
                o.getLong("principalMinor"), o.getLong("remainingMinor"), o.getString("status"),
                o.optNullableLong("dueDateMillis"), o.optNullableString("notes"),
                o.optBoolean("hasInstallments", false), false,
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseTransactions(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            TransactionEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("ledgerType"),
                o.getString("personId"), o.getString("debtId"), o.getString("type"),
                o.getString("currencyCode"), o.getInt("currencyPrecision"), o.getLong("amountMinor"),
                o.getString("paymentMethod"), o.getLong("balanceAfterMinor"),
                o.getString("referenceCode"), o.getString("idempotencyKey"),
                o.optNullableString("notes"), o.getLong("occurredAtMillis"),
                o.optBoolean("reversed", false), false,
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parsePayments(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            PaymentEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("debtId"),
                o.getString("personId"), o.getString("transactionId"), o.getString("currencyCode"),
                o.getInt("currencyPrecision"), o.getLong("amountMinor"), o.getString("paymentMethod"),
                o.getLong("paidAtMillis"), o.optNullableString("notes"), o.optBoolean("reversed", false),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseSettlements(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            SettlementEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("debtId"),
                o.getString("personId"), o.getString("transactionId"), o.getString("currencyCode"),
                o.getInt("currencyPrecision"), o.getString("kind"), o.getLong("settledAmountMinor"),
                o.getLong("waivedAmountMinor"), o.getLong("settledAtMillis"),
                o.optNullableString("notes"), false,
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseSchedules(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            InstallmentScheduleEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("debtId"),
                o.getString("currencyCode"), o.getInt("currencyPrecision"),
                o.getLong("totalPrincipalMinor"), o.getInt("installmentCount"), o.getString("frequency"),
                o.getLong("startDateMillis"), o.getString("status"), o.optNullableString("notes"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseInstallments(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            InstallmentEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("scheduleId"),
                o.getString("debtId"), o.getInt("installmentNumber"), o.getString("currencyCode"),
                o.getInt("currencyPrecision"), o.getLong("dueAmountMinor"), o.getLong("paidAmountMinor"),
                o.getLong("dueDateMillis"), o.optNullableLong("paidAtMillis"), o.getString("status"),
                o.optNullableString("paymentId"), false,
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseCreditLimits(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            CreditLimitEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("personId"),
                o.getString("currencyCode"), o.getInt("currencyPrecision"), o.getLong("limitMinor"),
                o.getInt("warningThresholdPercent"), o.getInt("criticalThresholdPercent"),
                o.optBoolean("blockOnExceed", false), o.optNullableString("notes"),
                o.optBoolean("active", true), false,
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parsePromises(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            PaymentPromiseEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("personId"),
                o.optNullableString("debtId"), o.getString("currencyCode"), o.getInt("currencyPrecision"),
                o.getLong("promisedAmountMinor"), o.getLong("promisedDateMillis"), o.getString("status"),
                o.optNullableString("fulfilledTransactionId"), o.optNullableString("notes"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseReminders(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            ReminderEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("targetType"),
                o.getString("targetId"), o.getString("title"), o.optNullableString("message"),
                o.getLong("scheduledAtMillis"), o.optNullableLong("snoozedUntilMillis"),
                o.optString("repeatRule", "NONE"), null, o.getString("status"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseAttachments(
        arr: JSONArray?,
        userId: String,
        restoredUris: Map<String, String>
    ) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            val id = o.getString("id")
            val mime = o.getString("mimeType")
            val safeName = SafeAttachmentStorage.sanitizeDisplayName(o.getString("fileName"), mime)
            AttachmentEntity(
                id, userId, o.getString("ledgerId"), o.getString("ownerType"), o.getString("ownerId"),
                safeName, mime, restoredUris[id] ?: o.getString("localUri"),
                o.getLong("sizeBytes"), o.optNullableString("checksumSha256"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseIncome(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            IncomeRecordEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("sourceName"),
                o.getString("category"), o.getString("currencyCode"), o.getInt("currencyPrecision"),
                o.getLong("amountMinor"), o.getLong("receivedAtMillis"),
                o.optBoolean("recurring", false), o.optNullableString("notes"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseExpenses(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            ExpenseRecordEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("title"),
                o.getString("category"), o.getString("currencyCode"), o.getInt("currencyPrecision"),
                o.getLong("amountMinor"), o.getString("paymentMethod"), o.getLong("spentAtMillis"),
                o.optBoolean("recurring", false), o.optNullableString("notes"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseBudgets(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            BudgetEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("category"),
                o.getString("periodType"), o.getString("periodKey"), o.getString("currencyCode"),
                o.getInt("currencyPrecision"), o.getLong("allocatedMinor"),
                o.getInt("warningThresholdPercent"), o.optBoolean("active", true),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parsePlans(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            FinancialPlanEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("name"),
                o.getString("currencyCode"), o.getInt("currencyPrecision"),
                o.getLong("periodStartMillis"), o.getLong("periodEndMillis"),
                o.getLong("plannedIncomeMinor"), o.getLong("emergencyReserveMinor"),
                o.getString("status"), o.optNullableString("notes"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parsePlanItems(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            FinancialPlanItemEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("planId"),
                o.getString("title"), o.getString("category"), o.getString("currencyCode"),
                o.getInt("currencyPrecision"), o.getLong("targetAmountMinor"),
                o.getLong("allocatedAmountMinor"), o.getInt("priorityOrder"),
                false, o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseGoals(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            SavingsGoalEntity(
                o.getString("id"), userId, o.getString("ledgerId"), o.getString("name"),
                o.getString("currencyCode"), o.getInt("currencyPrecision"),
                o.getLong("targetAmountMinor"), o.getLong("savedAmountMinor"),
                o.optNullableLong("targetDateMillis"), o.getString("status"),
                o.optNullableString("notes"), false,
                o.getLong("createdAtMillis"), o.getLong("updatedAtMillis"), "PENDING"
            )
        }
    }.orEmpty()

    private fun parseExchangeRates(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            ExchangeRateEntity(
                o.getString("id"), userId, o.optNullableString("ledgerId"),
                o.getString("baseCurrencyCode"), o.getString("quoteCurrencyCode"),
                BigDecimal(o.getString("rate")),
                runCatching { RoundingMode.valueOf(o.getString("roundingMode")) }.getOrDefault(RoundingMode.HALF_UP),
                o.getString("source"), o.getLong("effectiveAtMillis"),
                o.optNullableString("notes"), o.getLong("createdAtMillis")
            )
        }
    }.orEmpty()

    private fun parseAuditLogs(arr: JSONArray?, userId: String) = arr?.let {
        (0 until it.length()).map { i ->
            val o = it.getJSONObject(i)
            AuditLogEntity(
                o.getString("id"), userId, o.optNullableString("ledgerId"),
                o.getString("entityType"), o.getString("entityId"), o.getString("action"),
                o.getString("summary"), o.getLong("createdAtMillis"), false
            )
        }
    }.orEmpty()
}
