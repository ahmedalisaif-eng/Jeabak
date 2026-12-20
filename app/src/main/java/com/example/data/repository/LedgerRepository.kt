package com.example.data.repository

import com.example.data.finance.FinancialLedgerService
import com.example.data.finance.PaymentExecutionResult
import com.example.data.local.AuditLogEntity
import com.example.data.local.CoreReferenceDao
import com.example.data.local.LedgerDao
import com.example.data.local.LedgerEntity
import com.example.data.local.LedgerIds
import com.example.data.local.toEntity
import com.example.data.sync.FirestoreSyncService
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.FinancialDomainEngine
import com.example.domain.finance.FinancialValidationException
import com.example.domain.finance.PaymentValidationError
import com.example.domain.model.AuditAction
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PaymentRecord
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.domain.model.SettlementKind
import com.example.domain.model.SettlementRecord
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import com.example.domain.repository.LedgerRepositoryContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class DuplicatePersonIdentityException(
    val existingPersonId: String,
    val existingPersonName: String
) : IllegalStateException(
    "A counterparty matching '$existingPersonName' already exists in this ledger."
)

class LedgerRepository(
    private val dao: LedgerDao,
    private val syncService: FirestoreSyncService?,
    private val coreDao: CoreReferenceDao? = null,
    private val ledgerService: FinancialLedgerService? = null
) : LedgerRepositoryContract {

    override fun observePeople(userId: String): Flow<List<PersonItem>> =
        dao.observePeople(userId).map { list -> list.map { it.toDomain() } }

    fun observeArchivedPeople(userId: String): Flow<List<PersonItem>> =
        dao.observeArchivedPeople(userId).map { list -> list.map { it.toDomain() } }

    override fun observeDebts(userId: String): Flow<List<DebtItem>> =
        dao.observeDebts(userId).map { list -> list.map { it.toDomain() } }

    override fun observeTransactions(userId: String): Flow<List<TransactionItem>> =
        dao.observeTransactions(userId).map { list -> list.map { it.toDomain() } }

    override fun observePayments(userId: String, ledgerId: String): Flow<List<PaymentRecord>> =
        dao.observePaymentsInLedger(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override fun observeSettlements(userId: String, ledgerId: String): Flow<List<SettlementRecord>> =
        dao.observeSettlementsInLedger(userId, ledgerId).map { list -> list.map { it.toDomain() } }

    override suspend fun getPerson(userId: String, personId: String): PersonItem? =
        dao.getPersonById(userId, personId)?.toDomain()

    override suspend fun getDebt(userId: String, debtId: String): DebtItem? =
        dao.getDebtById(userId, debtId)?.toDomain()

    override suspend fun getTransaction(userId: String, txId: String): TransactionItem? =
        dao.getTransactionById(userId, txId)?.toDomain()

    private suspend fun ensureLedgerAndCurrency(userId: String, ledgerType: LedgerType, currencyCode: String): String {
        val ledgerId = LedgerIds.defaultLedgerId(userId, ledgerType)
        val refDao = coreDao ?: return ledgerId
        val normalizedCurrency = currencyCode.uppercase()
        if (refDao.getCurrency(normalizedCurrency) == null) {
            refDao.upsertCurrencies(CurrencyMath.defaultCurrencies().map { it.toEntity() })
        }
        if (refDao.getLedgerById(userId, ledgerId) == null) {
            val now = System.currentTimeMillis()
            refDao.upsertLedger(
                LedgerEntity(
                    id = ledgerId,
                    userId = userId,
                    name = if (ledgerType == LedgerType.PERSONAL) "Personal Ledger" else "Business Ledger",
                    type = ledgerType.name,
                    defaultCurrencyCode = normalizedCurrency,
                    demoLedger = false,
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatus.PENDING.name
                )
            )
        }
        return ledgerId
    }

    private suspend fun logAudit(
        userId: String,
        ledgerId: String?,
        entityType: String,
        entityId: String,
        action: AuditAction,
        summary: String,
        demoData: Boolean = false
    ) {
        coreDao?.insertAuditLog(
            AuditLogEntity(
                id = newDocId("aud"),
                userId = userId,
                ledgerId = ledgerId,
                entityType = entityType,
                entityId = entityId,
                action = action.name,
                summary = summary.take(240),
                createdAtMillis = System.currentTimeMillis(),
                demoData = demoData
            )
        )
    }

    override suspend fun addOrUpdatePerson(
        userId: String,
        existingId: String?,
        name: String,
        phone: String?,
        relationshipType: RelationshipType,
        ledgerType: LedgerType,
        creditLimitMinor: Long?,
        notes: String?
    ): Result<PersonItem> = addOrUpdatePersonWithCurrency(
        userId = userId,
        existingId = existingId,
        name = name,
        phone = phone,
        relationshipType = relationshipType,
        ledgerType = ledgerType,
        currencyCode = null,
        creditLimitMinor = creditLimitMinor,
        notes = notes
    )

    suspend fun addOrUpdatePersonWithCurrency(
        userId: String,
        existingId: String? = null,
        name: String,
        phone: String?,
        relationshipType: RelationshipType,
        ledgerType: LedgerType,
        currencyCode: String?,
        creditLimitMinor: Long?,
        notes: String?
    ): Result<PersonItem> {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 100) {
            return Result.failure(FinancialValidationException(PaymentValidationError.MISSING_REASON, "Invalid person name"))
        }
        val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getPersonById(userId, it)?.toDomain() }
        val requestedCurrency = currencyCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val effectiveCurrency = when {
            existing != null && dao.countDebtsForPerson(userId, existing.id) > 0 -> existing.currencyCode
            requestedCurrency != null -> {
                if (!FinancialDomainEngine.validateCurrencyCode(requestedCurrency)) {
                    return Result.failure(
                        FinancialValidationException(PaymentValidationError.INVALID_CURRENCY, "Unsupported currency: $requestedCurrency")
                    )
                }
                requestedCurrency
            }
            existing != null -> existing.currencyCode
            else -> "SAR"
        }
        val ledgerId = existing?.ledgerId ?: ensureLedgerAndCurrency(userId, ledgerType, effectiveCurrency)

        // Prevent duplicate/split person identity across debt directions inside the same ledger
        val identityKey = CurrencyMath.normalizePersonIdentityKey(trimmedName, cleanPhone)
        val duplicate = dao.findPersonByIdentityKey(ledgerId, identityKey)
        if (duplicate != null && duplicate.id != existing?.id) {
            return Result.failure(
                DuplicatePersonIdentityException(
                    existingPersonId = duplicate.id,
                    existingPersonName = duplicate.name
                )
            )
        }

        val person = PersonItem(
            id = existing?.id ?: newDocId("p"),
            userId = userId,
            ledgerType = ledgerType,
            name = trimmedName,
            phone = cleanPhone,
            relationshipType = relationshipType,
            creditLimitMinor = creditLimitMinor?.takeIf { it > 0L },
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
            archived = existing?.archived ?: false,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId,
            currencyCode = effectiveCurrency,
            demoData = existing?.demoData ?: false
        )
        dao.upsertPerson(person.toEntity(overrideLedgerId = ledgerId, overrideIdentityKey = identityKey))
        logAudit(
            userId = userId,
            ledgerId = ledgerId,
            entityType = "PERSON",
            entityId = person.id,
            action = if (existing == null) AuditAction.CREATE else AuditAction.UPDATE,
            summary = if (existing == null) "Created person ${person.name}" else "Updated person ${person.name}",
            demoData = person.demoData
        )
        val cloudResult = if (!person.demoData) syncService?.pushPerson(person) else null
        if (cloudResult?.isSuccess == true) {
            dao.updatePersonSyncStatus(person.id, SyncStatus.SYNCED.name)
            return Result.success(person.copy(syncStatus = SyncStatus.SYNCED))
        }
        return Result.success(person)
    }

    suspend fun setPersonArchived(
        userId: String,
        personId: String,
        archived: Boolean
    ): Result<PersonItem> {
        val existing = dao.getPersonById(userId, personId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Person not found"))
        val now = System.currentTimeMillis()
        dao.setPersonArchived(userId, personId, archived, now)
        val updated = existing.copy(
            archived = archived,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING
        )
        logAudit(
            userId = userId,
            ledgerId = existing.ledgerId,
            entityType = "PERSON",
            entityId = personId,
            action = if (archived) AuditAction.ARCHIVE else AuditAction.UPDATE,
            summary = if (archived) "Archived person ${existing.name}" else "Restored person ${existing.name}",
            demoData = existing.demoData
        )
        if (!updated.demoData && syncService?.pushPerson(updated)?.isSuccess == true) {
            dao.updatePersonSyncStatus(personId, SyncStatus.SYNCED.name)
            return Result.success(updated.copy(syncStatus = SyncStatus.SYNCED))
        }
        return Result.success(updated)
    }

    suspend fun countDebtsForPerson(userId: String, personId: String): Int =
        dao.countDebtsForPerson(userId, personId)

    suspend fun updateDebtAllowedFields(
        userId: String,
        debtId: String,
        title: String,
        dueDateMillis: Long?,
        notes: String?
    ): Result<DebtItem> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || cleanTitle.length > 140) {
            return Result.failure(FinancialValidationException(PaymentValidationError.MISSING_REASON, "Debt title is required"))
        }
        val current = dao.getDebtById(userId, debtId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Debt not found"))
        val now = System.currentTimeMillis()
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
        val newStatus = FinancialCalculator.computeDebtStatus(
            principalMinor = current.principalMinor,
            remainingMinor = current.remainingMinor,
            dueDateMillis = dueDateMillis,
            nowMillis = now
        )
        dao.updateDebtAllowedFields(
            userId = userId,
            debtId = debtId,
            title = cleanTitle,
            dueDateMillis = dueDateMillis,
            status = newStatus.name,
            notes = cleanNotes,
            updatedAt = now
        )
        val updated = current.copy(
            title = cleanTitle,
            dueDateMillis = dueDateMillis,
            status = newStatus,
            notes = cleanNotes,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING
        )
        logAudit(
            userId = userId,
            ledgerId = current.ledgerId,
            entityType = "DEBT",
            entityId = debtId,
            action = AuditAction.UPDATE,
            summary = "Updated metadata for debt ${updated.title}",
            demoData = current.demoData
        )
        return Result.success(updated)
    }

    override suspend fun createDebt(
        userId: String,
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        principalMinor: Long,
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean
    ): Result<DebtItem> = createDebtWithDetails(
        userId = userId,
        personId = personId,
        ledgerType = ledgerType,
        direction = direction,
        title = title,
        currencyCode = null,
        principalMinor = principalMinor,
        occurredAtMillis = System.currentTimeMillis(),
        dueDateMillis = dueDateMillis,
        notes = notes,
        hasInstallments = hasInstallments
    )

    suspend fun createDebtWithDetails(
        userId: String,
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        currencyCode: String?,
        principalMinor: Long,
        occurredAtMillis: Long,
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean
    ): Result<DebtItem> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty() || trimmedTitle.length > 140) {
            return Result.failure(FinancialValidationException(PaymentValidationError.MISSING_REASON, "Debt title is required"))
        }
        if (principalMinor <= 0L) {
            return Result.failure(
                FinancialValidationException(
                    if (principalMinor < 0L) PaymentValidationError.NEGATIVE_AMOUNT else PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT,
                    "Debt principal must be strictly positive"
                )
            )
        }
        val person = dao.getPersonById(userId, personId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Selected person not found"))

        val resolvedCurrency = currencyCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: person.currencyCode
        if (!FinancialDomainEngine.validateCurrencyCode(resolvedCurrency)) {
            return Result.failure(
                FinancialValidationException(PaymentValidationError.INVALID_CURRENCY, "Unsupported currency: $resolvedCurrency")
            )
        }
        val now = System.currentTimeMillis()
        FinancialDomainEngine.validateOccurredDate(occurredAtMillis, now)?.let { err ->
            return Result.failure(FinancialValidationException(err, "Invalid debt date: $err"))
        }

        val engine = ledgerService
        if (engine != null) {
            val res = engine.createDebt(
                userId = userId,
                personId = personId,
                ledgerType = ledgerType,
                direction = direction,
                title = trimmedTitle,
                currencyCode = resolvedCurrency,
                principalMinor = principalMinor,
                occurredAtMillis = occurredAtMillis,
                dueDateMillis = dueDateMillis,
                notes = notes,
                nowMillis = now
            )
            return res.map { (debt, initialTx) ->
                if (syncService != null && !debt.demoData && debt.currencyCode == "SAR") {
                    if (person.syncStatus != SyncStatus.SYNCED) {
                        if (syncService.pushPerson(person).isSuccess) {
                            dao.updatePersonSyncStatus(person.id, SyncStatus.SYNCED.name)
                        }
                    }
                    if (syncService.pushDebtCreate(debt).isSuccess) {
                        dao.updateDebtSyncStatus(debt.id, SyncStatus.SYNCED.name)
                        if (syncService.pushTransactionCreate(initialTx).isSuccess) {
                            dao.updateTransactionSyncStatus(initialTx.id, SyncStatus.SYNCED.name)
                        }
                    }
                }
                debt
            }
        }

        val currencyPrecision = coreDao?.getCurrency(resolvedCurrency)?.minorUnitDigits
            ?: CurrencyMath.defaultCurrencies().firstOrNull { it.code == resolvedCurrency }?.minorUnitDigits
            ?: 2
        val ledgerId = person.ledgerId ?: ensureLedgerAndCurrency(userId, ledgerType, resolvedCurrency)

        val debtId = newDocId("d")
        val status = FinancialCalculator.computeDebtStatus(
            principalMinor = principalMinor,
            remainingMinor = principalMinor,
            dueDateMillis = dueDateMillis,
            nowMillis = now
        )
        val debt = DebtItem(
            id = debtId,
            userId = userId,
            ledgerType = ledgerType,
            personId = personId,
            direction = direction,
            title = trimmedTitle,
            principalMinor = principalMinor,
            remainingMinor = principalMinor,
            status = status,
            dueDateMillis = dueDateMillis,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
            hasInstallments = hasInstallments,
            createdAtMillis = occurredAtMillis,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId,
            currencyCode = resolvedCurrency,
            currencyPrecision = currencyPrecision,
            demoData = person.demoData
        )
        val txId = newDocId("t")
        val initialTx = TransactionItem(
            id = txId,
            userId = userId,
            ledgerType = ledgerType,
            personId = personId,
            debtId = debtId,
            type = TransactionType.DEBT_CREATED,
            amountMinor = principalMinor,
            paymentMethod = PaymentMethod.OTHER,
            balanceAfterMinor = principalMinor,
            referenceCode = generateUniqueReferenceCode(),
            notes = trimmedTitle,
            occurredAtMillis = occurredAtMillis,
            reversed = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId,
            currencyCode = resolvedCurrency,
            currencyPrecision = currencyPrecision,
            idempotencyKey = "debt_init_$debtId",
            demoData = person.demoData
        )

        dao.createDebtWithTransaction(
            debt = debt.toEntity(overrideLedgerId = ledgerId),
            initialTx = initialTx.toEntity(overrideLedgerId = ledgerId)
        )
        logAudit(
            userId = userId,
            ledgerId = ledgerId,
            entityType = "DEBT",
            entityId = debt.id,
            action = AuditAction.CREATE,
            summary = "Created ${debt.direction.name} debt (${debt.currencyCode} ${debt.principalMinor})",
            demoData = debt.demoData
        )

        if (syncService != null && !debt.demoData && debt.currencyCode == "SAR") {
            if (person.syncStatus != SyncStatus.SYNCED) {
                if (syncService.pushPerson(person).isSuccess) {
                    dao.updatePersonSyncStatus(person.id, SyncStatus.SYNCED.name)
                }
            }
            if (syncService.pushDebtCreate(debt).isSuccess) {
                dao.updateDebtSyncStatus(debt.id, SyncStatus.SYNCED.name)
                if (syncService.pushTransactionCreate(initialTx).isSuccess) {
                    dao.updateTransactionSyncStatus(initialTx.id, SyncStatus.SYNCED.name)
                }
            }
        }
        return Result.success(debt)
    }

    override suspend fun recordPayment(
        userId: String,
        debtId: String,
        paymentMinor: Long,
        paymentMethod: PaymentMethod,
        occurredAtMillis: Long,
        notes: String?
    ): Result<TransactionItem> = recordPaymentExtended(
        userId = userId,
        debtId = debtId,
        paymentMinor = paymentMinor,
        paymentMethod = paymentMethod,
        occurredAtMillis = occurredAtMillis,
        referenceNote = null,
        notes = notes,
        allowOverpayment = false,
        overpaymentConfirmed = false
    ).map { it.primaryTransaction }

    suspend fun recordPaymentExtended(
        userId: String,
        debtId: String,
        paymentMinor: Long,
        paymentMethod: PaymentMethod,
        occurredAtMillis: Long,
        referenceNote: String?,
        notes: String?,
        allowOverpayment: Boolean,
        overpaymentConfirmed: Boolean
    ): Result<PaymentExecutionResult> {
        val currentDebt = dao.getDebtById(userId, debtId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Debt not found"))

        val combinedNotes = buildString {
            referenceNote?.trim()?.takeIf { it.isNotEmpty() }?.let {
                append("Ref: ").append(it)
            }
            notes?.trim()?.takeIf { it.isNotEmpty() }?.let {
                if (isNotEmpty()) append(" · ")
                append(it)
            }
        }.takeIf { it.isNotEmpty() }?.take(500)

        val engine = ledgerService
        if (engine != null) {
            val res = engine.recordPayment(
                userId = userId,
                debtId = debtId,
                amountMinor = paymentMinor,
                currencyCode = currentDebt.currencyCode,
                paymentMethod = paymentMethod,
                occurredAtMillis = occurredAtMillis,
                notes = combinedNotes,
                allowOverpayment = allowOverpayment,
                overpaymentConfirmed = overpaymentConfirmed
            )
            return res.map { exec ->
                if (syncService != null && !currentDebt.demoData && currentDebt.currencyCode == "SAR") {
                    if (syncService.pushDebtProgressUpdate(exec.updatedDebt).isSuccess) {
                        dao.updateDebtSyncStatus(exec.updatedDebt.id, SyncStatus.SYNCED.name)
                    }
                    if (syncService.pushTransactionCreate(exec.primaryTransaction).isSuccess) {
                        dao.updateTransactionSyncStatus(exec.primaryTransaction.id, SyncStatus.SYNCED.name)
                    }
                }
                exec
            }
        }

        val validation = FinancialDomainEngine.validatePayment(
            com.example.domain.finance.PaymentValidationRequest(
                debtId = currentDebt.id,
                debtCurrencyCode = currentDebt.currencyCode,
                debtCreatedAtMillis = currentDebt.createdAtMillis,
                outstandingMinor = currentDebt.remainingMinor,
                paymentCurrencyCode = currentDebt.currencyCode,
                paymentAmountMinor = paymentMinor,
                occurredAtMillis = occurredAtMillis,
                nowMillis = System.currentTimeMillis(),
                idempotencyKey = "pay_req_${UUID.randomUUID()}",
                allowOverpayment = allowOverpayment,
                overpaymentConfirmed = overpaymentConfirmed,
                justificationReason = combinedNotes
            )
        )
        if (validation is com.example.domain.finance.PaymentValidationResult.Invalid) {
            return Result.failure(FinancialValidationException(validation.error, validation.detail))
        }
        val valid = validation as com.example.domain.finance.PaymentValidationResult.Valid

        val ledgerId = currentDebt.ledgerId ?: ensureLedgerAndCurrency(userId, currentDebt.ledgerType, currentDebt.currencyCode)
        val now = System.currentTimeMillis()
        val newStatus = FinancialCalculator.computeDebtStatus(
            principalMinor = currentDebt.principalMinor,
            remainingMinor = valid.remainingAfterMinor,
            dueDateMillis = currentDebt.dueDateMillis,
            nowMillis = now
        )
        val updatedDebt = currentDebt.copy(
            remainingMinor = valid.remainingAfterMinor,
            status = newStatus,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId
        )

        val txType = when {
            valid.isFullSettlement -> TransactionType.SETTLEMENT
            currentDebt.direction == DebtDirection.RECEIVABLE -> TransactionType.PAYMENT_RECEIVED
            else -> TransactionType.PAYMENT_MADE
        }

        val txId = newDocId("t")
        val tx = TransactionItem(
            id = txId,
            userId = userId,
            ledgerType = currentDebt.ledgerType,
            personId = currentDebt.personId,
            debtId = currentDebt.id,
            type = txType,
            amountMinor = valid.appliedToDebtMinor,
            paymentMethod = paymentMethod,
            balanceAfterMinor = valid.remainingAfterMinor,
            referenceCode = generateUniqueReferenceCode(),
            notes = combinedNotes,
            occurredAtMillis = occurredAtMillis.coerceAtLeast(1L),
            reversed = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId,
            currencyCode = currentDebt.currencyCode,
            currencyPrecision = currentDebt.currencyPrecision,
            idempotencyKey = "pay_tx_$txId",
            demoData = currentDebt.demoData
        )
        val paymentRecord = PaymentRecord(
            id = newDocId("pay"),
            userId = userId,
            ledgerId = ledgerId,
            debtId = currentDebt.id,
            personId = currentDebt.personId,
            transactionId = txId,
            currencyCode = currentDebt.currencyCode,
            currencyPrecision = currentDebt.currencyPrecision,
            amountMinor = valid.appliedToDebtMinor,
            paymentMethod = paymentMethod,
            paidAtMillis = tx.occurredAtMillis,
            notes = combinedNotes,
            reversed = false,
            demoData = currentDebt.demoData,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING
        )
        val settlementRecord = if (valid.isFullSettlement) {
            SettlementRecord(
                id = newDocId("stl"),
                userId = userId,
                ledgerId = ledgerId,
                debtId = currentDebt.id,
                personId = currentDebt.personId,
                transactionId = txId,
                currencyCode = currentDebt.currencyCode,
                currencyPrecision = currentDebt.currencyPrecision,
                kind = SettlementKind.FULL_PAYMENT,
                settledAmountMinor = valid.appliedToDebtMinor,
                waivedAmountMinor = 0L,
                settledAtMillis = tx.occurredAtMillis,
                notes = combinedNotes,
                demoData = currentDebt.demoData,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING
            )
        } else null

        dao.applyPaymentAtomically(
            updatedDebt = updatedDebt.toEntity(overrideLedgerId = ledgerId),
            paymentTx = tx.toEntity(overrideLedgerId = ledgerId),
            paymentRecord = paymentRecord.toEntity(),
            settlementRecord = settlementRecord?.toEntity()
        )
        val excessTx = if (valid.excessOverpaymentMinor > 0L) {
            TransactionItem(
                id = newDocId("t"),
                userId = userId,
                ledgerType = currentDebt.ledgerType,
                personId = currentDebt.personId,
                debtId = currentDebt.id,
                type = TransactionType.OVERPAYMENT_EXCESS,
                amountMinor = valid.excessOverpaymentMinor,
                paymentMethod = paymentMethod,
                balanceAfterMinor = 0L,
                referenceCode = generateUniqueReferenceCode(),
                notes = "Confirmed overpayment excess from ref=${tx.referenceCode}" +
                    (combinedNotes?.let { " | $it" } ?: ""),
                occurredAtMillis = tx.occurredAtMillis,
                reversed = false,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING,
                ledgerId = ledgerId,
                currencyCode = currentDebt.currencyCode,
                currencyPrecision = currentDebt.currencyPrecision,
                idempotencyKey = "pay_excess_$txId",
                demoData = currentDebt.demoData
            ).also { dao.insertTransactionStrict(it.toEntity(overrideLedgerId = ledgerId)) }
        } else null

        logAudit(
            userId = userId,
            ledgerId = ledgerId,
            entityType = "PAYMENT",
            entityId = paymentRecord.id,
            action = if (valid.isFullSettlement) AuditAction.SETTLE else AuditAction.CREATE,
            summary = "Recorded ${paymentRecord.currencyCode} ${valid.appliedToDebtMinor} excess=${valid.excessOverpaymentMinor} on debt ${currentDebt.id}",
            demoData = currentDebt.demoData
        )

        if (syncService != null && !currentDebt.demoData && currentDebt.currencyCode == "SAR") {
            if (syncService.pushDebtProgressUpdate(updatedDebt).isSuccess) {
                dao.updateDebtSyncStatus(updatedDebt.id, SyncStatus.SYNCED.name)
            }
            if (syncService.pushTransactionCreate(tx).isSuccess) {
                dao.updateTransactionSyncStatus(tx.id, SyncStatus.SYNCED.name)
            }
        }
        return Result.success(
            PaymentExecutionResult(
                updatedDebt = updatedDebt,
                primaryTransaction = tx,
                paymentRecord = paymentRecord,
                settlementRecord = settlementRecord,
                excessOverpaymentTransaction = excessTx
            )
        )
    }

    override suspend fun recordSettlement(
        userId: String,
        debtId: String,
        kind: SettlementKind,
        settledAmountMinor: Long,
        waivedAmountMinor: Long,
        paymentMethod: PaymentMethod,
        settledAtMillis: Long,
        notes: String?
    ): Result<SettlementRecord> {
        val currentDebt = dao.getDebtById(userId, debtId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Debt not found"))
        if (settledAmountMinor < 0L || waivedAmountMinor < 0L || settledAmountMinor + waivedAmountMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Settlement amounts must be non-negative and sum > 0"))
        }
        if (settledAmountMinor + waivedAmountMinor > currentDebt.remainingMinor) {
            return Result.failure(IllegalArgumentException("Settlement exceeds remaining balance"))
        }

        val ledgerId = currentDebt.ledgerId ?: ensureLedgerAndCurrency(userId, currentDebt.ledgerType, currentDebt.currencyCode)
        val now = System.currentTimeMillis()
        val remainingAfter = currentDebt.remainingMinor - settledAmountMinor - waivedAmountMinor
        val newStatus = FinancialCalculator.computeDebtStatus(
            principalMinor = currentDebt.principalMinor,
            remainingMinor = remainingAfter,
            dueDateMillis = currentDebt.dueDateMillis,
            nowMillis = now
        )
        val updatedDebt = currentDebt.copy(
            remainingMinor = remainingAfter,
            status = newStatus,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId
        )
        val txId = newDocId("t")
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
        val settlementTx = TransactionItem(
            id = txId,
            userId = userId,
            ledgerType = currentDebt.ledgerType,
            personId = currentDebt.personId,
            debtId = currentDebt.id,
            type = TransactionType.SETTLEMENT,
            amountMinor = settledAmountMinor + waivedAmountMinor,
            paymentMethod = paymentMethod,
            balanceAfterMinor = remainingAfter,
            referenceCode = generateUniqueReferenceCode(),
            notes = cleanNotes ?: kind.name,
            occurredAtMillis = settledAtMillis.coerceAtLeast(1L),
            reversed = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId,
            currencyCode = currentDebt.currencyCode,
            currencyPrecision = currentDebt.currencyPrecision,
            idempotencyKey = "stl_tx_$txId",
            demoData = currentDebt.demoData
        )
        val paymentRecord = if (settledAmountMinor > 0L) {
            PaymentRecord(
                id = newDocId("pay"),
                userId = userId,
                ledgerId = ledgerId,
                debtId = currentDebt.id,
                personId = currentDebt.personId,
                transactionId = txId,
                currencyCode = currentDebt.currencyCode,
                currencyPrecision = currentDebt.currencyPrecision,
                amountMinor = settledAmountMinor,
                paymentMethod = paymentMethod,
                paidAtMillis = settlementTx.occurredAtMillis,
                notes = cleanNotes,
                reversed = false,
                demoData = currentDebt.demoData,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING
            )
        } else null
        val settlement = SettlementRecord(
            id = newDocId("stl"),
            userId = userId,
            ledgerId = ledgerId,
            debtId = currentDebt.id,
            personId = currentDebt.personId,
            transactionId = txId,
            currencyCode = currentDebt.currencyCode,
            currencyPrecision = currentDebt.currencyPrecision,
            kind = kind,
            settledAmountMinor = settledAmountMinor,
            waivedAmountMinor = waivedAmountMinor,
            settledAtMillis = settlementTx.occurredAtMillis,
            notes = cleanNotes,
            demoData = currentDebt.demoData,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING
        )

        dao.applySettlementAtomically(
            updatedDebt = updatedDebt.toEntity(overrideLedgerId = ledgerId),
            settlementTx = settlementTx.toEntity(overrideLedgerId = ledgerId),
            paymentRecord = paymentRecord?.toEntity(),
            settlementRecord = settlement.toEntity()
        )
        logAudit(
            userId = userId,
            ledgerId = ledgerId,
            entityType = "SETTLEMENT",
            entityId = settlement.id,
            action = AuditAction.SETTLE,
            summary = "${kind.name}: paid=$settledAmountMinor waived=$waivedAmountMinor (${currentDebt.currencyCode})",
            demoData = currentDebt.demoData
        )
        return Result.success(settlement)
    }

    override suspend fun reverseTransaction(
        userId: String,
        transactionId: String,
        reasonNote: String?
    ): Result<Unit> {
        val tx = dao.getTransactionById(userId, transactionId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Transaction not found"))
        if (tx.reversed || tx.type == TransactionType.REVERSAL) {
            return Result.failure(IllegalStateException("Transaction cannot be reversed"))
        }
        val debt = dao.getDebtById(userId, tx.debtId)?.toDomain()
            ?: return Result.failure(IllegalStateException("Linked debt not found"))

        val ledgerId = tx.ledgerId ?: ensureLedgerAndCurrency(userId, tx.ledgerType, tx.currencyCode)
        val now = System.currentTimeMillis()
        val outcome = FinancialCalculator.computeReversalOutcome(debt, tx, now)
        val updatedDebt = debt.copy(
            remainingMinor = outcome.newRemainingMinor,
            status = outcome.newStatus,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId
        )
        val markedOriginal = tx.copy(
            reversed = true,
            notes = reasonNote?.trim()?.takeIf { it.isNotEmpty() } ?: tx.notes,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId
        )
        val reversalId = newDocId("t")
        val reversalEntry = TransactionItem(
            id = reversalId,
            userId = userId,
            ledgerType = tx.ledgerType,
            personId = tx.personId,
            debtId = tx.debtId,
            type = TransactionType.REVERSAL,
            amountMinor = tx.amountMinor,
            paymentMethod = tx.paymentMethod,
            balanceAfterMinor = outcome.newRemainingMinor,
            referenceCode = generateUniqueReferenceCode(),
            notes = reasonNote?.trim()?.takeIf { it.isNotEmpty() } ?: "Reversal of #${tx.referenceCode}",
            occurredAtMillis = now,
            reversed = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING,
            ledgerId = ledgerId,
            currencyCode = tx.currencyCode,
            currencyPrecision = tx.currencyPrecision,
            idempotencyKey = "rev_${tx.id}",
            demoData = tx.demoData
        )

        dao.reverseTransactionAtomically(
            updatedDebt = updatedDebt.toEntity(overrideLedgerId = ledgerId),
            reversedOriginalTx = markedOriginal.toEntity(overrideLedgerId = ledgerId),
            reversalEntryTx = reversalEntry.toEntity(overrideLedgerId = ledgerId)
        )
        logAudit(
            userId = userId,
            ledgerId = ledgerId,
            entityType = "TRANSACTION",
            entityId = tx.id,
            action = AuditAction.REVERSE,
            summary = "Reversed ${tx.referenceCode} via ${reversalEntry.referenceCode}",
            demoData = tx.demoData
        )

        if (syncService != null && !tx.demoData) {
            if (syncService.pushDebtProgressUpdate(updatedDebt).isSuccess) {
                dao.updateDebtSyncStatus(updatedDebt.id, SyncStatus.SYNCED.name)
            }
            if (syncService.pushTransactionReverse(markedOriginal).isSuccess) {
                dao.updateTransactionSyncStatus(markedOriginal.id, SyncStatus.SYNCED.name)
            }
            if (syncService.pushTransactionCreate(reversalEntry).isSuccess) {
                dao.updateTransactionSyncStatus(reversalEntry.id, SyncStatus.SYNCED.name)
            }
        }
        return Result.success(Unit)
    }

    override suspend fun syncPending(userId: String): Result<Unit> {
        val remote = syncService ?: return Result.success(Unit)
        return try {
            val people = dao.getAllPeopleOnce(userId).map { it.toDomain() }
            for (person in people) {
                if (person.syncStatus != SyncStatus.SYNCED) {
                    if (remote.pushPerson(person).isSuccess) {
                        dao.updatePersonSyncStatus(person.id, SyncStatus.SYNCED.name)
                    }
                }
            }
            val debts = dao.getAllDebtsOnce(userId).map { it.toDomain() }
            for (debt in debts) {
                if (debt.syncStatus != SyncStatus.SYNCED) {
                    val pushOk = remote.pushDebtCreate(debt).isSuccess ||
                        remote.pushDebtProgressUpdate(debt).isSuccess
                    if (pushOk) {
                        dao.updateDebtSyncStatus(debt.id, SyncStatus.SYNCED.name)
                    }
                }
            }
            val txs = dao.getAllTransactionsOnce(userId).map { it.toDomain() }
            for (tx in txs) {
                if (tx.syncStatus != SyncStatus.SYNCED) {
                    val txOk = if (tx.reversed) {
                        remote.pushTransactionReverse(tx).isSuccess
                    } else {
                        remote.pushTransactionCreate(tx).isSuccess
                    }
                    if (txOk) {
                        dao.updateTransactionSyncStatus(tx.id, SyncStatus.SYNCED.name)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun mergeCloudSnapshot(
        userId: String,
        cloudPeople: List<PersonItem>,
        cloudDebts: List<DebtItem>,
        cloudTxs: List<TransactionItem>
    ) {
        ensureLedgerAndCurrency(userId, LedgerType.PERSONAL, "SAR")
        ensureLedgerAndCurrency(userId, LedgerType.BUSINESS, "SAR")

        val localPeople = dao.getAllPeopleOnce(userId).associateBy { it.id }
        val peopleToSave = cloudPeople.filter { remote ->
            val local = localPeople[remote.id]
            local == null || local.syncStatus == SyncStatus.SYNCED.name || remote.updatedAtMillis >= local.updatedAtMillis
        }.map { remote ->
            val ledgerId = LedgerIds.defaultLedgerId(userId, remote.ledgerType)
            val baseKey = CurrencyMath.normalizePersonIdentityKey(remote.name, remote.phone)
            val colliding = dao.findPersonByIdentityKey(ledgerId, baseKey)
            val safeKey = if (colliding != null && colliding.id != remote.id) {
                "$baseKey#${remote.id.take(8)}"
            } else {
                baseKey
            }
            remote.toEntity(overrideLedgerId = ledgerId, overrideIdentityKey = safeKey)
        }
        if (peopleToSave.isNotEmpty()) dao.upsertPeople(peopleToSave)

        val localDebts = dao.getAllDebtsOnce(userId).associateBy { it.id }
        val validPersonIds = (localPeople.keys + cloudPeople.map { it.id }).toSet()
        val debtsToSave = cloudDebts.filter { remote ->
            remote.personId in validPersonIds &&
                (localDebts[remote.id] == null ||
                    localDebts[remote.id]?.syncStatus == SyncStatus.SYNCED.name ||
                    remote.updatedAtMillis >= (localDebts[remote.id]?.updatedAtMillis ?: 0L))
        }.map { it.toEntity(overrideLedgerId = LedgerIds.defaultLedgerId(userId, it.ledgerType)) }
        if (debtsToSave.isNotEmpty()) dao.upsertDebts(debtsToSave)

        val localTxs = dao.getAllTransactionsOnce(userId).associateBy { it.id }
        val validDebtIds = (localDebts.keys + cloudDebts.map { it.id }).toSet()
        val txsToSave = cloudTxs.filter { remote ->
            remote.personId in validPersonIds &&
                remote.debtId in validDebtIds &&
                (localTxs[remote.id] == null ||
                    localTxs[remote.id]?.syncStatus == SyncStatus.SYNCED.name ||
                    remote.updatedAtMillis >= (localTxs[remote.id]?.updatedAtMillis ?: 0L))
        }.map { it.toEntity(overrideLedgerId = LedgerIds.defaultLedgerId(userId, it.ledgerType)) }
        if (txsToSave.isNotEmpty()) dao.upsertTransactions(txsToSave)
    }

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun generateUniqueReferenceCode(): String {
        val token = UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
        return "TX-$token"
    }
}
