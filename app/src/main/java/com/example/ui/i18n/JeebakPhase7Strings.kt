package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import com.example.domain.finance.AllocationBucket
import com.example.domain.finance.DailyBudgetStatus
import com.example.domain.finance.PlannedActualStatus
import com.example.domain.finance.PlannerPriorityWeight
import com.example.domain.finance.PlannerWarningCode
import com.example.domain.finance.PriorityReasonCode
import com.example.domain.finance.SavingsGoalTrackStatus

@Immutable
data class JeebakPhase7Strings(
    // Tabs
    val tabOverview: String,
    val tabPriorities: String,
    val tabGoalsTrack: String,
    val tabWhatIf: String,
    // Non-mutating notice
    val simulationSafeNotice: String,
    // Classification cards
    val classActualCash: String,
    val classReserved: String,
    val classUnallocated: String,
    val classReceivablesNotCash: String,
    val classLiabilities: String,
    val classExpectedIncome: String,
    val classShortfall: String,
    val notCashBadge: String,
    // Setup sheet fields
    val actualCashLabel: String,
    val expectedIncomeLabel: String,
    val essentialExpensesLabel: String,
    val dailyLivingPlannedLabel: String,
    val dailySpentSoFarLabel: String,
    val dailySpentTodayLabel: String,
    val emergencyContributionLabel: String,
    val priorityModeLabel: String,
    val weightDebtFirst: String,
    val weightBalanced: String,
    val weightSavingsFirst: String,
    val savePlanToDbAction: String,
    val planSavedFeedback: String,
    // Buckets
    val bucketEssentials: String,
    val bucketDebts: String,
    val bucketEmergency: String,
    val bucketSavingsGoals: String,
    val bucketDailyLiving: String,
    val bucketUnallocated: String,
    // Daily budget
    val dailyBudgetTitle: String,
    val dailySpentLabel: String,
    val dailyRemainingLabel: String,
    val dailyVarianceLabel: String,
    val dailyTodayLeftLabel: String,
    val statusOnTrack: String,
    val statusCaution: String,
    val statusOverBudget: String,
    // Priorities
    val prioritiesTitle: String,
    val prioritiesEmpty: String,
    val recommendedPayLabel: String,
    val boostPriorityAction: String,
    val clearPriorityAction: String,
    val reasonOverdue: (Int) -> String,
    val reasonDueVerySoon: (Int) -> String,
    val reasonDueThisWeek: (Int) -> String,
    val reasonDueSoon: (Int) -> String,
    val reasonCreditReached: (Int) -> String,
    val reasonCreditHigh: (Int) -> String,
    val reasonCreditWarning: (Int) -> String,
    val reasonUserTop: (Int) -> String,
    val reasonFullCash: String,
    val reasonPartialCash: String,
    val reasonDeferred: String,
    // Goals & Tracking
    val savingsGoalsTitle: String,
    val addGoalAction: String,
    val goalNameLabel: String,
    val goalTargetLabel: String,
    val goalSavedLabel: String,
    val goalDaysUntilLabel: String,
    val goalRequiredPerDay: (String) -> String,
    val goalRecommendedAlloc: (String) -> String,
    val goalCompleted: String,
    val goalOnTrack: String,
    val goalBehind: String,
    val goalUnfunded: String,
    val noGoalsYet: String,
    val deleteAction: String,
    val goalSavedFeedback: String,
    val plannedVsActualTitle: String,
    val colPlanned: String,
    val colActual: String,
    val colDiff: String,
    val pvaCompleted: String,
    val pvaOverSpent: String,
    val pvaUnderFunded: String,
    // Warnings
    val warnEssentials: String,
    val warnDebts: String,
    val warnEmergency: String,
    val warnDailyExceeded: String,
    val warnReceivablesNotCash: String,
    val warnExpectedIncomeNotCash: String,
    val warnSavingsShortfall: String,
    // What-If Simulator
    val whatIfTitle: String,
    val whatIfSubtitle: String,
    val scenarioFullPayoff: String,
    val scenarioPartialPayoff: String,
    val scenarioHigherSavings: String,
    val scenarioLowerDaily: String,
    val scenarioExtendPeriod: String,
    val scenarioDelayPurchase: String,
    val scenarioDelayIncome: String,
    val scenarioAmountInputLabel: String,
    val scenarioDaysInputLabel: String,
    val deltaDailyAllowance: String,
    val deltaUnallocated: String,
    val deltaDebtTotal: String,
    val deltaSavingsAlloc: String,
    val deltaShortfall: String,
    val baselineLabel: String,
    val simulatedLabel: String,
    val noDebtsForScenario: String,
    // Essentials quick CRUD
    val addEssentialAction: String,
    val essentialTitleLabel: String,
    val essentialPaidBadge: String
) {
    fun bucketLabel(bucket: AllocationBucket): String = when (bucket) {
        AllocationBucket.ESSENTIALS -> bucketEssentials
        AllocationBucket.DEBTS -> bucketDebts
        AllocationBucket.EMERGENCY -> bucketEmergency
        AllocationBucket.SAVINGS_GOALS -> bucketSavingsGoals
        AllocationBucket.DAILY_LIVING -> bucketDailyLiving
        AllocationBucket.UNALLOCATED -> bucketUnallocated
    }

    fun weightLabel(weight: PlannerPriorityWeight): String = when (weight) {
        PlannerPriorityWeight.DEBT_FIRST -> weightDebtFirst
        PlannerPriorityWeight.BALANCED -> weightBalanced
        PlannerPriorityWeight.SAVINGS_FIRST -> weightSavingsFirst
    }

    fun dailyStatusLabel(status: DailyBudgetStatus): String = when (status) {
        DailyBudgetStatus.ON_TRACK -> statusOnTrack
        DailyBudgetStatus.CAUTION -> statusCaution
        DailyBudgetStatus.OVER_BUDGET -> statusOverBudget
    }

    fun goalStatusLabel(status: SavingsGoalTrackStatus): String = when (status) {
        SavingsGoalTrackStatus.COMPLETED -> goalCompleted
        SavingsGoalTrackStatus.ON_TRACK -> goalOnTrack
        SavingsGoalTrackStatus.BEHIND -> goalBehind
        SavingsGoalTrackStatus.UNFUNDED -> goalUnfunded
    }

    fun pvaStatusLabel(status: PlannedActualStatus): String = when (status) {
        PlannedActualStatus.ON_TRACK -> statusOnTrack
        PlannedActualStatus.COMPLETED -> pvaCompleted
        PlannedActualStatus.OVER_SPENT -> pvaOverSpent
        PlannedActualStatus.UNDER_FUNDED -> pvaUnderFunded
    }

    fun reasonLabel(code: PriorityReasonCode, value: Int): String = when (code) {
        PriorityReasonCode.OVERDUE -> reasonOverdue(value)
        PriorityReasonCode.DUE_VERY_SOON -> reasonDueVerySoon(value)
        PriorityReasonCode.DUE_THIS_WEEK -> reasonDueThisWeek(value)
        PriorityReasonCode.DUE_SOON -> reasonDueSoon(value)
        PriorityReasonCode.CREDIT_PRESSURE_REACHED -> reasonCreditReached(value)
        PriorityReasonCode.CREDIT_PRESSURE_HIGH -> reasonCreditHigh(value)
        PriorityReasonCode.CREDIT_PRESSURE_WARNING -> reasonCreditWarning(value)
        PriorityReasonCode.USER_TOP_PRIORITY -> reasonUserTop(value)
        PriorityReasonCode.FULL_CASH_AVAILABLE -> reasonFullCash
        PriorityReasonCode.PARTIAL_CASH_ONLY -> reasonPartialCash
        PriorityReasonCode.DEFERRED_INSUFFICIENT_CASH -> reasonDeferred
    }

    fun warningLabel(code: PlannerWarningCode): String = when (code) {
        PlannerWarningCode.INSUFFICIENT_CASH_FOR_ESSENTIALS -> warnEssentials
        PlannerWarningCode.INSUFFICIENT_CASH_FOR_DEBTS -> warnDebts
        PlannerWarningCode.EMERGENCY_UNDERFUNDED -> warnEmergency
        PlannerWarningCode.DAILY_BUDGET_EXCEEDED -> warnDailyExceeded
        PlannerWarningCode.RECEIVABLES_NOT_CASH_NOTICE -> warnReceivablesNotCash
        PlannerWarningCode.EXPECTED_INCOME_NOT_CASH_NOTICE -> warnExpectedIncomeNotCash
        PlannerWarningCode.SAVINGS_SHORTFALL -> warnSavingsShortfall
    }
}

