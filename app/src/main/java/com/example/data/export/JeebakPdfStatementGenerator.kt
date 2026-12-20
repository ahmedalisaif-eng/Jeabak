package com.example.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.finance.AccountStatementDocument
import com.example.domain.finance.AccountStatementLine
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.ReportsAndStatementEngine
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfGenerationResult(
    val file: File,
    val contentUri: Uri,
    val pageCount: Int,
    val sizeBytes: Long,
    val mathVerified: Boolean
)

/**
 * Native A4 vector PDF statement generator using android.graphics.pdf.PdfDocument.
 * - True A4 dimensions: 595 x 842 pt (72 dpi).
 * - Proper Arabic RTL shaping and English LTR alignment via StaticLayout + TextDirectionHeuristics.
 * - Embedded bundled TTF fonts (Cairo for UI/Arabic, JetBrains Mono for codes/numbers).
 * - Exact approved JEEBAK v1.0 3-bar vector emblem.
 * - True multi-page pagination with repeated table headers, intact totals/notes box, and "Page X of Y" footer.
 */
object JeebakPdfStatementGenerator {

    const val PAGE_WIDTH_PT = 595
    const val PAGE_HEIGHT_PT = 842

    private const val MARGIN_H = 34f
    private const val MARGIN_TOP = 30f
    private const val MARGIN_BOTTOM = 38f
    private const val CONTENT_WIDTH = PAGE_WIDTH_PT - (MARGIN_H * 2f)
    private const val FOOTER_Y = PAGE_HEIGHT_PT - 28f
    private const val MAX_BODY_Y = PAGE_HEIGHT_PT - MARGIN_BOTTOM - 16f

    // Approved JEEBAK brand palette (mirrors Color.kt)
    private val COLOR_PRIMARY = Color.parseColor("#00236F")
    private val COLOR_INDIGO = Color.parseColor("#1E3A8A")
    private val COLOR_TEAL = Color.parseColor("#0F766E")
    private val COLOR_SECONDARY = Color.parseColor("#006A63")
    private val COLOR_GOLD = Color.parseColor("#D97706")
    private val COLOR_ERROR = Color.parseColor("#BA1A1A")
    private val COLOR_TEXT_MAIN = Color.parseColor("#0B1C30")
    private val COLOR_TEXT_MUTED = Color.parseColor("#444651")
    private val COLOR_SURFACE_TINT = Color.parseColor("#EFF4FF")
    private val COLOR_ROW_ALT = Color.parseColor("#F8FAFF")
    private val COLOR_BORDER = Color.parseColor("#C5C5D3")
    private val COLOR_VERIFIED_BG = Color.parseColor("#E6F4F1")
    private val COLOR_WARN_BG = Color.parseColor("#FFEDEA")
    private val COLOR_WHITE = Color.WHITE

    private data class ColumnSpec(
        val key: String,
        val titleAr: String,
        val titleEn: String,
        val weight: Float,
        val isNumeric: Boolean = false
    )

    private val COLUMNS_LTR = listOf(
        ColumnSpec("date", "التاريخ", "Date", 0.12f),
        ColumnSpec("ref", "المرجع", "Ref", 0.16f),
        ColumnSpec("desc", "البيان", "Description", 0.28f),
        ColumnSpec("debit", "مدين", "Debit", 0.14f, isNumeric = true),
        ColumnSpec("credit", "دائن", "Credit", 0.14f, isNumeric = true),
        ColumnSpec("balance", "الرصيد", "Balance", 0.16f, isNumeric = true)
    )

    private val COLUMNS_RTL = COLUMNS_LTR.reversed()

    internal class PagePlan(
        val pageIndex: Int,
        val isFirstPage: Boolean,
        val lines: List<AccountStatementLine>,
        val includeOpeningRow: Boolean,
        val includeClosingSummary: Boolean
    )

    fun generate(
        context: Context,
        document: AccountStatementDocument,
        hideBalances: Boolean = false
    ): PdfGenerationResult {
        val mathVerified = ReportsAndStatementEngine.verifyStatementMath(document)
        val isRtl = document.isArabic
        val columns = if (isRtl) COLUMNS_RTL else COLUMNS_LTR

        val baseTypeface = loadFontSafe(context, R.font.cairo, Typeface.DEFAULT)
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)
        val monoTypeface = loadFontSafe(context, R.font.jetbrains_mono, Typeface.MONOSPACE)
        val monoBoldTypeface = Typeface.create(monoTypeface, Typeface.BOLD)

        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val shortDateFmt = SimpleDateFormat("MM/dd", Locale.US)

        val headerHeightFirstPage = 232f
        val headerHeightContinuation = 56f
        val tableHeaderHeight = 24f
        val openingRowHeight = 24f
        val summaryBlockHeight = computeSummaryBlockHeight(document, boldTypeface, baseTypeface, isRtl)

