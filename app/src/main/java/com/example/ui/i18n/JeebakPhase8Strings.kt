package com.example.ui.i18n

import com.example.domain.sync.ConflictResolution
import com.example.domain.sync.SharedLedgerRole

data class JeebakPhase8Strings(
    val continueLocallyCta: String,
    val localOnlyNoticeShort: String,
    val screenTitle: String,
    val screenSubtitle: String,
    val settingsRowTitle: String,
    val settingsRowSubtitle: String,
    val authSectionTitle: String,
    val signedInLabel: String,
    val localOnlyModeTitle: String,
    val localOnlyModeBody: String,
    val connectGoogleButton: String,
    val reconnectSessionButton: String,
    val switchToLocalOnlyButton: String,
    val syncSectionTitle: String,
    val syncToggleTitle: String,
    val syncToggleSubtitle: String,
    val statusLocalOnly: String,
    val statusSynced: String,
    val statusSyncing: String,
    val statusPending: (Int) -> String,
    val statusFailed: (Int, Int) -> String,
    val lastSyncedNever: String,
    val lastSyncedAt: (String) -> String,
    val syncNowButton: String,
    val retryFailedButton: String,
    val queueSummaryTitle: String,
    val queueEmptyLabel: String,
    val conflictsTitle: String,
    val noConflictsLabel: String,
    val resolutionLabel: (ConflictResolution) -> String,
    val sharedSectionTitle: String,
    val sharedToggleTitle: String,
    val sharedToggleSubtitle: String,
    val sharedRequiresGoogleNotice: String,
    val createSharedLedgerButton: String,
    val ledgerNameLabel: String,
    val inviteMemberButton: String,
    val inviteEmailLabel: String,
    val roleLabel: (SharedLedgerRole) -> String,
    val revokeButton: String,
    val revokedBadge: String,
    val auditLogTitle: String,
    val noSharedLedgersLabel: String,
    val privacySectionTitle: String,
    val attachmentsLocalOnlyNote: String,
    val aiConsentTitle: String,
    val aiConsentSubtitle: String,
    val freeTierCostTitle: String,
    val freeTierCostBody: String,
    val sharedLedgerCreatedFeedback: String,
    val inviteSentFeedback: String,
    val memberRevokedFeedback: String,
    val retriesQueuedFeedback: (Int) -> String,
    val cancelLabel: String,
    val saveLabel: String
)

