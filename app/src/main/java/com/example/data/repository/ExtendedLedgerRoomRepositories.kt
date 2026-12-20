package com.example.data.repository

import com.example.data.local.AttachmentEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.CoreReferenceDao
import com.example.data.local.CreditLimitEntity
import com.example.data.local.ExtendedLedgerDao
import com.example.data.local.InstallmentEntity
import com.example.data.local.InstallmentScheduleEntity
import com.example.data.local.LedgerDao
import com.example.data.local.PaymentPromiseEntity
import com.example.data.local.ReminderEntity
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CreditLimitRecord
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.InstallmentScheduleStatus
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.PaymentPromiseRecord
import com.example.domain.model.PromiseStatus
import com.example.domain.model.ReminderRecord
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SyncStatus
import com.example.domain.repository.AttachmentRepository
import com.example.domain.repository.CreditLimitRepository
import com.example.domain.repository.InstallmentRepository
import com.example.domain.repository.PromiseReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.UUID

data class CreditLimitEvaluation(
    val limit: CreditLimitRecord,
    val usedMinor: Long,
    val projectedUsedMinor: Long,
    val remainingMinor: Long,
    val usagePercent: Int,
    val projectedUsagePercent: Int,
    val status: CreditLimitStatus,
    val exceedsLimit: Boolean,
    val blockedByPolicy: Boolean
)

class CreditLimitBlockedException(
    val evaluation: CreditLimitEvaluation
) : IllegalStateException(
    "Credit limit exceeded for ${evaluation.limit.currencyCode}: " +
        "projected=${evaluation.projectedUsedMinor} > limit=${evaluation.limit.limitMinor}"
)

