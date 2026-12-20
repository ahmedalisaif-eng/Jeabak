package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.CoreReferenceRoomRepository
import com.example.data.repository.CreditLimitBlockedException
import com.example.data.repository.CreditLimitEvaluation
import com.example.data.repository.DuplicatePersonIdentityException
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PlanningRoomRepository
import com.example.data.sync.FirestoreSyncService
import com.example.data.sync.QueuedSyncEngine
import com.example.data.sync.SharedLedgerService
import com.example.domain.sync.CloudPrivacyPolicy
import com.example.domain.sync.SharedAuditEntry
import com.example.domain.sync.SharedLedgerMember
import com.example.domain.sync.SharedLedgerRole
import com.example.domain.sync.SharedLedgerSummary
import com.example.domain.sync.SyncConflictRecord
import com.example.domain.sync.SyncQueueItem
import com.example.domain.sync.SyncQueueStatus
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.CurrencyMismatchException
import com.example.domain.finance.DebtBalanceBreakdown
import com.example.domain.finance.DuplicateTransactionException
import com.example.domain.finance.FinancialCalculator
import com.example.domain.finance.FinancialDomainEngine
import com.example.domain.finance.FinancialValidationException
import com.example.domain.finance.MultiCurrencyBalanceSummary
import com.example.domain.finance.PaymentValidationError
import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CreditLimitRecord
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.DashboardSummary
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.ExpenseRecordItem
import com.example.domain.model.FinancialPlanRecord
import com.example.domain.model.FinancialPlanStatus
import com.example.domain.model.IncomeRecordItem
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.LedgerFilter
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PaymentPromiseRecord
import com.example.domain.model.PersonBalanceSummary
import com.example.domain.model.PersonItem
import com.example.domain.model.PromiseStatus
import com.example.domain.model.RelationshipType
import com.example.domain.model.ReminderRecord
import com.example.domain.model.ReminderRepeatRule
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.SavingsGoalRecord
import com.example.domain.model.SavingsGoalStatus
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import com.example.notifications.ReminderScheduler
import com.example.ui.components.DraftAttachment
import com.example.ui.i18n.ArabicJeebakPhase4Strings
import com.example.ui.i18n.ArabicJeebakPhase5Strings
import com.example.ui.i18n.EnglishJeebakPhase4Strings
import com.example.ui.i18n.EnglishJeebakPhase5Strings
import com.example.ui.i18n.ReportPeriod
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class PeopleFilterChip {
    ALL,
    RECEIVABLE,
    PAYABLE,
    NEAR_LIMIT,
    ARCHIVED
}

enum class DebtsFilterChip {
    ALL,
    RECEIVABLE,
    PAYABLE,
    OVERDUE,
    SETTLED
}

enum class TransactionsFilterChip {
    ALL,
    PAYMENTS,
    DEBTS,
    SETTLEMENTS,
    ADJUSTMENTS,
    OVERPAYMENTS,
    REVERSALS
}

enum class TransactionsDateFilter {
    ALL,
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS
}

enum class TransactionsSortOrder {
    NEWEST,
    OLDEST,
    HIGHEST_AMOUNT,
    LOWEST_AMOUNT
}

sealed interface SyncUiState {
    data object LocalOnly : SyncUiState
    data object Synced : SyncUiState
    data object Syncing : SyncUiState
    data class Pending(val pendingCount: Int, val note: String? = null) : SyncUiState
    data class Failed(val pendingCount: Int, val failedCount: Int, val errorMessage: String?) : SyncUiState
}

data class MonthlyFlowBar(
    val year: Int,
    val monthZeroIndexed: Int,
    val sampleTimestampMillis: Long,
    val receivableMinor: Long,
    val payableMinor: Long,
    val receivableHeightPercent: Int,
    val payableHeightPercent: Int
)

sealed interface UiFeedback {
    data class Success(val key: FeedbackKey) : UiFeedback
    data class Failure(val message: String) : UiFeedback
}

