package com.example.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.finance.FinancialLedgerService
import com.example.data.repository.CoreReferenceRoomRepository
import com.example.data.repository.ExtendedLedgerRoomRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PlanningRoomRepository
import com.example.data.storage.SafeAttachmentStorage
import com.example.data.sync.FirestoreCloudSyncTransport
import com.example.data.sync.FirestoreSyncService
import com.example.data.sync.QueuedSyncEngine
import com.example.data.backup.JeebakBackupManager
import com.example.data.sync.SharedLedgerService
import com.example.domain.model.AttachmentOwnerType
import com.example.domain.model.LedgerType
import com.example.domain.model.ThemeMode
import com.example.domain.model.UsageMode
import com.example.domain.security.PinSecurityPolicy
import com.example.domain.sync.CloudPrivacyPolicy
import com.example.notifications.ReminderScheduler
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricAvailability
import com.example.security.GoogleAuthManager
import com.example.security.SecureStorageManager
import com.example.security.findActivity
import com.example.widgets.WidgetDeepLinks
import com.example.widgets.WidgetSnapshotStore
import com.example.widgets.WidgetSnapshotUpdater
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.components.BottomNavTab
import com.example.ui.components.JeebakBottomNavBar
import com.example.ui.i18n.ArabicJeebakStrings
import com.example.ui.i18n.EnglishJeebakStrings
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.LocalJeebakStrings
import com.example.ui.i18n.p4
import com.example.ui.i18n.p5
import com.example.ui.i18n.p7
import com.example.ui.i18n.p8
import com.example.ui.i18n.p9
import com.example.ui.screens.AddDebtScreen
import com.example.ui.screens.AddEditPersonScreen
import com.example.ui.screens.AppLockOverlayScreen
import com.example.ui.screens.BrandSystemShowcaseScreen
import com.example.ui.screens.CloudSyncAndSharingScreen
import com.example.ui.screens.CreditLimitsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SecurityBackupWidgetsScreen
import com.example.ui.screens.DebtDetailsScreen
import com.example.ui.screens.DebtsOverviewScreen
import com.example.ui.screens.FinancialPlanningScreen
import com.example.ui.screens.InstallmentScheduleScreen
import com.example.ui.screens.PdfStatementPreviewScreen
import com.example.ui.screens.PeopleListScreen
import com.example.ui.screens.PersonProfileScreen
import com.example.ui.screens.RecordPaymentScreen
import com.example.ui.screens.RemindersPromisesScreen
import com.example.ui.screens.ReportsOverviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionDetailsScreen
import com.example.ui.screens.TransactionsListScreen
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.AppPreferencesViewModel
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.FeedbackKey
import com.example.ui.viewmodel.LedgerViewModel
import com.example.ui.viewmodel.UiFeedback
import com.google.firebase.auth.FirebaseUser

private object JeebakRoutes {
    const val DASHBOARD = "dashboard"
    const val PEOPLE = "people"
    const val TRANSACTIONS = "transactions"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val DEBTS = "debts"
    const val ADD_PERSON = "add_person?personId={personId}"
    const val PERSON_PROFILE = "person_profile/{personId}"
    const val ADD_DEBT = "add_debt?personId={personId}"
    const val DEBT_DETAILS = "debt_details/{debtId}"
    const val RECORD_PAYMENT = "record_payment/{debtId}"
    const val TRANSACTION_DETAILS = "transaction_details/{txId}"
    const val CREDIT_LIMITS = "credit_limits"
    const val INSTALLMENTS = "installments?debtId={debtId}"
    const val REMINDERS = "reminders"
    const val PLANNING = "planning"
    const val STATEMENT_PREVIEW = "statement_preview?personId={personId}"
    const val DESIGN_SYSTEM = "design_system"
    const val CLOUD_SYNC = "cloud_sync"
    const val SECURITY_BACKUP = "security_backup"

    fun addPerson(personId: String? = null): String =
        if (personId != null) "add_person?personId=$personId" else "add_person"

    fun personProfile(personId: String): String = "person_profile/$personId"

    fun addDebt(personId: String? = null): String =
        if (personId != null) "add_debt?personId=$personId" else "add_debt"

    fun debtDetails(debtId: String): String = "debt_details/$debtId"

    fun recordPayment(debtId: String): String = "record_payment/$debtId"

    fun transactionDetails(txId: String): String = "transaction_details/$txId"

    fun installments(debtId: String? = null): String =
        if (debtId != null) "installments?debtId=$debtId" else "installments"

    fun statementPreview(personId: String? = null): String =
        if (personId != null) "statement_preview?personId=$personId" else "statement_preview"
}

