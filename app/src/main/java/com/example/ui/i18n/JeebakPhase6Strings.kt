package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import com.example.domain.finance.ReportCategory
import com.example.domain.finance.StatementPeriodPreset

@Immutable
data class JeebakPhase6Strings(
    // Report categories
    val catSummary: String,
    val catReceivable: String,
    val catPayable: String,
    val catOverdue: String,
    val catPeopleBalances: String,
    val catTransactions: String,
    val catPayments: String,
    val catInstallments: String,
    val catCreditLimits: String,
    val catStatementsAction: String,
    // Filters & actions
    val currencyFilterLabel: String,
    val exportCsvAction: String,
    val exportPdfAction: String,
    val savePdfAction: String,
    val printPdfAction: String,
    val sharePdfAction: String,
    val generatePdfBusy: String,
    val exportSuccessSaved: String,
    val exportSuccessCsvSaved: String,
    val exportErrorGeneric: String,
    val printJobTitle: String,
    val openStatementAction: String,
    // Report KPIs & section labels
    val overdueTotalLabel: String,
    val paymentsReceivedLabel: String,
    val paymentsMadeLabel: String,
    val installmentsDueLabel: String,
    val installmentsPaidLabel: String,
    val installmentsOverdueLabel: String,
    val remainingLabel: String,
    val principalLabel: String,
    val noRecordsInCategory: String,
    val singleCurrencyReportNote: (String) -> String,
    val usagePercentLabel: (Int) -> String,
    // Statement period presets
    val periodThisMonth: String,
    val periodLast30Days: String,
    val periodLast90Days: String,
    val periodThisYear: String,
    val periodAllTime: String,
    // Statement configuration & fields
    val statementPersonSelector: String,
    val statementAllPeopleOption: String,
    val statementBusinessNameLabel: String,
    val statementNotesLabel: String,
    val statementNotesPlaceholder: String,
    val statementPeriodLabel: String,
    val statementIssueDateLabel: String,
    val statementNumberLabel: String,
    val statementLedgerLabel: String,
    val statementLedgerAll: String,
    val statementLedgerPersonal: String,
    val statementLedgerBusiness: String,
    val statementAdditionsLabel: String,
    val statementColRef: String,
    val statementReversedBadge: String,
    val statementMathVerified: String,
    val statementMathCheckWarning: String,
    val statementPageXofY: (Int, Int) -> String,
    val statementA4Badge: String,
    val statementTotalsRowLabel: String,
    val statementNoTxInPeriod: String,
    val statementReceivableBalanceLabel: String,
    val statementPayableBalanceLabel: String,
    val statementReversedNote: (Int) -> String
) {
    fun categoryLabel(category: ReportCategory): String = when (category) {
        ReportCategory.SUMMARY -> catSummary
        ReportCategory.RECEIVABLE -> catReceivable
        ReportCategory.PAYABLE -> catPayable
        ReportCategory.OVERDUE -> catOverdue
        ReportCategory.PEOPLE_BALANCES -> catPeopleBalances
        ReportCategory.TRANSACTIONS -> catTransactions
        ReportCategory.PAYMENTS -> catPayments
        ReportCategory.INSTALLMENTS -> catInstallments
        ReportCategory.CREDIT_LIMITS -> catCreditLimits
    }

    fun periodPresetLabel(preset: StatementPeriodPreset): String = when (preset) {
        StatementPeriodPreset.THIS_MONTH -> periodThisMonth
        StatementPeriodPreset.LAST_30_DAYS -> periodLast30Days
        StatementPeriodPreset.LAST_90_DAYS -> periodLast90Days
        StatementPeriodPreset.THIS_YEAR -> periodThisYear
        StatementPeriodPreset.ALL_TIME -> periodAllTime
    }
}

