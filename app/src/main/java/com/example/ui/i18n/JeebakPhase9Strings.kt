package com.example.ui.i18n

import com.example.domain.security.AppLockTimeout
import com.example.domain.security.PinValidationError

data class JeebakPhase9Strings(
    val settingsRowTitle: String,
    val settingsRowSubtitle: String,
    val screenTitle: String,
    val screenSubtitle: String,
    val tabSecurity: String,
    val tabBackup: String,
    val tabWidgets: String,
    // Lock Screen
    val lockScreenTitle: String,
    val lockScreenSubtitle: String,
    val enterPinHint: String,
    val unlockWithBiometric: String,
    val wrongPinError: (Int) -> String,
    val lockedOutError: (Long) -> String,
    val lockNowButton: String,
    // Security Controls
    val pinLockTitle: String,
    val pinLockSubtitleOn: String,
    val pinLockSubtitleOff: String,
    val setPinAction: String,
    val changePinAction: String,
    val removePinAction: String,
    val pinDialogTitle: String,
    val pinNewLabel: String,
    val pinConfirmLabel: String,
    val pinMismatchError: String,
    val pinValidationMessage: (PinValidationError) -> String,
    val pinSavedFeedback: String,
    val pinRemovedFeedback: String,
    val biometricTitle: String,
    val biometricSubtitleAvailable: String,
    val biometricSubtitleNotEnrolled: String,
    val biometricSubtitleUnavailable: String,
    val privacyModeTitle: String,
    val privacyModeSubtitle: String,
    val autoLockTitle: String,
    val timeoutLabel: (AppLockTimeout) -> String,
    val secureStorageNotice: String,
    // Backup & Restore
    val backupStatusTitle: String,
    val backupNeverLabel: String,
    val backupLastAtLabel: (String, String) -> String,
    val backupStatusBadge: (String) -> String,
    val includeAttachmentsTitle: String,
    val includeAttachmentsSubtitle: String,
    val createBackupButton: String,
    val restoreBackupButton: String,
    val backupPassphraseTitle: String,
    val backupPassphraseBody: String,
    val backupPassphraseLabel: String,
    val backupPassphraseOptionalHint: String,
    val backupPassphraseTooShort: String,
    val restorePassphraseTitle: String,
    val restoreConfirmTitle: String,
    val restoreConfirmBody: (Int, Int, Int, Int, Int, Boolean) -> String,
    val restoreOverwriteAction: String,
    val backupSuccessFeedback: String,
    val restoreSuccessFeedback: String,
    val backupErrorPrefix: (String) -> String,
    val encryptionNoteTitle: String,
    val encryptionNoteBody: String,
    // Widgets
    val widgetPrivacyTitle: String,
    val widgetPrivacySubtitle: String,
    val refreshWidgetsButton: String,
    val widgetsRefreshedFeedback: String,
    val pinWidgetButton: String,
    val pinWidgetUnsupportedFeedback: String,
    val widgetSummaryTitle: String,
    val widgetSummaryDesc: String,
    val widgetRemindersTitle: String,
    val widgetRemindersDesc: String,
    val widgetQuickAddTitle: String,
    val widgetQuickAddDesc: String,
    val widgetCreditTitle: String,
    val widgetCreditDesc: String,
    val widgetAllowanceTitle: String,
    val widgetAllowanceDesc: String,
    val cancelLabel: String,
    val saveLabel: String,
    val continueLabel: String
)

