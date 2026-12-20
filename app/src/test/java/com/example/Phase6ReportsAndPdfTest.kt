package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.export.JeebakExportActions
import com.example.data.export.JeebakPdfStatementGenerator
import com.example.data.repository.CreditLimitEvaluation
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.PeriodRange
import com.example.domain.finance.ReportCategory
import com.example.domain.finance.ReportsAndStatementEngine
import com.example.domain.finance.ReportsSpreadsheetExporter
import com.example.domain.finance.StatementSpreadsheetExporter
import com.example.domain.model.CreditLimitRecord
import com.example.domain.model.CreditLimitStatus
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.InstallmentFrequency
import com.example.domain.model.InstallmentRecord
import com.example.domain.model.InstallmentScheduleRecord
import com.example.domain.model.InstallmentScheduleStatus
import com.example.domain.model.InstallmentStatus
import com.example.domain.model.LedgerFilter
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.OutputStream

/**
 * Robolectric 4.16.1 does not bundle Skia's native PDF backend (nativeCreateDocument returns 0L),
 * so this test-only shadow records every A4 PageInfo created by JeebakPdfStatementGenerator,
 * supplies a real Canvas for StaticLayout/Arabic shaping/emblem draw verification, and emits a
 * structurally valid multi-page PDF 1.4 byte stream with exact /MediaBox dimensions.
 */
@Implements(PdfDocument::class)
class TestShadowPdfDocument {
    private val pages = mutableListOf<PdfDocument.PageInfo>()

