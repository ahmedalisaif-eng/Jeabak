package com.example.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.domain.model.ReminderRecord
import com.example.domain.model.ReminderRepeatRule
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit

class ReminderScheduler(private val context: Context) {

    fun schedule(reminder: ReminderRecord, triggerAtMillis: Long = reminder.scheduledAtMillis): String {
        val delayMs = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    ReminderWorker.KEY_REMINDER_ID to reminder.id,
                    ReminderWorker.KEY_USER_ID to reminder.userId,
                    ReminderWorker.KEY_TITLE to reminder.title,
                    ReminderWorker.KEY_MESSAGE to (reminder.message ?: "")
                )
            )
            .addTag(TAG_ALL_REMINDERS)
            .addTag(uniqueWorkName(reminder.id))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(reminder.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
        return request.id.toString()
    }

    fun snooze(
        reminderId: String,
        userId: String,
        title: String,
        message: String?,
        snoozeUntilMillis: Long
    ): String {
        val delayMs = (snoozeUntilMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    ReminderWorker.KEY_REMINDER_ID to reminderId,
                    ReminderWorker.KEY_USER_ID to userId,
                    ReminderWorker.KEY_TITLE to title,
                    ReminderWorker.KEY_MESSAGE to (message ?: "")
                )
            )
            .addTag(TAG_ALL_REMINDERS)
            .addTag(uniqueWorkName(reminderId))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(reminderId),
            ExistingWorkPolicy.REPLACE,
            request
        )
        return request.id.toString()
    }

    fun cancel(reminderId: String, workRequestId: String? = null) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(uniqueWorkName(reminderId))
        workRequestId?.let { idStr ->
            runCatching { wm.cancelWorkById(UUID.fromString(idStr)) }
        }
    }

    companion object {
        const val TAG_ALL_REMINDERS = "jeebak_reminders_tag"

        fun uniqueWorkName(reminderId: String): String = "jeebak_rem_$reminderId"

        fun computeNextOccurrenceMillis(
            currentMillis: Long,
            repeatRule: ReminderRepeatRule
        ): Long? {
            if (repeatRule == ReminderRepeatRule.NONE) return null
            val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
            when (repeatRule) {
                ReminderRepeatRule.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
                ReminderRepeatRule.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
                ReminderRepeatRule.MONTHLY -> cal.add(Calendar.MONTH, 1)
                ReminderRepeatRule.NONE -> return null
            }
            return cal.timeInMillis
        }
    }
}