val ArabicJeebakPhase7Strings = JeebakPhase7Strings(
    tabOverview = "الملخص",
    tabPriorities = "الأولويات",
    tabGoalsTrack = "الأهداف والتتبع",
    tabWhatIf = "ماذا لو؟",
    simulationSafeNotice = "محرك التخطيط شفاف وغير مدمر — لا يُنفذ أي دفعات تلقائية ولا يغيّر أرصدة الديون أثناء المحاكاة.",
    classActualCash = "النقد الفعلي",
    classReserved = "مبلغ محجوز",
    classUnallocated = "غير مخصص",
    classReceivablesNotCash = "مستحق لك (ليست نقداً)",
    classLiabilities = "الالتزامات",
    classExpectedIncome = "دخل متوقع",
    classShortfall = "عجز التخطيط",
    notCashBadge = "ليست سيولة",
    actualCashLabel = "النقد الفعلي المتاح حالياً",
    expectedIncomeLabel = "الدخل القادم المتوقع",
    essentialExpensesLabel = "إجمالي المصروفات الأساسية",
    dailyLivingPlannedLabel = "ميزانية المعيشة اليومية المخططة",
    dailySpentSoFarLabel = "المنفق في الفترة حتى الآن",
    dailySpentTodayLabel = "المنفق اليوم",
    emergencyContributionLabel = "قسط تعزيز الطوارئ لهذه الفترة",
    priorityModeLabel = "سياسة الأولوية",
    weightDebtFirst = "الديون أولاً",
    weightBalanced = "متوازن",
    weightSavingsFirst = "الادخار أولاً",
    savePlanToDbAction = "حفظ الخطة محلياً",
    planSavedFeedback = "تم حفظ الخطة المالية بنجاح",
    bucketEssentials = "الأساسيات",
    bucketDebts = "سداد الديون",
    bucketEmergency = "احتياطي الطوارئ",
    bucketSavingsGoals = "أهداف الادخار",
    bucketDailyLiving = "المعيشة اليومية",
    bucketUnallocated = "غير مخصص",
    dailyBudgetTitle = "ميزانية الصرف اليومي",
    dailySpentLabel = "المنفق",
    dailyRemainingLabel = "المتبقي",
    dailyVarianceLabel = "الانحراف",
    dailyTodayLeftLabel = "متبقي اليوم",
    statusOnTrack = "على المسار",
    statusCaution = "تنبيه",
    statusOverBudget = "تجاوز",
    prioritiesTitle = "ترتيب سداد الالتزامات",
    prioritiesEmpty = "لا توجد التزامات قائمة بهذه العملة حالياً.",
    recommendedPayLabel = "المقترح سداده",
    boostPriorityAction = "رفع الأولوية",
    clearPriorityAction = "إلغاء",
    reasonOverdue = { d -> "متأخر $d يوم" },
    reasonDueVerySoon = { d -> "يستحق خلال $d يوم" },
    reasonDueThisWeek = { d -> "يستحق هذا الأسبوع ($d يوم)" },
    reasonDueSoon = { d -> "قريب الاستحقاق ($d يوم)" },
    reasonCreditReached = { p -> "الحد الائتماني $p%" },
    reasonCreditHigh = { p -> "ضغط ائتمان مرتفع $p%" },
    reasonCreditWarning = { p -> "تحذير ائتمان $p%" },
    reasonUserTop = { r -> "أولوية المستخدم #$r" },
    reasonFullCash = "تغطية نقدية كاملة",
    reasonPartialCash = "تخصيص جزئي فقط",
    reasonDeferred = "مؤجل لعدم كفاية النقد",
    savingsGoalsTitle = "أهداف الادخار",
    addGoalAction = "هدف جديد",
    goalNameLabel = "اسم الهدف",
    goalTargetLabel = "المبلغ المستهدف",
    goalSavedLabel = "الرصيد الحالي",
    goalDaysUntilLabel = "أيام حتى الموعد (اختياري)",
    goalRequiredPerDay = { amt -> "المطلوب يومياً: $amt" },
    goalRecommendedAlloc = { amt -> "المخصص بالخطة: $amt" },
    goalCompleted = "مكتمل",
    goalOnTrack = "على المسار",
    goalBehind = "يحتاج تعزيز",
    goalUnfunded = "غير ممول حالياً",
    noGoalsYet = "لا توجد أهداف ادخار بهذه العملة بعد.",
    deleteAction = "حذف",
    goalSavedFeedback = "تم حفظ هدف الادخار",
    plannedVsActualTitle = "المخطط مقابل الفعلي",
    colPlanned = "المخطط",
    colActual = "الفعلي",
    colDiff = "الفرق",
    pvaCompleted = "مكتمل",
    pvaOverSpent = "تجاوز",
    pvaUnderFunded = "غير منفذ",
    warnEssentials = "النقد الفعلي لا يكفي لتغطية جميع المصروفات الأساسية.",
    warnDebts = "النقد الفعلي لا يكفي لسداد كامل الالتزامات القائمة دفعة واحدة.",
    warnEmergency = "احتياطي الطوارئ لم يصل للمستهدف بعد.",
    warnDailyExceeded = "الصرف الفعلي يتجاوز الوتيرة المخططة للميزانية اليومية.",
    warnReceivablesNotCash = "المبالغ المستحقة لك مصنفة منفصلة وليست سيولة نقدية متاحة حتى تُحصّل.",
    warnExpectedIncomeNotCash = "الدخل القادم المتوقع لا يُحسب ضمن النقد الحالي حتى استلامه فعلياً.",
    warnSavingsShortfall = "لم يتبقَّ نقد كافٍ لتمويل كامل أهداف الادخار في هذه الفترة.",
    whatIfTitle = "مختبر سيناريوهات (ماذا لو؟)",
    whatIfSubtitle = "قارن أثر أي قرار مالي على خطتك فوراً دون تعديل أي بيانات فعلية.",
    scenarioFullPayoff = "سداد كامل لدين",
    scenarioPartialPayoff = "سداد جزئي",
    scenarioHigherSavings = "زيادة الادخار",
    scenarioLowerDaily = "خفض الصرف اليومي",
    scenarioExtendPeriod = "تمديد الفترة",
    scenarioDelayPurchase = "تأجيل عملية شراء",
    scenarioDelayIncome = "تأخر الدخل",
    scenarioAmountInputLabel = "المبلغ",
    scenarioDaysInputLabel = "عدد الأيام",
    deltaDailyAllowance = "التغير في المسموح اليومي",
    deltaUnallocated = "التغير في غير المخصص",
    deltaDebtTotal = "التغير في الديون",
    deltaSavingsAlloc = "التغير في الادخار",
    deltaShortfall = "التغير في العجز",
    baselineLabel = "الحالي",
    simulatedLabel = "المحاكاة",
    noDebtsForScenario = "لا توجد ديون عليك لاختبار هذا السيناريو.",
    addEssentialAction = "مصروف أساسي",
    essentialTitleLabel = "اسم المصروف",
    essentialPaidBadge = "مدفوع"
)