@Composable
fun JeebakAppRoot(
    pendingDeepLinkRoute: MutableStateFlow<String?> = remember { MutableStateFlow(null) },
    lastBackgroundAtMillis: StateFlow<Long> = remember { MutableStateFlow(0L) },
    resumeSignal: StateFlow<Long> = remember { MutableStateFlow(0L) },
    onApplyPrivacyScreenProtection: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    val prefsRepo = remember(context) { UserPreferencesRepository(context) }
    val secureStorage = remember(context) { SecureStorageManager(context) }

    val prefsViewModel: AppPreferencesViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AppPreferencesViewModel(prefsRepo) }
        }
    )
    val authViewModel: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(GoogleAuthManager(appContext = context)) }
        }
    )

    val preferences by prefsViewModel.preferences.collectAsStateWithLifecycle()
    val preferencesLoaded by prefsViewModel.preferencesLoaded.collectAsStateWithLifecycle()
    val currentUser by authViewModel.currentUser.collectAsStateWithLifecycle()
    val authBusy by authViewModel.authBusy.collectAsStateWithLifecycle()
    val authError by authViewModel.authError.collectAsStateWithLifecycle()
    val bgAtMillis by lastBackgroundAtMillis.collectAsStateWithLifecycle()
    val resumedAtMillis by resumeSignal.collectAsStateWithLifecycle()

    val isArabic = preferences.languageTag == "ar"
    val strings = if (isArabic) ArabicJeebakStrings else EnglishJeebakStrings
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val darkTheme = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val activityContext = LocalContext.current
    val biometricAvailability = remember(activityContext) { BiometricAuthHelper.checkAvailability(activityContext) }
    var hasPinConfigured by remember { mutableStateOf(secureStorage.hasPinConfigured()) }
    val effectiveBiometricEnabled = preferences.biometricEnabled && biometricAvailability == BiometricAvailability.AVAILABLE
    val hasAuthFactor = hasPinConfigured || effectiveBiometricEnabled
    var isAppLocked by remember { mutableStateOf(hasAuthFactor) }
    var lockErrorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutUntilMillis by remember { mutableStateOf(secureStorage.getLockoutUntilMillis()) }

    LaunchedEffect(preferences.privacyModeEnabled) {
        onApplyPrivacyScreenProtection(preferences.privacyModeEnabled)
    }

    LaunchedEffect(resumedAtMillis, hasAuthFactor, preferences.appLockTimeout) {
        if (resumedAtMillis > 0L && bgAtMillis > 0L) {
            if (PinSecurityPolicy.shouldLockOnResume(hasAuthFactor, bgAtMillis, resumedAtMillis, preferences.appLockTimeout)) {
                isAppLocked = true
                lockErrorMessage = null
                lockoutUntilMillis = secureStorage.getLockoutUntilMillis()
            }
        }
    }

    LaunchedEffect(preferencesLoaded, isAppLocked, preferences.localOnlyMode, currentUser) {
        if (preferencesLoaded && !isAppLocked && !preferences.localOnlyMode && currentUser == null) {
            authViewModel.attemptSilentSignInOnce(activityContext, localOnlyMode = preferences.localOnlyMode)
        }
    }

    CompositionLocalProvider(
        LocalJeebakStrings provides strings,
        LocalLayoutDirection provides layoutDirection
    ) {
        JeebakTheme(darkTheme = darkTheme) {
            if (isAppLocked && hasAuthFactor) {
                AppLockOverlayScreen(
                    strings = strings,
                    hasPinConfigured = hasPinConfigured,
                    biometricEnabled = effectiveBiometricEnabled,
                    lockoutUntilMillis = lockoutUntilMillis,
                    errorMessage = lockErrorMessage,
                    onSubmitPin = { pinChars ->
                        val outcome = secureStorage.verifyPin(pinChars)
                        lockoutUntilMillis = outcome.lockoutUntilMillis
                        if (outcome.success) {
                            lockErrorMessage = null
                            isAppLocked = false
                        } else if (outcome.lockedOut) {
                            val sec = ((outcome.lockoutUntilMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
                            lockErrorMessage = strings.p9.lockedOutError(sec)
                        } else {
                            lockErrorMessage = strings.p9.wrongPinError(outcome.remainingAttemptsBeforeLock)
                        }
                    },
                    onRequestBiometric = {
                        val fragmentActivity = activityContext.findActivity() as? FragmentActivity
                        if (fragmentActivity != null) {
                            BiometricAuthHelper.promptUnlock(
                                activity = fragmentActivity,
                                title = strings.p9.lockScreenTitle,
                                subtitle = strings.p9.lockScreenSubtitle,
                                negativeButtonText = strings.cancelAction,
                                onSuccess = {
                                    lockErrorMessage = null
                                    isAppLocked = false
                                },
                                onError = { msg -> lockErrorMessage = msg }
                            )
                        }
                    }
                )
            } else {
                val signedInUser = currentUser
                when {
                    signedInUser != null -> {
                        key(signedInUser.uid) {
                            AuthenticatedLedgerShell(
                                userId = signedInUser.uid,
                                userDisplayName = signedInUser.displayName ?: strings.defaultUserName,
                                userEmail = signedInUser.email,
                                isLocalOnly = false,
                                preferences = preferences,
                                strings = strings,
                                prefsRepo = prefsRepo,
                                prefsViewModel = prefsViewModel,
                                secureStorage = secureStorage,
                                hasPinConfigured = hasPinConfigured,
                                biometricAvailability = biometricAvailability,
                                pendingDeepLinkRoute = pendingDeepLinkRoute,
                                onPinStateChanged = { hasPinConfigured = secureStorage.hasPinConfigured() },
                                onLockNow = {
                                    if (hasAuthFactor) {
                                        lockErrorMessage = null
                                        isAppLocked = true
                                    }
                                },
                                onConnectGoogle = { authViewModel.signInWithGoogle(activityContext, isArabic) },
                                onSignOut = {
                                    WidgetSnapshotStore.clear(context)
                                    prefsViewModel.setLocalOnlyMode(false)
                                    authViewModel.signOut(activityContext)
                                },
                                authBusy = authBusy,
                                authError = authError,
                                onDismissAuthError = { authViewModel.dismissError() }
                            )
                        }
                    }
                    preferences.localOnlyMode -> {
                        key(CloudPrivacyPolicy.LOCAL_ONLY_USER_ID) {
                            AuthenticatedLedgerShell(
                                userId = CloudPrivacyPolicy.LOCAL_ONLY_USER_ID,
                                userDisplayName = strings.p8.localOnlyModeTitle,
                                userEmail = null,
                                isLocalOnly = true,
                                preferences = preferences,
                                strings = strings,
                                prefsRepo = prefsRepo,
                                prefsViewModel = prefsViewModel,
                                secureStorage = secureStorage,
                                hasPinConfigured = hasPinConfigured,
                                biometricAvailability = biometricAvailability,
                                pendingDeepLinkRoute = pendingDeepLinkRoute,
                                onPinStateChanged = { hasPinConfigured = secureStorage.hasPinConfigured() },
                                onLockNow = {
                                    if (hasAuthFactor) {
                                        lockErrorMessage = null
                                        isAppLocked = true
                                    }
                                },
                                onConnectGoogle = { authViewModel.signInWithGoogle(activityContext, isArabic) },
                                onSignOut = {
                                    WidgetSnapshotStore.clear(context)
                                    prefsViewModel.setLocalOnlyMode(false)
                                },
                                authBusy = authBusy,
                                authError = authError,
                                onDismissAuthError = { authViewModel.dismissError() }
                            )
                        }
                    }
                    else -> {
                        WelcomeAuthScreen(
                            strings = strings,
                            isBusy = authBusy,
                            errorMessage = authError,
                            onToggleLanguage = { prefsViewModel.toggleLanguage() },
                            onContinueWithGoogle = {
                                prefsViewModel.setLocalOnlyMode(false)
                                authViewModel.signInWithGoogle(activityContext, isArabic)
                            },
                            onContinueLocally = { prefsViewModel.setLocalOnlyMode(true) },
                            onDismissError = { authViewModel.dismissError() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedLedgerShell(
    userId: String,
    userDisplayName: String,
    userEmail: String?,
    isLocalOnly: Boolean,
    preferences: UserPreferences,
    strings: JeebakStrings,
    prefsRepo: UserPreferencesRepository,
    prefsViewModel: AppPreferencesViewModel,
    secureStorage: SecureStorageManager,
    hasPinConfigured: Boolean,
    biometricAvailability: BiometricAvailability,
    pendingDeepLinkRoute: MutableStateFlow<String?>,
    onPinStateChanged: () -> Unit,
    onLockNow: () -> Unit,
    onConnectGoogle: () -> Unit,
    onSignOut: () -> Unit,
    authBusy: Boolean = false,
    authError: String? = null,
    onDismissAuthError: () -> Unit = {}
) {
    val appContext = LocalContext.current.applicationContext
    val dbInstance = remember(appContext) { AppDatabase.getInstance(appContext) }
    val backupManager = remember(appContext, dbInstance, prefsRepo) {
        JeebakBackupManager(appContext, dbInstance, prefsRepo)
    }
    val ledgerViewModel: LedgerViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val db = AppDatabase.getInstance(appContext)
                val syncService = if (isLocalOnly) null else runCatching { FirestoreSyncService(appContext) }.getOrNull()
                val queueEngine = if (isLocalOnly || syncService == null) {
                    null
                } else {
                    QueuedSyncEngine(
                        ledgerDao = db.ledgerDao(),
                        syncDao = db.syncAndSharingDao(),
                        transport = FirestoreCloudSyncTransport(syncService)
                    )
                }
                val sharedService = if (isLocalOnly) null else runCatching { SharedLedgerService(appContext) }.getOrNull()
                val ledgerService = FinancialLedgerService(db)
                val extendedRepo = ExtendedLedgerRoomRepository(db.extendedLedgerDao(), db.ledgerDao(), db.coreReferenceDao())
                val coreRefRepo = CoreReferenceRoomRepository(db.coreReferenceDao())
                val planningRepo = PlanningRoomRepository(db.planningDao(), db.coreReferenceDao())
                val repo = LedgerRepository(db.ledgerDao(), syncService, db.coreReferenceDao(), ledgerService)
                LedgerViewModel(
                    repository = repo,
                    syncService = syncService,
                    currentUserId = userId,
                    currentUserName = userDisplayName,
                    currentUserEmail = userEmail,
                    initialLanguageTag = preferences.languageTag,
                    initialUsageMode = preferences.usageMode.name,
                    extendedRepository = extendedRepo,
                    coreReferenceRepository = coreRefRepo,
                    reminderScheduler = ReminderScheduler(appContext),
                    onDeleteAttachmentFile = { uri -> SafeAttachmentStorage.deletePrivateCopyIfOwned(appContext, uri) },
                    planningRepository = planningRepo,
                    syncQueueEngine = queueEngine,
                    sharedLedgerService = sharedService,
                    isLocalOnly = isLocalOnly,
                    onSyncCompletedAt = { ts -> prefsViewModel.setLastSyncedAtMillis(ts) }
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: JeebakRoutes.DASHBOARD
    val snackbarHostState = remember { SnackbarHostState() }
    val deepLinkTarget by pendingDeepLinkRoute.collectAsStateWithLifecycle()

    LaunchedEffect(deepLinkTarget) {
        val safeRoute = WidgetDeepLinks.sanitizeRoute(deepLinkTarget) ?: return@LaunchedEffect
        pendingDeepLinkRoute.value = null
        val target = when (safeRoute) {
            WidgetDeepLinks.ROUTE_ADD_DEBT -> JeebakRoutes.addDebt()
            WidgetDeepLinks.ROUTE_ADD_PERSON -> JeebakRoutes.addPerson()
            else -> safeRoute
        }
        navController.navigate(target) { launchSingleTop = true }
    }

    LaunchedEffect(preferences.languageTag) {
        ledgerViewModel.updateLanguageTag(preferences.languageTag)
    }

    LaunchedEffect(strings) {
        ledgerViewModel.feedback.collect { event ->
            val message = when (event) {
                is UiFeedback.Failure -> event.message
                is UiFeedback.Success -> when (event.key) {
                    FeedbackKey.PERSON_SAVED -> strings.personSavedSuccess
                    FeedbackKey.PERSON_ARCHIVED -> strings.p4.personArchivedFeedback
                    FeedbackKey.PERSON_RESTORED -> strings.p4.personRestoredFeedback
                    FeedbackKey.DEBT_SAVED -> strings.debtSavedSuccess
                    FeedbackKey.DEBT_UPDATED -> strings.p4.debtUpdatedFeedback
                    FeedbackKey.PAYMENT_SAVED -> strings.paymentSavedSuccess
                    FeedbackKey.TRANSACTION_REVERSED -> strings.reversalSuccess
                    FeedbackKey.ATTACHMENT_SAVED -> strings.p4.attachmentSavedFeedback
                    FeedbackKey.ATTACHMENT_DELETED -> strings.p4.attachmentDeletedFeedback
                    FeedbackKey.SYNC_COMPLETE -> strings.syncStatusSynced
                    FeedbackKey.SCHEDULE_CREATED -> strings.p5.scheduleCreatedFeedback
                    FeedbackKey.INSTALLMENT_PAID -> strings.p5.installmentPaidFeedback
                    FeedbackKey.EARLY_REPAYMENT -> strings.p5.earlyRepaymentFeedback
                    FeedbackKey.SCHEDULE_RESCHEDULED -> strings.p5.scheduleRescheduledFeedback
                    FeedbackKey.CREDIT_LIMIT_SAVED -> strings.p5.creditLimitSavedFeedback
                    FeedbackKey.PROMISE_SAVED -> strings.p5.promiseSavedFeedback
                    FeedbackKey.PROMISE_UPDATED -> strings.p5.promiseUpdatedFeedback
                    FeedbackKey.REMINDER_SCHEDULED -> strings.p5.reminderScheduledFeedback
                    FeedbackKey.REMINDER_SNOOZED -> strings.p5.reminderSnoozedFeedback
                    FeedbackKey.REMINDER_CANCELLED -> strings.p5.reminderCancelledFeedback
                    FeedbackKey.PLAN_SAVED -> strings.p7.planSavedFeedback
                    FeedbackKey.GOAL_SAVED -> strings.p7.goalSavedFeedback
                    FeedbackKey.SHARED_LEDGER_CREATED -> strings.p8.sharedLedgerCreatedFeedback
                    FeedbackKey.INVITE_SENT -> strings.p8.inviteSentFeedback
                    FeedbackKey.MEMBER_REVOKED -> strings.p8.memberRevokedFeedback
                }
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(preferences.cloudSyncEnabled) {
        ledgerViewModel.setCloudSyncEnabled(preferences.cloudSyncEnabled)
    }

    LaunchedEffect(preferences.sharedLedgersEnabled, isLocalOnly) {
        if (!isLocalOnly && preferences.sharedLedgersEnabled) {
            ledgerViewModel.loadSharedLedgers()
        }
    }

    val ledgerFilter by ledgerViewModel.ledgerFilter.collectAsStateWithLifecycle()
    val currencies by ledgerViewModel.currencies.collectAsStateWithLifecycle()
    val people by ledgerViewModel.people.collectAsStateWithLifecycle()
    val allKnownPeople by ledgerViewModel.allKnownPeople.collectAsStateWithLifecycle()
    val debts by ledgerViewModel.debts.collectAsStateWithLifecycle()
    val transactions by ledgerViewModel.transactions.collectAsStateWithLifecycle()
    val attachments by ledgerViewModel.attachments.collectAsStateWithLifecycle()
    val installmentSchedules by ledgerViewModel.installmentSchedules.collectAsStateWithLifecycle()
    val installments by ledgerViewModel.installments.collectAsStateWithLifecycle()
    val creditLimitEvaluations by ledgerViewModel.creditLimitEvaluations.collectAsStateWithLifecycle()
    val creditLimitHistory by ledgerViewModel.creditLimitHistory.collectAsStateWithLifecycle()
    val promises by ledgerViewModel.promises.collectAsStateWithLifecycle()
    val reminders by ledgerViewModel.reminders.collectAsStateWithLifecycle()
    val financialPlans by ledgerViewModel.financialPlans.collectAsStateWithLifecycle()
    val savingsGoals by ledgerViewModel.savingsGoals.collectAsStateWithLifecycle()
    val incomeRecords by ledgerViewModel.incomeRecords.collectAsStateWithLifecycle()
    val expenseRecords by ledgerViewModel.expenseRecords.collectAsStateWithLifecycle()
    val syncQueueItems by ledgerViewModel.syncQueueItems.collectAsStateWithLifecycle()
    val syncConflicts by ledgerViewModel.syncConflicts.collectAsStateWithLifecycle()
    val sharedLedgers by ledgerViewModel.sharedLedgers.collectAsStateWithLifecycle()
    val selectedLedgerMembers by ledgerViewModel.selectedLedgerMembers.collectAsStateWithLifecycle()
    val selectedLedgerAudit by ledgerViewModel.selectedLedgerAudit.collectAsStateWithLifecycle()
    val personSummaries by ledgerViewModel.personSummaries.collectAsStateWithLifecycle()
    val archivedPersonSummaries by ledgerViewModel.archivedPersonSummaries.collectAsStateWithLifecycle()
    val filteredPersonSummaries by ledgerViewModel.filteredPersonSummaries.collectAsStateWithLifecycle()
    val filteredDebts by ledgerViewModel.filteredDebts.collectAsStateWithLifecycle()
    val filteredTransactions by ledgerViewModel.filteredTransactions.collectAsStateWithLifecycle()
    val dashboardSummary by ledgerViewModel.dashboardSummary.collectAsStateWithLifecycle()
    val multiCurrencyBalances by ledgerViewModel.multiCurrencyBalances.collectAsStateWithLifecycle()
    val overdueDebts by ledgerViewModel.overdueDebts.collectAsStateWithLifecycle()
    val upcomingDebts by ledgerViewModel.upcomingDebts.collectAsStateWithLifecycle()
    val reportSummary by ledgerViewModel.reportDashboardSummary.collectAsStateWithLifecycle()
    val monthlyBars by ledgerViewModel.monthlyFlowBars.collectAsStateWithLifecycle()
    val syncUiState by ledgerViewModel.syncUiState.collectAsStateWithLifecycle()
    val peopleSearch by ledgerViewModel.peopleSearch.collectAsStateWithLifecycle()
    val peopleChip by ledgerViewModel.peopleChip.collectAsStateWithLifecycle()
    val debtsChip by ledgerViewModel.debtsChip.collectAsStateWithLifecycle()
    val txSearch by ledgerViewModel.txSearch.collectAsStateWithLifecycle()
    val txChip by ledgerViewModel.txChip.collectAsStateWithLifecycle()
    val txDateFilter by ledgerViewModel.txDateFilter.collectAsStateWithLifecycle()
    val txPersonFilterId by ledgerViewModel.txPersonFilterId.collectAsStateWithLifecycle()
    val txCurrencyFilter by ledgerViewModel.txCurrencyFilter.collectAsStateWithLifecycle()
    val txSortOrder by ledgerViewModel.txSortOrder.collectAsStateWithLifecycle()
    val reportPeriod by ledgerViewModel.reportPeriod.collectAsStateWithLifecycle()

    val isFullScreenTask = currentRoute.startsWith("add_person") ||
        currentRoute.startsWith("add_debt") ||
        currentRoute.startsWith("record_payment")

    val currentTab = when {
        currentRoute.startsWith(JeebakRoutes.PEOPLE) ||
            currentRoute.startsWith("person_profile") ||
            currentRoute.startsWith(JeebakRoutes.CREDIT_LIMITS) -> BottomNavTab.PEOPLE
        currentRoute.startsWith(JeebakRoutes.TRANSACTIONS) ||
            currentRoute.startsWith("transaction_details") ||
            currentRoute.startsWith("debt_details") ||
            currentRoute.startsWith("installments") ||
            currentRoute.startsWith(JeebakRoutes.DEBTS) -> BottomNavTab.TRANSACTIONS
        currentRoute.startsWith(JeebakRoutes.REPORTS) ||
            currentRoute.startsWith("statement_preview") -> BottomNavTab.REPORTS
        currentRoute.startsWith(JeebakRoutes.SETTINGS) ||
            currentRoute.startsWith(JeebakRoutes.REMINDERS) ||
            currentRoute.startsWith(JeebakRoutes.PLANNING) ||
            currentRoute.startsWith(JeebakRoutes.SECURITY_BACKUP) ||
            currentRoute.startsWith(JeebakRoutes.CLOUD_SYNC) ||
            currentRoute.startsWith(JeebakRoutes.DESIGN_SYSTEM) -> BottomNavTab.MORE
        else -> BottomNavTab.HOME
    }

    // Debounced widget snapshot refresh from single persistent Room + DataStore source
    LaunchedEffect(
        userId,
        debts.size,
        debts.sumOf { it.remainingMinor },
        reminders.size,
        creditLimitEvaluations.size,
        financialPlans.size,
        expenseRecords.size,
        preferences.hideBalances,
        preferences.privacyModeEnabled,
        preferences.lockScreenHideWidgets,
        preferences.languageTag
    ) {
        delay(250L)
        runCatching { WidgetSnapshotUpdater.refreshAll(appContext, userId) }
    }

    val defaultLedgerType = if (preferences.usageMode == UsageMode.BUSINESS) {
        LedgerType.BUSINESS
    } else {
        LedgerType.PERSONAL
    }

    val onSelectBottomTab: (BottomNavTab) -> Unit = { tab ->
        val route = when (tab) {
            BottomNavTab.HOME -> JeebakRoutes.DASHBOARD
            BottomNavTab.PEOPLE -> JeebakRoutes.PEOPLE
            BottomNavTab.TRANSACTIONS -> JeebakRoutes.TRANSACTIONS
            BottomNavTab.REPORTS -> JeebakRoutes.REPORTS
            BottomNavTab.MORE -> JeebakRoutes.SETTINGS
        }
        navController.navigate(route) {
            popUpTo(JeebakRoutes.DASHBOARD) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isFullScreenTask && !useNavRail) {
                    JeebakBottomNavBar(
                        currentTab = currentTab,
                        strings = strings,
                        onSelectTab = onSelectBottomTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isFullScreenTask && useNavRail) {
                    NavigationRail(
                        containerColor = JeebakTheme.colors.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        val railItems = listOf(
                            Triple(BottomNavTab.HOME, strings.navHome, Icons.Rounded.Home to Icons.Outlined.Home),
                            Triple(BottomNavTab.PEOPLE, strings.navPeople, Icons.Rounded.Group to Icons.Outlined.Group),
                            Triple(
                                BottomNavTab.TRANSACTIONS,
                                strings.navTransactions,
                                Icons.AutoMirrored.Rounded.ReceiptLong to Icons.AutoMirrored.Rounded.ReceiptLong
                            ),
                            Triple(BottomNavTab.REPORTS, strings.navReports, Icons.Rounded.BarChart to Icons.Outlined.BarChart),
                            Triple(BottomNavTab.MORE, strings.navMore, Icons.Rounded.Menu to Icons.Outlined.Menu)
                        )
                        railItems.forEach { (tab, label, icons) ->
                            val selected = tab == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectBottomTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = JeebakRoutes.DASHBOARD,
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize()
                    ) {
                        composable(JeebakRoutes.DASHBOARD) {
                            DashboardScreen(
                                userName = userDisplayName,
                                ledgerFilter = ledgerFilter,
                                hideBalances = preferences.hideBalances,
                                syncUiState = syncUiState,
                                summary = dashboardSummary,
                                people = allKnownPeople,
                                recentTransactions = transactions,
                                strings = strings,
                                onSelectLedgerFilter = { ledgerViewModel.setLedgerFilter(it) },
                                onToggleHideBalances = { prefsViewModel.toggleHideBalances() },
                                onSyncNow = { ledgerViewModel.syncNow() },
                                onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                onOpenDebtsOverview = { navController.navigate(JeebakRoutes.DEBTS) },
                                onOpenTransactions = { onSelectBottomTab(BottomNavTab.TRANSACTIONS) },
                                onOpenTransaction = { txId -> navController.navigate(JeebakRoutes.transactionDetails(txId)) },
                                onAddDebt = { navController.navigate(JeebakRoutes.addDebt()) },
                                onAddPerson = { navController.navigate(JeebakRoutes.addPerson()) },
                                onOpenCreditLimits = { navController.navigate(JeebakRoutes.CREDIT_LIMITS) },
                                onOpenReminders = { navController.navigate(JeebakRoutes.REMINDERS) },
                                onOpenPlanning = { navController.navigate(JeebakRoutes.PLANNING) },
                                onOpenStatementPreview = { navController.navigate(JeebakRoutes.statementPreview()) },
                                multiCurrencyBalances = multiCurrencyBalances,
                                overdueDebts = overdueDebts,
                                upcomingDebts = upcomingDebts,
                                onOpenDebt = { dId -> navController.navigate(JeebakRoutes.debtDetails(dId)) }
                            )
                        }

                        composable(JeebakRoutes.PEOPLE) {
                            PeopleListScreen(
                                summaries = filteredPersonSummaries,
                                totalPeopleCount = personSummaries.size,
                                searchQuery = peopleSearch,
                                selectedChip = peopleChip,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onSearchChange = { ledgerViewModel.setPeopleSearch(it) },
                                onSelectChip = { ledgerViewModel.setPeopleChip(it) },
                                onAddPerson = { navController.navigate(JeebakRoutes.addPerson()) },
                                onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                archivedPeopleCount = archivedPersonSummaries.size,
                                onRestorePerson = { pId -> ledgerViewModel.unarchivePerson(pId) }
                            )
                        }

                        composable(JeebakRoutes.TRANSACTIONS) {
                            TransactionsListScreen(
                                transactions = filteredTransactions,
                                people = allKnownPeople,
                                searchQuery = txSearch,
                                selectedChip = txChip,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onSearchChange = { ledgerViewModel.setTxSearch(it) },
                                onSelectChip = { ledgerViewModel.setTxChip(it) },
                                onOpenTransaction = { txId -> navController.navigate(JeebakRoutes.transactionDetails(txId)) },
                                onAddDebt = { navController.navigate(JeebakRoutes.addDebt()) },
                                dateFilter = txDateFilter,
                                selectedPersonId = txPersonFilterId,
                                selectedCurrency = txCurrencyFilter,
                                sortOrder = txSortOrder,
                                availableCurrencies = currencies.map { it.code },
                                onSelectDateFilter = { ledgerViewModel.setTxDateFilter(it) },
                                onSelectPersonFilter = { ledgerViewModel.setTxPersonFilter(it) },
                                onSelectCurrencyFilter = { ledgerViewModel.setTxCurrencyFilter(it) },
                                onSelectSortOrder = { ledgerViewModel.setTxSortOrder(it) },
                                onClearAllFilters = { ledgerViewModel.clearTransactionFilters() }
                            )
                        }

                        composable(JeebakRoutes.REPORTS) {
                            ReportsOverviewScreen(
                                selectedPeriod = reportPeriod,
                                summary = reportSummary,
                                monthlyBars = monthlyBars,
                                personSummaries = personSummaries,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onSelectPeriod = { ledgerViewModel.setReportPeriod(it) },
                                onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                onOpenDebtsOverview = { navController.navigate(JeebakRoutes.DEBTS) },
                                onOpenStatementPreview = { navController.navigate(JeebakRoutes.statementPreview()) },
                                onOpenCreditLimits = { navController.navigate(JeebakRoutes.CREDIT_LIMITS) },
                                ledgerFilter = ledgerFilter,
                                people = allKnownPeople,
                                debts = debts,
                                transactions = transactions,
                                installmentSchedules = installmentSchedules,
                                installments = installments,
                                creditLimitEvaluations = creditLimitEvaluations,
                                currencies = currencies,
                                onOpenStatementForPerson = { pId -> navController.navigate(JeebakRoutes.statementPreview(pId)) }
                            )
                        }

                        composable(JeebakRoutes.SETTINGS) {
                            SettingsScreen(
                                userName = userDisplayName,
                                userEmail = userEmail,
                                preferences = preferences,
                                syncUiState = syncUiState,
                                strings = strings,
                                onToggleLanguage = { prefsViewModel.toggleLanguage() },
                                onSelectUsageMode = { prefsViewModel.setUsageMode(it) },
                                onSelectThemeMode = { prefsViewModel.setThemeMode(it) },
                                onToggleHideBalances = { prefsViewModel.toggleHideBalances() },
                                onSyncNow = { ledgerViewModel.syncNow() },
                                onSignOut = onSignOut,
                                onOpenCreditLimits = { navController.navigate(JeebakRoutes.CREDIT_LIMITS) },
                                onOpenInstallments = { navController.navigate(JeebakRoutes.installments()) },
                                onOpenReminders = { navController.navigate(JeebakRoutes.REMINDERS) },
                                onOpenPlanning = { navController.navigate(JeebakRoutes.PLANNING) },
                                onOpenStatementPreview = { navController.navigate(JeebakRoutes.statementPreview()) },
                                onOpenDebtsOverview = { navController.navigate(JeebakRoutes.DEBTS) },
                                onOpenDesignSystem = { navController.navigate(JeebakRoutes.DESIGN_SYSTEM) },
                                onSetNotificationsEnabled = { prefsViewModel.setNotificationsEnabled(it) },
                                onSetRemindDaysBefore = { prefsViewModel.setRemindUpcomingDaysBefore(it) },
                                onSetInstallmentAlertsEnabled = { prefsViewModel.setInstallmentAlertsEnabled(it) },
                                onSetPromiseAlertsEnabled = { prefsViewModel.setPromiseAlertsEnabled(it) },
                                onSetCreditAlertsEnabled = { prefsViewModel.setCreditAlertsEnabled(it) },
                                onOpenCloudSync = { navController.navigate(JeebakRoutes.CLOUD_SYNC) },
                                onOpenSecurityBackup = { navController.navigate(JeebakRoutes.SECURITY_BACKUP) }
                            )
                        }

                        composable(JeebakRoutes.DEBTS) {
                            DebtsOverviewScreen(
                                summary = dashboardSummary,
                                debts = filteredDebts,
                                people = people,
                                selectedChip = debtsChip,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onSelectChip = { ledgerViewModel.setDebtsChip(it) },
                                onAddDebt = { navController.navigate(JeebakRoutes.addDebt()) },
                                onOpenDebt = { dId -> navController.navigate(JeebakRoutes.debtDetails(dId)) }
                            )
                        }

                        composable(
                            route = JeebakRoutes.ADD_PERSON,
                            arguments = listOf(
                                navArgument("personId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val editId = entry.arguments?.getString("personId")
                            val existing = remember(editId, allKnownPeople) { allKnownPeople.firstOrNull { it.id == editId } }
                            val currencyLocked = remember(editId, debts) {
                                editId != null && debts.any { it.personId == editId }
                            }
                            var formError by remember(editId) { mutableStateOf<String?>(null) }
                            AddEditPersonScreen(
                                existingPerson = existing,
                                defaultLedgerType = defaultLedgerType,
                                strings = strings,
                                onClose = { navController.popBackStack() },
                                onSave = { existingId, name, phone, relType, lType, limitMinor, notes ->
                                    formError = null
                                    ledgerViewModel.savePerson(
                                        existingId = existingId,
                                        name = name,
                                        phone = phone,
                                        relationshipType = relType,
                                        ledgerType = lType,
                                        creditLimitMinor = limitMinor,
                                        notes = notes,
                                        onError = { msg -> formError = msg }
                                    ) { saved ->
                                        navController.popBackStack()
                                        if (existingId == null) {
                                            navController.navigate(JeebakRoutes.personProfile(saved.id))
                                        }
                                    }
                                },
                                currencies = currencies,
                                currencyLocked = currencyLocked,
                                externalError = formError,
                                onCurrencyAwareSave = { existingId, name, phone, relType, lType, currencyCode, limitMinor, notes ->
                                    formError = null
                                    ledgerViewModel.savePerson(
                                        existingId = existingId,
                                        name = name,
                                        phone = phone,
                                        relationshipType = relType,
                                        ledgerType = lType,
                                        currencyCode = currencyCode,
                                        creditLimitMinor = limitMinor,
                                        notes = notes,
                                        onError = { msg -> formError = msg }
                                    ) { saved ->
                                        navController.popBackStack()
                                        if (existingId == null) {
                                            navController.navigate(JeebakRoutes.personProfile(saved.id))
                                        }
                                    }
                                }
                            )
                        }

                        composable(
                            route = JeebakRoutes.PERSON_PROFILE,
                            arguments = listOf(navArgument("personId") { type = NavType.StringType })
                        ) { entry ->
                            val personId = entry.arguments?.getString("personId").orEmpty()
                            val summary = remember(personId, personSummaries, archivedPersonSummaries) {
                                (personSummaries + archivedPersonSummaries).firstOrNull { it.person.id == personId }
                            }
                            if (summary != null) {
                                val pDebts = remember(personId, debts) {
                                    debts.filter { it.personId == personId }
                                }
                                val pTxs = remember(personId, transactions) {
                                    transactions.filter { it.personId == personId }
                                }
                                PersonProfileScreen(
                                    summary = summary,
                                    personDebts = pDebts,
                                    personTransactions = pTxs,
                                    hideBalances = preferences.hideBalances,
                                    strings = strings,
                                    onBack = { navController.popBackStack() },
                                    onEditPerson = { navController.navigate(JeebakRoutes.addPerson(personId)) },
                                    onAddDebtForPerson = { navController.navigate(JeebakRoutes.addDebt(personId)) },
                                    onRecordPaymentForDebt = { dId -> navController.navigate(JeebakRoutes.recordPayment(dId)) },
                                    onOpenDebt = { dId -> navController.navigate(JeebakRoutes.debtDetails(dId)) },
                                    onOpenTransaction = { txId -> navController.navigate(JeebakRoutes.transactionDetails(txId)) },
                                    onOpenStatement = { navController.navigate(JeebakRoutes.statementPreview(personId)) },
                                    onArchivePerson = {
                                        ledgerViewModel.archivePerson(personId) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onRestorePerson = {
                                        ledgerViewModel.unarchivePerson(personId)
                                    }
                                )
                            } else {
                                LaunchedEffect(personId) { navController.popBackStack() }
                            }
                        }

                        composable(
                            route = JeebakRoutes.ADD_DEBT,
                            arguments = listOf(
                                navArgument("personId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val preselectedId = entry.arguments?.getString("personId")
                            var formError by remember(preselectedId) { mutableStateOf<String?>(null) }
                            AddDebtScreen(
                                preselectedPersonId = preselectedId,
                                personSummaries = personSummaries,
                                defaultLedgerType = defaultLedgerType,
                                strings = strings,
                                onClose = { navController.popBackStack() },
                                onAddNewPerson = { navController.navigate(JeebakRoutes.addPerson()) },
                                onSaveDebt = { pId, lType, dir, title, principalMinor, dueMillis, notes, hasInst ->
                                    formError = null
                                    ledgerViewModel.createDebt(
                                        personId = pId,
                                        ledgerType = lType,
                                        direction = dir,
                                        title = title,
                                        principalMinor = principalMinor,
                                        dueDateMillis = dueMillis,
                                        notes = notes,
                                        hasInstallments = hasInst,
                                        onError = { msg -> formError = msg }
                                    ) { created ->
                                        navController.popBackStack()
                                        navController.navigate(JeebakRoutes.debtDetails(created.id))
                                    }
                                },
                                currencies = currencies,
                                externalError = formError,
                                onSaveDebtExtended = { pId, lType, dir, title, currencyCode, principalMinor, occurredAt, dueMillis, notes, hasInst, pendingAtts ->
                                    formError = null
                                    ledgerViewModel.createDebt(
                                        personId = pId,
                                        ledgerType = lType,
                                        direction = dir,
                                        title = title,
                                        currencyCode = currencyCode,
                                        principalMinor = principalMinor,
                                        occurredAtMillis = occurredAt,
                                        dueDateMillis = dueMillis,
                                        notes = notes,
                                        hasInstallments = hasInst,
                                        pendingAttachments = pendingAtts,
                                        onError = { msg -> formError = msg }
                                    ) { created ->
                                        navController.popBackStack()
                                        navController.navigate(JeebakRoutes.debtDetails(created.id))
                                    }
                                },
                                evaluateCreditLimit = { pId, curCode, incoming ->
                                    ledgerViewModel.evaluateCreditLimitForNewDebt(pId, curCode, incoming)
                                },
                                onSaveDebtWithOverride = { pId, lType, dir, title, currencyCode, principalMinor, occurredAt, dueMillis, notes, hasInst, pendingAtts, overrideReason ->
                                    formError = null
                                    ledgerViewModel.createDebt(
                                        personId = pId,
                                        ledgerType = lType,
                                        direction = dir,
                                        title = title,
                                        currencyCode = currencyCode,
                                        principalMinor = principalMinor,
                                        occurredAtMillis = occurredAt,
                                        dueDateMillis = dueMillis,
                                        notes = notes,
                                        hasInstallments = hasInst,
                                        pendingAttachments = pendingAtts,
                                        creditOverrideReason = overrideReason,
                                        onError = { msg -> formError = msg }
                                    ) { created ->
                                        navController.popBackStack()
                                        navController.navigate(JeebakRoutes.debtDetails(created.id))
                                    }
                                }
                            )
                        }

                        composable(
                            route = JeebakRoutes.DEBT_DETAILS,
                            arguments = listOf(navArgument("debtId") { type = NavType.StringType })
                        ) { entry ->
                            val debtId = entry.arguments?.getString("debtId").orEmpty()
                            val debt = remember(debtId, debts) { debts.firstOrNull { it.id == debtId } }
                            if (debt != null) {
                                val person = remember(debt.personId, allKnownPeople) {
                                    allKnownPeople.firstOrNull { it.id == debt.personId }
                                }
                                val debtTxs = remember(debtId, transactions) {
                                    transactions.filter { it.debtId == debtId }
                                }
                                val debtAttachments = remember(debtId, attachments) {
                                    attachments.filter { it.ownerType == AttachmentOwnerType.DEBT && it.ownerId == debtId }
                                }
                                DebtDetailsScreen(
                                    debt = debt,
                                    person = person,
                                    transactions = debtTxs,
                                    hideBalances = preferences.hideBalances,
                                    strings = strings,
                                    onBack = { navController.popBackStack() },
                                    onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                    onRecordPayment = { dId -> navController.navigate(JeebakRoutes.recordPayment(dId)) },
                                    onOpenTransaction = { txId -> navController.navigate(JeebakRoutes.transactionDetails(txId)) },
                                    onOpenInstallments = { dId -> navController.navigate(JeebakRoutes.installments(dId)) },
                                    attachments = debtAttachments,
                                    onUpdateDebtFields = { targetDebtId, title, dueMillis, notes ->
                                        ledgerViewModel.updateDebtAllowedFields(targetDebtId, title, dueMillis, notes)
                                    },
                                    onAddAttachment = { draft ->
                                        debt.ledgerId?.let { lId ->
                                            ledgerViewModel.addAttachment(lId, AttachmentOwnerType.DEBT, debt.id, draft)
                                        }
                                    },
                                    onDeleteAttachment = { attId -> ledgerViewModel.deleteAttachment(attId) },
                                    onAttachmentOpenError = { msg -> ledgerViewModel.notifyMessage(msg) }
                                )
                            } else {
                                LaunchedEffect(debtId) { navController.popBackStack() }
                            }
                        }

                        composable(
                            route = JeebakRoutes.RECORD_PAYMENT,
                            arguments = listOf(navArgument("debtId") { type = NavType.StringType })
                        ) { entry ->
                            val debtId = entry.arguments?.getString("debtId").orEmpty()
                            val debt = remember(debtId, debts) { debts.firstOrNull { it.id == debtId } }
                            if (debt != null) {
                                val person = remember(debt.personId, allKnownPeople) {
                                    allKnownPeople.firstOrNull { it.id == debt.personId }
                                }
                                var formError by remember(debtId) { mutableStateOf<String?>(null) }
                                RecordPaymentScreen(
                                    debt = debt,
                                    person = person,
                                    strings = strings,
                                    onClose = { navController.popBackStack() },
                                    onConfirmPayment = { dId, paymentMinor, method, occurredAt, notes ->
                                        formError = null
                                        ledgerViewModel.recordPayment(
                                            debtId = dId,
                                            paymentMinor = paymentMinor,
                                            paymentMethod = method,
                                            occurredAtMillis = occurredAt,
                                            notes = notes,
                                            onError = { msg -> formError = msg }
                                        ) { tx ->
                                            navController.popBackStack()
                                            navController.navigate(JeebakRoutes.transactionDetails(tx.id))
                                        }
                                    },
                                    externalError = formError,
                                    onConfirmPaymentExtended = { dId, paymentMinor, method, occurredAt, refNote, notes, allowOverpay, overpayConfirmed, pendingAtts ->
                                        formError = null
                                        ledgerViewModel.recordPayment(
                                            debtId = dId,
                                            paymentMinor = paymentMinor,
                                            paymentMethod = method,
                                            occurredAtMillis = occurredAt,
                                            referenceNote = refNote,
                                            notes = notes,
                                            allowOverpayment = allowOverpay,
                                            overpaymentConfirmed = overpayConfirmed,
                                            pendingAttachments = pendingAtts,
                                            onError = { msg -> formError = msg }
                                        ) { tx ->
                                            navController.popBackStack()
                                            navController.navigate(JeebakRoutes.transactionDetails(tx.id))
                                        }
                                    }
                                )
                            } else {
                                LaunchedEffect(debtId) { navController.popBackStack() }
                            }
                        }

                        composable(
                            route = JeebakRoutes.TRANSACTION_DETAILS,
                            arguments = listOf(navArgument("txId") { type = NavType.StringType })
                        ) { entry ->
                            val txId = entry.arguments?.getString("txId").orEmpty()
                            val tx = remember(txId, transactions) { transactions.firstOrNull { it.id == txId } }
                            if (tx != null) {
                                val person = remember(tx.personId, allKnownPeople) {
                                    allKnownPeople.firstOrNull { it.id == tx.personId }
                                }
                                val debt = remember(tx.debtId, debts) {
                                    debts.firstOrNull { it.id == tx.debtId }
                                }
                                val txAttachments = remember(txId, attachments) {
                                    attachments.filter { it.ownerType == AttachmentOwnerType.TRANSACTION && it.ownerId == txId }
                                }
                                TransactionDetailsScreen(
                                    transaction = tx,
                                    person = person,
                                    debt = debt,
                                    hideBalances = preferences.hideBalances,
                                    strings = strings,
                                    onBack = { navController.popBackStack() },
                                    onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                    onOpenDebt = { dId -> navController.navigate(JeebakRoutes.debtDetails(dId)) },
                                    onReverseTransaction = { targetTxId ->
                                        ledgerViewModel.reverseTransaction(targetTxId)
                                    },
                                    attachments = txAttachments,
                                    onReverseTransactionWithReason = { targetTxId, reason ->
                                        ledgerViewModel.reverseTransaction(targetTxId, reasonNote = reason)
                                    },
                                    onAddAttachment = { draft ->
                                        tx.ledgerId?.let { lId ->
                                            ledgerViewModel.addAttachment(lId, AttachmentOwnerType.TRANSACTION, tx.id, draft)
                                        }
                                    },
                                    onDeleteAttachment = { attId -> ledgerViewModel.deleteAttachment(attId) },
                                    onAttachmentOpenError = { msg -> ledgerViewModel.notifyMessage(msg) }
                                )
                            } else {
                                LaunchedEffect(txId) { navController.popBackStack() }
                            }
                        }

                        composable(JeebakRoutes.CREDIT_LIMITS) {
                            CreditLimitsScreen(
                                personSummaries = personSummaries,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                onAddPerson = { navController.navigate(JeebakRoutes.addPerson()) },
                                evaluations = creditLimitEvaluations,
                                historyLogs = creditLimitHistory,
                                currencies = currencies,
                                onUpsertCreditLimit = { pId, cur, lim, warn, crit, block, notes ->
                                    ledgerViewModel.upsertCreditLimit(pId, cur, lim, warn, crit, block, notes)
                                }
                            )
                        }

                        composable(
                            route = JeebakRoutes.INSTALLMENTS,
                            arguments = listOf(
                                navArgument("debtId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val debtId = entry.arguments?.getString("debtId")
                            InstallmentScheduleScreen(
                                initialDebtId = debtId,
                                debts = debts,
                                people = people,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onRecordPayment = { dId -> navController.navigate(JeebakRoutes.recordPayment(dId)) },
                                onAddDebt = { navController.navigate(JeebakRoutes.addDebt()) },
                                schedules = installmentSchedules,
                                installments = installments,
                                onCreateFixedSchedule = { dId, cnt, freq, start, interval, notes ->
                                    ledgerViewModel.createFixedInstallmentSchedule(dId, cnt, freq, start, interval, notes)
                                },
                                onCreateCustomSchedule = { dId, items, freq, notes ->
                                    ledgerViewModel.createCustomInstallmentSchedule(dId, items, freq, notes)
                                },
                                onPayInstallment = { ins, amt, method, notes ->
                                    ledgerViewModel.payInstallment(ins, amt, method, notes)
                                },
                                onEarlyRepaySchedule = { sch, method ->
                                    ledgerViewModel.earlyRepayInstallmentSchedule(sch, method)
                                },
                                onRescheduleRemaining = { schId, cnt, start, freq, interval, notes ->
                                    ledgerViewModel.rescheduleInstallments(schId, cnt, start, freq, interval, notes)
                                }
                            )
                        }

                        composable(JeebakRoutes.REMINDERS) {
                            RemindersPromisesScreen(
                                debts = debts,
                                people = people,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onRecordPayment = { dId -> navController.navigate(JeebakRoutes.recordPayment(dId)) },
                                promises = promises,
                                reminders = reminders,
                                onCreatePromise = { pId, dId, cur, amt, date, notes, alsoRem, remTitle ->
                                    ledgerViewModel.createPromise(pId, dId, cur, amt, date, notes, alsoRem, remTitle)
                                },
                                onUpdatePromiseStatus = { prmId, st, newDate ->
                                    ledgerViewModel.updatePromiseStatus(prmId, st, newDate)
                                },
                                onScheduleReminder = { lId, tType, tId, title, msg, whenMillis, repeat ->
                                    ledgerViewModel.scheduleReminder(lId, tType, tId, title, msg, whenMillis, repeat)
                                },
                                onSnoozeReminder = { rem, untilMillis ->
                                    ledgerViewModel.snoozeReminder(rem, untilMillis)
                                },
                                onCancelReminder = { rem ->
                                    ledgerViewModel.cancelReminder(rem)
                                }
                            )
                        }

                        composable(JeebakRoutes.PLANNING) {
                            FinancialPlanningScreen(
                                activePayableMinor = dashboardSummary.totalPayableMinor,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                people = allKnownPeople,
                                debts = debts,
                                creditLimitEvaluations = creditLimitEvaluations,
                                currencies = currencies,
                                savedPlans = financialPlans,
                                savingsGoals = savingsGoals,
                                incomeRecords = incomeRecords,
                                expenseRecords = expenseRecords,
                                onSavePlan = { name, cur, start, end, income, emergency ->
                                    ledgerViewModel.saveFinancialPlan(name, cur, start, end, income, emergency)
                                },
                                onSaveGoal = { name, cur, target, saved, targetDate ->
                                    ledgerViewModel.upsertSavingsGoal(
                                        name = name,
                                        currencyCode = cur,
                                        targetAmountMinor = target,
                                        savedAmountMinor = saved,
                                        targetDateMillis = targetDate
                                    )
                                },
                                onDeleteGoal = { goalId -> ledgerViewModel.deleteSavingsGoal(goalId) }
                            )
                        }

                        composable(
                            route = JeebakRoutes.STATEMENT_PREVIEW,
                            arguments = listOf(
                                navArgument("personId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val personId = entry.arguments?.getString("personId")
                            val targetPerson = remember(personId, people) {
                                people.firstOrNull { it.id == personId }
                            }
                            PdfStatementPreviewScreen(
                                accountOwnerName = userDisplayName,
                                selectedPerson = targetPerson,
                                transactions = transactions,
                                hideBalances = preferences.hideBalances,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onOpenPerson = { pId -> navController.navigate(JeebakRoutes.personProfile(pId)) },
                                allPeople = allKnownPeople,
                                debts = debts,
                                currencies = currencies,
                                ledgerFilter = ledgerFilter
                            )
                        }

                        composable(JeebakRoutes.DESIGN_SYSTEM) {
                            BrandSystemShowcaseScreen(
                                strings = strings,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(JeebakRoutes.CLOUD_SYNC) {
                            CloudSyncAndSharingScreen(
                                isSignedInWithGoogle = !isLocalOnly,
                                userName = userDisplayName,
                                userEmail = userEmail,
                                preferences = preferences,
                                syncUiState = syncUiState,
                                queueItems = syncQueueItems,
                                conflicts = syncConflicts,
                                sharedLedgers = sharedLedgers,
                                selectedLedgerMembers = selectedLedgerMembers,
                                selectedLedgerAudit = selectedLedgerAudit,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onConnectGoogle = onConnectGoogle,
                                onSignOut = onSignOut,
                                onToggleCloudSync = { prefsViewModel.setCloudSyncEnabled(it) },
                                onSyncNow = { ledgerViewModel.syncNow() },
                                onRetryFailed = { ledgerViewModel.retryFailedSync() },
                                onToggleSharedLedgers = { prefsViewModel.setSharedLedgersEnabled(it) },
                                onCreateSharedLedger = { name, cur -> ledgerViewModel.createSharedLedger(name, cur) },
                                onSelectSharedLedger = { ledger -> ledgerViewModel.loadSharedLedgerDetails(ledger) },
                                onInviteMember = { lId, ownerUid, email, role -> ledgerViewModel.inviteSharedMember(lId, ownerUid, email, role) },
                                onRevokeMember = { lId, mUid -> ledgerViewModel.revokeSharedMember(lId, mUid) },
                                onToggleAiConsent = { prefsViewModel.setAiDataConsentGranted(it) },
                                authBusy = authBusy,
                                authErrorMessage = authError,
                                onDismissAuthError = onDismissAuthError
                            )
                        }

                        composable(JeebakRoutes.SECURITY_BACKUP) {
                            SecurityBackupWidgetsScreen(
                                userId = userId,
                                preferences = preferences,
                                hasPinConfigured = hasPinConfigured,
                                biometricAvailability = biometricAvailability,
                                backupManager = backupManager,
                                strings = strings,
                                onBack = { navController.popBackStack() },
                                onSavePin = { pinChars ->
                                    val res = secureStorage.saveNewPin(pinChars)
                                    if (res.isSuccess) {
                                        prefsViewModel.setPinLockEnabled(true)
                                        onPinStateChanged()
                                    }
                                    res
                                },
                                onRemovePin = {
                                    secureStorage.clearPin()
                                    prefsViewModel.setPinLockEnabled(false)
                                    prefsViewModel.setBiometricEnabled(false)
                                    onPinStateChanged()
                                },
                                onSetBiometricEnabled = { prefsViewModel.setBiometricEnabled(it) },
                                onSetPrivacyModeEnabled = { prefsViewModel.setPrivacyModeEnabled(it) },
                                onSetLockScreenHideWidgets = { prefsViewModel.setLockScreenHideWidgets(it) },
                                onSetAppLockTimeout = { prefsViewModel.setAppLockTimeout(it) },
                                onLockNow = onLockNow,
                                onBackupStatusChanged = { ts, status, bytes ->
                                    prefsViewModel.setLastBackupInfo(ts, status, bytes)
                                },
                                onRefreshWidgets = {
                                    ledgerViewModel.viewModelScopeRefreshWidgets(appContext, userId)
                                },
                                onNotify = { msg -> ledgerViewModel.notifyMessage(msg) }
                            )
                        }
                    }
                }
            }
        }
    }
}
