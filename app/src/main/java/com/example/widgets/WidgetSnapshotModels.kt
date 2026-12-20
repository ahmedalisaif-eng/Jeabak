package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.finance.CurrencyMath
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.sync.CloudPrivacyPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class WidgetSnapshot(
    val languageTag: String = "ar",
    val currencyCode: String = "SAR",
    val currencyPrecision: Int = 2,
    val maskSensitiveValues: Boolean = true,
    val owedToMeMinor: Long = 0L,
    val iOweMinor: Long = 0L,
    val netBalanceMinor: Long = 0L,
    val activeReminderCount: Int = 0,
    val nextReminderTitle1: String = "",
    val nextReminderTitle2: String = "",
    val activeCreditLimitCount: Int = 0,
    val creditAlertCount: Int = 0,
    val peakCreditUsagePercent: Int = 0,
    val hasActivePlan: Boolean = false,
    val dailyAllowanceRemainingMinor: Long = 0L,
    val daysRemainingInPlan: Int = 0,
    val updatedAtMillis: Long = 0L
)

object WidgetDeepLinks {
    const val EXTRA_ROUTE = "jeebak_widget_deep_link_route"

    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_REMINDERS = "reminders"
    const val ROUTE_ADD_DEBT = "add_debt"
    const val ROUTE_DEBTS = "debts"
    const val ROUTE_ADD_PERSON = "add_person"
    const val ROUTE_CREDIT_LIMITS = "credit_limits"
    const val ROUTE_PLANNING = "planning"

    private val ALLOWLIST = setOf(
        ROUTE_DASHBOARD,
        ROUTE_REMINDERS,
        ROUTE_ADD_DEBT,
        ROUTE_DEBTS,
        ROUTE_ADD_PERSON,
        ROUTE_CREDIT_LIMITS,
        ROUTE_PLANNING
    )

    fun sanitizeRoute(raw: String?): String? =
        raw?.trim()?.takeIf { it in ALLOWLIST }
}

/**
 * Pure-Kotlin privacy-aware formatting helper for home screen widgets.
 * Strictly operates on integer Long minor units (never Float/Double).
 */
object WidgetPrivacyFormatter {
    const val MASK = "•••••"

    fun shouldMask(
        hideBalances: Boolean,
        privacyModeEnabled: Boolean,
        lockScreenHideWidgets: Boolean
    ): Boolean = hideBalances || lockScreenHideWidgets || privacyModeEnabled

    fun formatMoneyOrMask(
        amountMinor: Long,
        currencyCode: String,
        precision: Int,
        languageTag: String,
        masked: Boolean
    ): String {
        if (masked) return MASK
        val unit = if (languageTag == "ar" && currencyCode == "SAR") "ر.س" else currencyCode
        return CurrencyMath.formatMinorUnits(
            minorUnits = amountMinor,
            minorUnitDigits = precision,
            currencyLabel = unit,
            includeCurrency = true
        )
    }

    fun formatReminderLine(
        rawTitle: String,
        masked: Boolean,
        languageTag: String
    ): String {
        if (rawTitle.isBlank()) return ""
        return if (masked) {
            if (languageTag == "ar") "تذكير مجدول (وضع الخصوصية)" else "Scheduled reminder (hidden)"
        } else {
            rawTitle.take(48)
        }
    }
}

object WidgetSnapshotStore {
    const val PREFS_NAME = "jeebak_widget_prefs"
    private const val KEY_ACTIVE_USER_ID = "active_user_id"
    private const val KEY_LANG = "lang"
    private const val KEY_CURRENCY = "currency"
    private const val KEY_PRECISION = "precision"
    private const val KEY_MASKED = "masked"
    private const val KEY_OWED_TO_ME = "owed_to_me_minor"
    private const val KEY_I_OWE = "i_owe_minor"
    private const val KEY_NET = "net_minor"
    private const val KEY_REM_COUNT = "rem_count"
    private const val KEY_REM_1 = "rem_title_1"
    private const val KEY_REM_2 = "rem_title_2"
    private const val KEY_CL_COUNT = "cl_count"
    private const val KEY_CL_ALERTS = "cl_alerts"
    private const val KEY_CL_PEAK_PCT = "cl_peak_pct"
    private const val KEY_HAS_PLAN = "has_plan"
    private const val KEY_ALLOWANCE_MINOR = "allowance_remaining_minor"
    private const val KEY_DAYS_LEFT = "days_left"
    private const val KEY_UPDATED_AT = "updated_at"