        // Pre-measure every statement line so rows never split mid-line across pages.
        val rowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseTypeface
            textSize = 8.5f
            color = COLOR_TEXT_MAIN
        }
        val descColWidth = (CONTENT_WIDTH * 0.28f) - 10f
        val lineHeights = document.lines.map { line ->
            val label = if (line.reversed) {
                val badge = if (isRtl) "[معكوس] " else "[REVERSED] "
                badge + line.description
            } else {
                line.description
            }
            val layout = buildStaticLayout(
                text = label,
                paint = rowPaint,
                widthPx = descColWidth.toInt().coerceAtLeast(40),
                isRtl = isRtl,
                alignment = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
                maxLines = 3
            )
            maxOf(22f, layout.height.toFloat() + 10f)
        }

        // Compute deterministic multi-page plan so exact "Page X of Y" is known before drawing.
        val pages = buildPaginationPlan(
            lines = document.lines,
            lineHeights = lineHeights,
            firstPageStartY = MARGIN_TOP + headerHeightFirstPage,
            contPageStartY = MARGIN_TOP + headerHeightContinuation,
            tableHeaderHeight = tableHeaderHeight,
            openingRowHeight = openingRowHeight,
            summaryBlockHeight = summaryBlockHeight
        )
        val totalPages = pages.size

        val pdf = PdfDocument()
        try {
            for (plan in pages) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, plan.pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                // White clean A4 sheet
                canvas.drawColor(COLOR_WHITE)

                var cursorY = MARGIN_TOP
                if (plan.isFirstPage) {
                    cursorY = drawFirstPageHeader(
                        canvas = canvas,
                        doc = document,
                        startY = cursorY,
                        baseFont = baseTypeface,
                        boldFont = boldTypeface,
                        monoFont = monoTypeface,
                        monoBoldFont = monoBoldTypeface,
                        dateFmt = dateFmt,
                        hideBalances = hideBalances
                    )
                } else {
                    cursorY = drawContinuationHeader(
                        canvas = canvas,
                        doc = document,
                        startY = cursorY,
                        boldFont = boldTypeface,
                        monoFont = monoTypeface,
                        isRtl = isRtl
                    )
                }

                // Draw table if this page carries opening row or detail lines
                if (plan.includeOpeningRow || plan.lines.isNotEmpty()) {
                    cursorY = drawTableHeader(
                        canvas = canvas,
                        columns = columns,
                        startY = cursorY,
                        height = tableHeaderHeight,
                        boldFont = boldTypeface,
                        isRtl = isRtl
                    )

                    if (plan.includeOpeningRow) {
                        cursorY = drawOpeningRow(
                            canvas = canvas,
                            doc = document,
                            columns = columns,
                            startY = cursorY,
                            height = openingRowHeight,
                            baseFont = baseTypeface,
                            boldFont = boldTypeface,
                            monoBoldFont = monoBoldTypeface,
                            dateFmt = shortDateFmt,
                            hideBalances = hideBalances
                        )
                    }

                    var runningGlobalIdx = pages
                        .take(plan.pageIndex)
                        .sumOf { it.lines.size }
                    for (line in plan.lines) {
                        val rowH = if (runningGlobalIdx in lineHeights.indices) lineHeights[runningGlobalIdx] else 22f
                        val isAlt = (runningGlobalIdx % 2 == 1)
                        cursorY = drawLineRow(
                            canvas = canvas,
                            doc = document,
                            line = line,
                            columns = columns,
                            startY = cursorY,
                            height = rowH,
                            isAlt = isAlt,
                            baseFont = baseTypeface,
                            monoFont = monoTypeface,
                            monoBoldFont = monoBoldTypeface,
                            dateFmt = shortDateFmt,
                            hideBalances = hideBalances
                        )
                        runningGlobalIdx++
                    }
                }

                // Draw totals, verification banner, and notes intact on the final planned page.
                if (plan.includeClosingSummary) {
                    cursorY += 10f
                    drawClosingSummary(
                        canvas = canvas,
                        doc = document,
                        mathVerified = mathVerified,
                        startY = cursorY,
                        baseFont = baseTypeface,
                        boldFont = boldTypeface,
                        monoBoldFont = monoBoldTypeface,
                        hideBalances = hideBalances
                    )
                }

                drawFooter(
                    canvas = canvas,
                    doc = document,
                    pageNumber = plan.pageIndex + 1,
                    totalPages = totalPages,
                    generatedAt = dateTimeFmt.format(Date(document.issueDateMillis)),
                    baseFont = baseTypeface,
                    monoFont = monoTypeface
                )

                pdf.finishPage(page)
            }

            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val safeName = document.statementNumber.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(exportsDir, "${safeName}.pdf")
            FileOutputStream(file).use { out ->
                pdf.writeTo(out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            return PdfGenerationResult(
                file = file,
                contentUri = uri,
                pageCount = totalPages,
                sizeBytes = file.length(),
                mathVerified = mathVerified
            )
        } finally {
            pdf.close()
        }
    }

    internal fun buildPaginationPlan(
        lines: List<AccountStatementLine>,
        lineHeights: List<Float>,
        firstPageStartY: Float,
        contPageStartY: Float,
        tableHeaderHeight: Float,
        openingRowHeight: Float,
        summaryBlockHeight: Float
    ): List<PagePlan> {
        val result = mutableListOf<PagePlan>()
        var pageIndex = 0
        var cursorY = firstPageStartY + tableHeaderHeight + openingRowHeight
        var currentLines = mutableListOf<AccountStatementLine>()
        var includeOpening = true

        for (i in lines.indices) {
            val h = lineHeights[i]
            if (currentLines.isNotEmpty() && cursorY + h > MAX_BODY_Y) {
                result.add(
                    PagePlan(
                        pageIndex = pageIndex,
                        isFirstPage = pageIndex == 0,
                        lines = currentLines.toList(),
                        includeOpeningRow = includeOpening,
                        includeClosingSummary = false
                    )
                )
                pageIndex++
                includeOpening = false
                currentLines = mutableListOf()
                cursorY = contPageStartY + tableHeaderHeight
            }
            currentLines.add(lines[i])
            cursorY += h
        }

        // Check if closing totals/notes box fits on the current page.
        val needsExtraPageForSummary = (cursorY + 10f + summaryBlockHeight) > MAX_BODY_Y
        if (needsExtraPageForSummary) {
            result.add(
                PagePlan(
                    pageIndex = pageIndex,
                    isFirstPage = pageIndex == 0,
                    lines = currentLines.toList(),
                    includeOpeningRow = includeOpening,
                    includeClosingSummary = false
                )
            )
            pageIndex++
            result.add(
                PagePlan(
                    pageIndex = pageIndex,
                    isFirstPage = false,
                    lines = emptyList(),
                    includeOpeningRow = false,
                    includeClosingSummary = true
                )
            )
        } else {
            result.add(
                PagePlan(
                    pageIndex = pageIndex,
                    isFirstPage = pageIndex == 0,
                    lines = currentLines.toList(),
                    includeOpeningRow = includeOpening,
                    includeClosingSummary = true
                )
            )
        }
        return result
    }

    private fun drawJeebakEmblem(canvas: Canvas, x: Float, y: Float, size: Float) {
        val scale = size / 64f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.color = COLOR_INDIGO
        canvas.drawRoundRect(
            RectF(x + 8f * scale, y + 10f * scale, x + 30f * scale, y + 46f * scale),
            6f * scale,
            6f * scale,
            paint
        )
        paint.color = COLOR_TEAL
        canvas.drawRoundRect(
            RectF(x + 34f * scale, y + 18f * scale, x + 56f * scale, y + 54f * scale),
            6f * scale,
            6f * scale,
            paint
        )
        paint.color = COLOR_GOLD
        canvas.drawRoundRect(
            RectF(x + 18f * scale, y + 29f * scale, x + 46f * scale, y + 35f * scale),
            3f * scale,
            3f * scale,
            paint
        )
    }

    private fun drawFirstPageHeader(
        canvas: Canvas,
        doc: AccountStatementDocument,
        startY: Float,
        baseFont: Typeface,
        boldFont: Typeface,
        monoFont: Typeface,
        monoBoldFont: Typeface,
        dateFmt: SimpleDateFormat,
        hideBalances: Boolean
    ): Float {
        val isRtl = doc.isArabic
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = COLOR_BORDER
        }

        // Top navy accent stripe
        fillPaint.color = COLOR_PRIMARY
        canvas.drawRoundRect(
            RectF(MARGIN_H, startY, PAGE_WIDTH_PT - MARGIN_H, startY + 5f),
            2.5f,
            2.5f,
            fillPaint
        )

        val brandY = startY + 14f
        val emblemSize = 36f
        val emblemX = if (isRtl) PAGE_WIDTH_PT - MARGIN_H - emblemSize else MARGIN_H
        drawJeebakEmblem(canvas, emblemX, brandY, emblemSize)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 15f
            color = COLOR_PRIMARY
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseFont
            textSize = 8.5f
            color = COLOR_TEXT_MUTED
        }
        val metaBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBoldFont
            textSize = 9.5f
            color = COLOR_TEXT_MAIN
        }
        val metaMutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseFont
            textSize = 8f
            color = COLOR_TEXT_MUTED
        }

        val brandTextWidth = 260
        val brandTextX = if (isRtl) {
            emblemX - 10f - brandTextWidth
        } else {
            emblemX + emblemSize + 10f
        }
        drawTextBlock(
            canvas,
            if (isRtl) "جيبك | JEEBAK" else "JEEBAK | جيبك",
            titlePaint,
            brandTextX,
            brandY + 1f,
            brandTextWidth,
            isRtl,
            if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        )
        drawTextBlock(
            canvas,
            if (isRtl) "كشف حساب رسمي • نظام إدارة الديون" else "Official Account Statement • Debt Ledger",
            subtitlePaint,
            brandTextX,
            brandY + 21f,
            brandTextWidth,
            isRtl,
            if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        )

        val metaBlockWidth = 190
        val metaBlockX = if (isRtl) MARGIN_H else PAGE_WIDTH_PT - MARGIN_H - metaBlockWidth
        val metaAlign = if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
        drawTextBlock(
            canvas,
            doc.statementNumber,
            metaBoldPaint,
            metaBlockX,
            brandY + 1f,
            metaBlockWidth,
            false,
            metaAlign
        )
        val issueLabel = if (isRtl) {
            "تاريخ الإصدار: ${dateFmt.format(Date(doc.issueDateMillis))}"
        } else {
            "Issued: ${dateFmt.format(Date(doc.issueDateMillis))}"
        }
        drawTextBlock(
            canvas,
            issueLabel,
            metaMutedPaint,
            metaBlockX,
            brandY + 16f,
            metaBlockWidth,
            isRtl,
            metaAlign
        )
        val curBadge = if (isRtl) "العملة: ${doc.currencyCode}" else "Currency: ${doc.currencyCode}"
        val currencyBadgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 8.5f
            color = COLOR_TEAL
        }
        drawTextBlock(
            canvas,
            curBadge,
            currencyBadgePaint,
            metaBlockX,
            brandY + 29f,
            metaBlockWidth,
            isRtl,
            metaAlign
        )

        // Metadata card: Business/Ledger & Counterparty & Period
        val metaCardTop = brandY + 48f
        val metaCardBottom = metaCardTop + 62f
        val metaCardRect = RectF(MARGIN_H, metaCardTop, PAGE_WIDTH_PT - MARGIN_H, metaCardBottom)
        fillPaint.color = COLOR_SURFACE_TINT
        canvas.drawRoundRect(metaCardRect, 8f, 8f, fillPaint)
        canvas.drawRoundRect(metaCardRect, 8f, 8f, strokePaint)

        val halfW = (CONTENT_WIDTH / 2f) - 16f
        val rightColX = MARGIN_H + (CONTENT_WIDTH / 2f) + 8f
        val leftColX = MARGIN_H + 10f
        val ownerX = if (isRtl) rightColX else leftColX
        val counterpartyX = if (isRtl) leftColX else rightColX
        val alignCol = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseFont
            textSize = 7.5f
            color = COLOR_TEXT_MUTED
        }
        val valueBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 9.5f
            color = COLOR_TEXT_MAIN
        }
        val subValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseFont
            textSize = 8f
            color = COLOR_TEXT_MUTED
        }

        drawTextBlock(
            canvas,
            if (isRtl) "الدفتر / النشاط" else "Ledger / Business",
            labelPaint,
            ownerX,
            metaCardTop + 7f,
            halfW.toInt(),
            isRtl,
            alignCol
        )
        drawTextBlock(
            canvas,
            doc.businessName,
            valueBoldPaint,
            ownerX,
            metaCardTop + 18f,
            halfW.toInt(),
            isRtl,
            alignCol,
            maxLines = 1
        )
        drawTextBlock(
            canvas,
            doc.ledgerLabel,
            subValuePaint,
            ownerX,
            metaCardTop + 32f,
            halfW.toInt(),
            isRtl,
            alignCol,
            maxLines = 1
        )
        val periodLine = if (isRtl) {
            "الفترة: ${doc.periodLabel} (${dateFmt.format(Date(doc.periodStartMillis))} — ${dateFmt.format(Date(doc.periodEndMillis))})"
        } else {
            "Period: ${doc.periodLabel} (${dateFmt.format(Date(doc.periodStartMillis))} – ${dateFmt.format(Date(doc.periodEndMillis))})"
        }
        drawTextBlock(
            canvas,
            periodLine,
            subValuePaint,
            ownerX,
            metaCardTop + 44f,
            halfW.toInt(),
            isRtl,
            alignCol,
            maxLines = 1
        )

        // Vertical divider
        val divX = MARGIN_H + (CONTENT_WIDTH / 2f)
        canvas.drawLine(divX, metaCardTop + 8f, divX, metaCardBottom - 8f, strokePaint)

        drawTextBlock(
            canvas,
            if (isRtl) "صاحب الحساب المقابل" else "Counterparty",
            labelPaint,
            counterpartyX,
            metaCardTop + 7f,
            halfW.toInt(),
            isRtl,
            alignCol
        )
        drawTextBlock(
            canvas,
            doc.counterpartyName,
            valueBoldPaint,
            counterpartyX,
            metaCardTop + 18f,
            halfW.toInt(),
            isRtl,
            alignCol,
            maxLines = 1
        )
        if (!doc.counterpartyPhone.isNullOrBlank()) {
            drawTextBlock(
                canvas,
                doc.counterpartyPhone,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = monoFont
                    textSize = 8f
                    color = COLOR_TEXT_MUTED
                },
                counterpartyX,
                metaCardTop + 33f,
                halfW.toInt(),
                false,
                alignCol,
                maxLines = 1
            )
        }
        val txCountText = if (isRtl) {
            "عدد الحركات: ${doc.lines.size}"
        } else {
            "Transactions: ${doc.lines.size}"
        }
        drawTextBlock(
            canvas,
            txCountText,
            subValuePaint,
            counterpartyX,
            metaCardTop + 44f,
            halfW.toInt(),
            isRtl,
            alignCol,
            maxLines = 1
        )

        // KPI Strip: Opening | Additions (Debit) | Payments (Credit) | Closing
        val kpiTop = metaCardBottom + 12f
        val kpiH = 44f
        val kpiGap = 8f
        val kpiW = (CONTENT_WIDTH - (kpiGap * 3f)) / 4f

        val kpiSpecs = listOf(
            Triple(
                if (isRtl) "الرصيد الافتتاحي" else "Opening Balance",
                formatMoney(doc.openingBalanceMinor, doc, hideBalances),
                false to COLOR_TEXT_MAIN
            ),
            Triple(
                if (isRtl) "الإضافات (مدين)" else "Additions (Debit)",
                formatMoney(doc.totalAdditionsMinor, doc, hideBalances),
                false to COLOR_INDIGO
            ),
            Triple(
                if (isRtl) "الدفعات (دائن)" else "Payments (Credit)",
                formatMoney(doc.totalPaymentsMinor, doc, hideBalances),
                false to COLOR_SECONDARY
            ),
            Triple(
                if (isRtl) "الرصيد الختامي" else "Closing Balance",
                formatMoney(doc.closingBalanceMinor, doc, hideBalances),
                true to COLOR_WHITE
            )
        )
        val orderedKpis = if (isRtl) kpiSpecs.reversed() else kpiSpecs
        orderedKpis.forEachIndexed { idx, (label, value, stylePair) ->
            val (highlighted, textColor) = stylePair
            val left = MARGIN_H + idx * (kpiW + kpiGap)
            val rect = RectF(left, kpiTop, left + kpiW, kpiTop + kpiH)
            fillPaint.color = if (highlighted) COLOR_PRIMARY else COLOR_WHITE
            canvas.drawRoundRect(rect, 7f, 7f, fillPaint)
            if (!highlighted) {
                canvas.drawRoundRect(rect, 7f, 7f, strokePaint)
            }
            val kpLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = baseFont
                textSize = 7.2f
                color = if (highlighted) Color.parseColor("#B6C4FF") else COLOR_TEXT_MUTED
            }
            val kpValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = monoBoldFont
                textSize = 9f
                color = textColor
            }
            drawTextBlock(
                canvas, label, kpLabelPaint,
                left + 6f, kpiTop + 7f, (kpiW - 12f).toInt(),
                isRtl, Layout.Alignment.ALIGN_CENTER, maxLines = 1
            )
            drawTextBlock(
                canvas, value, kpValPaint,
                left + 4f, kpiTop + 21f, (kpiW - 8f).toInt(),
                false, Layout.Alignment.ALIGN_CENTER, maxLines = 1
            )
        }

        // Section heading above table
        val headingY = kpiTop + kpiH + 14f
        drawTextBlock(
            canvas,
            if (isRtl) "تفاصيل حركة الحساب (${doc.currencyCode})" else "Account Activity Details (${doc.currencyCode})",
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldFont
                textSize = 9.5f
                color = COLOR_PRIMARY
            },
            MARGIN_H,
            headingY,
            CONTENT_WIDTH.toInt(),
            isRtl,
            if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        )

        return headingY + 18f
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        doc: AccountStatementDocument,
        startY: Float,
        boldFont: Typeface,
        monoFont: Typeface,
        isRtl: Boolean
    ): Float {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY }
        canvas.drawRoundRect(
            RectF(MARGIN_H, startY, PAGE_WIDTH_PT - MARGIN_H, startY + 3.5f),
            2f, 2f, fillPaint
        )
        drawJeebakEmblem(
            canvas,
            if (isRtl) PAGE_WIDTH_PT - MARGIN_H - 22f else MARGIN_H,
            startY + 10f,
            22f
        )
        val text = if (isRtl) {
            "تابع كشف حساب: ${doc.counterpartyName} (${doc.currencyCode})"
        } else {
            "Statement Continuation: ${doc.counterpartyName} (${doc.currencyCode})"
        }
        val titleX = if (isRtl) MARGIN_H + 130f else MARGIN_H + 30f
        val titleW = (CONTENT_WIDTH - 160f).toInt()
        drawTextBlock(
            canvas,
            text,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldFont
                textSize = 10f
                color = COLOR_PRIMARY
            },
            titleX,
            startY + 13f,
            titleW,
            isRtl,
            if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
            maxLines = 1
        )
        drawTextBlock(
            canvas,
            doc.statementNumber,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = monoFont
                textSize = 8.5f
                color = COLOR_TEXT_MUTED
            },
            if (isRtl) MARGIN_H else PAGE_WIDTH_PT - MARGIN_H - 125f,
            startY + 14f,
            125,
            false,
            if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE,
            maxLines = 1
        )
        val linePaint = Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 0.8f
        }
        canvas.drawLine(MARGIN_H, startY + 38f, PAGE_WIDTH_PT - MARGIN_H, startY + 38f, linePaint)
        return startY + 46f
    }

    private fun drawTableHeader(
        canvas: Canvas,
        columns: List<ColumnSpec>,
        startY: Float,
        height: Float,
        boldFont: Typeface,
        isRtl: Boolean
    ): Float {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_INDIGO }
        canvas.drawRect(MARGIN_H, startY, PAGE_WIDTH_PT - MARGIN_H, startY + height, fillPaint)

        val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 8f
            color = COLOR_WHITE
        }

        var x = MARGIN_H
        for (col in columns) {
            val w = CONTENT_WIDTH * col.weight
            val align = when {
                col.isNumeric -> Layout.Alignment.ALIGN_OPPOSITE
                isRtl -> Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_NORMAL
            }
            drawTextBlock(
                canvas = canvas,
                text = if (isRtl) col.titleAr else col.titleEn,
                paint = headerTextPaint,
                x = x + 4f,
                y = startY + 6f,
                widthPx = (w - 8f).toInt().coerceAtLeast(24),
                isRtl = isRtl,
                alignment = align,
                maxLines = 1
            )
            x += w
        }
        return startY + height
    }

    private fun drawOpeningRow(
        canvas: Canvas,
        doc: AccountStatementDocument,
        columns: List<ColumnSpec>,
        startY: Float,
        height: Float,
        baseFont: Typeface,
        boldFont: Typeface,
        monoBoldFont: Typeface,
        dateFmt: SimpleDateFormat,
        hideBalances: Boolean
    ): Float {
        val isRtl = doc.isArabic
        canvas.drawRect(
            MARGIN_H, startY, PAGE_WIDTH_PT - MARGIN_H, startY + height,
            Paint().apply { color = COLOR_SURFACE_TINT }
        )
        canvas.drawLine(
            MARGIN_H, startY + height, PAGE_WIDTH_PT - MARGIN_H, startY + height,
            Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f }
        )

        var x = MARGIN_H
        for (col in columns) {
            val w = CONTENT_WIDTH * col.weight
            val cellText = when (col.key) {
                "date" -> dateFmt.format(Date(doc.periodStartMillis))
                "ref" -> "OPEN"
                "desc" -> if (isRtl) "الرصيد الافتتاحي المرحّل" else "Opening Balance Carried Forward"
                "balance" -> formatMoney(doc.openingBalanceMinor, doc, hideBalances, includeCurrency = false)
                else -> "—"
            }
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = when (col.key) {
                    "balance", "ref" -> monoBoldFont
                    "desc" -> boldFont
                    else -> baseFont
                }
                textSize = 8f
                color = if (col.key == "balance") COLOR_PRIMARY else COLOR_TEXT_MAIN
            }
            val align = when {
                col.isNumeric -> Layout.Alignment.ALIGN_OPPOSITE
                isRtl -> Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_NORMAL
            }
            drawTextBlock(
                canvas, cellText, paint,
                x + 4f, startY + 6f, (w - 8f).toInt().coerceAtLeast(24),
                if (col.isNumeric || col.key == "ref" || col.key == "date") false else isRtl,
                align, maxLines = 1
            )
            x += w
        }
        return startY + height
    }

    private fun drawLineRow(
        canvas: Canvas,
        doc: AccountStatementDocument,
        line: AccountStatementLine,
        columns: List<ColumnSpec>,
        startY: Float,
        height: Float,
        isAlt: Boolean,
        baseFont: Typeface,
        monoFont: Typeface,
        monoBoldFont: Typeface,
        dateFmt: SimpleDateFormat,
        hideBalances: Boolean
    ): Float {
        val isRtl = doc.isArabic
        if (isAlt || line.reversed) {
            canvas.drawRect(
                MARGIN_H, startY, PAGE_WIDTH_PT - MARGIN_H, startY + height,
                Paint().apply { color = if (line.reversed) COLOR_WARN_BG else COLOR_ROW_ALT }
            )
        }
        canvas.drawLine(
            MARGIN_H, startY + height, PAGE_WIDTH_PT - MARGIN_H, startY + height,
            Paint().apply { color = COLOR_BORDER; strokeWidth = 0.45f }
        )

        var x = MARGIN_H
        for (col in columns) {
            val w = CONTENT_WIDTH * col.weight
            val cellText = when (col.key) {
                "date" -> dateFmt.format(Date(line.occurredAtMillis))
                "ref" -> line.referenceCode
                "desc" -> if (line.reversed) {
                    val badge = if (isRtl) "[معكوس] " else "[REVERSED] "
                    badge + line.description
                } else {
                    line.description
                }
                "debit" -> if (line.debitMinor == 0L) "—"
                    else formatMoney(line.debitMinor, doc, hideBalances, includeCurrency = false)
                "credit" -> if (line.creditMinor == 0L) "—"
                    else formatMoney(line.creditMinor, doc, hideBalances, includeCurrency = false)
                "balance" -> formatMoney(line.runningBalanceMinor, doc, hideBalances, includeCurrency = false)
                else -> ""
            }
            val color = when {
                line.reversed && col.key == "desc" -> COLOR_ERROR
                col.key == "debit" && line.debitMinor > 0L -> COLOR_INDIGO
                col.key == "credit" && line.creditMinor > 0L -> COLOR_SECONDARY
                col.key == "balance" -> COLOR_TEXT_MAIN
                col.key == "date" || col.key == "ref" -> COLOR_TEXT_MUTED
                else -> COLOR_TEXT_MAIN
            }
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = when (col.key) {
                    "balance" -> monoBoldFont
                    "debit", "credit", "date", "ref" -> monoFont
                    else -> baseFont
                }
                textSize = if (col.key == "ref") 7.2f else 8f
                this.color = color
                if (line.reversed && (col.key == "debit" || col.key == "credit")) {
                    isStrikeThruText = true
                }
            }
            val align = when {
                col.isNumeric -> Layout.Alignment.ALIGN_OPPOSITE
                isRtl -> Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_NORMAL
            }
            drawTextBlock(
                canvas, cellText, paint,
                x + 4f, startY + 5f, (w - 8f).toInt().coerceAtLeast(24),
                if (col.isNumeric || col.key == "ref" || col.key == "date") false else isRtl,
                align,
                maxLines = if (col.key == "desc") 3 else 1
            )
            x += w
        }
        return startY + height
    }

    private fun computeSummaryBlockHeight(
        doc: AccountStatementDocument,
        boldFont: Typeface,
        baseFont: Typeface,
        isRtl: Boolean
    ): Float {
        var h = 76f // totals card + verification pill
        if (doc.reversedCount > 0) h += 18f
        if (!doc.notes.isNullOrBlank()) {
            val layout = buildStaticLayout(
                text = doc.notes,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = baseFont
                    textSize = 8.2f
                },
                widthPx = (CONTENT_WIDTH - 24f).toInt(),
                isRtl = isRtl,
                alignment = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
                maxLines = 6
            )
            h += 24f + layout.height.toFloat()
        }
        return h + 10f
    }

    private fun drawClosingSummary(
        canvas: Canvas,
        doc: AccountStatementDocument,
        mathVerified: Boolean,
        startY: Float,
        baseFont: Typeface,
        boldFont: Typeface,
        monoBoldFont: Typeface,
        hideBalances: Boolean
    ) {
        val isRtl = doc.isArabic
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = COLOR_BORDER
        }

        // Totals card
        val totalsH = 44f
        val rect = RectF(MARGIN_H, startY, PAGE_WIDTH_PT - MARGIN_H, startY + totalsH)
        fillPaint.color = COLOR_SURFACE_TINT
        canvas.drawRoundRect(rect, 7f, 7f, fillPaint)
        canvas.drawRoundRect(rect, 7f, 7f, strokePaint)

        val cellW = CONTENT_WIDTH / 3f
        val totalsSpecs = listOf(
            Triple(
                if (isRtl) "إجمالي الإضافات (مدين)" else "Total Additions (Debit)",
                formatMoney(doc.totalAdditionsMinor, doc, hideBalances),
                COLOR_INDIGO
            ),
            Triple(
                if (isRtl) "إجمالي الدفعات (دائن)" else "Total Payments (Credit)",
                formatMoney(doc.totalPaymentsMinor, doc, hideBalances),
                COLOR_SECONDARY
            ),
            Triple(
                if (isRtl) "الرصيد الختامي" else "Closing Balance",
                formatMoney(doc.closingBalanceMinor, doc, hideBalances),
                COLOR_PRIMARY
            )
        )
        val orderedTotals = if (isRtl) totalsSpecs.reversed() else totalsSpecs
        orderedTotals.forEachIndexed { idx, (label, value, valColor) ->
            val lx = MARGIN_H + idx * cellW
            drawTextBlock(
                canvas, label,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = baseFont
                    textSize = 7.5f
                    color = COLOR_TEXT_MUTED
                },
                lx + 8f, startY + 7f, (cellW - 16f).toInt(),
                isRtl, Layout.Alignment.ALIGN_CENTER, maxLines = 1
            )
            drawTextBlock(
                canvas, value,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = monoBoldFont
                    textSize = 10f
                    color = valColor
                },
                lx + 6f, startY + 21f, (cellW - 12f).toInt(),
                false, Layout.Alignment.ALIGN_CENTER, maxLines = 1
            )
        }

        // Math Verification banner
        var y = startY + totalsH + 8f
        val badgeRect = RectF(MARGIN_H, y, PAGE_WIDTH_PT - MARGIN_H, y + 22f)
        fillPaint.color = if (mathVerified) COLOR_VERIFIED_BG else COLOR_WARN_BG
        canvas.drawRoundRect(badgeRect, 6f, 6f, fillPaint)
        val verifyText = if (mathVerified) {
            if (isRtl) {
                "✓ تطابق حسابي موثق: الافتتاحي + الإضافات − الدفعات = الختامي (${doc.currencyCode})"
            } else {
                "✓ Math verified: Opening + Additions − Payments = Closing (${doc.currencyCode})"
            }
        } else {
            if (isRtl) "تحذير: يرجى مراجعة تسلسل الأرصدة" else "Warning: Please review running balance sequence"
        }
        drawTextBlock(
            canvas, verifyText,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldFont
                textSize = 8f
                color = if (mathVerified) COLOR_SECONDARY else COLOR_ERROR
            },
            MARGIN_H + 10f, y + 6f, (CONTENT_WIDTH - 20f).toInt(),
            isRtl,
            if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
            maxLines = 1
        )
        y += 28f

        if (doc.reversedCount > 0) {
            val revMsg = if (isRtl) {
                "ملاحظة تدقيق: يتضمن الكشف ${doc.reversedCount} حركة معكوسة معروضة للشفافية ولا تؤثر على الإجماليات."
            } else {
                "Audit note: ${doc.reversedCount} reversed entry/entries shown for transparency and excluded from totals."
            }
            drawTextBlock(
                canvas, revMsg,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = baseFont
                    textSize = 7.5f
                    color = COLOR_ERROR
                },
                MARGIN_H + 4f, y, (CONTENT_WIDTH - 8f).toInt(),
                isRtl,
                if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
                maxLines = 1
            )
            y += 16f
        }

        if (!doc.notes.isNullOrBlank()) {
            val noteLayout = buildStaticLayout(
                text = doc.notes,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = baseFont
                    textSize = 8.2f
                    color = COLOR_TEXT_MAIN
                },
                widthPx = (CONTENT_WIDTH - 24f).toInt(),
                isRtl = isRtl,
                alignment = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
                maxLines = 6
            )
            val noteH = 22f + noteLayout.height.toFloat()
            val noteRect = RectF(MARGIN_H, y, PAGE_WIDTH_PT - MARGIN_H, y + noteH)
            fillPaint.color = COLOR_WHITE
            canvas.drawRoundRect(noteRect, 6f, 6f, fillPaint)
            canvas.drawRoundRect(noteRect, 6f, 6f, strokePaint)
            drawTextBlock(
                canvas,
                if (isRtl) "ملاحظات الكشف" else "Statement Notes",
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = boldFont
                    textSize = 8f
                    color = COLOR_PRIMARY
                },
                MARGIN_H + 10f, y + 6f, (CONTENT_WIDTH - 20f).toInt(),
                isRtl,
                if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL,
                maxLines = 1
            )
            canvas.save()
            canvas.translate(MARGIN_H + 12f, y + 18f)
            noteLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawFooter(
        canvas: Canvas,
        doc: AccountStatementDocument,
        pageNumber: Int,
        totalPages: Int,
        generatedAt: String,
        baseFont: Typeface,
        monoFont: Typeface
    ) {
        val isRtl = doc.isArabic
        canvas.drawLine(
            MARGIN_H, FOOTER_Y - 8f, PAGE_WIDTH_PT - MARGIN_H, FOOTER_Y - 8f,
            Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f }
        )
        val leftText = if (isRtl) {
            "صادر عبر تطبيق جيبك (JEEBAK) • $generatedAt"
        } else {
            "Generated by JEEBAK (جيبك) • $generatedAt"
        }
        val pageLabel = if (isRtl) {
            "صفحة $pageNumber من $totalPages"
        } else {
            "Page $pageNumber of $totalPages"
        }

        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseFont
            textSize = 7.5f
            color = COLOR_TEXT_MUTED
        }
        val pagePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoFont
            textSize = 7.5f
            color = COLOR_TEXT_MAIN
        }

        if (isRtl) {
            drawTextBlock(canvas, leftText, footerPaint, PAGE_WIDTH_PT - MARGIN_H - 320f, FOOTER_Y - 3f, 320, true, Layout.Alignment.ALIGN_OPPOSITE, 1)
            drawTextBlock(canvas, pageLabel, pagePaint, MARGIN_H, FOOTER_Y - 3f, 120, true, Layout.Alignment.ALIGN_NORMAL, 1)
        } else {
            drawTextBlock(canvas, leftText, footerPaint, MARGIN_H, FOOTER_Y - 3f, 320, false, Layout.Alignment.ALIGN_NORMAL, 1)
            drawTextBlock(canvas, pageLabel, pagePaint, PAGE_WIDTH_PT - MARGIN_H - 120f, FOOTER_Y - 3f, 120, false, Layout.Alignment.ALIGN_OPPOSITE, 1)
        }
    }

    private fun formatMoney(
        minor: Long,
        doc: AccountStatementDocument,
        hideBalances: Boolean,
        includeCurrency: Boolean = true
    ): String {
        if (hideBalances) return "••••"
        return CurrencyMath.formatMinorUnits(
            minorUnits = minor,
            minorUnitDigits = doc.currencyPrecision,
            currencyLabel = if (includeCurrency) doc.currencyCode else "",
            includeCurrency = includeCurrency
        )
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        widthPx: Int,
        isRtl: Boolean,
        alignment: Layout.Alignment,
        maxLines: Int
    ): StaticLayout {
        val dir = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(16))
            .setAlignment(alignment)
            .setTextDirection(dir)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .build()
    }

    private fun drawTextBlock(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        widthPx: Int,
        isRtl: Boolean,
        alignment: Layout.Alignment,
        maxLines: Int = 2
    ) {
        val layout = buildStaticLayout(text, paint, widthPx, isRtl, alignment, maxLines)
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun loadFontSafe(context: Context, resId: Int, fallback: Typeface): Typeface {
        return try {
            ResourcesCompat.getFont(context, resId) ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