enum class FeedbackKey {
    PERSON_SAVED,
    PERSON_ARCHIVED,
    PERSON_RESTORED,
    DEBT_SAVED,
    DEBT_UPDATED,
    PAYMENT_SAVED,
    TRANSACTION_REVERSED,
    ATTACHMENT_SAVED,
    ATTACHMENT_DELETED,
    SYNC_COMPLETE,
    SCHEDULE_CREATED,
    INSTALLMENT_PAID,
    EARLY_REPAYMENT,
    SCHEDULE_RESCHEDULED,
    CREDIT_LIMIT_SAVED,
    PROMISE_SAVED,
    PROMISE_UPDATED,
    REMINDER_SCHEDULED,
    REMINDER_SNOOZED,
    REMINDER_CANCELLED,
    PLAN_SAVED,
    GOAL_SAVED,
    SHARED_LEDGER_CREATED,
    INVITE_SENT,
    MEMBER_REVOKED
}

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val syncService: FirestoreSyncService?,
    private val currentUserId: String,
    private val currentUserName: String,
    private val currentUserEmail: String?,
    private val initialLanguageTag: String,
    private val initialUsageMode: String,
    private val extendedRepository: ExtendedLedgerRoomRepository? = null,
    private val coreReferenceRepository: CoreReferenceRoomRepository? = null,
    private val reminderScheduler: ReminderScheduler? = null,
    private val onDeleteAttachmentFile: ((String) -> Unit)? = null,
    private val planningRepository: PlanningRoomRepository? = null,
    private val syncQueueEngine: QueuedSyncEngine? = null,
    private val sharedLedgerService: SharedLedgerService? = null,
    private val isLocalOnly: Boolean = currentUserId == CloudPrivacyPolicy.LOCAL_ONLY_USER_ID,
    private val onSyncCompletedAt: ((Long) -> Unit)? = null
) : ViewModel() {

    private val _cloudSyncEnabled = MutableStateFlow(!isLocalOnly)
    val syncQueueItems: StateFlow<List<SyncQueueItem>> =
        (syncQueueEngine?.observeActiveQueue(currentUserId) ?: kotlinx.coroutines.flow.flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncConflicts: StateFlow<List<SyncConflictRecord>> =
        (syncQueueEngine?.observeConflicts(currentUserId) ?: kotlinx.coroutines.flow.flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _sharedLedgers = MutableStateFlow<List<SharedLedgerSummary>>(emptyList())
    val sharedLedgers: StateFlow<List<SharedLedgerSummary>> = _sharedLedgers.asStateFlow()

    private val _selectedLedgerMembers = MutableStateFlow<List<SharedLedgerMember>>(emptyList())
    val selectedLedgerMembers: StateFlow<List<SharedLedgerMember>> = _selectedLedgerMembers.asStateFlow()

    private val _selectedLedgerAudit = MutableStateFlow<List<SharedAuditEntry>>(emptyList())
    val selectedLedgerAudit: StateFlow<List<SharedAuditEntry>> = _selectedLedgerAudit.asStateFlow()

    private val _languageTag = MutableStateFlow(initialLanguageTag)

    private val _ledgerFilter = MutableStateFlow(LedgerFilter.ALL)
    val ledgerFilter: StateFlow<LedgerFilter> = _ledgerFilter.asStateFlow()

    private val _peopleSearch = MutableStateFlow("")
    val peopleSearch: StateFlow<String> = _peopleSearch.asStateFlow()

    private val _peopleChip = MutableStateFlow(PeopleFilterChip.ALL)
    val peopleChip: StateFlow<PeopleFilterChip> = _peopleChip.asStateFlow()

    private val _debtsChip = MutableStateFlow(DebtsFilterChip.ALL)
    val debtsChip: StateFlow<DebtsFilterChip> = _debtsChip.asStateFlow()

    private val _txSearch = MutableStateFlow("")
    val txSearch: StateFlow<String> = _txSearch.asStateFlow()

    private val _txChip = MutableStateFlow(TransactionsFilterChip.ALL)
    val txChip: StateFlow<TransactionsFilterChip> = _txChip.asStateFlow()

    private val _txDateFilter = MutableStateFlow(TransactionsDateFilter.ALL)
    val txDateFilter: StateFlow<TransactionsDateFilter> = _txDateFilter.asStateFlow()

    private val _txPersonFilterId = MutableStateFlow<String?>(null)
    val txPersonFilterId: StateFlow<String?> = _txPersonFilterId.asStateFlow()

    private val _txCurrencyFilter = MutableStateFlow<String?>(null)
    val txCurrencyFilter: StateFlow<String?> = _txCurrencyFilter.asStateFlow()

    private val _txSortOrder = MutableStateFlow(TransactionsSortOrder.NEWEST)
    val txSortOrder: StateFlow<TransactionsSortOrder> = _txSortOrder.asStateFlow()

    private val _reportPeriod = MutableStateFlow(ReportPeriod.THIS_YEAR)
    val reportPeriod: StateFlow<ReportPeriod> = _reportPeriod.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    private val _lastSyncError = MutableStateFlow<String?>(null)

    private val _feedback = MutableSharedFlow<UiFeedback>(extraBufferCapacity = 8)
    val feedback: SharedFlow<UiFeedback> = _feedback.asSharedFlow()

    val currencies: StateFlow<List<CurrencyRecord>> = (
        coreReferenceRepository?.observeCurrencies(enabledOnly = true)
            ?: flowOf(CurrencyMath.defaultCurrencies().filter { it.enabled })
        ).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CurrencyMath.defaultCurrencies().filter { it.enabled }
    )

    val people: StateFlow<List<PersonItem>> = repository.observePeople(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val archivedPeople: StateFlow<List<PersonItem>> = repository.observeArchivedPeople(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allKnownPeople: StateFlow<List<PersonItem>> = combine(people, archivedPeople) { active, arch ->
        active + arch
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val debts: StateFlow<List<DebtItem>> = repository.observeDebts(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val transactions: StateFlow<List<TransactionItem>> = repository.observeTransactions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val attachments: StateFlow<List<AttachmentRecord>> = (
        extendedRepository?.observeAllAttachments(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val installmentSchedules: StateFlow<List<InstallmentScheduleRecord>> = (
        extendedRepository?.observeAllSchedules(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val installments: StateFlow<List<InstallmentRecord>> = (
        extendedRepository?.observeAllInstallments(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val creditLimits: StateFlow<List<CreditLimitRecord>> = (
        extendedRepository?.observeAllCreditLimits(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val creditLimitHistory: StateFlow<List<AuditLogRecord>> = (
        extendedRepository?.observeCreditLimitHistory(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val promises: StateFlow<List<PaymentPromiseRecord>> = (
        extendedRepository?.observeAllPromises(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<ReminderRecord>> = (
        extendedRepository?.observeAllReminders(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val financialPlans: StateFlow<List<FinancialPlanRecord>> = (
        planningRepository?.observeAllPlans(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savingsGoals: StateFlow<List<SavingsGoalRecord>> = (
        planningRepository?.observeAllSavingsGoals(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val incomeRecords: StateFlow<List<IncomeRecordItem>> = (
        planningRepository?.observeAllIncomeRecords(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val expenseRecords: StateFlow<List<ExpenseRecordItem>> = (
        planningRepository?.observeAllExpenseRecords(currentUserId) ?: flowOf(emptyList())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val creditLimitEvaluations: StateFlow<List<CreditLimitEvaluation>> = combine(
        creditLimits,
        debts
    ) { limits, allDebts ->
        limits.map { limit ->
            ExtendedLedgerRoomRepository.evaluateCreditLimit(
                limit = limit,
                debts = allDebts,
                personId = limit.personId,
                incomingReceivableMinor = 0L
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val scopedPeople: StateFlow<List<PersonItem>> = combine(people, _ledgerFilter) { list, filter ->
        when (filter) {
            LedgerFilter.ALL -> list
            LedgerFilter.PERSONAL -> list.filter { it.ledgerType == LedgerType.PERSONAL }
            LedgerFilter.BUSINESS -> list.filter { it.ledgerType == LedgerType.BUSINESS }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val scopedArchivedPeople: StateFlow<List<PersonItem>> = combine(archivedPeople, _ledgerFilter) { list, filter ->
        when (filter) {
            LedgerFilter.ALL -> list
            LedgerFilter.PERSONAL -> list.filter { it.ledgerType == LedgerType.PERSONAL }
            LedgerFilter.BUSINESS -> list.filter { it.ledgerType == LedgerType.BUSINESS }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val scopedDebts: StateFlow<List<DebtItem>> = combine(debts, _ledgerFilter) { list, filter ->
        when (filter) {
            LedgerFilter.ALL -> list
            LedgerFilter.PERSONAL -> list.filter { it.ledgerType == LedgerType.PERSONAL }
            LedgerFilter.BUSINESS -> list.filter { it.ledgerType == LedgerType.BUSINESS }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val scopedTransactions: StateFlow<List<TransactionItem>> = combine(transactions, _ledgerFilter) { list, filter ->
        when (filter) {
            LedgerFilter.ALL -> list
            LedgerFilter.PERSONAL -> list.filter { it.ledgerType == LedgerType.PERSONAL }
            LedgerFilter.BUSINESS -> list.filter { it.ledgerType == LedgerType.BUSINESS }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val personSummaries: StateFlow<List<PersonBalanceSummary>> = combine(scopedPeople, scopedDebts) { peopleList, debtList ->
        val now = System.currentTimeMillis()
        peopleList
            .filter { !it.archived }
            .map { FinancialCalculator.computePersonBalance(it, debtList, now) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val archivedPersonSummaries: StateFlow<List<PersonBalanceSummary>> = combine(scopedArchivedPeople, scopedDebts) { peopleList, debtList ->
        val now = System.currentTimeMillis()
        peopleList.map { FinancialCalculator.computePersonBalance(it, debtList, now) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dashboardSummary: StateFlow<DashboardSummary> = combine(
        scopedPeople,
        scopedDebts,
        scopedTransactions
    ) { peopleList, debtList, txList ->
        FinancialCalculator.computeDashboardSummary(
            people = peopleList,
            debts = debtList,
            transactions = txList,
            nowMillis = System.currentTimeMillis()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DashboardSummary(0L, 0L, 0L, 0, 0, 0, 0, 0, null, 0L, 0)
    )

    val multiCurrencyBalances: StateFlow<MultiCurrencyBalanceSummary> = combine(
        scopedDebts,
        scopedTransactions,
        currencies
    ) { debtList, txList, currencyList ->
        FinancialDomainEngine.computeMultiCurrencyBalances(
            debts = debtList,
            transactions = txList,
            currenciesByCode = currencyList.associateBy { it.code.uppercase() }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MultiCurrencyBalanceSummary(emptyMap())
    )

    val overdueDebts: StateFlow<List<DebtItem>> = scopedDebts.combine(_ledgerFilter) { list, _ ->
        val now = System.currentTimeMillis()
        list.filter { debt ->
            debt.remainingMinor > 0L && FinancialCalculator.computeDebtStatus(
                principalMinor = debt.principalMinor,
                remainingMinor = debt.remainingMinor,
                dueDateMillis = debt.dueDateMillis,
                nowMillis = now
            ) == DebtStatus.OVERDUE
        }.sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val upcomingDebts: StateFlow<List<DebtItem>> = scopedDebts.combine(_ledgerFilter) { list, _ ->
        val now = System.currentTimeMillis()
        val horizon = now + 14L * 86_400_000L
        list.filter { debt ->
            val due = debt.dueDateMillis
            debt.remainingMinor > 0L && due != null && due >= now && due <= horizon
        }.sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredPersonSummaries: StateFlow<List<PersonBalanceSummary>> = combine(
        personSummaries,
        archivedPersonSummaries,
        _peopleSearch,
        _peopleChip
    ) { active, archived, query, chip ->
        val normalizedQuery = query.trim().lowercase()
        val source = if (chip == PeopleFilterChip.ARCHIVED) archived else active
        source.filter { item ->
            val matchesQuery = normalizedQuery.isEmpty() ||
                item.person.name.lowercase().contains(normalizedQuery) ||
                (item.person.phone?.contains(normalizedQuery) == true)
            val matchesChip = when (chip) {
                PeopleFilterChip.ALL, PeopleFilterChip.ARCHIVED -> true
                PeopleFilterChip.RECEIVABLE -> item.receivableMinor > 0L
                PeopleFilterChip.PAYABLE -> item.payableMinor > 0L
                PeopleFilterChip.NEAR_LIMIT -> item.creditLimitStatus == CreditLimitStatus.WARNING ||
                    item.creditLimitStatus == CreditLimitStatus.CRITICAL ||
                    item.creditLimitStatus == CreditLimitStatus.REACHED
            }
            matchesQuery && matchesChip
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredDebts: StateFlow<List<DebtItem>> = combine(scopedDebts, _debtsChip) { debtList, chip ->
        val now = System.currentTimeMillis()
        debtList.filter { debt ->
            val effectiveStatus = FinancialCalculator.computeDebtStatus(
                principalMinor = debt.principalMinor,
                remainingMinor = debt.remainingMinor,
                dueDateMillis = debt.dueDateMillis,
                nowMillis = now
            )
            when (chip) {
                DebtsFilterChip.ALL -> debt.remainingMinor > 0L
                DebtsFilterChip.RECEIVABLE -> debt.direction == DebtDirection.RECEIVABLE && debt.remainingMinor > 0L
                DebtsFilterChip.PAYABLE -> debt.direction == DebtDirection.PAYABLE && debt.remainingMinor > 0L
                DebtsFilterChip.OVERDUE -> effectiveStatus == DebtStatus.OVERDUE
                DebtsFilterChip.SETTLED -> debt.remainingMinor <= 0L
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private data class TxFilterState(
        val search: String,
        val chip: TransactionsFilterChip,
        val dateFilter: TransactionsDateFilter,
        val personId: String?,
        val currencyCode: String?,
        val sortOrder: TransactionsSortOrder
    )

    private val txFilterState = combine(
        combine(_txSearch, _txChip, _txDateFilter) { s, c, d -> Triple(s, c, d) },
        combine(_txPersonFilterId, _txCurrencyFilter, _txSortOrder) { p, cur, sort -> Triple(p, cur, sort) }
    ) { first, second ->
        TxFilterState(
            search = first.first,
            chip = first.second,
            dateFilter = first.third,
            personId = second.first,
            currencyCode = second.second,
            sortOrder = second.third
        )
    }

    val filteredTransactions: StateFlow<List<TransactionItem>> = combine(
        scopedTransactions,
        allKnownPeople,
        txFilterState
    ) { txList, peopleList, f ->
        val peopleById = peopleList.associateBy { it.id }
        val normalizedQuery = f.search.trim().lowercase()
        val cutoffMillis = when (f.dateFilter) {
            TransactionsDateFilter.ALL -> null
            TransactionsDateFilter.TODAY -> startOfTodayMillis()
            TransactionsDateFilter.LAST_7_DAYS -> System.currentTimeMillis() - 7L * 86_400_000L
            TransactionsDateFilter.LAST_30_DAYS -> System.currentTimeMillis() - 30L * 86_400_000L
        }

        val filtered = txList.filter { tx ->
            val personName = peopleById[tx.personId]?.name.orEmpty().lowercase()
            val matchesQuery = normalizedQuery.isEmpty() ||
                tx.referenceCode.lowercase().contains(normalizedQuery) ||
                personName.contains(normalizedQuery) ||
                (tx.notes?.lowercase()?.contains(normalizedQuery) == true)
            val matchesChip = when (f.chip) {
                TransactionsFilterChip.ALL -> true
                TransactionsFilterChip.PAYMENTS ->
                    tx.type == TransactionType.PAYMENT_RECEIVED || tx.type == TransactionType.PAYMENT_MADE
                TransactionsFilterChip.DEBTS ->
                    tx.type == TransactionType.DEBT_CREATED || tx.type == TransactionType.DEBT_INCREASE
                TransactionsFilterChip.SETTLEMENTS -> tx.type == TransactionType.SETTLEMENT
                TransactionsFilterChip.ADJUSTMENTS ->
                    tx.type == TransactionType.ADJUSTMENT_INCREASE || tx.type == TransactionType.ADJUSTMENT_REDUCTION
                TransactionsFilterChip.OVERPAYMENTS -> tx.type == TransactionType.OVERPAYMENT_EXCESS
                TransactionsFilterChip.REVERSALS -> tx.type == TransactionType.REVERSAL || tx.reversed
            }
            val matchesDate = cutoffMillis == null || tx.occurredAtMillis >= cutoffMillis
            val matchesPerson = f.personId == null || tx.personId == f.personId
            val matchesCurrency = f.currencyCode == null || tx.currencyCode.equals(f.currencyCode, ignoreCase = true)
            matchesQuery && matchesChip && matchesDate && matchesPerson && matchesCurrency
        }

        when (f.sortOrder) {
            TransactionsSortOrder.NEWEST -> filtered.sortedWith(compareByDescending<TransactionItem> { it.occurredAtMillis }.thenByDescending { it.createdAtMillis })
            TransactionsSortOrder.OLDEST -> filtered.sortedWith(compareBy<TransactionItem> { it.occurredAtMillis }.thenBy { it.createdAtMillis })
            TransactionsSortOrder.HIGHEST_AMOUNT -> filtered.sortedByDescending { it.amountMinor }
            TransactionsSortOrder.LOWEST_AMOUNT -> filtered.sortedBy { it.amountMinor }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reportDashboardSummary: StateFlow<DashboardSummary> = combine(
        scopedPeople,
        scopedDebts,
        scopedTransactions,
        _reportPeriod
    ) { peopleList, debtList, txList, period ->
        val cutoff = periodCutoffMillis(period)
        val filteredDebts = if (cutoff == null) debtList else debtList.filter { it.createdAtMillis >= cutoff }
        val filteredTxs = if (cutoff == null) txList else txList.filter { it.occurredAtMillis >= cutoff }
        FinancialCalculator.computeDashboardSummary(
            people = peopleList,
            debts = filteredDebts,
            transactions = filteredTxs,
            nowMillis = System.currentTimeMillis()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DashboardSummary(0L, 0L, 0L, 0, 0, 0, 0, 0, null, 0L, 0)
    )

    val monthlyFlowBars: StateFlow<List<MonthlyFlowBar>> = combine(
        scopedDebts,
        _reportPeriod
    ) { debtList, period ->
        val cutoff = periodCutoffMillis(period)
        val inPeriod = if (cutoff == null) debtList else debtList.filter { it.createdAtMillis >= cutoff }
        if (inPeriod.isEmpty()) {
            emptyList()
        } else {
            val grouped = inPeriod.groupBy { debt ->
                val cal = Calendar.getInstance().apply { timeInMillis = debt.createdAtMillis }
                cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
            }
            val sortedKeys = grouped.keys
                .sortedWith(compareBy({ it.first }, { it.second }))
                .takeLast(4)

            val rawTotals = sortedKeys.map { key ->
                val bucket = grouped[key].orEmpty()
                val rec = bucket.filter { it.direction == DebtDirection.RECEIVABLE }.sumOf { it.principalMinor }
                val pay = bucket.filter { it.direction == DebtDirection.PAYABLE }.sumOf { it.principalMinor }
                val sample = bucket.first().createdAtMillis
                Triple(key, rec to pay, sample)
            }
            val maxAmount = rawTotals.maxOfOrNull { maxOf(it.second.first, it.second.second) }?.coerceAtLeast(1L) ?: 1L
            rawTotals.map { (key, amounts, sample) ->
                MonthlyFlowBar(
                    year = key.first,
                    monthZeroIndexed = key.second,
                    sampleTimestampMillis = sample,
                    receivableMinor = amounts.first,
                    payableMinor = amounts.second,
                    receivableHeightPercent = FinancialCalculator.computeUtilizationPercent(amounts.first, maxAmount)
                        .coerceIn(0, 100),
                    payableHeightPercent = FinancialCalculator.computeUtilizationPercent(amounts.second, maxAmount)
                        .coerceIn(0, 100)
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncUiState: StateFlow<SyncUiState> = combine(
        allKnownPeople,
        debts,
        transactions,
        _isSyncing,
        _lastSyncError
    ) { peopleList, debtList, txList, syncing, err ->
        if (isLocalOnly) {
            SyncUiState.LocalOnly
        } else {
            val pendingCount = peopleList.count { it.syncStatus != SyncStatus.SYNCED } +
                debtList.count { it.syncStatus != SyncStatus.SYNCED } +
                txList.count { it.syncStatus != SyncStatus.SYNCED }
            val failedCount = syncQueueItems.value.count { it.status == SyncQueueStatus.FAILED }
            when {
                syncing -> SyncUiState.Syncing
                failedCount > 0 -> SyncUiState.Failed(pendingCount, failedCount, err)
                pendingCount > 0 || err != null -> SyncUiState.Pending(pendingCount, err)
                else -> SyncUiState.Synced
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        if (isLocalOnly) SyncUiState.LocalOnly else SyncUiState.Synced
    )

    init {
        startCloudSyncSession()
    }

    fun updateLanguageTag(tag: String) {
        _languageTag.value = if (tag == "en") "en" else "ar"
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        _cloudSyncEnabled.value = enabled && !isLocalOnly
    }

    private fun startCloudSyncSession() {
        // Strictly no Firestore calls in local-only mode.
        if (isLocalOnly) return
        val remote = syncService ?: return
        viewModelScope.launch {
            if (!_cloudSyncEnabled.value) return@launch
            _isSyncing.value = true
            val profileRes = remote.upsertUserProfile(
                userId = currentUserId,
                displayName = currentUserName,
                email = currentUserEmail,
                languageTag = initialLanguageTag,
                usageMode = initialUsageMode,
                currencyCode = "SAR"
            )
            val engine = syncQueueEngine
            if (engine != null) {
                val report = engine.processQueueAndPull(currentUserId, _cloudSyncEnabled.value)
                _lastSyncError.value = report.lastError ?: profileRes.exceptionOrNull()?.localizedMessage
                if (report.failed == 0 && profileRes.isSuccess && !report.skippedOfflineOrSignedOut) {
                    onSyncCompletedAt?.invoke(System.currentTimeMillis())
                }
            } else {
                val pushRes = repository.syncPending(currentUserId)
                _lastSyncError.value = pushRes.exceptionOrNull()?.localizedMessage
                    ?: profileRes.exceptionOrNull()?.localizedMessage
            }
            _isSyncing.value = false
        }
    }

    fun setLedgerFilter(filter: LedgerFilter) {
        _ledgerFilter.value = filter
    }

    fun setPeopleSearch(query: String) {
        _peopleSearch.value = query
    }

    fun setPeopleChip(chip: PeopleFilterChip) {
        _peopleChip.value = chip
    }

    fun setDebtsChip(chip: DebtsFilterChip) {
        _debtsChip.value = chip
    }

    fun setTxSearch(query: String) {
        _txSearch.value = query
    }

    fun setTxChip(chip: TransactionsFilterChip) {
        _txChip.value = chip
    }

    fun setTxDateFilter(filter: TransactionsDateFilter) {
        _txDateFilter.value = filter
    }

    fun setTxPersonFilter(personId: String?) {
        _txPersonFilterId.value = personId
    }

    fun setTxCurrencyFilter(currencyCode: String?) {
        _txCurrencyFilter.value = currencyCode
    }

    fun setTxSortOrder(order: TransactionsSortOrder) {
        _txSortOrder.value = order
    }

    fun clearTransactionFilters() {
        _txSearch.value = ""
        _txChip.value = TransactionsFilterChip.ALL
        _txDateFilter.value = TransactionsDateFilter.ALL
        _txPersonFilterId.value = null
        _txCurrencyFilter.value = null
        _txSortOrder.value = TransactionsSortOrder.NEWEST
    }

    fun setReportPeriod(period: ReportPeriod) {
        _reportPeriod.value = period
    }

    fun computeDebtBreakdown(debt: DebtItem, debtTransactions: List<TransactionItem>): DebtBalanceBreakdown =
        FinancialDomainEngine.computeDebtBreakdown(debt, debtTransactions)

    fun savePerson(
        existingId: String? = null,
        name: String,
        phone: String?,
        relationshipType: RelationshipType,
        ledgerType: LedgerType,
        currencyCode: String? = null,
        creditLimitMinor: Long?,
        notes: String?,
        onError: (String) -> Unit = {},
        onSaved: (PersonItem) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.addOrUpdatePersonWithCurrency(
                userId = currentUserId,
                existingId = existingId,
                name = name,
                phone = phone,
                relationshipType = relationshipType,
                ledgerType = ledgerType,
                currencyCode = currencyCode,
                creditLimitMinor = creditLimitMinor,
                notes = notes
            )
            result.onSuccess { person ->
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PERSON_SAVED))
                onSaved(person)
            }.onFailure { err ->
                val msg = mapErrorMessage(err, defaultKind = ErrorDefault.SAVE_PERSON)
                onError(msg)
                _feedback.tryEmit(UiFeedback.Failure(msg))
            }
        }
    }

    fun archivePerson(personId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.setPersonArchived(currentUserId, personId, archived = true)
            res.onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PERSON_ARCHIVED))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.ARCHIVE)))
            }
        }
    }

    fun unarchivePerson(personId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.setPersonArchived(currentUserId, personId, archived = false)
            res.onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PERSON_RESTORED))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.ARCHIVE)))
            }
        }
    }

    fun evaluateCreditLimitForNewDebt(
        personId: String,
        currencyCode: String,
        incomingReceivableMinor: Long
    ): CreditLimitEvaluation? {
        val code = currencyCode.trim().uppercase()
        val limit = creditLimits.value.firstOrNull {
            it.personId == personId && it.currencyCode.equals(code, ignoreCase = true)
        } ?: return null
        return ExtendedLedgerRoomRepository.evaluateCreditLimit(
            limit = limit,
            debts = debts.value,
            personId = personId,
            incomingReceivableMinor = incomingReceivableMinor
        )
    }

    fun createDebt(
        personId: String,
        ledgerType: LedgerType,
        direction: DebtDirection,
        title: String,
        currencyCode: String? = null,
        principalMinor: Long,
        occurredAtMillis: Long = System.currentTimeMillis(),
        dueDateMillis: Long?,
        notes: String?,
        hasInstallments: Boolean,
        pendingAttachments: List<DraftAttachment> = emptyList(),
        creditOverrideReason: String? = null,
        onError: (String) -> Unit = {},
        onCreated: (DebtItem) -> Unit
    ) {
        viewModelScope.launch {
            val effectiveCurrency = (currencyCode ?: people.value.firstOrNull { it.id == personId }?.currencyCode ?: "SAR")
                .trim().uppercase()
            var overrideToLog: Pair<CreditLimitEvaluation, String>? = null
            if (direction == DebtDirection.RECEIVABLE && extendedRepository != null) {
                val limit = extendedRepository.getCreditLimitForPersonAndCurrency(
                    userId = currentUserId,
                    personId = personId,
                    currencyCode = effectiveCurrency
                )
                if (limit != null) {
                    val evaluation = ExtendedLedgerRoomRepository.evaluateCreditLimit(
                        limit = limit,
                        debts = debts.value,
                        personId = personId,
                        incomingReceivableMinor = principalMinor
                    )
                    if (evaluation.blockedByPolicy) {
                        val reason = creditOverrideReason?.trim().orEmpty()
                        if (reason.isEmpty()) {
                            val err = CreditLimitBlockedException(evaluation)
                            val msg = mapErrorMessage(err, ErrorDefault.SAVE_DEBT)
                            onError(msg)
                            _feedback.tryEmit(UiFeedback.Failure(msg))
                            return@launch
                        } else {
                            overrideToLog = evaluation to reason
                        }
                    } else if (evaluation.exceedsLimit && !creditOverrideReason.isNullOrBlank()) {
                        overrideToLog = evaluation to creditOverrideReason.trim()
                    }
                }
            }

            val result = repository.createDebtWithDetails(
                userId = currentUserId,
                personId = personId,
                ledgerType = ledgerType,
                direction = direction,
                title = title,
                currencyCode = currencyCode,
                principalMinor = principalMinor,
                occurredAtMillis = occurredAtMillis,
                dueDateMillis = dueDateMillis,
                notes = notes,
                hasInstallments = hasInstallments
            )
            result.onSuccess { debt ->
                if (overrideToLog != null && extendedRepository != null && !debt.ledgerId.isNullOrBlank()) {
                    val (eval, reason) = overrideToLog
                    extendedRepository.logCreditLimitOverride(
                        userId = currentUserId,
                        ledgerId = debt.ledgerId,
                        creditLimitId = eval.limit.id,
                        currencyCode = eval.limit.currencyCode,
                        amountMinor = principalMinor,
                        reason = reason
                    )
                }
                if (pendingAttachments.isNotEmpty() && extendedRepository != null && !debt.ledgerId.isNullOrBlank()) {
                    pendingAttachments.forEach { draft ->
                        extendedRepository.addAttachment(
                            userId = currentUserId,
                            ledgerId = debt.ledgerId,
                            ownerType = AttachmentOwnerType.DEBT,
                            ownerId = debt.id,
                            fileName = draft.fileName,
                            mimeType = draft.mimeType,
                            localUri = draft.uriString,
                            sizeBytes = draft.sizeBytes,
                            checksumSha256 = draft.checksumSha256
                        )
                    }
                }
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.DEBT_SAVED))
                onCreated(debt)
            }.onFailure { err ->
                val msg = mapErrorMessage(err, ErrorDefault.SAVE_DEBT)
                onError(msg)
                _feedback.tryEmit(UiFeedback.Failure(msg))
            }
        }
    }

    fun updateDebtAllowedFields(
        debtId: String,
        title: String,
        dueDateMillis: Long?,
        notes: String?,
        onUpdated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.updateDebtAllowedFields(
                userId = currentUserId,
                debtId = debtId,
                title = title,
                dueDateMillis = dueDateMillis,
                notes = notes
            )
            result.onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.DEBT_UPDATED))
                onUpdated()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.UPDATE_DEBT)))
            }
        }
    }

    fun recordPayment(
        debtId: String,
        paymentMinor: Long,
        paymentMethod: PaymentMethod,
        occurredAtMillis: Long,
        referenceNote: String? = null,
        notes: String?,
        allowOverpayment: Boolean = false,
        overpaymentConfirmed: Boolean = false,
        pendingAttachments: List<DraftAttachment> = emptyList(),
        onError: (String) -> Unit = {},
        onRecorded: (TransactionItem) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.recordPaymentExtended(
                userId = currentUserId,
                debtId = debtId,
                paymentMinor = paymentMinor,
                paymentMethod = paymentMethod,
                occurredAtMillis = occurredAtMillis,
                referenceNote = referenceNote,
                notes = notes,
                allowOverpayment = allowOverpayment,
                overpaymentConfirmed = overpaymentConfirmed
            )
            result.onSuccess { exec ->
                val tx = exec.primaryTransaction
                if (pendingAttachments.isNotEmpty() && extendedRepository != null && !tx.ledgerId.isNullOrBlank()) {
                    pendingAttachments.forEach { draft ->
                        extendedRepository.addAttachment(
                            userId = currentUserId,
                            ledgerId = tx.ledgerId,
                            ownerType = AttachmentOwnerType.TRANSACTION,
                            ownerId = tx.id,
                            fileName = draft.fileName,
                            mimeType = draft.mimeType,
                            localUri = draft.uriString,
                            sizeBytes = draft.sizeBytes,
                            checksumSha256 = draft.checksumSha256
                        )
                    }
                }
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PAYMENT_SAVED))
                onRecorded(tx)
            }.onFailure { err ->
                val msg = mapErrorMessage(err, ErrorDefault.SAVE_PAYMENT)
                onError(msg)
                _feedback.tryEmit(UiFeedback.Failure(msg))
            }
        }
    }

    fun addAttachment(
        ledgerId: String,
        ownerType: AttachmentOwnerType,
        ownerId: String,
        draft: DraftAttachment
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            val res = ext.addAttachment(
                userId = currentUserId,
                ledgerId = ledgerId,
                ownerType = ownerType,
                ownerId = ownerId,
                fileName = draft.fileName,
                mimeType = draft.mimeType,
                localUri = draft.uriString,
                sizeBytes = draft.sizeBytes,
                checksumSha256 = draft.checksumSha256
            )
            res.onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.ATTACHMENT_SAVED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.ATTACHMENT)))
            }
        }
    }

    fun deleteAttachment(attachmentId: String) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            val res = ext.deleteAttachmentReturningUri(currentUserId, attachmentId)
            res.onSuccess { uri ->
                if (!uri.isNullOrBlank()) onDeleteAttachmentFile?.invoke(uri)
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.ATTACHMENT_DELETED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.ATTACHMENT)))
            }
        }
    }

    // --- Phase 5: Installments ---
    fun createFixedInstallmentSchedule(
        debtId: String,
        installmentCount: Int,
        frequency: InstallmentFrequency,
        startDateMillis: Long,
        customIntervalDays: Int = 30,
        notes: String? = null,
        onError: (String) -> Unit = {},
        onCreated: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            ext.createScheduleWithInstallments(
                userId = currentUserId,
                debtId = debtId,
                installmentCount = installmentCount,
                frequency = frequency,
                startDateMillis = startDateMillis,
                customIntervalDays = customIntervalDays,
                notes = notes
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.SCHEDULE_CREATED))
                onCreated()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.SAVE_DEBT)
                onError(msg)
                _feedback.tryEmit(UiFeedback.Failure(msg))
            }
        }
    }

    fun createCustomInstallmentSchedule(
        debtId: String,
        customItems: List<Pair<Long, Long>>,
        frequency: InstallmentFrequency = InstallmentFrequency.CUSTOM,
        notes: String? = null,
        onError: (String) -> Unit = {},
        onCreated: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            ext.createCustomScheduleWithInstallments(
                userId = currentUserId,
                debtId = debtId,
                customItems = customItems,
                frequency = frequency,
                notes = notes
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.SCHEDULE_CREATED))
                onCreated()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.SAVE_DEBT)
                onError(msg)
                _feedback.tryEmit(UiFeedback.Failure(msg))
            }
        }
    }

    fun payInstallment(
        installment: InstallmentRecord,
        paymentMinor: Long,
        paymentMethod: PaymentMethod = PaymentMethod.BANK_TRANSFER,
        notes: String? = null,
        onDone: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val payRes = repository.recordPaymentExtended(
                userId = currentUserId,
                debtId = installment.debtId,
                paymentMinor = paymentMinor,
                paymentMethod = paymentMethod,
                occurredAtMillis = now,
                referenceNote = "INS-${installment.installmentNumber}",
                notes = notes ?: "Installment #${installment.installmentNumber}",
                allowOverpayment = false,
                overpaymentConfirmed = false
            )
            payRes.onSuccess { exec ->
                ext.markInstallmentPaid(
                    userId = currentUserId,
                    installmentId = installment.id,
                    paymentId = exec.primaryTransaction.id,
                    paidAmountMinor = paymentMinor,
                    paidAtMillis = now
                )
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.INSTALLMENT_PAID))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.SAVE_PAYMENT)))
            }
        }
    }

    fun earlyRepayInstallmentSchedule(
        schedule: InstallmentScheduleRecord,
        paymentMethod: PaymentMethod = PaymentMethod.BANK_TRANSFER,
        onDone: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        val debt = debts.value.firstOrNull { it.id == schedule.debtId } ?: return
        if (debt.remainingMinor <= 0L) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val payRes = repository.recordPaymentExtended(
                userId = currentUserId,
                debtId = debt.id,
                paymentMinor = debt.remainingMinor,
                paymentMethod = paymentMethod,
                occurredAtMillis = now,
                referenceNote = "EARLY-${schedule.id.takeLast(6).uppercase()}",
                notes = "Early repayment of installment schedule",
                allowOverpayment = false,
                overpaymentConfirmed = false
            )
            payRes.onSuccess { exec ->
                ext.recordEarlyRepayment(
                    userId = currentUserId,
                    scheduleId = schedule.id,
                    paidAtMillis = now,
                    paymentId = exec.primaryTransaction.id
                )
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.EARLY_REPAYMENT))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.SAVE_PAYMENT)))
            }
        }
    }

    fun rescheduleInstallments(
        scheduleId: String,
        newCount: Int,
        newStartDateMillis: Long,
        newFrequency: InstallmentFrequency,
        customIntervalDays: Int = 30,
        notes: String? = null,
        onDone: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            ext.rescheduleRemainingInstallments(
                userId = currentUserId,
                scheduleId = scheduleId,
                newCount = newCount,
                newStartDateMillis = newStartDateMillis,
                newFrequency = newFrequency,
                customIntervalDays = customIntervalDays,
                notes = notes
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.SCHEDULE_RESCHEDULED))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.UPDATE_DEBT)))
            }
        }
    }

    // --- Phase 5: Credit Limits ---
    fun upsertCreditLimit(
        personId: String,
        currencyCode: String,
        limitMinor: Long,
        warningThresholdPercent: Int,
        criticalThresholdPercent: Int,
        blockOnExceed: Boolean,
        notes: String? = null,
        onDone: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        val person = allKnownPeople.value.firstOrNull { it.id == personId } ?: return
        val ledgerId = person.ledgerId ?: return
        viewModelScope.launch {
            ext.upsertCreditLimitExtended(
                userId = currentUserId,
                ledgerId = ledgerId,
                personId = personId,
                currencyCode = currencyCode,
                limitMinor = limitMinor,
                warningThresholdPercent = warningThresholdPercent,
                criticalThresholdPercent = criticalThresholdPercent,
                blockOnExceed = blockOnExceed,
                notes = notes
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.CREDIT_LIMIT_SAVED))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.SAVE_PERSON)))
            }
        }
    }

    // --- Phase 5: Payment Promises & Reminders ---
    fun createPromise(
        personId: String,
        debtId: String?,
        currencyCode: String,
        promisedAmountMinor: Long,
        promisedDateMillis: Long,
        notes: String?,
        alsoScheduleReminder: Boolean,
        reminderTitle: String,
        onDone: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        val person = allKnownPeople.value.firstOrNull { it.id == personId } ?: return
        val ledgerId = person.ledgerId ?: return
        viewModelScope.launch {
            ext.createPromise(
                userId = currentUserId,
                ledgerId = ledgerId,
                personId = personId,
                debtId = debtId,
                currencyCode = currencyCode,
                promisedAmountMinor = promisedAmountMinor,
                promisedDateMillis = promisedDateMillis,
                notes = notes
            ).onSuccess { promise ->
                if (alsoScheduleReminder) {
                    val remRes = ext.scheduleReminderExtended(
                        userId = currentUserId,
                        ledgerId = ledgerId,
                        targetType = ReminderTargetType.PAYMENT_PROMISE,
                        targetId = promise.id,
                        title = reminderTitle,
                        message = notes,
                        scheduledAtMillis = promisedDateMillis,
                        repeatRule = ReminderRepeatRule.NONE
                    )
                    remRes.getOrNull()?.let { rem ->
                        val workId = reminderScheduler?.schedule(rem)
                        if (workId != null) {
                            ext.updateReminderWorkRequestId(currentUserId, rem.id, workId)
                        }
                    }
                }
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PROMISE_SAVED))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.SAVE_DEBT)))
            }
        }
    }

    fun updatePromiseStatus(
        promiseId: String,
        status: PromiseStatus,
        newPromisedDateMillis: Long? = null
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            ext.updatePromiseStatus(
                userId = currentUserId,
                promiseId = promiseId,
                status = status,
                newPromisedDateMillis = newPromisedDateMillis
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PROMISE_UPDATED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.UPDATE_DEBT)))
            }
        }
    }

    fun scheduleReminder(
        ledgerId: String,
        targetType: ReminderTargetType,
        targetId: String,
        title: String,
        message: String?,
        scheduledAtMillis: Long,
        repeatRule: ReminderRepeatRule,
        onDone: () -> Unit = {}
    ) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            ext.scheduleReminderExtended(
                userId = currentUserId,
                ledgerId = ledgerId,
                targetType = targetType,
                targetId = targetId,
                title = title,
                message = message,
                scheduledAtMillis = scheduledAtMillis,
                repeatRule = repeatRule
            ).onSuccess { rem ->
                val workId = reminderScheduler?.schedule(rem)
                if (workId != null) {
                    ext.updateReminderWorkRequestId(currentUserId, rem.id, workId)
                }
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.REMINDER_SCHEDULED))
                onDone()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.SAVE_DEBT)))
            }
        }
    }

    fun snoozeReminder(reminder: ReminderRecord, snoozeUntilMillis: Long) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            val newWorkId = reminderScheduler?.snooze(
                reminderId = reminder.id,
                userId = reminder.userId,
                title = reminder.title,
                message = reminder.message,
                snoozeUntilMillis = snoozeUntilMillis
            )
            ext.snoozeReminder(
                userId = currentUserId,
                reminderId = reminder.id,
                snoozeUntilMillis = snoozeUntilMillis,
                newWorkRequestId = newWorkId
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.REMINDER_SNOOZED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.UPDATE_DEBT)))
            }
        }
    }

    fun cancelReminder(reminder: ReminderRecord) {
        val ext = extendedRepository ?: return
        viewModelScope.launch {
            reminderScheduler?.cancel(reminder.id, reminder.workRequestId)
            ext.cancelReminder(currentUserId, reminder.id).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.REMINDER_CANCELLED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.localizedMessage ?: mapErrorMessage(err, ErrorDefault.UPDATE_DEBT)))
            }
        }
    }

    fun notifyMessage(message: String) {
        _feedback.tryEmit(UiFeedback.Failure(message))
    }

    fun reverseTransaction(
        transactionId: String,
        reasonNote: String? = null,
        onReversed: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.reverseTransaction(
                userId = currentUserId,
                transactionId = transactionId,
                reasonNote = reasonNote
            )
            result.onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.TRANSACTION_REVERSED))
                onReversed()
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(err, ErrorDefault.REVERSE)))
            }
        }
    }

    fun syncNow() {
        if (isLocalOnly) return
        if (!_cloudSyncEnabled.value) {
            val msg = if (_languageTag.value == "ar") {
                "المزامنة السحابية معطلة. فعّلها من إعدادات السحابة للمتابعة."
            } else {
                "Cloud sync is disabled. Enable it in Cloud Sync settings to sync."
            }
            _feedback.tryEmit(UiFeedback.Failure(msg))
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            val engine = syncQueueEngine
            if (engine != null) {
                val report = engine.processQueueAndPull(currentUserId, _cloudSyncEnabled.value)
                _lastSyncError.value = report.lastError
                _isSyncing.value = false
                if (report.failed == 0 && !report.skippedOfflineOrSignedOut) {
                    onSyncCompletedAt?.invoke(System.currentTimeMillis())
                    _feedback.tryEmit(UiFeedback.Success(FeedbackKey.SYNC_COMPLETE))
                } else if (report.lastError != null) {
                    _feedback.tryEmit(UiFeedback.Failure(report.lastError))
                }
            } else {
                val res = repository.syncPending(currentUserId)
                _lastSyncError.value = res.exceptionOrNull()?.localizedMessage
                _isSyncing.value = false
                if (res.isSuccess) {
                    onSyncCompletedAt?.invoke(System.currentTimeMillis())
                    _feedback.tryEmit(UiFeedback.Success(FeedbackKey.SYNC_COMPLETE))
                } else {
                    _feedback.tryEmit(UiFeedback.Failure(mapErrorMessage(res.exceptionOrNull(), ErrorDefault.SYNC)))
                }
            }
        }
    }

    fun retryFailedSync() {
        if (isLocalOnly) return
        viewModelScope.launch {
            syncQueueEngine?.retryFailedItems(currentUserId)
            syncNow()
        }
    }

    fun loadSharedLedgers() {
        if (isLocalOnly) return
        val svc = sharedLedgerService ?: return
        viewModelScope.launch {
            svc.fetchMySharedLedgers().onSuccess { _sharedLedgers.value = it }
                .onFailure { _feedback.tryEmit(UiFeedback.Failure(it.localizedMessage ?: "Failed to load shared ledgers")) }
        }
    }

    fun createSharedLedger(name: String, currencyCode: String) {
        if (isLocalOnly) return
        val svc = sharedLedgerService ?: return
        viewModelScope.launch {
            svc.createSharedLedger(name, currencyCode)
                .onSuccess { created ->
                    _sharedLedgers.value = _sharedLedgers.value + created
                    _feedback.tryEmit(UiFeedback.Success(FeedbackKey.SHARED_LEDGER_CREATED))
                }
                .onFailure { _feedback.tryEmit(UiFeedback.Failure(it.localizedMessage ?: "Failed to create shared ledger")) }
        }
    }

    fun loadSharedLedgerDetails(ledger: SharedLedgerSummary) {
        if (isLocalOnly) return
        val svc = sharedLedgerService ?: return
        viewModelScope.launch {
            svc.fetchMembers(ledger.id).onSuccess { list ->
                _selectedLedgerMembers.value = _selectedLedgerMembers.value.filterNot { it.ledgerId == ledger.id } + list
            }
            svc.fetchAuditLogs(ledger.id).onSuccess { logs ->
                _selectedLedgerAudit.value = _selectedLedgerAudit.value.filterNot { it.ledgerId == ledger.id } + logs
            }
        }
    }

    fun inviteSharedMember(ledgerId: String, ownerUserId: String, email: String, role: SharedLedgerRole) {
        if (isLocalOnly) return
        val svc = sharedLedgerService ?: return
        viewModelScope.launch {
            svc.inviteMember(ledgerId, ownerUserId, email, role)
                .onSuccess {
                    _feedback.tryEmit(UiFeedback.Success(FeedbackKey.INVITE_SENT))
                    _sharedLedgers.value.firstOrNull { it.id == ledgerId }?.let { loadSharedLedgerDetails(it) }
                }
                .onFailure { _feedback.tryEmit(UiFeedback.Failure(it.localizedMessage ?: "Failed to invite member")) }
        }
    }

    fun revokeSharedMember(ledgerId: String, memberUid: String) {
        if (isLocalOnly) return
        val svc = sharedLedgerService ?: return
        viewModelScope.launch {
            svc.revokeMember(ledgerId, memberUid)
                .onSuccess {
                    _feedback.tryEmit(UiFeedback.Success(FeedbackKey.MEMBER_REVOKED))
                    loadSharedLedgers()
                    _sharedLedgers.value.firstOrNull { it.id == ledgerId }?.let { loadSharedLedgerDetails(it) }
                }
                .onFailure { _feedback.tryEmit(UiFeedback.Failure(it.localizedMessage ?: "Failed to revoke member")) }
        }
    }

    private enum class ErrorDefault {
        SAVE_PERSON, SAVE_DEBT, UPDATE_DEBT, SAVE_PAYMENT, REVERSE, ATTACHMENT, ARCHIVE, SYNC
    }

    private fun mapErrorMessage(error: Throwable?, defaultKind: ErrorDefault): String {
        val p4 = if (_languageTag.value == "ar") ArabicJeebakPhase4Strings else EnglishJeebakPhase4Strings
        val p5 = if (_languageTag.value == "ar") ArabicJeebakPhase5Strings else EnglishJeebakPhase5Strings
        return when (error) {
            is CreditLimitBlockedException -> p5.creditBlockedError(
                error.evaluation.limit.currencyCode,
                CurrencyMath.formatMinorUnits(
                    minorUnits = error.evaluation.limit.limitMinor,
                    minorUnitDigits = error.evaluation.limit.currencyPrecision,
                    currencyLabel = ""
                ).trim()
            )
            is DuplicatePersonIdentityException -> p4.errDuplicatePerson(error.existingPersonName)
            is DuplicateTransactionException -> p4.errDuplicateTx
            is CurrencyMismatchException -> p4.errCurrencyMismatch(error.expectedCurrency, error.actualCurrency)
            is FinancialValidationException -> when (error.error) {
                PaymentValidationError.NEGATIVE_AMOUNT -> p4.errNegativeAmount
                PaymentValidationError.UNJUSTIFIED_ZERO_AMOUNT -> p4.errZeroAmount
                PaymentValidationError.EXCEEDS_OUTSTANDING_WITHOUT_CONFIRMATION -> p4.errOverpaymentUnconfirmed
                PaymentValidationError.DEBT_ALREADY_SETTLED -> p4.errDebtAlreadySettled
                PaymentValidationError.DUPLICATE_SUBMISSION -> p4.errDuplicateTx
                PaymentValidationError.INVALID_CURRENCY -> p4.errInvalidCurrency
                PaymentValidationError.CURRENCY_MISMATCH -> p4.errCurrencyMismatch("?", "?")
                PaymentValidationError.INVALID_DATE -> p4.errInvalidDate
                PaymentValidationError.FUTURE_DATE_OUT_OF_RANGE -> p4.errFutureDate
                PaymentValidationError.PREDATES_DEBT_CREATION -> p4.errPredatesDebt
                PaymentValidationError.MISSING_REASON -> p4.errMissingReason
            }
            else -> when {
                error?.message?.contains("Person not found", ignoreCase = true) == true -> p4.errPersonNotFound
                error?.message?.contains("Debt not found", ignoreCase = true) == true -> p4.errDebtNotFound
                defaultKind == ErrorDefault.SAVE_PERSON -> p4.errSavePersonFailed
                defaultKind == ErrorDefault.SAVE_DEBT -> p4.errSaveDebtFailed
                defaultKind == ErrorDefault.UPDATE_DEBT -> p4.errUpdateDebtFailed
                defaultKind == ErrorDefault.SAVE_PAYMENT -> p4.errSavePaymentFailed
                defaultKind == ErrorDefault.REVERSE -> p4.errReverseFailed
                defaultKind == ErrorDefault.ATTACHMENT -> p4.errAttachmentFailed
                defaultKind == ErrorDefault.ARCHIVE -> p4.errArchiveFailed
                else -> p4.errSyncPausedOffline
            }
        }
    }

    fun saveFinancialPlan(
        name: String,
        currencyCode: String,
        periodStartMillis: Long,
        periodEndMillis: Long,
        plannedIncomeMinor: Long,
        emergencyReserveMinor: Long,
        notes: String? = null
    ) {
        val repo = planningRepository ?: return
        viewModelScope.launch {
            val ledgerId = resolvePlanningLedgerId(repo) ?: return@launch
            repo.createPlan(
                userId = currentUserId,
                ledgerId = ledgerId,
                name = name,
                currencyCode = currencyCode,
                periodStartMillis = periodStartMillis,
                periodEndMillis = periodEndMillis,
                plannedIncomeMinor = plannedIncomeMinor,
                emergencyReserveMinor = emergencyReserveMinor,
                status = FinancialPlanStatus.ACTIVE,
                notes = notes
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.PLAN_SAVED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.message ?: "Plan save failed"))
            }
        }
    }

    fun upsertSavingsGoal(
        existingId: String? = null,
        name: String,
        currencyCode: String,
        targetAmountMinor: Long,
        savedAmountMinor: Long,
        targetDateMillis: Long? = null,
        notes: String? = null
    ) {
        val repo = planningRepository ?: return
        viewModelScope.launch {
            val ledgerId = resolvePlanningLedgerId(repo) ?: return@launch
            val status = if (savedAmountMinor >= targetAmountMinor) SavingsGoalStatus.COMPLETED else SavingsGoalStatus.ACTIVE
            repo.upsertSavingsGoal(
                userId = currentUserId,
                existingId = existingId,
                ledgerId = ledgerId,
                name = name,
                currencyCode = currencyCode,
                targetAmountMinor = targetAmountMinor,
                savedAmountMinor = savedAmountMinor,
                targetDateMillis = targetDateMillis,
                status = status,
                notes = notes
            ).onSuccess {
                _feedback.tryEmit(UiFeedback.Success(FeedbackKey.GOAL_SAVED))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback.Failure(err.message ?: "Goal save failed"))
            }
        }
    }

    fun deleteSavingsGoal(goalId: String) {
        val repo = planningRepository ?: return
        viewModelScope.launch {
            repo.deleteSavingsGoal(currentUserId, goalId)
        }
    }

    private suspend fun resolvePlanningLedgerId(repo: PlanningRoomRepository): String? {
        return people.value.firstOrNull { !it.ledgerId.isNullOrBlank() }?.ledgerId
            ?: repo.resolvePrimaryLedgerId(currentUserId)
    }

    private fun startOfTodayMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun periodCutoffMillis(period: ReportPeriod): Long? {
        val cal = Calendar.getInstance()
        return when (period) {
            ReportPeriod.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            ReportPeriod.LAST_THREE_MONTHS -> {
                cal.add(Calendar.MONTH, -3)
                cal.timeInMillis
            }
            ReportPeriod.THIS_YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            ReportPeriod.ALL_TIME -> null
        }
    }

    fun viewModelScopeRefreshWidgets(context: android.content.Context, userId: String) {
        viewModelScope.launch {
            com.example.widgets.WidgetSnapshotUpdater.refreshAll(context.applicationContext, userId)
        }
    }
}