    fun setActiveUserId(context: Context, userId: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (userId.isNullOrBlank()) remove(KEY_ACTIVE_USER_ID) else putString(KEY_ACTIVE_USER_ID, userId)
        }.apply()
    }

    fun getActiveUserId(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_USER_ID, null)
    }

    fun save(context: Context, snapshot: WidgetSnapshot) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LANG, snapshot.languageTag)
            .putString(KEY_CURRENCY, snapshot.currencyCode)
            .putInt(KEY_PRECISION, snapshot.currencyPrecision)
            .putBoolean(KEY_MASKED, snapshot.maskSensitiveValues)
            .putLong(KEY_OWED_TO_ME, snapshot.owedToMeMinor)
            .putLong(KEY_I_OWE, snapshot.iOweMinor)
            .putLong(KEY_NET, snapshot.netBalanceMinor)
            .putInt(KEY_REM_COUNT, snapshot.activeReminderCount)
            .putString(KEY_REM_1, snapshot.nextReminderTitle1)
            .putString(KEY_REM_2, snapshot.nextReminderTitle2)
            .putInt(KEY_CL_COUNT, snapshot.activeCreditLimitCount)
            .putInt(KEY_CL_ALERTS, snapshot.creditAlertCount)
            .putInt(KEY_CL_PEAK_PCT, snapshot.peakCreditUsagePercent)
            .putBoolean(KEY_HAS_PLAN, snapshot.hasActivePlan)
            .putLong(KEY_ALLOWANCE_MINOR, snapshot.dailyAllowanceRemainingMinor)
            .putInt(KEY_DAYS_LEFT, snapshot.daysRemainingInPlan)
            .putLong(KEY_UPDATED_AT, snapshot.updatedAtMillis)
            .apply()
    }

    fun load(context: Context): WidgetSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetSnapshot(
            languageTag = prefs.getString(KEY_LANG, "ar") ?: "ar",
            currencyCode = prefs.getString(KEY_CURRENCY, "SAR") ?: "SAR",
            currencyPrecision = prefs.getInt(KEY_PRECISION, 2),
            maskSensitiveValues = prefs.getBoolean(KEY_MASKED, true),
            owedToMeMinor = prefs.getLong(KEY_OWED_TO_ME, 0L),
            iOweMinor = prefs.getLong(KEY_I_OWE, 0L),
            netBalanceMinor = prefs.getLong(KEY_NET, 0L),
            activeReminderCount = prefs.getInt(KEY_REM_COUNT, 0),
            nextReminderTitle1 = prefs.getString(KEY_REM_1, "") ?: "",
            nextReminderTitle2 = prefs.getString(KEY_REM_2, "") ?: "",
            activeCreditLimitCount = prefs.getInt(KEY_CL_COUNT, 0),
            creditAlertCount = prefs.getInt(KEY_CL_ALERTS, 0),
            peakCreditUsagePercent = prefs.getInt(KEY_CL_PEAK_PCT, 0),
            hasActivePlan = prefs.getBoolean(KEY_HAS_PLAN, false),
            dailyAllowanceRemainingMinor = prefs.getLong(KEY_ALLOWANCE_MINOR, 0L),
            daysRemainingInPlan = prefs.getInt(KEY_DAYS_LEFT, 0),
            updatedAtMillis = prefs.getLong(KEY_UPDATED_AT, 0L)
        )
    }

    fun clear(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}

/**
 * Computes fresh widget snapshots directly from Room (AppDatabase) + DataStore (UserPreferencesRepository)
 * using strictly integer minor-unit arithmetic, then triggers updates across all 5 AppWidgetProviders.
 */
object WidgetSnapshotUpdater {