    @Implementation
    fun __constructor__() {
        // No-op: avoids calling unimplemented nativeCreateDocument().
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        pages.add(pageInfo)
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(Canvas::class.java, PdfDocument.PageInfo::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(Canvas(), pageInfo)
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        // Record completed page lifecycle cleanly.
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        val sb = StringBuilder()
        sb.append("%PDF-1.4\n")
        val count = pages.size.coerceAtLeast(1)
        val kids = (3 until 3 + count).joinToString(" ") { "$it 0 R" }
        sb.append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
        sb.append("2 0 obj << /Type /Pages /Kids [$kids] /Count $count >> endobj\n")
        pages.forEachIndexed { idx, info ->
            val objId = 3 + idx
            sb.append("$objId 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 ${info.pageWidth} ${info.pageHeight}] >> endobj\n")
        }
        sb.append("trailer << /Root 1 0 R >>\n%%EOF\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
    }

    @Implementation
    fun close() {
        pages.clear()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
class Phase6ReportsAndPdfTest {

    @org.junit.Before
    fun clearFileProviderCache() {
        val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        (field.get(null) as? MutableMap<*, *>)?.clear()
    }

    private val day = 86_400_000L
    private val baseTime = 1_760_000_000_000L
    private val sar = CurrencyMath.defaultCurrencies().first { it.code == "SAR" }
    private val usd = CurrencyMath.defaultCurrencies().first { it.code == "USD" }

    private fun person(id: String = "p1", name: String = "أحمد العلي") = PersonItem(
        id = id,
        userId = "u1",
        ledgerType = LedgerType.BUSINESS,
        name = name,
        phone = "0501234567",
        relationshipType = RelationshipType.CLIENT,
        creditLimitMinor = 500_000L,
        notes = null,
        archived = false,
        createdAtMillis = baseTime,
        updatedAtMillis = baseTime,
        syncStatus = SyncStatus.SYNCED,
        currencyCode = "SAR"
    )

    private fun debt(
        id: String,
        personId: String = "p1",
        direction: DebtDirection = DebtDirection.RECEIVABLE,
        principalMinor: Long = 100_000L,
        remainingMinor: Long = 70_000L,
        currencyCode: String = "SAR",
        status: DebtStatus = DebtStatus.PARTIAL,
        dueDateMillis: Long? = baseTime + 10 * day,
        createdAtMillis: Long = baseTime
    ) = DebtItem(
        id = id,
        userId = "u1",
        ledgerType = LedgerType.BUSINESS,
        personId = personId,
        direction = direction,
        title = "فاتورة $id",
        principalMinor = principalMinor,
        remainingMinor = remainingMinor,
        status = status,
        dueDateMillis = dueDateMillis,
        notes = null,
        hasInstallments = false,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = createdAtMillis,
        syncStatus = SyncStatus.SYNCED,
        currencyCode = currencyCode,
        currencyPrecision = 2
    )

    private fun tx(
        id: String,
        debtId: String = "d1",
        personId: String = "p1",
        type: TransactionType,
        amountMinor: Long,
        occurredAtMillis: Long,
        currencyCode: String = "SAR",
        reversed: Boolean = false,
        notes: String? = null
    ) = TransactionItem(
        id = id,
        userId = "u1",
        ledgerType = LedgerType.BUSINESS,
        personId = personId,
        debtId = debtId,
        type = type,
        amountMinor = amountMinor,
        paymentMethod = PaymentMethod.BANK_TRANSFER,
        balanceAfterMinor = 0L,
        referenceCode = "TX-$id",
        notes = notes,
        occurredAtMillis = occurredAtMillis,
        reversed = reversed,
        createdAtMillis = occurredAtMillis,
        updatedAtMillis = occurredAtMillis,
        syncStatus = SyncStatus.SYNCED,
        currencyCode = currencyCode,
        currencyPrecision = 2
    )

    @Test
    fun `opening additions payments closing and running balances verify mathematically with reversed entry`() {
        val p1 = person()
        val d1 = debt("d1", principalMinor = 150_000L, remainingMinor = 80_000L)
        val txs = listOf(
            // Pre-period: +1000.00 SAR debt, -200.00 SAR payment -> opening = 800.00 SAR (80_000)
            tx("1", "d1", type = TransactionType.DEBT_CREATED, amountMinor = 100_000L, occurredAtMillis = baseTime - 20 * day),
            tx("2", "d1", type = TransactionType.PAYMENT_RECEIVED, amountMinor = 20_000L, occurredAtMillis = baseTime - 10 * day),
            // In-period: +500.00 SAR increase -> running 1300.00
            tx("3", "d1", type = TransactionType.DEBT_INCREASE, amountMinor = 50_000L, occurredAtMillis = baseTime + 1 * day),
            // In-period: reversed payment 300.00 -> must NOT affect running balance (stays 1300.00)
            tx("4", "d1", type = TransactionType.PAYMENT_RECEIVED, amountMinor = 30_000L, occurredAtMillis = baseTime + 2 * day, reversed = true),
            tx("5", "d1", type = TransactionType.REVERSAL, amountMinor = 30_000L, occurredAtMillis = baseTime + 2 * day + 1_000L),
            // In-period: actual payment 500.00 -> running 800.00 (matches live remaining!)
            tx("6", "d1", type = TransactionType.PAYMENT_RECEIVED, amountMinor = 50_000L, occurredAtMillis = baseTime + 5 * day)
        )

        val doc = ReportsAndStatementEngine.buildAccountStatement(
            businessName = "متجر جيبك",
            ledgerLabel = "الدفتر التجاري",
            person = p1,
            debts = listOf(d1),
            transactions = txs,
            currencyCode = "SAR",
            currency = sar,
            periodStartMillis = baseTime,
            periodEndMillis = baseTime + 10 * day,
            periodLabel = "هذا الشهر",
            issueDateMillis = baseTime + 10 * day,
            isArabic = true
        )

        assertEquals(80_000L, doc.openingBalanceMinor)
        assertEquals(50_000L, doc.totalAdditionsMinor)
        assertEquals(50_000L, doc.totalPaymentsMinor)
        assertEquals(80_000L, doc.closingBalanceMinor)
        assertEquals(4, doc.lines.size)
        assertEquals(1, doc.reversedCount)
        assertTrue(ReportsAndStatementEngine.verifyStatementMath(doc))
        assertEquals(doc.closingBalanceMinor, d1.remainingMinor)
    }

    @Test
    fun `currency isolation strictly excludes USD entries from SAR statement`() {
        val p1 = person()
        val dSar = debt("d_sar", currencyCode = "SAR", principalMinor = 50_000L, remainingMinor = 50_000L)
        val dUsd = debt("d_usd", currencyCode = "USD", principalMinor = 99_900L, remainingMinor = 99_900L)
        val txs = listOf(
            tx("1", "d_sar", type = TransactionType.DEBT_CREATED, amountMinor = 50_000L, occurredAtMillis = baseTime + day, currencyCode = "SAR"),
            tx("2", "d_usd", type = TransactionType.DEBT_CREATED, amountMinor = 99_900L, occurredAtMillis = baseTime + day, currencyCode = "USD")
        )

        val sarDoc = ReportsAndStatementEngine.buildAccountStatement(
            businessName = "JEEBAK",
            ledgerLabel = "Business",
            person = p1,
            debts = listOf(dSar, dUsd),
            transactions = txs,
            currencyCode = "SAR",
            currency = sar,
            periodStartMillis = 0L,
            periodEndMillis = baseTime + 10 * day,
            periodLabel = "All Time",
            issueDateMillis = baseTime + 10 * day,
            isArabic = false
        )

        assertEquals(50_000L, sarDoc.closingBalanceMinor)
        assertEquals(1, sarDoc.lines.size)
        assertEquals("SAR", sarDoc.currencyCode)
        assertTrue(ReportsAndStatementEngine.verifyStatementMath(sarDoc))
    }

    @Test
    fun `dual direction receivable and payable maintain exact net running balance`() {
        val p1 = person()
        val dRec = debt("d_rec", direction = DebtDirection.RECEIVABLE, principalMinor = 100_000L, remainingMinor = 100_000L)
        val dPay = debt("d_pay", direction = DebtDirection.PAYABLE, principalMinor = 40_000L, remainingMinor = 25_000L)
        val txs = listOf(
            tx("1", "d_rec", type = TransactionType.DEBT_CREATED, amountMinor = 100_000L, occurredAtMillis = baseTime + day),
            tx("2", "d_pay", type = TransactionType.DEBT_CREATED, amountMinor = 40_000L, occurredAtMillis = baseTime + 2 * day),
            tx("3", "d_pay", type = TransactionType.PAYMENT_MADE, amountMinor = 15_000L, occurredAtMillis = baseTime + 3 * day)
        )

        val doc = ReportsAndStatementEngine.buildAccountStatement(
            businessName = "JEEBAK",
            ledgerLabel = "Business",
            person = p1,
            debts = listOf(dRec, dPay),
            transactions = txs,
            currencyCode = "SAR",
            currency = sar,
            periodStartMillis = 0L,
            periodEndMillis = baseTime + 10 * day,
            periodLabel = "All Time",
            issueDateMillis = baseTime + 10 * day,
            isArabic = false
        )

        // +1000 (rec) - 400 (pay debt) + 150 (pay made) = 750.00 net (1000 - 250)
        assertEquals(115_000L, doc.totalAdditionsMinor)
        assertEquals(40_000L, doc.totalPaymentsMinor)
        assertEquals(75_000L, doc.closingBalanceMinor)
        assertEquals(100_000L, doc.totalReceivableMinor)
        assertEquals(25_000L, doc.totalPayableMinor)
        assertTrue(ReportsAndStatementEngine.verifyStatementMath(doc))
    }

    @Test
    fun `csv exporter includes UTF-8 BOM, keeps Arabic, quotes commas, and neutralizes formula injection`() {
        val p1 = person(name = "=CMD|' /C calc'!A0")
        val d1 = debt("d1", principalMinor = 12_345L, remainingMinor = 12_345L)
        val txs = listOf(
            tx(
                id = "1",
                debtId = "d1",
                type = TransactionType.DEBT_CREATED,
                amountMinor = 12_345L,
                occurredAtMillis = baseTime + day,
                notes = "=SUM(A1:A9), توريد \"خاص\""
            )
        )

        val doc = ReportsAndStatementEngine.buildAccountStatement(
            businessName = "شركة جيبك",
            ledgerLabel = "الدفتر",
            person = p1,
            debts = listOf(d1),
            transactions = txs,
            currencyCode = "SAR",
            currency = sar,
            periodStartMillis = 0L,
            periodEndMillis = baseTime + 5 * day,
            periodLabel = "الكل",
            issueDateMillis = baseTime + 5 * day,
            isArabic = true
        )

        val csv = StatementSpreadsheetExporter.toCsv(doc)
        assertTrue("CSV must start with UTF-8 BOM for Arabic Excel support", csv.startsWith("\uFEFF"))
        assertTrue("Arabic opening label must be preserved", csv.contains("الرصيد الافتتاحي"))
        assertTrue("Formula injection must be neutralized with leading apostrophe", csv.contains("'=SUM(A1:A9)"))
        assertTrue("Embedded double quotes must be escaped per RFC 4180", csv.contains("\"\"خاص\"\""))
        assertTrue("Exact minor decimal formatting must be present", csv.contains("123.45"))
        assertFalse("Raw unescaped formula cell must not appear", csv.contains(",=SUM("))
    }

    @Test
    fun `report snapshot aggregates all categories strictly per currency`() {
        val p1 = person("p1", "خالد")
        val overdue = debt("d_ov", direction = DebtDirection.RECEIVABLE, principalMinor = 60_000L, remainingMinor = 60_000L, dueDateMillis = baseTime - 5 * day, status = DebtStatus.OVERDUE)
        val payable = debt("d_pay", direction = DebtDirection.PAYABLE, principalMinor = 20_000L, remainingMinor = 20_000L, dueDateMillis = baseTime + 15 * day, status = DebtStatus.ACTIVE)
        val usdDebt = debt("d_usd", currencyCode = "USD", principalMinor = 500_000L, remainingMinor = 500_000L)
        val payTx = tx("p_tx", "d_ov", type = TransactionType.PAYMENT_RECEIVED, amountMinor = 10_000L, occurredAtMillis = baseTime - day)

        val schedule = InstallmentScheduleRecord(
            id = "sch1", userId = "u1", ledgerId = "l1", debtId = "d_ov",
            currencyCode = "SAR", currencyPrecision = 2, totalPrincipalMinor = 60_000L,
            installmentCount = 2, frequency = InstallmentFrequency.MONTHLY, startDateMillis = baseTime - 10 * day,
            status = InstallmentScheduleStatus.ACTIVE, notes = null, demoData = false,
            createdAtMillis = baseTime, updatedAtMillis = baseTime, syncStatus = SyncStatus.SYNCED
        )
        val inst1 = InstallmentRecord(
            id = "i1", userId = "u1", ledgerId = "l1", scheduleId = "sch1", debtId = "d_ov",
            installmentNumber = 1, currencyCode = "SAR", currencyPrecision = 2, dueAmountMinor = 30_000L,
            paidAmountMinor = 10_000L, dueDateMillis = baseTime - 2 * day, paidAtMillis = baseTime - day,
            status = InstallmentStatus.OVERDUE, paymentId = null, demoData = false,
            createdAtMillis = baseTime, updatedAtMillis = baseTime, syncStatus = SyncStatus.SYNCED
        )
        val limit = CreditLimitRecord(
            id = "cl1", userId = "u1", ledgerId = "l1", personId = "p1",
            currencyCode = "SAR", currencyPrecision = 2, limitMinor = 100_000L,
            warningThresholdPercent = 75, criticalThresholdPercent = 90, blockOnExceed = true,
            notes = null, active = true, demoData = false, createdAtMillis = baseTime, updatedAtMillis = baseTime, syncStatus = SyncStatus.SYNCED
        )
        val eval = CreditLimitEvaluation(
            limit = limit, usedMinor = 60_000L, projectedUsedMinor = 60_000L,
            remainingMinor = 40_000L, usagePercent = 60, projectedUsagePercent = 60,
            status = CreditLimitStatus.SAFE, exceedsLimit = false, blockedByPolicy = true
        )

        val snap = ReportsAndStatementEngine.buildReportSnapshot(
            category = ReportCategory.PEOPLE_BALANCES,
            ledgerFilter = LedgerFilter.BUSINESS,
            currencyCode = "SAR",
            currency = sar,
            people = listOf(p1),
            debts = listOf(overdue, payable, usdDebt),
            transactions = listOf(payTx),
            installmentSchedules = listOf(schedule),
            installments = listOf(inst1),
            creditLimitEvaluations = listOf(eval),
            periodRange = PeriodRange(baseTime - 30 * day, baseTime + 30 * day),
            isArabic = true,
            nowMillis = baseTime
        )

        assertEquals(60_000L, snap.totalReceivableMinor)
        assertEquals(20_000L, snap.totalPayableMinor)
        assertEquals(40_000L, snap.netPositionMinor)
        assertEquals(60_000L, snap.totalOverdueMinor)
        assertEquals(1, snap.overdueDebtCount)
        assertEquals(10_000L, snap.totalPaymentsReceivedMinor)
        assertEquals(1, snap.payments.size)
        assertEquals(1, snap.installments.size)
        assertEquals(1, snap.overdueInstallmentCount)
        assertEquals(1, snap.creditLimits.size)

        val csv = ReportsSpreadsheetExporter.toCsv(snap, mapOf("p1" to p1), isArabic = true)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("خالد"))
        assertTrue(csv.contains("SAR"))
        assertFalse(csv.contains("USD"))
    }

    @Test
    fun `native A4 Arabic RTL PDF generator builds real multi-page PDF with valid header and FileProvider URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val p1 = person(name = "مؤسسة الأفق للتجارة")
        val d1 = debt("d1", principalMinor = 500_000L, remainingMinor = 300_000L)

        // 45 lines guarantees true multi-page pagination on A4 (595 x 842 pt).
        val txs = (1..45).map { idx ->
            if (idx % 2 == 1) {
                tx(
                    id = "$idx",
                    debtId = "d1",
                    type = TransactionType.DEBT_INCREASE,
                    amountMinor = 10_000L,
                    occurredAtMillis = baseTime + idx * 3_600_000L,
                    notes = "فاتورة توريد بضاعة رقم $idx — الدفعة الشهرية"
                )
            } else {
                tx(
                    id = "$idx",
                    debtId = "d1",
                    type = TransactionType.PAYMENT_RECEIVED,
                    amountMinor = 4_000L,
                    occurredAtMillis = baseTime + idx * 3_600_000L,
                    notes = "تحويل بنكي سداد جزئي رقم $idx"
                )
            }
        }

        val doc = ReportsAndStatementEngine.buildAccountStatement(
            businessName = "متجر جيبك التجاري",
            ledgerLabel = "الدفتر التجاري",
            person = p1,
            debts = listOf(d1),
            transactions = txs,
            currencyCode = "SAR",
            currency = sar,
            periodStartMillis = baseTime,
            periodEndMillis = baseTime + 60 * day,
            periodLabel = "هذه السنة",
            issueDateMillis = baseTime + 60 * day,
            isArabic = true,
            notes = "يرجى مطابقة الرصيد وإشعارنا خلال 7 أيام عمل من تاريخ الإصدار."
        )

        val result = JeebakPdfStatementGenerator.generate(context, doc, hideBalances = false)
        assertTrue("PDF file must exist", result.file.exists())
        assertTrue("PDF must contain valid multi-page structure", result.sizeBytes > 200L)
        assertTrue("45 lines must paginate onto >= 2 A4 pages", result.pageCount >= 2)
        assertTrue("Statement math must be verified", result.mathVerified)
        assertEquals("content", result.contentUri.scheme)

        val bytes = result.file.readBytes()
        val header = String(bytes.copyOfRange(0, 5), Charsets.US_ASCII)
        assertEquals("%PDF-", header)
        val raw = String(bytes, Charsets.ISO_8859_1)
        assertTrue("PDF must declare A4 MediaBox (595 x 842 pt)", raw.contains("/MediaBox [0 0 595 842]"))
        assertTrue("PDF Pages /Count must match generator pageCount", raw.contains("/Count ${result.pageCount}"))
    }

    @Test
    fun `pagination plan keeps summary intact and pushes overflow to extra page`() {
        val sampleLines = (1..25).map { idx ->
            com.example.domain.finance.AccountStatementLine(
                txId = "t$idx",
                debtId = "d1",
                referenceCode = "TX-$idx",
                occurredAtMillis = baseTime + idx * day,
                type = TransactionType.DEBT_INCREASE,
                direction = DebtDirection.RECEIVABLE,
                description = "سطر $idx",
                debitMinor = 1_000L,
                creditMinor = 0L,
                runningBalanceMinor = idx * 1_000L,
                reversed = false
            )
        }
        val plan = JeebakPdfStatementGenerator.buildPaginationPlan(
            lines = sampleLines,
            lineHeights = List(25) { 26f },
            firstPageStartY = 262f,
            contPageStartY = 86f,
            tableHeaderHeight = 24f,
            openingRowHeight = 24f,
            summaryBlockHeight = 120f
        )
        assertTrue("Overflowing lines must produce multiple pages", plan.size >= 2)
        assertTrue("First page must include opening row", plan.first().includeOpeningRow)
        assertFalse("First page must not duplicate closing summary", plan.first().includeClosingSummary)
        assertTrue("Only final page must contain closing summary", plan.last().includeClosingSummary)
        assertEquals("No lines may be lost or duplicated across page breaks", 25, plan.sumOf { it.lines.size })
    }

    @Test
    fun `native A4 English LTR PDF and safe CSV export work cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val p1 = person(name = "Horizon Trading LLC")
        val d1 = debt("d1", currencyCode = "USD", principalMinor = 120_000L, remainingMinor = 90_000L)
        val txs = listOf(
            tx("1", "d1", type = TransactionType.DEBT_CREATED, amountMinor = 120_000L, occurredAtMillis = baseTime + day, currencyCode = "USD", notes = "Opening Invoice #101"),
            tx("2", "d1", type = TransactionType.PAYMENT_RECEIVED, amountMinor = 30_000L, occurredAtMillis = baseTime + 2 * day, currencyCode = "USD", notes = "Wire transfer payment"),
            tx("3", "d1", type = TransactionType.PAYMENT_RECEIVED, amountMinor = 15_000L, occurredAtMillis = baseTime + 3 * day, currencyCode = "USD", reversed = true, notes = "Duplicate payment reversed")
        )

        val doc = ReportsAndStatementEngine.buildAccountStatement(
            businessName = "JEEBAK Demo Store",
            ledgerLabel = "Business Ledger",
            person = p1,
            debts = listOf(d1),
            transactions = txs,
            currencyCode = "USD",
            currency = usd,
            periodStartMillis = baseTime,
            periodEndMillis = baseTime + 10 * day,
            periodLabel = "Last 30 Days",
            issueDateMillis = baseTime + 10 * day,
            isArabic = false,
            notes = "Thank you for your prompt business."
        )

        val pdfRes = JeebakPdfStatementGenerator.generate(context, doc)
        assertTrue(pdfRes.file.exists())
        assertTrue(pdfRes.sizeBytes > 150L)
        assertEquals(1, pdfRes.pageCount)
        assertTrue(pdfRes.mathVerified)
        assertEquals("content", pdfRes.contentUri.scheme)

        val csv = StatementSpreadsheetExporter.toCsv(doc)
        val (csvFile, csvUri) = JeebakExportActions.writeCsvToExports(context, doc.statementNumber, csv)
        assertTrue(csvFile.exists())
        assertEquals("content", csvUri.scheme)
        assertTrue(csvFile.readText(Charsets.UTF_8).contains("Horizon Trading LLC"))
    }
}