val ArabicJeebakPhase8Strings = JeebakPhase8Strings(
    continueLocallyCta = "المتابعة بدون اتصال (وضع محلي)",
    localOnlyNoticeShort = "جميع بياناتك محفوظة بأمان على جهازك بدون الحاجة لتسجيل الدخول.",
    screenTitle = "المزامنة السحابية والمشاركة",
    screenSubtitle = "محلي أولاً • مجاني على خطة Spark",
    settingsRowTitle = "المزامنة السحابية والمشاركة",
    settingsRowSubtitle = "حالة القائمة، التعارضات، الدفاتر المشتركة، والخصوصية",
    authSectionTitle = "حساب Google والجلسة",
    signedInLabel = "متصل بحساب Google",
    localOnlyModeTitle = "وضع الجهاز المحلي (غير متصل)",
    localOnlyModeBody = "التطبيق يعمل بالكامل محلياً باستخدام قاعدة Room. لا يتم إرسال أي بيانات للسحابة حتى تربط حساب Google.",
    connectGoogleButton = "ربط حساب Google للمزامنة",
    reconnectSessionButton = "تحديث الجلسة",
    switchToLocalOnlyButton = "الاستمرار في الوضع المحلي",
    syncSectionTitle = "قائمة المزامنة (Room ↔ Firestore)",
    syncToggleTitle = "تفعيل المزامنة السحابية الاختيارية",
    syncToggleSubtitle = "مزامنة بدفعات محدودة ومنع تكرار العمليات",
    statusLocalOnly = "محلي فقط — لا توجد اتصالات سحابية",
    statusSynced = "مزامن بالكامل",
    statusSyncing = "جارٍ تنفيذ قائمة المزامنة...",
    statusPending = { n -> "بانتظار المزامنة: $n عملية" },
    statusFailed = { pending, failed -> "معلق: $pending • فشل: $failed" },
    lastSyncedNever = "آخر مزامنة: لم تتم بعد",
    lastSyncedAt = { t -> "آخر مزامنة: $t" },
    syncNowButton = "مزامنة الآن",
    retryFailedButton = "إعادة محاولة الفاشلة",
    queueSummaryTitle = "العمليات النشطة والفاشلة",
    queueEmptyLabel = "لا توجد عمليات معلقة أو فاشلة.",
    conflictsTitle = "سجل حل التعارضات (آمن وحتمي)",
    noConflictsLabel = "لا توجد تعارضات مسجلة.",
    resolutionLabel = { r ->
        when (r) {
            ConflictResolution.PENDING -> "قيد المراجعة"
            ConflictResolution.LOCAL_WON -> "اعتماد النسخة المحلية"
            ConflictResolution.REMOTE_WON -> "اعتماد النسخة السحابية"
            ConflictResolution.MERGED_IMMUTABLE -> "دمج سجل غير قابل للتعديل"
            ConflictResolution.DUPLICATE_IGNORED -> "تجاهل معرّف مكرر"
        }
    },
    sharedSectionTitle = "الدفاتر المشتركة (موقوف افتراضياً)",
    sharedToggleTitle = "تفعيل الدفاتر المشتركة",
    sharedToggleSubtitle = "صلاحيات مالك / مدير / محرر / مشاهد مع سجل تدقيق",
    sharedRequiresGoogleNotice = "يتطلب تفعيل الدفاتر المشتركة تسجيل الدخول بحساب Google. الدفاتر الخاصة تبقى معزولة تماماً.",
    createSharedLedgerButton = "إنشاء دفتر مشترك",
    ledgerNameLabel = "اسم الدفتر المشترك",
    inviteMemberButton = "دعوة عضو",
    inviteEmailLabel = "البريد الإلكتروني للعضو",
    roleLabel = { r ->
        when (r) {
            SharedLedgerRole.OWNER -> "مالك"
            SharedLedgerRole.MANAGER -> "مدير"
            SharedLedgerRole.EDITOR -> "محرر"
            SharedLedgerRole.VIEWER -> "مشاهد"
        }
    },
    revokeButton = "إلغاء الوصول",
    revokedBadge = "ملغى",
    auditLogTitle = "سجل التدقيق غير القابل للتعديل",
    noSharedLedgersLabel = "لا توجد دفاتر مشتركة بعد.",
    privacySectionTitle = "الخصوصية والتحكم في التكاليف",
    attachmentsLocalOnlyNote = "المرفقات الخاصة (الصور وملفات PDF) تبقى على جهازك فقط ولا يتم رفعها تلقائياً أبداً.",
    aiConsentTitle = "موافقة مشاركة البيانات مع الذكاء الاصطناعي",
    aiConsentSubtitle = "موقوفة افتراضياً — لا يتم إرسال أي سجل مالي لأي خدمة خارجية بدون إذنك الصريح.",
    freeTierCostTitle = "ضبط استهلاك الخطة المجانية (Spark)",
    freeTierCostBody = "يستخدم التطبيق دفعات محدودة (25 عملية كحد أقصى) وتأخير تصاعدي عند الفشل ومزامنة يدوية/مجدولة للبقاء ضمن الحصة المجانية. لن يتم تفعيل أي خدمة مدفوعة بدون موافقتك.",
    sharedLedgerCreatedFeedback = "تم إنشاء الدفتر المشترك بنجاح.",
    inviteSentFeedback = "تم إنشاء الدعوة وتسجيلها في سجل التدقيق.",
    memberRevokedFeedback = "تم إلغاء وصول العضو فوراً.",
    retriesQueuedFeedback = { n -> "تمت إعادة جدولة $n عملية للمزامنة." },
    cancelLabel = "إلغاء",
    saveLabel = "حفظ"
)