val ArabicJeebakPhase6Strings = JeebakPhase6Strings(
    catSummary = "الملخص العام",
    catReceivable = "مستحق لي",
    catPayable = "مستحق عليّ",
    catOverdue = "المتأخرة",
    catPeopleBalances = "أرصدة الأشخاص",
    catTransactions = "سجل الحركات",
    catPayments = "المدفوعات",
    catInstallments = "الأقساط",
    catCreditLimits = "الحدود الائتمانية",
    catStatementsAction = "كشوف الحساب PDF",
    currencyFilterLabel = "العملة",
    exportCsvAction = "تصدير CSV",
    exportPdfAction = "تصدير PDF",
    savePdfAction = "حفظ PDF",
    printPdfAction = "طباعة",
    sharePdfAction = "مشاركة PDF",
    generatePdfBusy = "جارٍ تجهيز ملف A4...",
    exportSuccessSaved = "تم حفظ كشف الحساب PDF بنجاح",
    exportSuccessCsvSaved = "تم تصدير ملف CSV الجاهز للجداول بنجاح",
    exportErrorGeneric = "تعذر إنشاء أو تصدير الملف. يرجى المحاولة مجدداً.",
    printJobTitle = "كشف حساب جيبك",
    openStatementAction = "فتح الكشف",
    overdueTotalLabel = "إجمالي المتأخرات",
    paymentsReceivedLabel = "تحصيلات مستلمة",
    paymentsMadeLabel = "دفعات مسددة",
    installmentsDueLabel = "إجمالي الأقساط",
    installmentsPaidLabel = "الأقساط المدفوعة",
    installmentsOverdueLabel = "أقساط متأخرة",
    remainingLabel = "المتبقي",
    principalLabel = "الأصل",
    noRecordsInCategory = "لا توجد سجلات ضمن هذه العملة والفترة المحددة.",
    singleCurrencyReportNote = { cur -> "يعرض هذا التقرير بيانات عملة $cur فقط دون خلط العملات." },
    usagePercentLabel = { pct -> "الاستخدام: $pct%" },
    periodThisMonth = "هذا الشهر",
    periodLast30Days = "آخر 30 يوماً",
    periodLast90Days = "آخر 90 يوماً",
    periodThisYear = "هذه السنة",
    periodAllTime = "الكل",
    statementPersonSelector = "صاحب الحساب المقابل",
    statementAllPeopleOption = "جميع الأشخاص (كشف موحد)",
    statementBusinessNameLabel = "اسم الدفتر / النشاط",
    statementNotesLabel = "ملاحظات الكشف (اختياري)",
    statementNotesPlaceholder = "مثال: يرجى مراجعة الرصيد خلال 7 أيام عمل",
    statementPeriodLabel = "الفترة",
    statementIssueDateLabel = "تاريخ الإصدار",
    statementNumberLabel = "رقم الكشف",
    statementLedgerLabel = "نوع الدفتر",
    statementLedgerAll = "الدفتر الموحد (شخصي + تجاري)",
    statementLedgerPersonal = "الدفتر الشخصي",
    statementLedgerBusiness = "الدفتر التجاري",
    statementAdditionsLabel = "الإضافات (مدين)",
    statementColRef = "المرجع",
    statementReversedBadge = "معكوس",
    statementMathVerified = "تطابق حسابي موثق (الافتتاحي + الإضافات − الدفعات = الختامي)",
    statementMathCheckWarning = "تنبيه: يرجى مراجعة تسلسل الأرصدة",
    statementPageXofY = { page, total -> "صفحة $page من $total" },
    statementA4Badge = "PDF • A4 RTL",
    statementTotalsRowLabel = "الإجمالي",
    statementNoTxInPeriod = "لا توجد حركات خلال هذه الفترة (يُعرض الرصيد الافتتاحي فقط).",
    statementReceivableBalanceLabel = "متبقي لك",
    statementPayableBalanceLabel = "متبقي عليك",
    statementReversedNote = { n -> "تتضمن هذه الفترة $n حركة معكوسة معروضة للتدقيق ولا تؤثر على الإجماليات." }
)

val EnglishJeebakPhase6Strings = JeebakPhase6Strings(
    catSummary = "Overview",
    catReceivable = "Owed to Me",
    catPayable = "I Owe",
    catOverdue = "Overdue",
    catPeopleBalances = "People Balances",
    catTransactions = "Transactions",
    catPayments = "Payments",
    catInstallments = "Installments",
    catCreditLimits = "Credit Limits",
    catStatementsAction = "PDF Statements",
    currencyFilterLabel = "Currency",
    exportCsvAction = "Export CSV",
    exportPdfAction = "Export PDF",
    savePdfAction = "Save PDF",
    printPdfAction = "Print",
    sharePdfAction = "Share PDF",
    generatePdfBusy = "Generating A4 PDF...",
    exportSuccessSaved = "PDF statement saved successfully",
    exportSuccessCsvSaved = "Spreadsheet-ready CSV exported successfully",
    exportErrorGeneric = "Could not generate or export the file. Please try again.",
    printJobTitle = "JEEBAK Account Statement",
    openStatementAction = "Open Statement",
    overdueTotalLabel = "Overdue Total",
    paymentsReceivedLabel = "Payments Received",
    paymentsMadeLabel = "Payments Made",
    installmentsDueLabel = "Total Installments",
    installmentsPaidLabel = "Installments Paid",
    installmentsOverdueLabel = "Overdue Installments",
    remainingLabel = "Remaining",
    principalLabel = "Principal",
    noRecordsInCategory = "No records found for this currency and period.",
    singleCurrencyReportNote = { cur -> "Scoped strictly to $cur — currencies are never mixed." },
    usagePercentLabel = { pct -> "Used: $pct%" },
    periodThisMonth = "This Month",
    periodLast30Days = "Last 30 Days",
    periodLast90Days = "Last 90 Days",
    periodThisYear = "This Year",
    periodAllTime = "All Time",
    statementPersonSelector = "Counterparty",
    statementAllPeopleOption = "All Counterparties (Consolidated)",
    statementBusinessNameLabel = "Ledger / Business Name",
    statementNotesLabel = "Statement Notes (optional)",
    statementNotesPlaceholder = "e.g., Please review and confirm within 7 business days",
    statementPeriodLabel = "Period",
    statementIssueDateLabel = "Issue Date",
    statementNumberLabel = "Statement #",
    statementLedgerLabel = "Ledger",
    statementLedgerAll = "Consolidated (Personal + Business)",
    statementLedgerPersonal = "Personal Ledger",
    statementLedgerBusiness = "Business Ledger",
    statementAdditionsLabel = "Additions (Debit)",
    statementColRef = "Ref",
    statementReversedBadge = "Reversed",
    statementMathVerified = "Math verified (Opening + Additions − Payments = Closing)",
    statementMathCheckWarning = "Warning: please verify running balance sequence",
    statementPageXofY = { page, total -> "Page $page of $total" },
    statementA4Badge = "PDF • A4 LTR",
    statementTotalsRowLabel = "Totals",
    statementNoTxInPeriod = "No transactions in this period (opening balance carried forward).",
    statementReceivableBalanceLabel = "Open Receivable",
    statementPayableBalanceLabel = "Open Payable",
    statementReversedNote = { n -> "Includes $n reversed audit entries excluded from totals." }
)

val JeebakStrings.p6: JeebakPhase6Strings
    get() = if (isArabic) ArabicJeebakPhase6Strings else EnglishJeebakPhase6Strings