    suspend fun computeSnapshot(
        context: Context,
        userId: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): WidgetSnapshot = withContext(Dispatchers.IO) {
        val prefs = runCatching {
            UserPreferencesRepository(context).preferencesFlow.firstOrNull()
        }.getOrNull()
        val lang = prefs?.languageTag ?: "ar"
        val currency = prefs?.currencyCode ?: "SAR"
        val masked = WidgetPrivacyFormatter.shouldMask(
            hideBalances = prefs?.hideBalances ?: false,
            privacyModeEnabled = prefs?.privacyModeEnabled ?: false,
            lockScreenHideWidgets = prefs?.lockScreenHideWidgets ?: true
        )

        val effectiveUserId = userId
            ?: WidgetSnapshotStore.getActiveUserId(context)
            ?: if (prefs?.localOnlyMode == true) CloudPrivacyPolicy.LOCAL_ONLY_USER_ID else null

        if (effectiveUserId.isNullOrBlank()) {
            return@withContext WidgetSnapshot(
                languageTag = lang,
                currencyCode = currency,
                maskSensitiveValues = true,
                updatedAtMillis = nowMillis
            )
        }

        val db = AppDatabase.getInstance(context)
        val ledgerDao = db.ledgerDao()
        val backupDao = db.backupDao()
        val currencyRow = db.coreReferenceDao().getCurrency(currency)
        val precision = currencyRow?.minorUnitDigits ?: 2

        val debts = ledgerDao.getAllDebtsOnce(effectiveUserId)
            .filter { it.currencyCode.equals(currency, ignoreCase = true) && it.status != DebtStatus.SETTLED.name && it.remainingMinor > 0L }

        var owedToMe = 0L
        var iOwe = 0L
        val usedReceivableByPerson = mutableMapOf<String, Long>()
        for (d in debts) {
            if (d.direction == DebtDirection.RECEIVABLE.name) {
                owedToMe += d.remainingMinor
                usedReceivableByPerson[d.personId] = (usedReceivableByPerson[d.personId] ?: 0L) + d.remainingMinor
            } else {
                iOwe += d.remainingMinor
            }
        }
        val net = owedToMe - iOwe

        // Upcoming reminders (bounded query LIMIT 2)
        val remCount = backupDao.countActiveReminders(effectiveUserId)
        val topReminders = backupDao.getUpcomingRemindersLimited(effectiveUserId, 2)
        val title1 = topReminders.getOrNull(0)?.title.orEmpty()
        val title2 = topReminders.getOrNull(1)?.title.orEmpty()

        // Credit limits (same currency only — never mixes currencies)
        val limits = backupDao.getCreditLimitsOnce(effectiveUserId)
            .filter { it.active && it.currencyCode.equals(currency, ignoreCase = true) && it.limitMinor > 0L }
        var alertCount = 0
        var peakPct = 0
        for (lim in limits) {
            val used = usedReceivableByPerson[lim.personId] ?: 0L
            val pct = ((used * 100L) / lim.limitMinor).toInt().coerceIn(0, 999)
            if (pct > peakPct) peakPct = pct
            if (pct >= lim.warningThresholdPercent) alertCount++
        }

        // Daily spending allowance from active financial plan minus today's expenses (pure integer minor units)
        val activePlan = backupDao.getActivePlanOnce(effectiveUserId)
            ?.takeIf { it.currencyCode.equals(currency, ignoreCase = true) }
        var hasPlan = false
        var remainingDailyMinor = 0L
        var daysLeft = 0
        if (activePlan != null) {
            hasPlan = true
            val startOfToday = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val msRemaining = (activePlan.periodEndMillis - startOfToday).coerceAtLeast(TimeUnit.DAYS.toMillis(1))
            daysLeft = ((msRemaining + TimeUnit.DAYS.toMillis(1) - 1L) / TimeUnit.DAYS.toMillis(1)).toInt().coerceAtLeast(1)
            val spendablePool = (activePlan.plannedIncomeMinor - activePlan.emergencyReserveMinor).coerceAtLeast(0L)
            val dailyAllowance = spendablePool / daysLeft.toLong()
            val todayExpenses = backupDao.getExpensesSinceOnce(effectiveUserId, startOfToday)
                .filter { it.currencyCode.equals(currency, ignoreCase = true) }
                .sumOf { it.amountMinor }
            remainingDailyMinor = dailyAllowance - todayExpenses
        }

        WidgetSnapshot(
            languageTag = lang,
            currencyCode = currency,
            currencyPrecision = precision,
            maskSensitiveValues = masked,
            owedToMeMinor = owedToMe,
            iOweMinor = iOwe,
            netBalanceMinor = net,
            activeReminderCount = remCount,
            nextReminderTitle1 = title1,
            nextReminderTitle2 = title2,
            activeCreditLimitCount = limits.size,
            creditAlertCount = alertCount,
            peakCreditUsagePercent = peakPct.coerceAtMost(100),
            hasActivePlan = hasPlan,
            dailyAllowanceRemainingMinor = remainingDailyMinor,
            daysRemainingInPlan = daysLeft,
            updatedAtMillis = nowMillis
        )
    }

    suspend fun refreshAll(context: Context, userId: String? = null) {
        if (!userId.isNullOrBlank()) {
            WidgetSnapshotStore.setActiveUserId(context, userId)
        }
        val snapshot = computeSnapshot(context, userId)
        WidgetSnapshotStore.save(context, snapshot)
        withContext(Dispatchers.Main.immediate) {
            pushToInstalledWidgets(context, snapshot)
        }
    }

    fun pushToInstalledWidgets(context: Context, snapshot: WidgetSnapshot) {
        val manager = AppWidgetManager.getInstance(context)
        val providers = listOf(
            FinancialSummaryWidgetProvider::class.java,
            UpcomingRemindersWidgetProvider::class.java,
            QuickAddWidgetProvider::class.java,
            CreditLimitsWidgetProvider::class.java,
            DailyAllowanceWidgetProvider::class.java
        )
        for (cls in providers) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isEmpty()) continue
            when (cls) {
                FinancialSummaryWidgetProvider::class.java ->
                    FinancialSummaryWidgetProvider.render(context, manager, ids, snapshot)
                UpcomingRemindersWidgetProvider::class.java ->
                    UpcomingRemindersWidgetProvider.render(context, manager, ids, snapshot)
                QuickAddWidgetProvider::class.java ->
                    QuickAddWidgetProvider.render(context, manager, ids, snapshot)
                CreditLimitsWidgetProvider::class.java ->
                    CreditLimitsWidgetProvider.render(context, manager, ids, snapshot)
                DailyAllowanceWidgetProvider::class.java ->
                    DailyAllowanceWidgetProvider.render(context, manager, ids, snapshot)
            }
        }
    }
}