class ExtendedLedgerRoomRepository(
    private val extDao: ExtendedLedgerDao,
    private val ledgerDao: LedgerDao,
    private val coreDao: CoreReferenceDao
) : InstallmentRepository, CreditLimitRepository, PromiseReminderRepository, AttachmentRepository {

    companion object {
        /**
         * Dynamic status evaluation for installments.
         * Rule: NEVER auto-mark an installment PAID on its due date.
         */
        fun effectiveInstallmentStatus(
            item: InstallmentRecord,
            nowMillis: Long = System.currentTimeMillis()
        ): InstallmentStatus {
            return when (item.status) {
                InstallmentStatus.PAID -> InstallmentStatus.PAID
                InstallmentStatus.WAIVED -> InstallmentStatus.WAIVED
                InstallmentStatus.PENDING, InstallmentStatus.PARTIAL, InstallmentStatus.OVERDUE -> {
                    if (nowMillis > item.dueDateMillis && item.paidAmountMinor < item.dueAmountMinor) {
                        InstallmentStatus.OVERDUE
                    } else if (item.paidAmountMinor > 0L) {
                        InstallmentStatus.PARTIAL
                    } else {
                        InstallmentStatus.PENDING
                    }
                }
            }
        }

        /**
         * Evaluates a credit limit strictly within the limit's own currency.
         * Never mixes currencies and only counts active RECEIVABLE debts.
         */
        fun evaluateCreditLimit(
            limit: CreditLimitRecord,
            debts: List<DebtItem>,
            personId: String,
            incomingReceivableMinor: Long = 0L
        ): CreditLimitEvaluation {
            val usedMinor = debts
                .asSequence()
                .filter { debt ->
                    debt.personId == personId &&
                        debt.currencyCode.equals(limit.currencyCode, ignoreCase = true) &&
                        debt.direction == DebtDirection.RECEIVABLE &&
                        debt.remainingMinor > 0L
                }
                .sumOf { it.remainingMinor }

            val safeIncoming = incomingReceivableMinor.coerceAtLeast(0L)
            val projectedUsed = usedMinor + safeIncoming
            val remaining = (limit.limitMinor - usedMinor).coerceAtLeast(0L)
            val usagePercent = if (limit.limitMinor > 0L) {
                FinancialCalculator.computeUtilizationPercent(usedMinor, limit.limitMinor)
            } else 0
            val projectedPercent = if (limit.limitMinor > 0L) {
                FinancialCalculator.computeUtilizationPercent(projectedUsed, limit.limitMinor)
            } else 0

            val status = when {
                usagePercent >= 100 || usedMinor >= limit.limitMinor -> CreditLimitStatus.REACHED
                usagePercent >= limit.criticalThresholdPercent -> CreditLimitStatus.CRITICAL
                usagePercent >= limit.warningThresholdPercent -> CreditLimitStatus.WARNING
                else -> CreditLimitStatus.SAFE
            }
            val exceeds = projectedUsed > limit.limitMinor
            return CreditLimitEvaluation(
                limit = limit,
                usedMinor = usedMinor,
                projectedUsedMinor = projectedUsed,
                remainingMinor = remaining,
                usagePercent = usagePercent,
                projectedUsagePercent = projectedPercent,
                status = status,
                exceedsLimit = exceeds,
                blockedByPolicy = exceeds && limit.blockOnExceed
            )
        }
    }

    // --- Installments ---
    fun observeAllSchedules(userId: String): Flow<List<InstallmentScheduleRecord>> =
        extDao.observeAllSchedules(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllInstallments(userId: String): Flow<List<InstallmentRecord>> =
        extDao.observeAllInstallments(userId).map { list -> list.map { it.toDomain() } }

    override fun observeSchedulesForLedger(userId: String, ledgerId: String): Flow<List<InstallmentScheduleRecord>> =
        extDao.observeSchedulesForLedger(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override fun observeScheduleForDebt(userId: String, debtId: String): Flow<InstallmentScheduleRecord?> =
        extDao.observeScheduleForDebt(userId, debtId).map { it?.toDomain() }

    override fun observeInstallmentsForSchedule(userId: String, scheduleId: String): Flow<List<InstallmentRecord>> =
        extDao.observeInstallmentsForSchedule(userId, scheduleId).map { list -> list.map { it.toDomain() } }

    override fun observeUpcomingInstallments(userId: String, ledgerId: String): Flow<List<InstallmentRecord>> =
        extDao.observeUpcomingInstallments(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override suspend fun createScheduleWithInstallments(
        userId: String,
        debtId: String,
        installmentCount: Int,
        frequency: InstallmentFrequency,
        startDateMillis: Long,
        customIntervalDays: Int,
        notes: String?
    ): Result<Pair<InstallmentScheduleRecord, List<InstallmentRecord>>> {
        if (installmentCount !in 2..120) {
            return Result.failure(IllegalArgumentException("Installment count must be between 2 and 120"))
        }
        val debt = ledgerDao.getDebtById(userId, debtId)
            ?: return Result.failure(IllegalStateException("Debt not found"))
        if (debt.remainingMinor <= 0L) {
            return Result.failure(IllegalStateException("Cannot create installments for a settled debt"))
        }
        if (extDao.getScheduleForDebt(userId, debtId) != null) {
            return Result.failure(IllegalStateException("Installment schedule already exists for this debt"))
        }

        val now = System.currentTimeMillis()
        val scheduleId = newId("sch")
        val splitAmounts = FinancialCalculator.splitInstallments(debt.remainingMinor, installmentCount)
        val scheduleEntity = InstallmentScheduleEntity(
            id = scheduleId,
            userId = userId,
            ledgerId = debt.ledgerId,
            debtId = debt.id,
            currencyCode = debt.currencyCode,
            currencyPrecision = debt.currencyPrecision,
            totalPrincipalMinor = debt.remainingMinor,
            installmentCount = installmentCount,
            frequency = frequency.name,
            startDateMillis = startDateMillis,
            status = InstallmentScheduleStatus.ACTIVE.name,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = debt.demoData,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )

        val dueDates = buildScheduleDates(startDateMillis, installmentCount, frequency, customIntervalDays)
        val installmentEntities = splitAmounts.mapIndexed { idx, amountMinor ->
            InstallmentEntity(
                id = newId("ins"),
                userId = userId,
                ledgerId = debt.ledgerId,
                scheduleId = scheduleId,
                debtId = debt.id,
                installmentNumber = idx + 1,
                currencyCode = debt.currencyCode,
                currencyPrecision = debt.currencyPrecision,
                dueAmountMinor = amountMinor,
                paidAmountMinor = 0L,
                dueDateMillis = dueDates[idx],
                paidAtMillis = null,
                status = InstallmentStatus.PENDING.name,
                paymentId = null,
                demoData = debt.demoData,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING.name
            )
        }

        extDao.createScheduleWithInstallmentsAtomically(scheduleEntity, installmentEntities)
        ledgerDao.updateDebt(debt.copy(hasInstallments = true, updatedAtMillis = now))
        return Result.success(scheduleEntity.toDomain() to installmentEntities.map { it.toDomain() })
    }

    suspend fun createCustomScheduleWithInstallments(
        userId: String,
        debtId: String,
        customItems: List<Pair<Long, Long>>, // (dueAmountMinor, dueDateMillis)
        frequency: InstallmentFrequency = InstallmentFrequency.CUSTOM,
        notes: String? = null
    ): Result<Pair<InstallmentScheduleRecord, List<InstallmentRecord>>> {
        if (customItems.size !in 2..120) {
            return Result.failure(IllegalArgumentException("Installment count must be between 2 and 120"))
        }
        if (customItems.any { it.first <= 0L }) {
            return Result.failure(IllegalArgumentException("Each installment amount must be positive"))
        }
        val debt = ledgerDao.getDebtById(userId, debtId)
            ?: return Result.failure(IllegalStateException("Debt not found"))
        if (debt.remainingMinor <= 0L) {
            return Result.failure(IllegalStateException("Cannot create installments for a settled debt"))
        }
        if (extDao.getScheduleForDebt(userId, debtId) != null) {
            return Result.failure(IllegalStateException("Installment schedule already exists for this debt"))
        }
        val total = customItems.sumOf { it.first }
        if (total != debt.remainingMinor) {
            return Result.failure(
                IllegalArgumentException("Custom installments total ($total) must match debt remaining (${debt.remainingMinor})")
            )
        }

        val sorted = customItems.sortedBy { it.second }
        val now = System.currentTimeMillis()
        val scheduleId = newId("sch")
        val scheduleEntity = InstallmentScheduleEntity(
            id = scheduleId,
            userId = userId,
            ledgerId = debt.ledgerId,
            debtId = debt.id,
            currencyCode = debt.currencyCode,
            currencyPrecision = debt.currencyPrecision,
            totalPrincipalMinor = debt.remainingMinor,
            installmentCount = sorted.size,
            frequency = frequency.name,
            startDateMillis = sorted.first().second,
            status = InstallmentScheduleStatus.ACTIVE.name,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = debt.demoData,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )

        val installmentEntities = sorted.mapIndexed { idx, (amountMinor, dueMillis) ->
            InstallmentEntity(
                id = newId("ins"),
                userId = userId,
                ledgerId = debt.ledgerId,
                scheduleId = scheduleId,
                debtId = debt.id,
                installmentNumber = idx + 1,
                currencyCode = debt.currencyCode,
                currencyPrecision = debt.currencyPrecision,
                dueAmountMinor = amountMinor,
                paidAmountMinor = 0L,
                dueDateMillis = dueMillis,
                paidAtMillis = null,
                status = InstallmentStatus.PENDING.name,
                paymentId = null,
                demoData = debt.demoData,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING.name
            )
        }

        extDao.createScheduleWithInstallmentsAtomically(scheduleEntity, installmentEntities)
        ledgerDao.updateDebt(debt.copy(hasInstallments = true, updatedAtMillis = now))
        return Result.success(scheduleEntity.toDomain() to installmentEntities.map { it.toDomain() })
    }

    override suspend fun markInstallmentPaid(
        userId: String,
        installmentId: String,
        paymentId: String?,
        paidAmountMinor: Long,
        paidAtMillis: Long
    ): Result<InstallmentRecord> {
        val current = extDao.getInstallmentById(userId, installmentId)
            ?: return Result.failure(IllegalStateException("Installment not found"))
        if (paidAmountMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Paid amount must be positive"))
        }
        val newPaidTotal = (current.paidAmountMinor + paidAmountMinor).coerceAtMost(current.dueAmountMinor)
        val newStatus = if (newPaidTotal >= current.dueAmountMinor) {
            InstallmentStatus.PAID
        } else {
            InstallmentStatus.PARTIAL
        }
        val now = System.currentTimeMillis()
        val resolvedPaymentId = resolvePaymentEntityId(userId, paymentId)
        val updated = current.copy(
            paidAmountMinor = newPaidTotal,
            paidAtMillis = if (newStatus == InstallmentStatus.PAID) paidAtMillis else current.paidAtMillis,
            status = newStatus.name,
            paymentId = resolvedPaymentId ?: current.paymentId,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updateInstallment(updated)

        // Update schedule status strictly when all installments are PAID or WAIVED
        val siblings = extDao.getInstallmentsForSchedule(userId, current.scheduleId)
        val allSettled = siblings.isNotEmpty() && siblings.all {
            it.status == InstallmentStatus.PAID.name || it.status == InstallmentStatus.WAIVED.name
        }
        if (allSettled) {
            extDao.getScheduleById(userId, current.scheduleId)?.let { sch ->
                extDao.updateSchedule(
                    sch.copy(
                        status = InstallmentScheduleStatus.COMPLETED.name,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
            }
        }
        return Result.success(updated.toDomain())
    }

    suspend fun recordEarlyRepayment(
        userId: String,
        scheduleId: String,
        paidAtMillis: Long,
        paymentId: String?
    ): Result<Int> {
        val schedule = extDao.getScheduleById(userId, scheduleId)
            ?: return Result.failure(IllegalStateException("Installment schedule not found"))
        val items = extDao.getInstallmentsForSchedule(userId, scheduleId)
        val now = System.currentTimeMillis()
        val resolvedPaymentId = resolvePaymentEntityId(userId, paymentId)
        var updatedCount = 0
        items.forEach { item ->
            if (item.status != InstallmentStatus.PAID.name && item.status != InstallmentStatus.WAIVED.name) {
                extDao.updateInstallment(
                    item.copy(
                        paidAmountMinor = item.dueAmountMinor,
                        paidAtMillis = paidAtMillis,
                        status = InstallmentStatus.PAID.name,
                        paymentId = resolvedPaymentId ?: item.paymentId,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                updatedCount++
            }
        }
        extDao.updateSchedule(
            schedule.copy(
                status = InstallmentScheduleStatus.COMPLETED.name,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING.name
            )
        )
        coreDao.insertAuditLog(
            AuditLogEntity(
                id = newId("aud"),
                userId = userId,
                ledgerId = schedule.ledgerId,
                entityType = "INSTALLMENT_SCHEDULE",
                entityId = schedule.id,
                action = AuditAction.SETTLE.name,
                summary = "Early repayment completed ($updatedCount remaining installments marked paid)",
                createdAtMillis = now,
                demoData = schedule.demoData
            )
        )
        return Result.success(updatedCount)
    }

    suspend fun rescheduleRemainingInstallments(
        userId: String,
        scheduleId: String,
        newCount: Int,
        newStartDateMillis: Long,
        newFrequency: InstallmentFrequency,
        customIntervalDays: Int = 30,
        customAmountsMinor: List<Long>? = null,
        notes: String? = null
    ): Result<List<InstallmentRecord>> {
        val schedule = extDao.getScheduleById(userId, scheduleId)
            ?: return Result.failure(IllegalStateException("Installment schedule not found"))
        val existing = extDao.getInstallmentsForSchedule(userId, scheduleId)
        val settled = existing.filter {
            it.status == InstallmentStatus.PAID.name || it.status == InstallmentStatus.WAIVED.name
        }
        val unpaid = existing.filter {
            it.status != InstallmentStatus.PAID.name && it.status != InstallmentStatus.WAIVED.name
        }
        val unpaidBalance = unpaid.sumOf { (it.dueAmountMinor - it.paidAmountMinor).coerceAtLeast(0L) }
        if (unpaidBalance <= 0L) {
            return Result.failure(IllegalStateException("No unpaid balance left to reschedule"))
        }

        val targetAmounts: List<Long> = if (customAmountsMinor != null) {
            if (customAmountsMinor.isEmpty() || customAmountsMinor.any { it <= 0L }) {
                return Result.failure(IllegalArgumentException("All rescheduled amounts must be positive"))
            }
            if (customAmountsMinor.sum() != unpaidBalance) {
                return Result.failure(
                    IllegalArgumentException("Rescheduled amounts must equal remaining balance ($unpaidBalance)")
                )
            }
            customAmountsMinor
        } else {
            if (newCount !in 1..120) {
                return Result.failure(IllegalArgumentException("New installment count must be between 1 and 120"))
            }
            FinancialCalculator.splitInstallments(unpaidBalance, newCount)
        }

        val dueDates = buildScheduleDates(newStartDateMillis, targetAmounts.size, newFrequency, customIntervalDays)
        val now = System.currentTimeMillis()
        val startNumber = (settled.maxOfOrNull { it.installmentNumber } ?: 0) + 1
        val newUnpaidEntities = targetAmounts.mapIndexed { idx, amountMinor ->
            InstallmentEntity(
                id = newId("ins"),
                userId = userId,
                ledgerId = schedule.ledgerId,
                scheduleId = schedule.id,
                debtId = schedule.debtId,
                installmentNumber = startNumber + idx,
                currencyCode = schedule.currencyCode,
                currencyPrecision = schedule.currencyPrecision,
                dueAmountMinor = amountMinor,
                paidAmountMinor = 0L,
                dueDateMillis = dueDates[idx],
                paidAtMillis = null,
                status = InstallmentStatus.PENDING.name,
                paymentId = null,
                demoData = schedule.demoData,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING.name
            )
        }

        val updatedSchedule = schedule.copy(
            installmentCount = settled.size + newUnpaidEntities.size,
            frequency = newFrequency.name,
            startDateMillis = if (settled.isEmpty()) newStartDateMillis else schedule.startDateMillis,
            status = InstallmentScheduleStatus.ACTIVE.name,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300) ?: schedule.notes,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )

        extDao.replaceUnpaidInstallmentsAtomically(updatedSchedule, newUnpaidEntities)
        coreDao.insertAuditLog(
            AuditLogEntity(
                id = newId("aud"),
                userId = userId,
                ledgerId = schedule.ledgerId,
                entityType = "INSTALLMENT_SCHEDULE",
                entityId = schedule.id,
                action = AuditAction.UPDATE.name,
                summary = "Rescheduled remaining balance ($unpaidBalance) into ${newUnpaidEntities.size} ${newFrequency.name} installments",
                createdAtMillis = now,
                demoData = schedule.demoData
            )
        )
        return Result.success((settled + newUnpaidEntities).map { it.toDomain() })
    }

    private suspend fun resolvePaymentEntityId(userId: String, paymentOrTxId: String?): String? {
        if (paymentOrTxId.isNullOrBlank()) return null
        return ledgerDao.getPaymentByTransactionId(userId, paymentOrTxId)?.id
            ?: paymentOrTxId.takeIf { it.startsWith("pay_") }
    }

    private fun buildScheduleDates(
        startDateMillis: Long,
        count: Int,
        frequency: InstallmentFrequency,
        customIntervalDays: Int
    ): List<Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = startDateMillis }
        return List(count) { idx ->
            if (idx > 0) {
                when (frequency) {
                    InstallmentFrequency.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
                    InstallmentFrequency.BIWEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 14)
                    InstallmentFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
                    InstallmentFrequency.QUARTERLY -> cal.add(Calendar.MONTH, 3)
                    InstallmentFrequency.CUSTOM -> cal.add(Calendar.DAY_OF_YEAR, customIntervalDays.coerceAtLeast(1))
                }
            }
            cal.timeInMillis
        }
    }

    // --- Credit Limits ---
    fun observeAllCreditLimits(userId: String): Flow<List<CreditLimitRecord>> =
        extDao.observeAllCreditLimits(userId).map { list -> list.map { it.toDomain() } }

    fun observeCreditLimitHistory(userId: String): Flow<List<AuditLogRecord>> =
        coreDao.observeAuditLogs(userId, 250).map { list ->
            list.filter { it.entityType == "CREDIT_LIMIT" }.map { it.toDomain() }
        }

    override fun observeCreditLimits(userId: String, ledgerId: String): Flow<List<CreditLimitRecord>> =
        extDao.observeCreditLimits(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override suspend fun getCreditLimit(
        userId: String,
        ledgerId: String,
        personId: String,
        currencyCode: String
    ): CreditLimitRecord? =
        extDao.getCreditLimit(userId, ledgerId, personId, currencyCode.uppercase())?.toDomain()

    suspend fun getCreditLimitForPersonAndCurrency(
        userId: String,
        personId: String,
        currencyCode: String
    ): CreditLimitRecord? {
        val person = ledgerDao.getPersonById(userId, personId) ?: return null
        return extDao.getCreditLimit(userId, person.ledgerId, personId, currencyCode.trim().uppercase())?.toDomain()
    }

    override suspend fun upsertCreditLimit(
        userId: String,
        ledgerId: String,
        personId: String,
        currencyCode: String,
        limitMinor: Long,
        warningThresholdPercent: Int,
        criticalThresholdPercent: Int,
        notes: String?
    ): Result<CreditLimitRecord> = upsertCreditLimitExtended(
        userId = userId,
        ledgerId = ledgerId,
        personId = personId,
        currencyCode = currencyCode,
        limitMinor = limitMinor,
        warningThresholdPercent = warningThresholdPercent,
        criticalThresholdPercent = criticalThresholdPercent,
        blockOnExceed = false,
        notes = notes
    )

    suspend fun upsertCreditLimitExtended(
        userId: String,
        ledgerId: String,
        personId: String,
        currencyCode: String,
        limitMinor: Long,
        warningThresholdPercent: Int = 75,
        criticalThresholdPercent: Int = 90,
        blockOnExceed: Boolean = false,
        notes: String? = null
    ): Result<CreditLimitRecord> {
        val code = currencyCode.trim().uppercase()
        if (limitMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Credit limit must be positive"))
        }
        if (warningThresholdPercent !in 1..99 || criticalThresholdPercent !in warningThresholdPercent..100) {
            return Result.failure(IllegalArgumentException("Invalid alert threshold percentages"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val existing = extDao.getCreditLimit(userId, ledgerId, personId, code)
        val now = System.currentTimeMillis()
        val entity = CreditLimitEntity(
            id = existing?.id ?: newId("cl"),
            userId = userId,
            ledgerId = ledgerId,
            personId = personId,
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            limitMinor = limitMinor,
            warningThresholdPercent = warningThresholdPercent,
            criticalThresholdPercent = criticalThresholdPercent,
            blockOnExceed = blockOnExceed,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            active = true,
            demoData = ledger.demoLedger,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.upsertCreditLimit(entity)
        coreDao.insertAuditLog(
            AuditLogEntity(
                id = newId("aud"),
                userId = userId,
                ledgerId = ledgerId,
                entityType = "CREDIT_LIMIT",
                entityId = entity.id,
                action = if (existing == null) AuditAction.CREATE.name else AuditAction.UPDATE.name,
                summary = "Credit limit $code=${limitMinor} (warn=${warningThresholdPercent}%, crit=${criticalThresholdPercent}%, block=$blockOnExceed)",
                createdAtMillis = now,
                demoData = ledger.demoLedger
            )
        )
        return Result.success(entity.toDomain())
    }

    suspend fun logCreditLimitOverride(
        userId: String,
        ledgerId: String,
        creditLimitId: String,
        currencyCode: String,
        amountMinor: Long,
        reason: String
    ) {
        val cleanReason = reason.trim().take(240)
        if (cleanReason.isEmpty()) return
        val ledger = coreDao.getLedgerById(userId, ledgerId)
        coreDao.insertAuditLog(
            AuditLogEntity(
                id = newId("aud"),
                userId = userId,
                ledgerId = ledgerId,
                entityType = "CREDIT_LIMIT",
                entityId = creditLimitId,
                action = AuditAction.UPDATE.name,
                summary = "OVERRIDE $currencyCode amount=$amountMinor reason=$cleanReason",
                createdAtMillis = System.currentTimeMillis(),
                demoData = ledger?.demoLedger ?: false
            )
        )
    }

    // --- Payment Promises & Reminders ---
    fun observeAllPromises(userId: String): Flow<List<PaymentPromiseRecord>> =
        extDao.observeAllPromises(userId).map { list -> list.map { it.toDomain() } }

    fun observeAllReminders(userId: String): Flow<List<ReminderRecord>> =
        extDao.observeAllReminders(userId).map { list -> list.map { it.toDomain() } }

    override fun observePromises(userId: String, ledgerId: String): Flow<List<PaymentPromiseRecord>> =
        extDao.observePromises(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override fun observeReminders(userId: String, ledgerId: String): Flow<List<ReminderRecord>> =
        extDao.observeReminders(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override suspend fun createPromise(
        userId: String,
        ledgerId: String,
        personId: String,
        debtId: String?,
        currencyCode: String,
        promisedAmountMinor: Long,
        promisedDateMillis: Long,
        notes: String?
    ): Result<PaymentPromiseRecord> {
        // RULE: Payment promises NEVER reduce debt balance or modify debts table.
        val code = currencyCode.trim().uppercase()
        if (promisedAmountMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Promised amount must be positive"))
        }
        val currency = coreDao.getCurrency(code)
            ?: return Result.failure(IllegalArgumentException("Unknown currency: $code"))
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val now = System.currentTimeMillis()
        val entity = PaymentPromiseEntity(
            id = newId("prm"),
            userId = userId,
            ledgerId = ledgerId,
            personId = personId,
            debtId = debtId,
            currencyCode = code,
            currencyPrecision = currency.minorUnitDigits,
            promisedAmountMinor = promisedAmountMinor,
            promisedDateMillis = promisedDateMillis,
            status = PromiseStatus.PENDING.name,
            fulfilledTransactionId = null,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            demoData = ledger.demoLedger,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.upsertPromise(entity)
        return Result.success(entity.toDomain())
    }

    override suspend fun updatePromiseStatus(
        userId: String,
        promiseId: String,
        status: PromiseStatus,
        fulfilledTransactionId: String?,
        newPromisedDateMillis: Long?
    ): Result<PaymentPromiseRecord> {
        val existing = extDao.getPromiseById(userId, promiseId)
            ?: return Result.failure(IllegalStateException("Payment promise not found"))
        val updated = existing.copy(
            status = status.name,
            fulfilledTransactionId = fulfilledTransactionId ?: existing.fulfilledTransactionId,
            promisedDateMillis = newPromisedDateMillis ?: existing.promisedDateMillis,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updatePromise(updated)
        return Result.success(updated.toDomain())
    }

    override suspend fun scheduleReminder(
        userId: String,
        ledgerId: String,
        targetType: ReminderTargetType,
        targetId: String,
        title: String,
        message: String?,
        scheduledAtMillis: Long
    ): Result<ReminderRecord> = scheduleReminderExtended(
        userId = userId,
        ledgerId = ledgerId,
        targetType = targetType,
        targetId = targetId,
        title = title,
        message = message,
        scheduledAtMillis = scheduledAtMillis,
        repeatRule = ReminderRepeatRule.NONE,
        workRequestId = null
    )

    suspend fun scheduleReminderExtended(
        userId: String,
        ledgerId: String,
        targetType: ReminderTargetType,
        targetId: String,
        title: String,
        message: String?,
        scheduledAtMillis: Long,
        repeatRule: ReminderRepeatRule = ReminderRepeatRule.NONE,
        workRequestId: String? = null
    ): Result<ReminderRecord> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || cleanTitle.length > 140) {
            return Result.failure(IllegalArgumentException("Invalid reminder title"))
        }
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val now = System.currentTimeMillis()
        val entity = ReminderEntity(
            id = newId("rem"),
            userId = userId,
            ledgerId = ledgerId,
            targetType = targetType.name,
            targetId = targetId,
            title = cleanTitle,
            message = message?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            scheduledAtMillis = scheduledAtMillis,
            snoozedUntilMillis = null,
            repeatRule = repeatRule.name,
            workRequestId = workRequestId,
            status = ReminderStatus.SCHEDULED.name,
            demoData = ledger.demoLedger,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.upsertReminder(entity)
        return Result.success(entity.toDomain())
    }

    suspend fun getReminderById(userId: String, reminderId: String): ReminderRecord? =
        extDao.getReminderById(userId, reminderId)?.toDomain()

    suspend fun updateReminderWorkRequestId(
        userId: String,
        reminderId: String,
        workRequestId: String?
    ): Result<ReminderRecord> {
        val existing = extDao.getReminderById(userId, reminderId)
            ?: return Result.failure(IllegalStateException("Reminder not found"))
        val updated = existing.copy(
            workRequestId = workRequestId,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updateReminder(updated)
        return Result.success(updated.toDomain())
    }

    suspend fun snoozeReminder(
        userId: String,
        reminderId: String,
        snoozeUntilMillis: Long,
        newWorkRequestId: String? = null
    ): Result<ReminderRecord> {
        val existing = extDao.getReminderById(userId, reminderId)
            ?: return Result.failure(IllegalStateException("Reminder not found"))
        val updated = existing.copy(
            status = ReminderStatus.SNOOZED.name,
            snoozedUntilMillis = snoozeUntilMillis,
            workRequestId = newWorkRequestId ?: existing.workRequestId,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updateReminder(updated)
        return Result.success(updated.toDomain())
    }

    suspend fun cancelReminder(userId: String, reminderId: String): Result<ReminderRecord> {
        val existing = extDao.getReminderById(userId, reminderId)
            ?: return Result.failure(IllegalStateException("Reminder not found"))
        val updated = existing.copy(
            status = ReminderStatus.DISMISSED.name,
            workRequestId = null,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updateReminder(updated)
        return Result.success(updated.toDomain())
    }

    suspend fun markReminderTriggered(
        userId: String,
        reminderId: String,
        nextScheduledMillis: Long? = null,
        nextWorkRequestId: String? = null
    ): Result<ReminderRecord> {
        val existing = extDao.getReminderById(userId, reminderId)
            ?: return Result.failure(IllegalStateException("Reminder not found"))
        val isRepeating = nextScheduledMillis != null && existing.repeatRule != ReminderRepeatRule.NONE.name
        val updated = existing.copy(
            scheduledAtMillis = nextScheduledMillis ?: existing.scheduledAtMillis,
            snoozedUntilMillis = null,
            status = if (isRepeating) ReminderStatus.SCHEDULED.name else ReminderStatus.TRIGGERED.name,
            workRequestId = if (isRepeating) nextWorkRequestId else null,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updateReminder(updated)
        return Result.success(updated.toDomain())
    }

    override suspend fun updateReminderStatus(
        userId: String,
        reminderId: String,
        status: ReminderStatus,
        snoozedUntilMillis: Long?
    ): Result<ReminderRecord> {
        val existing = extDao.getReminderById(userId, reminderId)
            ?: return Result.failure(IllegalStateException("Reminder not found"))
        val updated = existing.copy(
            status = status.name,
            snoozedUntilMillis = snoozedUntilMillis ?: existing.snoozedUntilMillis,
            workRequestId = if (status == ReminderStatus.DISMISSED || status == ReminderStatus.COMPLETED) null else existing.workRequestId,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.updateReminder(updated)
        return Result.success(updated.toDomain())
    }

    // --- Attachments ---
    fun observeAllAttachments(userId: String): Flow<List<AttachmentRecord>> =
        extDao.observeAllAttachments(userId).map { list -> list.map { it.toDomain() } }

    override fun observeAttachmentsForOwner(
        userId: String,
        ownerType: AttachmentOwnerType,
        ownerId: String
    ): Flow<List<AttachmentRecord>> =
        extDao.observeAttachmentsForOwner(userId, ownerType.name, ownerId)
            .map { list -> list.map { it.toDomain() } }

    override suspend fun addAttachment(
        userId: String,
        ledgerId: String,
        ownerType: AttachmentOwnerType,
        ownerId: String,
        fileName: String,
        mimeType: String,
        localUri: String,
        sizeBytes: Long,
        checksumSha256: String?
    ): Result<AttachmentRecord> {
        if (fileName.isBlank() || localUri.isBlank() || sizeBytes < 0L) {
            return Result.failure(IllegalArgumentException("Invalid attachment metadata"))
        }
        val ledger = coreDao.getLedgerById(userId, ledgerId)
            ?: return Result.failure(IllegalStateException("Ledger not found"))
        val now = System.currentTimeMillis()
        val entity = AttachmentEntity(
            id = newId("att"),
            userId = userId,
            ledgerId = ledgerId,
            ownerType = ownerType.name,
            ownerId = ownerId,
            fileName = fileName.trim().take(180),
            mimeType = mimeType.trim().take(100),
            localUri = localUri.trim(),
            sizeBytes = sizeBytes,
            checksumSha256 = checksumSha256?.trim()?.takeIf { it.isNotEmpty() },
            demoData = ledger.demoLedger,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING.name
        )
        extDao.upsertAttachment(entity)
        return Result.success(entity.toDomain())
    }

    suspend fun deleteAttachmentReturningUri(userId: String, attachmentId: String): Result<String?> {
        val existing = extDao.getAttachmentById(userId, attachmentId)
        extDao.deleteAttachment(userId, attachmentId)
        return Result.success(existing?.localUri)
    }

    override suspend fun deleteAttachment(userId: String, attachmentId: String): Result<Unit> {
        extDao.deleteAttachment(userId, attachmentId)
        return Result.success(Unit)
    }

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"
}
