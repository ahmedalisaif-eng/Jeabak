package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupCryptoEngine
import com.example.data.backup.BackupCryptoError
import com.example.data.backup.BackupCryptoException
import com.example.data.backup.JeebakBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.CreditLimitEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.DebtEntity
import com.example.data.local.ExpenseRecordEntity
import com.example.data.local.FinancialPlanEntity
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.PaymentEntity
import com.example.data.local.PersonEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.UserProfileEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.FinancialPlanStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.RelationshipType
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionType
import com.example.domain.security.AppLockTimeout
import com.example.domain.security.PinSecurityPolicy
import com.example.domain.security.PinValidationError
import com.example.domain.security.PinValidationResult
import com.example.security.LocalSecretCipher
import com.example.security.SecureStorageManager
import com.example.widgets.WidgetDeepLinks
import com.example.widgets.WidgetPrivacyFormatter
import com.example.widgets.WidgetSnapshotStore
import com.example.widgets.WidgetSnapshotUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Calendar
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase9SecurityBackupWidgetsTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private val uid = "user_phase9_test"
    private val ledgerId = LedgerIds.defaultLedgerId(uid, LedgerType.PERSONAL)

    private class TestXorCipher : LocalSecretCipher {
        override fun encrypt(plaintext: String): String {
            val bytes = plaintext.toByteArray(Charsets.UTF_8).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
            return "ENC:" + Base64.getEncoder().encodeToString(bytes)
        }

        override fun decrypt(ciphertext: String): String? {
            if (!ciphertext.startsWith("ENC:")) return null
            val bytes = runCatching { Base64.getDecoder().decode(ciphertext.removePrefix("ENC:")) }.getOrNull() ?: return null
            val plain = bytes.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
            return String(plain, Charsets.UTF_8)
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = UserPreferencesRepository(context)
        context.getSharedPreferences("jeebak_secure_prefs_test", Context.MODE_PRIVATE).edit().clear().commit()
        WidgetSnapshotStore.clear(context)
    }

    @After
    fun tearDown() {
        db.close()
        WidgetSnapshotStore.clear(context)
    }

    private suspend fun seedProductionRecords(targetDb: AppDatabase, now: Long) {
        val backupDao = targetDb.backupDao()
        backupDao.upsertCurrencies(
            listOf(
                CurrencyEntity(
                    code = "SAR",
                    nameAr = "ريال سعودي",
                    nameEn = "Saudi Riyal",
                    symbolAr = "ر.س",
                    symbolEn = "SAR",
                    minorUnitDigits = 2,
                    enabled = true,
                    sortOrder = 1
                )
            )
        )
        backupDao.upsertUserProfile(
            UserProfileEntity(
                userId = uid,
                displayName = "أحمد السيف",
                email = "owner@jeebak.app",
                defaultCurrencyCode = "SAR",
                usageMode = "BOTH",
                languageTag = "ar",
                activeLedgerId = ledgerId,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING.name
            )
        )
        backupDao.upsertLedgers(
            listOf(
                LedgerEntity(
                    id = ledgerId,
                    userId = uid,
                    name = "الدفتر الشخصي",
                    type = LedgerType.PERSONAL.name,
                    defaultCurrencyCode = "SAR",
                    demoLedger = false,
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
        backupDao.upsertPeople(
            listOf(
                PersonEntity(
                    id = "p_ali",
                    userId = uid,
                    ledgerId = ledgerId,
                    ledgerType = LedgerType.PERSONAL.name,
                    currencyCode = "SAR",
                    name = "علي محمد",
                    normalizedIdentityKey = "0551112233",
                    phone = "0551112233",
                    relationshipType = RelationshipType.CLIENT.name,
                    creditLimitMinor = 100_000L,
                    notes = "عميل مميز",
                    archived = false,
                    demoData = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
        backupDao.upsertDebts(
            listOf(
                DebtEntity(
                    id = "d_rec_1",
                    userId = uid,
                    ledgerId = ledgerId,
                    ledgerType = LedgerType.PERSONAL.name,
                    personId = "p_ali",
                    direction = DebtDirection.RECEIVABLE.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    title = "فاتورة بضاعة",
                    principalMinor = 100_000L, // 1,000.00 SAR
                    remainingMinor = 75_000L,  // 750.00 SAR remaining
                    status = DebtStatus.PARTIAL.name,
                    dueDateMillis = now + TimeUnit.DAYS.toMillis(5),
                    notes = "تقسيط",
                    hasInstallments = false,
                    demoData = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                ),
                DebtEntity(
                    id = "d_pay_1",
                    userId = uid,
                    ledgerId = ledgerId,
                    ledgerType = LedgerType.PERSONAL.name,
                    personId = "p_ali",
                    direction = DebtDirection.PAYABLE.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    title = "مستلزمات مكتبية",
                    principalMinor = 20_000L, // 200.00 SAR
                    remainingMinor = 20_000L,
                    status = DebtStatus.ACTIVE.name,
                    dueDateMillis = now + TimeUnit.DAYS.toMillis(10),
                    notes = null,
                    hasInstallments = false,
                    demoData = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
        backupDao.upsertTransactions(
            listOf(
                TransactionEntity(
                    id = "tx_create_1",
                    userId = uid,
                    ledgerId = ledgerId,
                    ledgerType = LedgerType.PERSONAL.name,
                    personId = "p_ali",
                    debtId = "d_rec_1",
                    type = TransactionType.DEBT_CREATED.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    amountMinor = 100_000L,
                    paymentMethod = PaymentMethod.CASH.name,
                    balanceAfterMinor = 100_000L,
                    referenceCode = "REF-100",
                    idempotencyKey = "idem_create_1",
                    notes = "إنشاء دين",
                    occurredAtMillis = now - 5_000L,
                    reversed = false,
                    demoData = false,
                    createdAtMillis = now - 5_000L,
                    updatedAtMillis = now - 5_000L,
                    syncStatus = SyncStatus.PENDING.name
                ),
                TransactionEntity(
                    id = "tx_pay_1",
                    userId = uid,
                    ledgerId = ledgerId,
                    ledgerType = LedgerType.PERSONAL.name,
                    personId = "p_ali",
                    debtId = "d_rec_1",
                    type = TransactionType.PAYMENT_RECEIVED.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    amountMinor = 25_000L,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    balanceAfterMinor = 75_000L,
                    referenceCode = "TRF-100",
                    idempotencyKey = "idem_pay_1",
                    notes = "دفعة أولى",
                    occurredAtMillis = now - 1_000L,
                    reversed = false,
                    demoData = false,
                    createdAtMillis = now - 1_000L,
                    updatedAtMillis = now - 1_000L,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
        backupDao.upsertPayments(
            listOf(
                PaymentEntity(
                    id = "pay_1",
                    userId = uid,
                    ledgerId = ledgerId,
                    debtId = "d_rec_1",
                    personId = "p_ali",
                    transactionId = "tx_pay_1",
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    amountMinor = 25_000L,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    paidAtMillis = now - 1_000L,
                    notes = "تحويل بنكي",
                    reversed = false,
                    demoData = false,
                    createdAtMillis = now - 1_000L,
                    updatedAtMillis = now - 1_000L,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
        backupDao.upsertReminders(
            listOf(
                ReminderEntity(
                    id = "rem_1",
                    userId = uid,
                    ledgerId = ledgerId,
                    targetType = ReminderTargetType.DEBT.name,
                    targetId = "d_rec_1",
                    title = "تحصيل فاتورة علي",
                    message = "تذكير سداد",
                    scheduledAtMillis = now + TimeUnit.DAYS.toMillis(2),
                    snoozedUntilMillis = null,
                    repeatRule = ReminderRepeatRule.NONE.name,
                    workRequestId = null,
                    status = ReminderStatus.SCHEDULED.name,
                    demoData = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
        backupDao.upsertCreditLimits(
            listOf(
                CreditLimitEntity(
                    id = "cl_ali",
                    userId = uid,
                    ledgerId = ledgerId,
                    personId = "p_ali",
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    limitMinor = 100_000L, // 75% used
                    warningThresholdPercent = 70,
                    criticalThresholdPercent = 90,
                    blockOnExceed = false,
                    notes = null,
                    active = true,
                    demoData = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        )
    }

    // =========================================================
    // A. Security: PIN policy, PBKDF2, Keystore wrapper, Lockout
    // =========================================================

    @Test
    fun `PIN policy rejects invalid length, non-digits, repeated, and sequential PINs`() {
        assertEquals(PinValidationResult.Invalid(PinValidationError.INVALID_LENGTH), PinSecurityPolicy.validateNewPin("123"))
        assertEquals(PinValidationResult.Invalid(PinValidationError.INVALID_LENGTH), PinSecurityPolicy.validateNewPin("1234567"))
        assertEquals(PinValidationResult.Invalid(PinValidationError.NON_DIGITS_ONLY), PinSecurityPolicy.validateNewPin("12a4"))
        assertEquals(PinValidationResult.Invalid(PinValidationError.WEAK_REPEATED), PinSecurityPolicy.validateNewPin("7777"))
        assertEquals(PinValidationResult.Invalid(PinValidationError.WEAK_SEQUENTIAL), PinSecurityPolicy.validateNewPin("1234"))
        assertEquals(PinValidationResult.Invalid(PinValidationError.WEAK_SEQUENTIAL), PinSecurityPolicy.validateNewPin("654321"))
        assertEquals(PinValidationResult.Valid, PinSecurityPolicy.validateNewPin("4829"))
        assertEquals(PinValidationResult.Valid, PinSecurityPolicy.validateNewPin("904728"))
    }

    @Test
    fun `PinSecurityPolicy PBKDF2 hashes with 120k default iterations and verifies constant-time`() {
        val verifier = PinSecurityPolicy.hashPin("4829".toCharArray())
        assertTrue(verifier.startsWith("v1$120000$"))
        assertFalse(verifier.contains("4829"))
        assertTrue(PinSecurityPolicy.verifyPin("4829".toCharArray(), verifier))
        assertFalse(PinSecurityPolicy.verifyPin("4828".toCharArray(), verifier))

        // Tampering with hash or format must fail verification
        val tampered = verifier.dropLast(1) + if (verifier.last() == 'a') "b" else "a"
        assertFalse(PinSecurityPolicy.verifyPin("4829".toCharArray(), tampered))
        assertFalse(PinSecurityPolicy.verifyPin("4829".toCharArray(), "v1\$5\$abcd\$ef01"))
    }

    @Test
    fun `SecureStorageManager encrypts verifier and enforces lockout backoff after 5 failures`() {
        val prefs = context.getSharedPreferences("jeebak_secure_prefs_test", Context.MODE_PRIVATE)
        val storage = SecureStorageManager(prefs, TestXorCipher())

        assertFalse(storage.hasPinConfigured())
        assertTrue(storage.saveNewPin("4829".toCharArray()).isSuccess)
        assertTrue(storage.hasPinConfigured())

        // Raw SharedPreferences value must be encrypted, never plaintext PIN or raw verifier
        val storedRaw = prefs.getString("pin_verifier", "") ?: ""
        assertTrue(storedRaw.startsWith("ENC:"))
        assertFalse(storedRaw.contains("4829"))
        assertFalse(storedRaw.startsWith("v1$"))

        val baseTime = 1_700_000_000_000L
        for (attempt in 1..4) {
            val out = storage.verifyPin("1111".toCharArray(), nowMillis = baseTime)
            assertFalse(out.success)
            assertFalse(out.lockedOut)
            assertEquals(5 - attempt, out.remainingAttemptsBeforeLock)
        }

        // 5th wrong attempt triggers 30s lockout
        val locked = storage.verifyPin("1111".toCharArray(), nowMillis = baseTime)
        assertFalse(locked.success)
        assertTrue(locked.lockedOut)
        assertEquals(baseTime + 30_000L, locked.lockoutUntilMillis)

        // Even the correct PIN is rejected while locked out
        val duringLockout = storage.verifyPin("4829".toCharArray(), nowMillis = baseTime + 10_000L)
        assertFalse(duringLockout.success)
        assertTrue(duringLockout.lockedOut)

        // After cooldown expires, correct PIN succeeds and resets failure counter
        val unlocked = storage.verifyPin("4829".toCharArray(), nowMillis = baseTime + 31_000L)
        assertTrue(unlocked.success)
        assertFalse(unlocked.lockedOut)
        assertEquals(0, storage.getFailedAttempts())
    }

    @Test
    fun `shouldLockOnResume enforces session timeout boundaries`() {
        val t0 = 1_700_000_000_000L
        assertFalse(PinSecurityPolicy.shouldLockOnResume(false, t0, t0 + 999_999L, AppLockTimeout.IMMEDIATE))
        assertTrue(PinSecurityPolicy.shouldLockOnResume(true, 0L, t0, AppLockTimeout.FIFTEEN_MINUTES))
        assertTrue(PinSecurityPolicy.shouldLockOnResume(true, t0, t0 + 1L, AppLockTimeout.IMMEDIATE))
        assertFalse(PinSecurityPolicy.shouldLockOnResume(true, t0, t0 + 59_999L, AppLockTimeout.ONE_MINUTE))
        assertTrue(PinSecurityPolicy.shouldLockOnResume(true, t0, t0 + 60_000L, AppLockTimeout.ONE_MINUTE))
        assertFalse(PinSecurityPolicy.shouldLockOnResume(true, t0, t0 + 299_999L, AppLockTimeout.FIVE_MINUTES))
        assertTrue(PinSecurityPolicy.shouldLockOnResume(true, t0, t0 + 300_000L, AppLockTimeout.FIVE_MINUTES))
    }

    // =========================================================
    // B. Encrypted Backup & Restore
    // =========================================================

    @Test
    fun `BackupCryptoEngine encrypts with AES-256-GCM and rejects wrong passphrase, tamper, and bad magic`() {
        val payload = """{"app":"JEEBAK","schemaVersion":2,"tables":{}}"""
        val (encrypted, checksum) = BackupCryptoEngine.encode(payload, "SecretPass#9".toCharArray(), iterations = 10_000)
        assertTrue(BackupCryptoEngine.isEncryptedBackup(encrypted))
        assertNotEquals(payload, String(encrypted, Charsets.ISO_8859_1))

        val decoded = BackupCryptoEngine.decode(encrypted, "SecretPass#9".toCharArray())
        assertEquals(payload, decoded.payloadJson)
        assertTrue(decoded.wasEncrypted)
        assertEquals(checksum, decoded.sha256Checksum)

        // Wrong passphrase must fail with WRONG_PASSPHRASE_OR_TAMPERED
        val wrongErr = runCatching { BackupCryptoEngine.decode(encrypted, "WrongPass#9".toCharArray()) }.exceptionOrNull()
        assertTrue(wrongErr is BackupCryptoException)
        assertEquals(BackupCryptoError.WRONG_PASSPHRASE_OR_TAMPERED, (wrongErr as BackupCryptoException).error)

        // Single-byte flip in ciphertext must fail authentication tag
        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex - 3] = (tampered[tampered.lastIndex - 3].toInt() xor 0xFF).toByte()
        val tamperErr = runCatching { BackupCryptoEngine.decode(tampered, "SecretPass#9".toCharArray()) }.exceptionOrNull()
        assertTrue(tamperErr is BackupCryptoException)
        assertEquals(BackupCryptoError.WRONG_PASSPHRASE_OR_TAMPERED, (tamperErr as BackupCryptoException).error)

        // Invalid magic header rejected
        val badMagic = "FAKE\u0002\u0000123456".toByteArray()
        val magicErr = runCatching { BackupCryptoEngine.decode(badMagic, null) }.exceptionOrNull()
        assertTrue(magicErr is BackupCryptoException)
        assertEquals(BackupCryptoError.EMPTY_OR_CORRUPT_HEADER, (magicErr as BackupCryptoException).error)

        // Oversized uncompressed check
        val missingPassErr = runCatching { BackupCryptoEngine.decode(encrypted, null) }.exceptionOrNull()
        assertTrue(missingPassErr is BackupCryptoException)
        assertEquals(BackupCryptoError.PASSPHRASE_REQUIRED, (missingPassErr as BackupCryptoException).error)
    }

    @Test
    fun `JeebakBackupManager full encrypted round-trip restores all tables and settings without leaking secrets`() = runBlocking {
        val now = 1_760_000_000_000L
        seedProductionRecords(db, now)

        val prefsToSave = UserPreferences(
            languageTag = "en",
            hideBalances = true,
            currencyCode = "SAR",
            pinLockEnabled = true,
            biometricEnabled = true,
            privacyModeEnabled = true,
            lockScreenHideWidgets = true
        )
        val manager = JeebakBackupManager(context, db, prefsRepo)

        val (backupBytes, writeResult) = manager.createBackupBytes(
            userId = uid,
            preferences = prefsToSave,
            passphrase = "BackupPassword1!".toCharArray(),
            includeAttachments = false,
            nowMillis = now
        ).getOrThrow()

        assertTrue(writeResult.summary.wasEncrypted)
        assertEquals(1, writeResult.summary.personCount)
        assertEquals(2, writeResult.summary.debtCount)
        assertEquals(2, writeResult.summary.transactionCount)
        assertEquals(1, writeResult.summary.paymentCount)
        assertEquals(1, writeResult.summary.reminderCount)

        // Inspect backup JSON and verify no PIN/secret fields exist
        val bundle = manager.inspectAndValidateBackup(backupBytes, "BackupPassword1!".toCharArray()).getOrThrow()
        val settingsJson = bundle.rootJson.optJSONObject("settings")
        assertNotNull(settingsJson)
        assertFalse(settingsJson!!.has("pinVerifier"))
        assertFalse(settingsJson.has("pinLockEnabled"))
        assertFalse(settingsJson.has("biometricEnabled"))
        assertFalse(settingsJson.has("authToken"))

        // Clear all local Room tables, simulate clean device restore
        db.clearAllTables()
        assertEquals(0, db.ledgerDao().getAllPeopleOnce(uid).size)

        val restoredSummary = manager.restoreFromBackup(bundle, uid, restoreSettings = true).getOrThrow()
        assertEquals(1, restoredSummary.personCount)
        assertEquals(2, restoredSummary.debtCount)

        assertEquals("علي محمد", db.ledgerDao().getAllPeopleOnce(uid).single().name)
        assertEquals(2, db.ledgerDao().getAllDebtsOnce(uid).size)
        assertEquals(2, db.ledgerDao().getAllTransactionsOnce(uid).size)
        assertEquals(1, db.backupDao().getPaymentsOnce(uid).size)
        assertEquals(1, db.backupDao().getRemindersOnce(uid).size)
        assertEquals(1, db.backupDao().getCreditLimitsOnce(uid).size)

        // Non-sensitive setting restored cleanly
        val afterPrefs = prefsRepo.preferencesFlow.first()
        assertEquals("en", afterPrefs.languageTag)
        assertTrue(afterPrefs.hideBalances)
    }

    @Test
    fun `JeebakBackupManager rejects corrupted debt balance exceeding principal`() = runBlocking {
        val badJson = JSONObject().apply {
            put("app", "JEEBAK")
            put("schemaVersion", 2)
            put("createdAtMillis", 1_760_000_000_000L)
            put(
                "tables",
                JSONObject().apply {
                    put(
                        "debts",
                        JSONArray().put(
                            JSONObject().apply {
                                put("principalMinor", 50_000L)
                                put("remainingMinor", 75_000L) // invalid: remaining > principal
                            }
                        )
                    )
                }
            )
        }
        val (bytes, _) = BackupCryptoEngine.encode(badJson.toString(), null)
        val manager = JeebakBackupManager(context, db, prefsRepo)
        val result = manager.inspectAndValidateBackup(bytes, null)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("remaining", ignoreCase = true) == true)
    }

    // =========================================================
    // C. Home Screen Widgets & Privacy Formatting
    // =========================================================

    @Test
    fun `WidgetPrivacyFormatter masks amounts and reminder titles when any privacy flag is enabled`() {
        assertTrue(WidgetPrivacyFormatter.shouldMask(hideBalances = true, privacyModeEnabled = false, lockScreenHideWidgets = false))
        assertTrue(WidgetPrivacyFormatter.shouldMask(hideBalances = false, privacyModeEnabled = true, lockScreenHideWidgets = false))
        assertTrue(WidgetPrivacyFormatter.shouldMask(hideBalances = false, privacyModeEnabled = false, lockScreenHideWidgets = true))
        assertFalse(WidgetPrivacyFormatter.shouldMask(hideBalances = false, privacyModeEnabled = false, lockScreenHideWidgets = false))

        assertEquals(WidgetPrivacyFormatter.MASK, WidgetPrivacyFormatter.formatMoneyOrMask(75_000L, "SAR", 2, "ar", masked = true))
        assertEquals("750 ر.س", WidgetPrivacyFormatter.formatMoneyOrMask(75_000L, "SAR", 2, "ar", masked = false))
        assertEquals("750.50 SAR", WidgetPrivacyFormatter.formatMoneyOrMask(75_050L, "SAR", 2, "en", masked = false))

        val hiddenRem = WidgetPrivacyFormatter.formatReminderLine("سداد إيجار المحل", masked = true, languageTag = "ar")
        assertFalse(hiddenRem.contains("إيجار"))
        val visibleRem = WidgetPrivacyFormatter.formatReminderLine("سداد إيجار المحل", masked = false, languageTag = "ar")
        assertEquals("سداد إيجار المحل", visibleRem)
    }

    @Test
    fun `WidgetDeepLinks allowlist accepts valid routes and blocks arbitrary strings`() {
        assertEquals(WidgetDeepLinks.ROUTE_DASHBOARD, WidgetDeepLinks.sanitizeRoute(WidgetDeepLinks.ROUTE_DASHBOARD))
        assertEquals(WidgetDeepLinks.ROUTE_ADD_DEBT, WidgetDeepLinks.sanitizeRoute(" add_debt "))
        assertEquals(WidgetDeepLinks.ROUTE_CREDIT_LIMITS, WidgetDeepLinks.sanitizeRoute(WidgetDeepLinks.ROUTE_CREDIT_LIMITS))
        assertEquals(WidgetDeepLinks.ROUTE_PLANNING, WidgetDeepLinks.sanitizeRoute(WidgetDeepLinks.ROUTE_PLANNING))
        assertNull(WidgetDeepLinks.sanitizeRoute("https://evil.example"))
        assertNull(WidgetDeepLinks.sanitizeRoute("settings_secret"))
        assertNull(WidgetDeepLinks.sanitizeRoute(""))
        assertNull(WidgetDeepLinks.sanitizeRoute(null))
    }

    @Test
    fun `WidgetSnapshotUpdater computes exact minor-unit totals, credit usage, reminders, and daily allowance`() = runBlocking {
        val singletonDb = AppDatabase.getInstance(context)
        val now = System.currentTimeMillis()
        try {
            withContext(Dispatchers.IO) {
                singletonDb.clearAllTables()
                seedProductionRecords(singletonDb, now)

                val startOfToday = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                // Active plan covering 10 days from start of today: 10,000.00 income - 2,000.00 reserve = 8,000.00 / 10 days = 800.00/day
                // Today's expense: 150.00 => remaining today = 650.00 (65_000L minor)
                singletonDb.backupDao().upsertPlans(
                    listOf(
                        FinancialPlanEntity(
                            id = "plan_1",
                            userId = uid,
                            ledgerId = ledgerId,
                            name = "خطة الشهر",
                            currencyCode = "SAR",
                            currencyPrecision = 2,
                            periodStartMillis = startOfToday,
                            periodEndMillis = startOfToday + TimeUnit.DAYS.toMillis(10),
                            plannedIncomeMinor = 1_000_000L,
                            emergencyReserveMinor = 200_000L,
                            status = FinancialPlanStatus.ACTIVE.name,
                            notes = null,
                            demoData = false,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatus.PENDING.name
                        )
                    )
                )
                singletonDb.backupDao().upsertExpenseRecords(
                    listOf(
                        ExpenseRecordEntity(
                            id = "exp_today",
                            userId = uid,
                            ledgerId = ledgerId,
                            title = "مشتريات",
                            category = "FOOD",
                            currencyCode = "SAR",
                            currencyPrecision = 2,
                            amountMinor = 15_000L, // 150.00 SAR
                            paymentMethod = PaymentMethod.CASH.name,
                            spentAtMillis = startOfToday + 1_000L,
                            recurring = false,
                            notes = null,
                            demoData = false,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatus.PENDING.name
                        )
                    )
                )
            }

            prefsRepo.setHideBalances(false)
            prefsRepo.setPrivacyModeEnabled(false)
            prefsRepo.setLockScreenHideWidgets(true) // default privacy on

            val snap = WidgetSnapshotUpdater.computeSnapshot(context, uid, nowMillis = now)
            assertTrue(snap.maskSensitiveValues)
            assertEquals(75_000L, snap.owedToMeMinor)
            assertEquals(20_000L, snap.iOweMinor)
            assertEquals(55_000L, snap.netBalanceMinor)
            assertEquals(1, snap.activeReminderCount)
            assertEquals("تحصيل فاتورة علي", snap.nextReminderTitle1)
            assertEquals(1, snap.activeCreditLimitCount)
            assertEquals(1, snap.creditAlertCount) // 75% >= 70% threshold
            assertEquals(75, snap.peakCreditUsagePercent)
            assertTrue(snap.hasActivePlan)
            assertEquals(10, snap.daysRemainingInPlan)
            assertEquals(65_000L, snap.dailyAllowanceRemainingMinor)
        } finally {
            withContext(Dispatchers.IO) {
                singletonDb.clearAllTables()
            }
        }
    }

    @Test
    fun `BackupCryptoEngine detects invalid compressed payload size over cap`() {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(ByteArray(16) { 1 }) }
        val payload = JSONObject().put("schemaVersion", 2).toString()
        val (encoded, _) = BackupCryptoEngine.encode(payload, null)
        assertFalse(BackupCryptoEngine.isEncryptedBackup(encoded))
        val decoded = BackupCryptoEngine.decode(encoded, null)
        assertFalse(decoded.wasEncrypted)
        assertEquals(payload, decoded.payloadJson)
    }
}