val EnglishJeebakPhase8Strings = JeebakPhase8Strings(
    continueLocallyCta = "Continue locally (offline)",
    localOnlyNoticeShort = "All records stay safely on your device without requiring sign-in.",
    screenTitle = "Cloud Sync & Sharing",
    screenSubtitle = "Local-first • Spark free-tier safe",
    settingsRowTitle = "Cloud Sync & Sharing",
    settingsRowSubtitle = "Sync queue, conflicts, shared ledgers, and privacy controls",
    authSectionTitle = "Google Account & Session",
    signedInLabel = "Connected with Google",
    localOnlyModeTitle = "Local-only device mode",
    localOnlyModeBody = "The app works completely offline using Room. No data leaves your device until you connect a Google account.",
    connectGoogleButton = "Connect Google Account",
    reconnectSessionButton = "Refresh Session",
    switchToLocalOnlyButton = "Stay in Local-Only Mode",
    syncSectionTitle = "Sync Queue (Room ↔ Firestore)",
    syncToggleTitle = "Enable optional cloud sync",
    syncToggleSubtitle = "Bounded batches with duplicate prevention",
    statusLocalOnly = "Local-only — no cloud calls active",
    statusSynced = "Fully synced",
    statusSyncing = "Processing sync queue...",
    statusPending = { n -> "Pending sync: $n ops" },
    statusFailed = { pending, failed -> "Pending: $pending • Failed: $failed" },
    lastSyncedNever = "Last sync: not yet",
    lastSyncedAt = { t -> "Last sync: $t" },
    syncNowButton = "Sync Now",
    retryFailedButton = "Retry Failed",
    queueSummaryTitle = "Active & Failed Queue Items",
    queueEmptyLabel = "No pending or failed operations.",
    conflictsTitle = "Conflict Resolution Log",
    noConflictsLabel = "No conflicts recorded.",
    resolutionLabel = { r ->
        when (r) {
            ConflictResolution.PENDING -> "Pending review"
            ConflictResolution.LOCAL_WON -> "Kept local version"
            ConflictResolution.REMOTE_WON -> "Adopted cloud version"
            ConflictResolution.MERGED_IMMUTABLE -> "Merged immutable TX"
            ConflictResolution.DUPLICATE_IGNORED -> "Duplicate ID ignored"
        }
    },
    sharedSectionTitle = "Shared Ledgers (off by default)",
    sharedToggleTitle = "Enable shared ledgers",
    sharedToggleSubtitle = "Owner / Manager / Editor / Viewer roles with audit log",
    sharedRequiresGoogleNotice = "Shared ledgers require Google Sign-In. Private personal/business ledgers always remain strictly isolated.",
    createSharedLedgerButton = "Create Shared Ledger",
    ledgerNameLabel = "Shared ledger name",
    inviteMemberButton = "Invite Member",
    inviteEmailLabel = "Member email address",
    roleLabel = { r ->
        when (r) {
            SharedLedgerRole.OWNER -> "Owner"
            SharedLedgerRole.MANAGER -> "Manager"
            SharedLedgerRole.EDITOR -> "Editor"
            SharedLedgerRole.VIEWER -> "Viewer"
        }
    },
    revokeButton = "Revoke",
    revokedBadge = "Revoked",
    auditLogTitle = "Immutable Audit Log",
    noSharedLedgersLabel = "No shared ledgers yet.",
    privacySectionTitle = "Privacy & Free-Tier Cost Control",
    attachmentsLocalOnlyNote = "Private attachments (photos & PDFs) remain on device only and are never auto-uploaded.",
    aiConsentTitle = "External AI Data Consent",
    aiConsentSubtitle = "Off by default — no financial records are sent to Gemini or external AI without explicit consent.",
    freeTierCostTitle = "Spark / Free-Tier Quota Guardrails",
    freeTierCostBody = "Uses bounded batches (max 25 ops), exponential retry backoff, and queued/manual sync to stay inside free quotas. Paid services will never be enabled without asking.",
    sharedLedgerCreatedFeedback = "Shared ledger created.",
    inviteSentFeedback = "Invitation saved and logged in audit trail.",
    memberRevokedFeedback = "Member access revoked immediately.",
    retriesQueuedFeedback = { n -> "Re-queued $n failed operations for retry." },
    cancelLabel = "Cancel",
    saveLabel = "Save"
)

val JeebakStrings.p8: JeebakPhase8Strings
    get() = if (isArabic) ArabicJeebakPhase8Strings else EnglishJeebakPhase8Strings
