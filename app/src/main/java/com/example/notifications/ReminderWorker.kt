package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import kotlinx.coroutines.flow.firstOrNull

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val reminderId = inputData.getString(KEY_REMINDER_ID) ?: return Result.failure()
        val userId = inputData.getString(KEY_USER_ID) ?: return Result.failure()
        val fallbackTitle = inputData.getString(KEY_TITLE).orEmpty()
        val fallbackMessage = inputData.getString(KEY_MESSAGE)?.takeIf { it.isNotBlank() }

        val db = AppDatabase.getInstance(applicationContext)
        val repo = ExtendedLedgerRoomRepository(
            extDao = db.extendedLedgerDao(),
            ledgerDao = db.ledgerDao(),
            coreDao = db.coreReferenceDao()
        )
        val reminder = repo.getReminderById(userId, reminderId) ?: return Result.success()

        // Skip cancelled or already completed reminders
        if (reminder.status == ReminderStatus.DISMISSED || reminder.status == ReminderStatus.COMPLETED) {
            return Result.success()
        }

        // Respect DataStore notification preferences
        val prefs = runCatching {
            UserPreferencesRepository(applicationContext).preferencesFlow.firstOrNull()
        }.getOrNull()

        val categoryEnabled = when (reminder.targetType) {
            ReminderTargetType.INSTALLMENT -> prefs?.installmentAlertsEnabled ?: true
            ReminderTargetType.PAYMENT_PROMISE -> prefs?.promiseAlertsEnabled ?: true
            ReminderTargetType.CREDIT_LIMIT -> prefs?.creditAlertsEnabled ?: true
            else -> true
        }
        if ((prefs?.notificationsEnabled ?: true) && categoryEnabled) {
            JeebakNotificationChannels.postReminderNotification(
                context = applicationContext,
                reminderId = reminder.id,
                title = reminder.title.ifBlank { fallbackTitle },
                message = reminder.message ?: fallbackMessage
            )
        }

        // Handle repeat rule vs one-shot trigger
        val nextMillis = ReminderScheduler.computeNextOccurrenceMillis(
            currentMillis = reminder.scheduledAtMillis,
            repeatRule = reminder.repeatRule
        )
        if (nextMillis != null && reminder.repeatRule != ReminderRepeatRule.NONE) {
            val nextWorkId = ReminderScheduler(applicationContext).schedule(reminder, nextMillis)
            repo.markReminderTriggered(
                userId = userId,
                reminderId = reminderId,
                nextScheduledMillis = nextMillis,
                nextWorkRequestId = nextWorkId
            )
        } else {
            repo.markReminderTriggered(userId = userId, reminderId = reminderId)
        }

        return Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "reminder_id"
        const val KEY_USER_ID = "user_id"
        const val KEY_TITLE = "title"
        const val KEY_MESSAGE = "message"
    }
}
