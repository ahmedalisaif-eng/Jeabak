package com.example.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private fun deepLinkPendingIntent(context: Context, route: String, requestCode: Int): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(WidgetDeepLinks.EXTRA_ROUTE, route)
    }
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

private fun AppWidgetProvider.refreshAsync(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
    renderer: (Context, AppWidgetManager, IntArray, WidgetSnapshot) -> Unit
) {
    // Paint immediately from cached snapshot, then refresh from Room on IO
    renderer(context, appWidgetManager, appWidgetIds, WidgetSnapshotStore.load(context))
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val fresh = WidgetSnapshotUpdater.computeSnapshot(context.applicationContext, null)
            WidgetSnapshotStore.save(context.applicationContext, fresh)
            renderer(context.applicationContext, appWidgetManager, appWidgetIds, fresh)
        } finally {
            pendingResult.finish()
        }
    }
}

object WidgetPinHelper {
    fun requestPin(context: Context, providerClass: Class<out AppWidgetProvider>): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val component = ComponentName(context, providerClass)
        return manager.requestPinAppWidget(component, null, null)
    }
}

class FinancialSummaryWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetManager, appWidgetIds, ::render)
    }

    companion object {
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, snapshot: WidgetSnapshot) {
            val isAr = snapshot.languageTag == "ar"
            val netText = WidgetPrivacyFormatter.formatMoneyOrMask(
                snapshot.netBalanceMinor, snapshot.currencyCode, snapshot.currencyPrecision, snapshot.languageTag, snapshot.maskSensitiveValues
            )
            val owedText = WidgetPrivacyFormatter.formatMoneyOrMask(
                snapshot.owedToMeMinor, snapshot.currencyCode, snapshot.currencyPrecision, snapshot.languageTag, snapshot.maskSensitiveValues
            )
            val oweText = WidgetPrivacyFormatter.formatMoneyOrMask(
                snapshot.iOweMinor, snapshot.currencyCode, snapshot.currencyPrecision, snapshot.languageTag, snapshot.maskSensitiveValues
            )
            val pi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_DASHBOARD, 9101)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_financial_summary).apply {
                    setTextViewText(R.id.widget_summary_title, if (isAr) "جيبك • الملخص" else "JEEBAK • Summary")
                    setTextViewText(R.id.widget_summary_badge, snapshot.currencyCode)
                    setTextViewText(R.id.widget_summary_net_label, if (isAr) "صافي المركز المالي" else "Net Position")
                    setTextViewText(R.id.widget_summary_net_value, netText)
                    setTextViewText(R.id.widget_summary_owed_to_me_label, if (isAr) "لي" else "Owed to me")
                    setTextViewText(R.id.widget_summary_owed_to_me_value, owedText)
                    setTextViewText(R.id.widget_summary_i_owe_label, if (isAr) "علي" else "I owe")
                    setTextViewText(R.id.widget_summary_i_owe_value, oweText)
                    setOnClickPendingIntent(R.id.widget_summary_root, pi)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}

class UpcomingRemindersWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetManager, appWidgetIds, ::render)
    }

    companion object {
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, snapshot: WidgetSnapshot) {
            val isAr = snapshot.languageTag == "ar"
            val line1 = if (snapshot.nextReminderTitle1.isBlank()) {
                if (isAr) "لا توجد تذكيرات قادمة" else "No upcoming reminders"
            } else {
                WidgetPrivacyFormatter.formatReminderLine(snapshot.nextReminderTitle1, snapshot.maskSensitiveValues, snapshot.languageTag)
            }
            val line2 = WidgetPrivacyFormatter.formatReminderLine(snapshot.nextReminderTitle2, snapshot.maskSensitiveValues, snapshot.languageTag)
            val pi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_REMINDERS, 9102)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_upcoming_reminders).apply {
                    setTextViewText(R.id.widget_reminders_title, if (isAr) "التذكيرات القادمة" else "Upcoming Reminders")
                    setTextViewText(R.id.widget_reminders_count, snapshot.activeReminderCount.toString())
                    setTextViewText(R.id.widget_reminders_item1, line1)
                    setTextViewText(R.id.widget_reminders_item2, line2)
                    setTextViewText(R.id.widget_reminders_footer, if (isAr) "اضغط لعرض التذكيرات" else "Tap to open reminders")
                    setOnClickPendingIntent(R.id.widget_reminders_root, pi)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}

class QuickAddWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetManager, appWidgetIds, ::render)
    }

    companion object {
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, snapshot: WidgetSnapshot) {
            val isAr = snapshot.languageTag == "ar"
            val addDebtPi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_ADD_DEBT, 9103)
            val debtsPi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_DEBTS, 9104)
            val addPersonPi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_ADD_PERSON, 9105)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_quick_add).apply {
                    setTextViewText(R.id.widget_quick_add_title, if (isAr) "إجراءات سريعة • جيبك" else "Quick Actions • JEEBAK")
                    setTextViewText(R.id.widget_quick_add_debt_btn, if (isAr) "+ دين" else "+ Debt")
                    setTextViewText(R.id.widget_quick_add_debts_btn, if (isAr) "سداد" else "Pay")
                    setTextViewText(R.id.widget_quick_add_person_btn, if (isAr) "+ شخص" else "+ Person")
                    setOnClickPendingIntent(R.id.widget_quick_add_debt_btn, addDebtPi)
                    setOnClickPendingIntent(R.id.widget_quick_add_debts_btn, debtsPi)
                    setOnClickPendingIntent(R.id.widget_quick_add_person_btn, addPersonPi)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}

class CreditLimitsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetManager, appWidgetIds, ::render)
    }

    companion object {
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, snapshot: WidgetSnapshot) {
            val isAr = snapshot.languageTag == "ar"
            val badge = if (isAr) "${snapshot.creditAlertCount} تنبيه" else "${snapshot.creditAlertCount} Alerts"
            val peakText = if (snapshot.maskSensitiveValues) {
                if (isAr) "أعلى استخدام: •••" else "Highest usage: •••"
            } else {
                if (isAr) "أعلى استخدام: ${snapshot.peakCreditUsagePercent}%" else "Highest usage: ${snapshot.peakCreditUsagePercent}%"
            }
            val summaryText = if (isAr) "${snapshot.activeCreditLimitCount} حدود نشطة" else "${snapshot.activeCreditLimitCount} active limits"
            val progressVal = if (snapshot.maskSensitiveValues) 0 else snapshot.peakCreditUsagePercent.coerceIn(0, 100)
            val pi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_CREDIT_LIMITS, 9106)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_credit_limits).apply {
                    setTextViewText(R.id.widget_credit_title, if (isAr) "حدود الائتمان" else "Credit Limits")
                    setTextViewText(R.id.widget_credit_alert_badge, badge)
                    setTextViewText(R.id.widget_credit_peak_label, peakText)
                    setProgressBar(R.id.widget_credit_progress, 100, progressVal, false)
                    setTextViewText(R.id.widget_credit_summary, summaryText)
                    setOnClickPendingIntent(R.id.widget_credit_root, pi)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}

class DailyAllowanceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetManager, appWidgetIds, ::render)
    }

    companion object {
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, snapshot: WidgetSnapshot) {
            val isAr = snapshot.languageTag == "ar"
            val valueText = if (!snapshot.hasActivePlan) {
                if (isAr) "لا توجد خطة نشطة" else "No active plan"
            } else {
                WidgetPrivacyFormatter.formatMoneyOrMask(
                    snapshot.dailyAllowanceRemainingMinor,
                    snapshot.currencyCode,
                    snapshot.currencyPrecision,
                    snapshot.languageTag,
                    snapshot.maskSensitiveValues
                )
            }
            val subtitle = if (!snapshot.hasActivePlan) {
                if (isAr) "اضغط لإنشاء خطتك المالية" else "Tap to set up your plan"
            } else {
                if (isAr) "متبقي ${snapshot.daysRemainingInPlan} يوم في الخطة" else "${snapshot.daysRemainingInPlan} days left in plan"
            }
            val pi = deepLinkPendingIntent(context, WidgetDeepLinks.ROUTE_PLANNING, 9107)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_daily_allowance).apply {
                    setTextViewText(R.id.widget_allowance_title, if (isAr) "الحد اليومي للإنفاق" else "Daily Spending Allowance")
                    setTextViewText(R.id.widget_allowance_value, valueText)
                    setTextViewText(R.id.widget_allowance_subtitle, subtitle)
                    setOnClickPendingIntent(R.id.widget_allowance_root, pi)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}
