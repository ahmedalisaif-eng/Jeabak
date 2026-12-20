package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.AuditLogEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CreditLimitEntity
import com.example.data.local.DebtEntity
import com.example.data.local.ExpenseRecordEntity
import com.example.data.local.FinancialPlanEntity
import com.example.data.local.FinancialPlanItemEntity
import com.example.data.local.IncomeRecordEntity
import com.example.data.local.InstallmentEntity
import com.example.data.local.InstallmentScheduleEntity
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentPromiseEntity
import com.example.data.local.PersonEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.SettlementEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.toEntity
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.AuditAction
import com.example.domain.model.BudgetPeriodType
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.FinancialPlanStatus
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentScheduleStatus
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.LedgerRecord
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlanItemCategory
import com.example.domain.model.PromiseStatus
import com.example.domain.model.RelationshipType
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SavingsGoalStatus
import com.example.domain.model.SettlementKind
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionType
import com.example.domain.repository.DemoDataController
import kotlinx.coroutines.CancellationException
import java.util.UUID

/**
 * Isolated development/demo data manager.
 * All seeded rows belong strictly to `ledger_{userId}_demo` with `demoData = true`
 * and are excluded from production queries. Safe reset never touches real user ledgers.
 */
class DemoDataManager(
    private val db: AppDatabase
) : DemoDataController {

    private val coreDao = db.coreReferenceDao()
    private val ledgerDao = db.ledgerDao()
    private val extDao = db.extendedLedgerDao()
    private val planningDao = db.planningDao()

    override suspend fun hasDemoLedger(userId: String): Boolean =
        coreDao.getDemoLedger(userId) != null

    override suspend fun seedIsolatedDemoLedger(userId: String): Result<LedgerRecord> {
        return try {
            val demoLedger = db.withTransaction {
                coreDao.upsertCurrencies(CurrencyMath.defaultCurrencies().map { it.toEntity() })
                val demoLedgerId = LedgerIds.demoLedgerId(userId)
                val now = System.currentTimeMillis()
                val dayMs = 86_400_000L

                val ledger = LedgerEntity(
                    id = demoLedgerId,
                    userId = userId,
                    name = "Demo Sandbox (Temporary)",
                    type = LedgerType.BUSINESS.name,
                    defaultCurrencyCode = "SAR",
                    demoLedger = true,
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
                coreDao.upsertLedger(ledger)

                val pClient = PersonEntity(
                    id = "demo_${userId}_p_client",
                    userId = userId,
                    ledgerId = demoLedgerId,
                    ledgerType = LedgerType.BUSINESS.name,
                    currencyCode = "SAR",
                    name = "Demo Client Al-Noor",
                    normalizedIdentityKey = CurrencyMath.normalizePersonIdentityKey("Demo Client Al-Noor", "0500000101"),
                    phone = "0500000101",
                    relationshipType = RelationshipType.CLIENT.name,
                    creditLimitMinor = 1_000_000L,
                    notes = "Temporary isolated demo counterparty",
                    archived = false,
                    demoData = true,
                    createdAtMillis = now - 20 * dayMs,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
                val pSupplier = PersonEntity(
                    id = "demo_${userId}_p_supplier",
                    userId = userId,
                    ledgerId = demoLedgerId,
                    ledgerType = LedgerType.BUSINESS.name,
                    currencyCode = "SAR",
                    name = "Demo Supplier Gulf Tech",
                    normalizedIdentityKey = CurrencyMath.normalizePersonIdentityKey("Demo Supplier Gulf Tech", "0500000202"),
                    phone = "0500000202",
                    relationshipType = RelationshipType.SUPPLIER.name,
                    creditLimitMinor = null,
                    notes = "Temporary isolated demo supplier",
                    archived = false,
                    demoData = true,
                    createdAtMillis = now - 15 * dayMs,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
                ledgerDao.upsertPeople(listOf(pClient, pSupplier))

                val dReceivable = DebtEntity(
                    id = "demo_${userId}_d_rec",
                    userId = userId,
                    ledgerId = demoLedgerId,
                    ledgerType = LedgerType.BUSINESS.name,
                    personId = pClient.id,
                    direction = DebtDirection.RECEIVABLE.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    title = "Demo Invoice #104",
                    principalMinor = 600_000L,
                    remainingMinor = 400_000L,
                    status = DebtStatus.PARTIAL.name,
                    dueDateMillis = now + 15 * dayMs,
                    notes = "Demo receivable with installment plan",
                    hasInstallments = true,
                    demoData = true,
                    createdAtMillis = now - 10 * dayMs,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
                val dPayable = DebtEntity(
                    id = "demo_${userId}_d_pay",
                    userId = userId,
                    ledgerId = demoLedgerId,
                    ledgerType = LedgerType.BUSINESS.name,
                    personId = pSupplier.id,
                    direction = DebtDirection.PAYABLE.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    title = "Demo Stock Purchase",
                    principalMinor = 250_000L,
                    remainingMinor = 0L,
                    status = DebtStatus.SETTLED.name,
                    dueDateMillis = now - 2 * dayMs,
                    notes = "Demo settled payable",
                    hasInstallments = false,
                    demoData = true,
                    createdAtMillis = now - 12 * dayMs,
                    updatedAtMillis = now - 2 * dayMs,
                    syncStatus = SyncStatus.PENDING.name
                )
                ledgerDao.upsertDebts(listOf(dReceivable, dPayable))

                val txPay = TransactionEntity(
                    id = "demo_${userId}_t_pay",
                    userId = userId,
                    ledgerId = demoLedgerId,
                    ledgerType = LedgerType.BUSINESS.name,
                    personId = pClient.id,
                    debtId = dReceivable.id,
                    type = TransactionType.PAYMENT_RECEIVED.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    amountMinor = 200_000L,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    balanceAfterMinor = 400_000L,
                    referenceCode = "DEMO-PAY-001",
                    idempotencyKey = "demo_${userId}_idem_pay",
                    notes = "Demo partial collection",
                    occurredAtMillis = now - 5 * dayMs,
                    reversed = false,
                    demoData = true,
                    createdAtMillis = now - 5 * dayMs,
                    updatedAtMillis = now - 5 * dayMs,
                    syncStatus = SyncStatus.PENDING.name
                )
                val txSettle = TransactionEntity(
                    id = "demo_${userId}_t_stl",
                    userId = userId,
                    ledgerId = demoLedgerId,
                    ledgerType = LedgerType.BUSINESS.name,
                    personId = pSupplier.id,
                    debtId = dPayable.id,
                    type = TransactionType.SETTLEMENT.name,
                    currencyCode = "SAR",
                    currencyPrecision = 2,
                    amountMinor = 250_000L,
                    paymentMethod = PaymentMethod.CASH.name,
                    balanceAfterMinor = 0L,
                    referenceCode = "DEMO-STL-001",
                    idempotencyKey = "demo_${userId}_idem_stl",
                    notes = "Demo full settlement",
                    occurredAtMillis = now - 2 * dayMs,
                    reversed = false,
                    demoData = true,
                    createdAtMillis = now - 2 * dayMs,
                    updatedAtMillis = now - 2 * dayMs,
                    syncStatus = SyncStatus.PENDING.name
                )
                ledgerDao.upsertTransactions(listOf(txPay, txSettle))

                ledgerDao.upsertPayment(
                    PaymentEntity(
                        id = "demo_${userId}_pay_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        debtId = dReceivable.id,
                        personId = pClient.id,
                        transactionId = txPay.id,
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        amountMinor = 200_000L,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        paidAtMillis = txPay.occurredAtMillis,
                        notes = txPay.notes,
                        reversed = false,
                        demoData = true,
                        createdAtMillis = txPay.createdAtMillis,
                        updatedAtMillis = txPay.updatedAtMillis,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                ledgerDao.insertSettlementStrict(
                    SettlementEntity(
                        id = "demo_${userId}_stl_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        debtId = dPayable.id,
                        personId = pSupplier.id,
                        transactionId = txSettle.id,
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        kind = SettlementKind.FULL_PAYMENT.name,
                        settledAmountMinor = 250_000L,
                        waivedAmountMinor = 0L,
                        settledAtMillis = txSettle.occurredAtMillis,
                        notes = txSettle.notes,
                        demoData = true,
                        createdAtMillis = txSettle.createdAtMillis,
                        updatedAtMillis = txSettle.updatedAtMillis,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )

                val schId = "demo_${userId}_sch_1"
                val split = FinancialCalculator.splitInstallments(400_000L, 2)
                extDao.createScheduleWithInstallmentsAtomically(
                    schedule = InstallmentScheduleEntity(
                        id = schId,
                        userId = userId,
                        ledgerId = demoLedgerId,
                        debtId = dReceivable.id,
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        totalPrincipalMinor = 400_000L,
                        installmentCount = 2,
                        frequency = InstallmentFrequency.MONTHLY.name,
                        startDateMillis = now + 15 * dayMs,
                        status = InstallmentScheduleStatus.ACTIVE.name,
                        notes = "Demo 2-part schedule",
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    ),
                    installments = split.mapIndexed { idx, amt ->
                        InstallmentEntity(
                            id = "demo_${userId}_ins_${idx + 1}",
                            userId = userId,
                            ledgerId = demoLedgerId,
                            scheduleId = schId,
                            debtId = dReceivable.id,
                            installmentNumber = idx + 1,
                            currencyCode = "SAR",
                            currencyPrecision = 2,
                            dueAmountMinor = amt,
                            paidAmountMinor = 0L,
                            dueDateMillis = now + ((idx + 1) * 30L) * dayMs,
                            paidAtMillis = null,
                            status = InstallmentStatus.PENDING.name,
                            paymentId = null,
                            demoData = true,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatus.PENDING.name
                        )
                    }
                )

                extDao.upsertCreditLimit(
                    CreditLimitEntity(
                        id = "demo_${userId}_cl_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        personId = pClient.id,
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        limitMinor = 1_000_000L,
                        warningThresholdPercent = 75,
                        criticalThresholdPercent = 90,
                        notes = "Demo credit limit",
                        active = true,
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                extDao.upsertPromise(
                    PaymentPromiseEntity(
                        id = "demo_${userId}_prm_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        personId = pClient.id,
                        debtId = dReceivable.id,
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        promisedAmountMinor = 200_000L,
                        promisedDateMillis = now + 7 * dayMs,
                        status = PromiseStatus.PENDING.name,
                        fulfilledTransactionId = null,
                        notes = "Demo promise (not a recorded payment)",
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                extDao.upsertReminder(
                    ReminderEntity(
                        id = "demo_${userId}_rem_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        targetType = ReminderTargetType.PAYMENT_PROMISE.name,
                        targetId = "demo_${userId}_prm_1",
                        title = "Demo Follow-up",
                        message = "Temporary sandbox reminder",
                        scheduledAtMillis = now + 6 * dayMs,
                        snoozedUntilMillis = null,
                        status = ReminderStatus.SCHEDULED.name,
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )

                planningDao.upsertIncome(
                    IncomeRecordEntity(
                        id = "demo_${userId}_inc_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        sourceName = "Demo Consulting Income",
                        category = "SALARY",
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        amountMinor = 1_200_000L,
                        receivedAtMillis = now - 3 * dayMs,
                        recurring = true,
                        notes = "Demo income",
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                planningDao.upsertExpense(
                    ExpenseRecordEntity(
                        id = "demo_${userId}_exp_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        title = "Demo Office Supplies",
                        category = "OPERATIONS",
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        amountMinor = 150_000L,
                        paymentMethod = PaymentMethod.MADA_CARD.name,
                        spentAtMillis = now - dayMs,
                        recurring = false,
                        notes = "Demo expense",
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                planningDao.upsertBudget(
                    BudgetEntity(
                        id = "demo_${userId}_bdg_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        category = "OPERATIONS",
                        periodType = BudgetPeriodType.MONTHLY.name,
                        periodKey = "2026-12",
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        allocatedMinor = 300_000L,
                        warningThresholdPercent = 80,
                        active = true,
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                val planId = "demo_${userId}_pln_1"
                planningDao.upsertPlan(
                    FinancialPlanEntity(
                        id = planId,
                        userId = userId,
                        ledgerId = demoLedgerId,
                        name = "Demo Monthly Plan",
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        periodStartMillis = now - 5 * dayMs,
                        periodEndMillis = now + 25 * dayMs,
                        plannedIncomeMinor = 1_200_000L,
                        emergencyReserveMinor = 200_000L,
                        status = FinancialPlanStatus.ACTIVE.name,
                        notes = "Temporary sandbox plan",
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                planningDao.upsertPlanItem(
                    FinancialPlanItemEntity(
                        id = "demo_${userId}_pli_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        planId = planId,
                        title = "Demo Debt Repayment Allocation",
                        category = PlanItemCategory.DEBT_REPAYMENT.name,
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        targetAmountMinor = 400_000L,
                        allocatedAmountMinor = 250_000L,
                        priorityOrder = 1,
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                planningDao.upsertSavingsGoal(
                    SavingsGoalEntity(
                        id = "demo_${userId}_svg_1",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        name = "Demo Emergency Reserve",
                        currencyCode = "SAR",
                        currencyPrecision = 2,
                        targetAmountMinor = 1_000_000L,
                        savedAmountMinor = 350_000L,
                        targetDateMillis = now + 180 * dayMs,
                        status = SavingsGoalStatus.ACTIVE.name,
                        notes = "Temporary sandbox goal",
                        demoData = true,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatus.PENDING.name
                    )
                )
                coreDao.insertAuditLog(
                    AuditLogEntity(
                        id = "demo_${userId}_aud_seed",
                        userId = userId,
                        ledgerId = demoLedgerId,
                        entityType = "LEDGER",
                        entityId = demoLedgerId,
                        action = AuditAction.DEMO_SEED.name,
                        summary = "Seeded isolated demo sandbox ledger",
                        createdAtMillis = now,
                        demoData = true
                    )
                )
                ledger.toDomain()
            }
            Result.success(demoLedger)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun resetDemoDataSafely(userId: String): Result<Int> {
        return try {
            val deletedCount = db.withTransaction {
                var total = 0
                // Delete strictly demoData = 1 rows in child-before-parent FK order
                total += planningDao.deleteDemoPlanItems(userId)
                total += planningDao.deleteDemoPlans(userId)
                total += planningDao.deleteDemoSavingsGoals(userId)
                total += planningDao.deleteDemoBudgets(userId)
                total += planningDao.deleteDemoExpenses(userId)
                total += planningDao.deleteDemoIncome(userId)

                total += extDao.deleteDemoAttachments(userId)
                total += extDao.deleteDemoReminders(userId)
                total += extDao.deleteDemoPromises(userId)
                total += extDao.deleteDemoCreditLimits(userId)
                total += extDao.deleteDemoInstallments(userId)
                total += extDao.deleteDemoSchedules(userId)

                total += ledgerDao.deleteDemoSettlements(userId)
                total += ledgerDao.deleteDemoPayments(userId)
                total += ledgerDao.deleteDemoTransactions(userId)
                total += ledgerDao.deleteDemoDebts(userId)
                total += ledgerDao.deleteDemoPeople(userId)

                total += coreDao.deleteDemoAuditLogs(userId)
                val demoLedger = coreDao.getDemoLedger(userId)
                if (demoLedger != null) {
                    total += coreDao.deleteDemoLedgerRow(userId, demoLedger.id)
                }

                // Permanent non-demo audit entry recording safe sandbox reset
                coreDao.insertAuditLog(
                    AuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                        userId = userId,
                        ledgerId = null,
                        entityType = "LEDGER",
                        entityId = LedgerIds.demoLedgerId(userId),
                        action = AuditAction.DEMO_RESET.name,
                        summary = "Safely cleared $total isolated demo records without affecting real data",
                        createdAtMillis = System.currentTimeMillis(),
                        demoData = false
                    )
                )
                total
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