val ArabicJeebakPhase9Strings = JeebakPhase9Strings(
    settingsRowTitle = "الأمان والنسخ الاحتياطي والودجات",
    settingsRowSubtitle = "قفل التطبيق، البصمة، وضع الخصوصية، النسخ المشفر، ودجات الشاشة الرئيسية",
    screenTitle = "الأمان والنسخ الاحتياطي والودجات",
    screenSubtitle = "حماية محلية مشفرة • خصوصية كاملة",
    tabSecurity = "الأمان",
    tabBackup = "النسخ",
    tabWidgets = "الودجات",
    lockScreenTitle = "جيبك مقفل لحماية بياناتك",
    lockScreenSubtitle = "أدخل رمز الدخول أو استخدم البصمة للمتابعة",
    enterPinHint = "رمز PIN (4 إلى 6 أرقام)",
    unlockWithBiometric = "فتح بالبصمة",
    wrongPinError = { left -> "رمز غير صحيح. المحاولات المتبقية قبل القفل المؤقت: $left" },
    lockedOutError = { sec -> "تم إيقاف المحاولات مؤقتاً لحماية الحساب. حاول بعد $sec ثانية." },
    lockNowButton = "قفل التطبيق الآن",
    pinLockTitle = "رمز قفل التطبيق (PIN)",
    pinLockSubtitleOn = "مفعل ومخزن بتجزئة مشفرة عبر مخزن مفاتيح Android",
    pinLockSubtitleOff = "غير مفعل — أضف رمزاً لحماية الدفتر عند فتح التطبيق",
    setPinAction = "تعيين رمز",
    changePinAction = "تغيير الرمز",
    removePinAction = "إزالة الرمز",
    pinDialogTitle = "تعيين رمز PIN",
    pinNewLabel = "الرمز الجديد (4–6 أرقام)",
    pinConfirmLabel = "تأكيد الرمز",
    pinMismatchError = "الرمزان غير متطابقين.",
    pinValidationMessage = { err ->
        when (err) {
            PinValidationError.INVALID_LENGTH -> "يجب أن يتكون الرمز من 4 إلى 6 أرقام."
            PinValidationError.NON_DIGITS_ONLY -> "يسمح بالأرقام فقط."
            PinValidationError.WEAK_REPEATED -> "اختر رمزاً أقوى غير مكرر."
            PinValidationError.WEAK_SEQUENTIAL -> "تجنب الأرقام المتتالية مثل 1234."
        }
    },
    pinSavedFeedback = "تم حفظ رمز القفل بأمان.",
    pinRemovedFeedback = "تمت إزالة رمز القفل.",
    biometricTitle = "فتح بالبصمة / الوجه",
    biometricSubtitleAvailable = "متاح على هذا الجهاز لفتح سريع وآمن",
    biometricSubtitleNotEnrolled = "لا توجد بصمة مسجلة في إعدادات الجهاز",
    biometricSubtitleUnavailable = "المصادقة الحيوية غير مدعومة على هذا الجهاز",
    privacyModeTitle = "وضع الخصوصية وحماية الشاشة",
    privacyModeSubtitle = "يمنع لقطات الشاشة وتسجيلها ويخفي المعاينة في قائمة التطبيقات",
    autoLockTitle = "مهلة القفل التلقائي",
    timeoutLabel = { t ->
        when (t) {
            AppLockTimeout.IMMEDIATE -> "فوراً"
            AppLockTimeout.ONE_MINUTE -> "دقيقة"
            AppLockTimeout.FIVE_MINUTES -> "5 دقائق"
            AppLockTimeout.FIFTEEN_MINUTES -> "15 دقيقة"
        }
    },
    secureStorageNotice = "لا يتم تخزين أي رمز دخول كنص واضح، ولا توجد أسرار ثابتة أو سجلات مالية حساسة. جميع مفاتيح الأمان محلية ومستثناة من النسخ التلقائي لنظام Android.",
    backupStatusTitle = "حالة النسخ الاحتياطي",
    backupNeverLabel = "آخر نسخة احتياطية: لم يتم إنشاء نسخة بعد",
    backupLastAtLabel = { date, size -> "آخر نسخة: $date ($size)" },
    backupStatusBadge = { status ->
        when (status) {
            "SUCCESS" -> "ناجحة"
            "RESTORED" -> "تمت الاستعادة"
            "FAILED" -> "فشلت"
            else -> "لا توجد نسخة"
        }
    },
    includeAttachmentsTitle = "تضمين المرفقات الخاصة",
    includeAttachmentsSubtitle = "صور الإيصالات وملفات PDF المحفوظة داخل التطبيق (حتى 20 ميجابايت)",
    createBackupButton = "إنشاء نسخة احتياطية مشفرة",
    restoreBackupButton = "استعادة من ملف نسخة",
    backupPassphraseTitle = "كلمة مرور تشفير النسخة",
    backupPassphraseBody = "ننصح بشدة بتعيين كلمة مرور لتشفير ملف النسخة باستخدام AES-256-GCM. احتفظ بها في مكان آمن لأنها ضرورية عند الاستعادة.",
    backupPassphraseLabel = "كلمة المرور (6 أحرف على الأقل)",
    backupPassphraseOptionalHint = "لا يمكن استرداد النسخة المشفرة عند نسيان كلمة المرور.",
    backupPassphraseTooShort = "يجب أن تتكون كلمة المرور من 6 أحرف على الأقل.",
    restorePassphraseTitle = "فك تشفير ملف النسخة",
    restoreConfirmTitle = "تأكيد استبدال البيانات الحالية",
    restoreConfirmBody = { ledgers, people, debts, txs, atts, enc ->
        val encText = if (enc) "مشفرة وموثقة" else "غير مشفرة"
        "حالة النسخة: $encText\nسيتم استبدال السجلات الحالية بهذه البيانات بعد التحقق من سلامتها:\n• الدفاتر: $ledgers\n• الأشخاص: $people\n• الديون: $debts\n• المعاملات: $txs\n• المرفقات: $atts\n\nهل تريد المتابعة؟"
    },
    restoreOverwriteAction = "تأكيد الاستعادة",
    backupSuccessFeedback = "تم حفظ النسخة الاحتياطية والتحقق من سلامتها.",
    restoreSuccessFeedback = "تمت استعادة البيانات وتحديث الودجات بنجاح.",
    backupErrorPrefix = { msg -> "تعذر إكمال العملية: $msg" },
    encryptionNoteTitle = "حماية النسخ والخصوصية",
    encryptionNoteBody = "تتم عمليات الحفظ والاستعادة عبر منتقي الملفات الرسمي لنظام Android بدون أي أذونات تخزين واسعة، ولا يتم تضمين رمز PIN أو بيانات تسجيل الدخول في ملف النسخة.",
    widgetPrivacyTitle = "خصوصية الودجات وشاشة القفل",
    widgetPrivacySubtitle = "إخفاء المبالغ وتفاصيل التذكيرات على الشاشة الرئيسية وشاشة القفل",
    refreshWidgetsButton = "تحديث الودجات الآن",
    widgetsRefreshedFeedback = "تم تحديث بيانات الودجات من قاعدة البيانات.",
    pinWidgetButton = "إضافة للشاشة",
    pinWidgetUnsupportedFeedback = "يمكنك إضافة الودجة يدوياً من قائمة ودجات الشاشة الرئيسية.",
    widgetSummaryTitle = "1. ملخص المركز المالي",
    widgetSummaryDesc = "يعرض لك، عليك، وصافي الرصيد من قاعدة Room مع احترام إخفاء الأرصدة.",
    widgetRemindersTitle = "2. التذكيرات القادمة",
    widgetRemindersDesc = "عدد التذكيرات النشطة وأقرب موعدين مع فتح شاشة التذكيرات مباشرة.",
    widgetQuickAddTitle = "3. الإضافة السريعة",
    widgetQuickAddDesc = "اختصارات فورية لإضافة دين أو السداد أو إضافة شخص جديد.",
    widgetCreditTitle = "4. ملخص حدود الائتمان",
    widgetCreditDesc = "عدد الحدود النشطة والتنبيهات وأعلى نسبة استخدام.",
    widgetAllowanceTitle = "5. الحد اليومي للإنفاق",
    widgetAllowanceDesc = "المتبقي المسموح به يومياً وفق الخطة المالية النشطة ومصروفات اليوم.",
    cancelLabel = "إلغاء",
    saveLabel = "حفظ",
    continueLabel = "متابعة"
)