val EnglishJeebakPhase7Strings = JeebakPhase7Strings(
    tabOverview = "Overview",
    tabPriorities = "Priorities",
    tabGoalsTrack = "Goals & Track",
    tabWhatIf = "What-If",
    simulationSafeNotice = "Transparent non-destructive planner — never executes payments or mutates debt balances during simulation.",
    classActualCash = "Actual Cash",
    classReserved = "Reserved",
    classUnallocated = "Unallocated",
    classReceivablesNotCash = "Receivables (Not Cash)",
    classLiabilities = "Liabilities",
    classExpectedIncome = "Expected Income",
    classShortfall = "Plan Shortfall",
    notCashBadge = "Not Cash",
    actualCashLabel = "Actual Liquid Cash on Hand",
    expectedIncomeLabel = "Expected Next Income",
    essentialExpensesLabel = "Total Essential Expenses",
    dailyLivingPlannedLabel = "Planned Daily Living Pool",
    dailySpentSoFarLabel = "Actual Spent So Far",
    dailySpentTodayLabel = "Actual Spent Today",
    emergencyContributionLabel = "Emergency Contribution This Period",
    priorityModeLabel = "Priority Policy",
    weightDebtFirst = "Debt First",
    weightBalanced = "Balanced",
    weightSavingsFirst = "Savings First",
    savePlanToDbAction = "Save Plan",
    planSavedFeedback = "Financial plan saved locally",
    bucketEssentials = "Essentials",
    bucketDebts = "Debt Repayments",
    bucketEmergency = "Emergency Reserve",
    bucketSavingsGoals = "Savings Goals",
    bucketDailyLiving = "Daily Living",
    bucketUnallocated = "Unallocated",
    dailyBudgetTitle = "Daily Spending Budget",
    dailySpentLabel = "Spent",
    dailyRemainingLabel = "Remaining",
    dailyVarianceLabel = "Variance",
    dailyTodayLeftLabel = "Today Left",
    statusOnTrack = "On Track",
    statusCaution = "Caution",
    statusOverBudget = "Over Budget",
    prioritiesTitle = "Repayment Priorities",
    prioritiesEmpty = "No open liabilities in this currency.",
    recommendedPayLabel = "Recommended",
    boostPriorityAction = "Top Priority",
    clearPriorityAction = "Clear",
    reasonOverdue = { d -> "Overdue by ${d}d" },
    reasonDueVerySoon = { d -> "Due in ${d}d" },
    reasonDueThisWeek = { d -> "Due this week (${d}d)" },
    reasonDueSoon = { d -> "Upcoming (${d}d)" },
    reasonCreditReached = { p -> "Credit limit $p%" },
    reasonCreditHigh = { p -> "High credit pressure $p%" },
    reasonCreditWarning = { p -> "Credit alert $p%" },
    reasonUserTop = { r -> "User priority #$r" },
    reasonFullCash = "Fully funded",
    reasonPartialCash = "Partial allocation",
    reasonDeferred = "Deferred (insufficient cash)",
    savingsGoalsTitle = "Savings Goals",
    addGoalAction = "New Goal",
    goalNameLabel = "Goal Name",
    goalTargetLabel = "Target Amount",
    goalSavedLabel = "Current Saved",
    goalDaysUntilLabel = "Days Until Target (optional)",
    goalRequiredPerDay = { amt -> "Needed/day: $amt" },
    goalRecommendedAlloc = { amt -> "Planned alloc: $amt" },
    goalCompleted = "Completed",
    goalOnTrack = "On Track",
    goalBehind = "Behind",
    goalUnfunded = "Unfunded",
    noGoalsYet = "No savings goals in this currency yet.",
    deleteAction = "Delete",
    goalSavedFeedback = "Savings goal saved",
    plannedVsActualTitle = "Planned vs Actual",
    colPlanned = "Planned",
    colActual = "Actual",
    colDiff = "Diff",
    pvaCompleted = "Completed",
    pvaOverSpent = "Over Spent",
    pvaUnderFunded = "Pending",
    warnEssentials = "Actual cash cannot cover all unpaid essential expenses.",
    warnDebts = "Actual cash cannot settle all open liabilities right now.",
    warnEmergency = "Emergency reserve is below your target.",
    warnDailyExceeded = "Actual spending is running ahead of your daily budget pace.",
    warnReceivablesNotCash = "Receivables are classified separately and never counted as spendable cash until collected.",
    warnExpectedIncomeNotCash = "Expected future income is excluded from liquid cash until actually received.",
    warnSavingsShortfall = "Remaining cash is insufficient to fully fund all savings goals this period.",
    whatIfTitle = "What-If Scenario Lab",
    whatIfSubtitle = "Test decisions instantly with zero changes to real ledger records.",
    scenarioFullPayoff = "Full Payoff",
    scenarioPartialPayoff = "Partial Payoff",
    scenarioHigherSavings = "Higher Savings",
    scenarioLowerDaily = "Lower Daily Spend",
    scenarioExtendPeriod = "Longer Period",
    scenarioDelayPurchase = "Delay Purchase",
    scenarioDelayIncome = "Delayed Income",
    scenarioAmountInputLabel = "Amount",
    scenarioDaysInputLabel = "Days",
    deltaDailyAllowance = "Daily Allowance Δ",
    deltaUnallocated = "Unallocated Cash Δ",
    deltaDebtTotal = "Liabilities Δ",
    deltaSavingsAlloc = "Savings Alloc Δ",
    deltaShortfall = "Shortfall Δ",
    baselineLabel = "Current",
    simulatedLabel = "Simulated",
    noDebtsForScenario = "No open liabilities to simulate this scenario.",
    addEssentialAction = "Essential",
    essentialTitleLabel = "Expense Name",
    essentialPaidBadge = "Paid"
)

val JeebakStrings.p7: JeebakPhase7Strings
    get() = if (isArabic) ArabicJeebakPhase7Strings else EnglishJeebakPhase7Strings
