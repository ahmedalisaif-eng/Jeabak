package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtendedLedgerDao {

    // --- Installment Schedules & Installments ---
    @Query("SELECT * FROM installment_schedules WHERE userId = :userId AND demoData = 0 ORDER BY createdAtMillis DESC")
    fun observeAllSchedules(userId: String): Flow<List<InstallmentScheduleEntity>>

    @Query("SELECT * FROM installment_schedules WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY createdAtMillis DESC")
    fun observeSchedulesForLedger(userId: String, ledgerId: String): Flow<List<InstallmentScheduleEntity>>

    @Query("SELECT * FROM installment_schedules WHERE userId = :userId AND debtId = :debtId LIMIT 1")
    fun observeScheduleForDebt(userId: String, debtId: String): Flow<InstallmentScheduleEntity?>

    @Query("SELECT * FROM installment_schedules WHERE userId = :userId AND debtId = :debtId LIMIT 1")
    suspend fun getScheduleForDebt(userId: String, debtId: String): InstallmentScheduleEntity?

    @Query("SELECT * FROM installment_schedules WHERE id = :scheduleId AND userId = :userId LIMIT 1")
    suspend fun getScheduleById(userId: String, scheduleId: String): InstallmentScheduleEntity?

    @Query("SELECT * FROM installments WHERE userId = :userId AND demoData = 0 ORDER BY dueDateMillis ASC, installmentNumber ASC")
    fun observeAllInstallments(userId: String): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments WHERE userId = :userId AND scheduleId = :scheduleId ORDER BY installmentNumber ASC")
    fun observeInstallmentsForSchedule(userId: String, scheduleId: String): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments WHERE userId = :userId AND scheduleId = :scheduleId ORDER BY installmentNumber ASC")
    suspend fun getInstallmentsForSchedule(userId: String, scheduleId: String): List<InstallmentEntity>

    @Query("SELECT * FROM installments WHERE userId = :userId AND ledgerId = :ledgerId AND status IN ('PENDING', 'PARTIAL', 'OVERDUE') ORDER BY dueDateMillis ASC")
    fun observeUpcomingInstallments(userId: String, ledgerId: String): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments WHERE id = :installmentId AND userId = :userId LIMIT 1")
    suspend fun getInstallmentById(userId: String, installmentId: String): InstallmentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertScheduleStrict(schedule: InstallmentScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInstallmentsStrict(installments: List<InstallmentEntity>)

    @Update
    suspend fun updateSchedule(schedule: InstallmentScheduleEntity)

    @Update
    suspend fun updateInstallment(installment: InstallmentEntity)

    @Query("DELETE FROM installments WHERE userId = :userId AND scheduleId = :scheduleId")
    suspend fun deleteInstallmentsForSchedule(userId: String, scheduleId: String): Int

    @Query("DELETE FROM installments WHERE userId = :userId AND scheduleId = :scheduleId AND status != 'PAID' AND status != 'WAIVED'")
    suspend fun deleteUnpaidInstallmentsForSchedule(userId: String, scheduleId: String): Int

    @Query("DELETE FROM installment_schedules WHERE userId = :userId AND id = :scheduleId")
    suspend fun deleteScheduleById(userId: String, scheduleId: String): Int

    @Transaction
    suspend fun createScheduleWithInstallmentsAtomically(
        schedule: InstallmentScheduleEntity,
        installments: List<InstallmentEntity>
    ) {
        insertScheduleStrict(schedule)
        insertInstallmentsStrict(installments)
    }

    @Transaction
    suspend fun replaceUnpaidInstallmentsAtomically(
        schedule: InstallmentScheduleEntity,
        newUnpaidInstallments: List<InstallmentEntity>
    ) {
        updateSchedule(schedule)
        deleteUnpaidInstallmentsForSchedule(schedule.userId, schedule.id)
        if (newUnpaidInstallments.isNotEmpty()) {
            insertInstallmentsStrict(newUnpaidInstallments)
        }
    }

    // --- Credit Limits ---
    @Query("SELECT * FROM credit_limits WHERE userId = :userId AND demoData = 0 AND active = 1 ORDER BY updatedAtMillis DESC")
    fun observeAllCreditLimits(userId: String): Flow<List<CreditLimitEntity>>

    @Query("SELECT * FROM credit_limits WHERE userId = :userId AND ledgerId = :ledgerId AND active = 1 ORDER BY updatedAtMillis DESC")
    fun observeCreditLimits(userId: String, ledgerId: String): Flow<List<CreditLimitEntity>>

    @Query("SELECT * FROM credit_limits WHERE userId = :userId AND ledgerId = :ledgerId AND personId = :personId AND currencyCode = :currencyCode LIMIT 1")
    suspend fun getCreditLimit(userId: String, ledgerId: String, personId: String, currencyCode: String): CreditLimitEntity?

    @Query("SELECT * FROM credit_limits WHERE id = :limitId AND userId = :userId LIMIT 1")
    suspend fun getCreditLimitById(userId: String, limitId: String): CreditLimitEntity?

    @Upsert
    suspend fun upsertCreditLimit(limit: CreditLimitEntity)

    @Update
    suspend fun updateCreditLimit(limit: CreditLimitEntity)

    // --- Payment Promises ---
    @Query("SELECT * FROM payment_promises WHERE userId = :userId AND demoData = 0 ORDER BY promisedDateMillis ASC")
    fun observeAllPromises(userId: String): Flow<List<PaymentPromiseEntity>>

    @Query("SELECT * FROM payment_promises WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY promisedDateMillis ASC")
    fun observePromises(userId: String, ledgerId: String): Flow<List<PaymentPromiseEntity>>

    @Query("SELECT * FROM payment_promises WHERE id = :promiseId AND userId = :userId LIMIT 1")
    suspend fun getPromiseById(userId: String, promiseId: String): PaymentPromiseEntity?

    @Upsert
    suspend fun upsertPromise(promise: PaymentPromiseEntity)

    @Update
    suspend fun updatePromise(promise: PaymentPromiseEntity)

    @Query("DELETE FROM payment_promises WHERE userId = :userId AND id = :promiseId")
    suspend fun deletePromise(userId: String, promiseId: String): Int

    // --- Reminders ---
    @Query("SELECT * FROM reminders WHERE userId = :userId AND demoData = 0 ORDER BY scheduledAtMillis ASC")
    fun observeAllReminders(userId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY scheduledAtMillis ASC")
    fun observeReminders(userId: String, ledgerId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :reminderId AND userId = :userId LIMIT 1")
    suspend fun getReminderById(userId: String, reminderId: String): ReminderEntity?

    @Upsert
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Update
    suspend fun updateReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE userId = :userId AND id = :reminderId")
    suspend fun deleteReminder(userId: String, reminderId: String): Int

    // --- Attachments ---
    @Query("SELECT * FROM attachments WHERE userId = :userId AND demoData = 0 ORDER BY createdAtMillis DESC")
    fun observeAllAttachments(userId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE userId = :userId AND ownerType = :ownerType AND ownerId = :ownerId ORDER BY createdAtMillis DESC")
    fun observeAttachmentsForOwner(userId: String, ownerType: String, ownerId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE id = :attachmentId AND userId = :userId LIMIT 1")
    suspend fun getAttachmentById(userId: String, attachmentId: String): AttachmentEntity?

    @Upsert
    suspend fun upsertAttachment(attachment: AttachmentEntity)

    @Query("DELETE FROM attachments WHERE id = :attachmentId AND userId = :userId")
    suspend fun deleteAttachment(userId: String, attachmentId: String): Int

    // --- Isolated demo cleanup (child-before-parent) ---
    @Query("DELETE FROM installments WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoInstallments(userId: String): Int

    @Query("DELETE FROM installment_schedules WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoSchedules(userId: String): Int

    @Query("DELETE FROM credit_limits WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoCreditLimits(userId: String): Int

    @Query("DELETE FROM payment_promises WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoPromises(userId: String): Int

    @Query("DELETE FROM reminders WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoReminders(userId: String): Int

    @Query("DELETE FROM attachments WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoAttachments(userId: String): Int
}