val EnglishJeebakPhase9Strings = JeebakPhase9Strings(
    settingsRowTitle = "Security, Backup & Widgets",
    settingsRowSubtitle = "App PIN, biometrics, privacy mode, encrypted backup, and home widgets",
    screenTitle = "Security, Backup & Widgets",
    screenSubtitle = "Local encrypted protection • Complete privacy",
    tabSecurity = "Security",
    tabBackup = "Backup",
    tabWidgets = "Widgets",
    lockScreenTitle = "JEEBAK is locked",
    lockScreenSubtitle = "Enter your PIN or use biometrics to continue",
    enterPinHint = "PIN (4 to 6 digits)",
    unlockWithBiometric = "Unlock with Biometrics",
    wrongPinError = { left -> "Incorrect PIN. Attempts left before temporary lock: $left" },
    lockedOutError = { sec -> "Too many attempts. Try again in $sec seconds." },
    lockNowButton = "Lock App Now",
    pinLockTitle = "App PIN Lock",
    pinLockSubtitleOn = "Enabled and protected via Android Keystore-wrapped PBKDF2 hash",
    pinLockSubtitleOff = "Disabled — add a PIN to protect your ledger on open",
    setPinAction = "Set PIN",
    changePinAction = "Change PIN",
    removePinAction = "Remove PIN",
    pinDialogTitle = "Configure App PIN",
    pinNewLabel = "New PIN (4–6 digits)",
    pinConfirmLabel = "Confirm PIN",
    pinMismatchError = "PIN entries do not match.",
    pinValidationMessage = { err ->
        when (err) {
            PinValidationError.INVALID_LENGTH -> "PIN must be 4 to 6 digits."
            PinValidationError.NON_DIGITS_ONLY -> "Digits only are allowed."
            PinValidationError.WEAK_REPEATED -> "Choose a stronger non-repeating PIN."
            PinValidationError.WEAK_SEQUENTIAL -> "Avoid sequential digits like 1234."
        }
    },
    pinSavedFeedback = "App PIN saved securely.",
    pinRemovedFeedback = "App PIN removed.",
    biometricTitle = "Biometric Unlock",
    biometricSubtitleAvailable = "Ready on this device for fast, secure unlock",
    biometricSubtitleNotEnrolled = "No biometrics enrolled in device settings",
    biometricSubtitleUnavailable = "Biometric authentication is unavailable on this device",
    privacyModeTitle = "Privacy Mode (Screen Protection)",
    privacyModeSubtitle = "Blocks screenshots, screen recording, and recents previews",
    autoLockTitle = "Auto-Lock Timeout",
    timeoutLabel = { t ->
        when (t) {
            AppLockTimeout.IMMEDIATE -> "Immediate"
            AppLockTimeout.ONE_MINUTE -> "1 min"
            AppLockTimeout.FIVE_MINUTES -> "5 min"
            AppLockTimeout.FIFTEEN_MINUTES -> "15 min"
        }
    },
    secureStorageNotice = "No plaintext PINs, hardcoded secrets, or sensitive financial logs are stored. Security metadata is device-bound and excluded from Android Auto Backup.",
    backupStatusTitle = "Backup Status",
    backupNeverLabel = "Last backup: no backup created yet",
    backupLastAtLabel = { date, size -> "Last backup: $date ($size)" },
    backupStatusBadge = { status ->
        when (status) {
            "SUCCESS" -> "Success"
            "RESTORED" -> "Restored"
            "FAILED" -> "Failed"
            else -> "None"
        }
    },
    includeAttachmentsTitle = "Include private attachments",
    includeAttachmentsSubtitle = "App-private receipt photos & PDFs (bounded to 20 MB)",
    createBackupButton = "Create Encrypted Backup",
    restoreBackupButton = "Restore From Backup File",
    backupPassphraseTitle = "Encrypt Backup Passphrase",
    backupPassphraseBody = "Protect this backup with AES-256-GCM encryption. Keep this passphrase safe — it is required to restore.",
    backupPassphraseLabel = "Passphrase (min 6 characters)",
    backupPassphraseOptionalHint = "Encrypted backups cannot be recovered without the passphrase.",
    backupPassphraseTooShort = "Passphrase must be at least 6 characters.",
    restorePassphraseTitle = "Decrypt Backup File",
    restoreConfirmTitle = "Confirm Overwrite Before Restore",
    restoreConfirmBody = { ledgers, people, debts, txs, atts, enc ->
        val encText = if (enc) "Encrypted & verified" else "Unencrypted"
        "Archive status: $encText\nCurrent local records will be replaced after validation:\n• Ledgers: $ledgers\n• People: $people\n• Debts: $debts\n• Transactions: $txs\n• Attachments: $atts\n\nContinue?"
    },
    restoreOverwriteAction = "Overwrite & Restore",
    backupSuccessFeedback = "Backup saved and integrity verified.",
    restoreSuccessFeedback = "Backup restored and widgets refreshed.",
    backupErrorPrefix = { msg -> "Operation failed: $msg" },
    encryptionNoteTitle = "Safe Backup & Privacy",
    encryptionNoteBody = "Uses Android's official file picker with zero broad storage permissions. PIN hashes, biometric keys, and sign-in tokens are never exported.",
    widgetPrivacyTitle = "Widget & Lock-Screen Privacy",
    widgetPrivacySubtitle = "Mask amounts and sensitive reminder titles on home & lock screens",
    refreshWidgetsButton = "Refresh Widgets Now",
    widgetsRefreshedFeedback = "Widgets updated from local database.",
    pinWidgetButton = "Pin Widget",
    pinWidgetUnsupportedFeedback = "Add this widget manually from your launcher's widget picker.",
    widgetSummaryTitle = "1. Financial Summary",
    widgetSummaryDesc = "Shows owed to me, I owe, and net balance from Room with privacy masking.",
    widgetRemindersTitle = "2. Upcoming Reminders",
    widgetRemindersDesc = "Active reminder count and next 2 items linking straight to Reminders.",
    widgetQuickAddTitle = "3. Quick Add",
    widgetQuickAddDesc = "Instant shortcuts for New Debt, Pay/Debts, and Add Person.",
    widgetCreditTitle = "4. Credit Limits Summary",
    widgetCreditDesc = "Active credit limits, warning alerts, and peak utilization %.",
    widgetAllowanceTitle = "5. Daily Spending Allowance",
    widgetAllowanceDesc = "Remaining daily allowance from your active plan minus today's expenses.",
    cancelLabel = "Cancel",
    saveLabel = "Save",
    continueLabel = "Continue"
)

val JeebakStrings.p9: JeebakPhase9Strings
    get() = if (isArabic) ArabicJeebakPhase9Strings else EnglishJeebakPhase9Strings
