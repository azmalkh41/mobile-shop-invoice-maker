package com.mobileshop.invoice.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.models.PaymentStatus
import com.mobileshop.invoice.models.UpiPayment
import com.mobileshop.invoice.utils.DateUtils
import kotlin.math.max

class PdfContentTooLargeException(message: String) : Exception(message)

/**
 * Premium navy/gold invoice renderer. Draws with bundled static TTF fonts
 * (no variable/system fonts) so spacing and glyph metrics are stable in the
 * generated PDF. The tail (terms/totals/QR/signature/footer) is placed
 * immediately after the items table (wrap-content), never pinned to the page
 * bottom.
 */
internal class InvoicePageRenderer(
    private val invoice: Invoice,
    private val pageWidth: Float,
    private val pageHeight: Float,
    private val compact: Boolean,
    private val typefaces: PdfTypefaces
) {
    private val margin = if (compact) 14f else 18f
    private val contentW = pageWidth - margin * 2f
    private val contentRight = margin + contentW

    // Palette
    private val navy = Color.rgb(14, 26, 43)      // #0E1A2B
    private val navy2 = Color.rgb(22, 38, 61)     // #16263D
    private val gold = Color.rgb(201, 162, 77)    // #C9A24D
    private val goldLight = Color.rgb(246, 239, 220) // #F6EFDC
    private val ink = Color.rgb(27, 36, 51)        // #1B2433
    private val mute = Color.rgb(107, 114, 128)    // #6B7280
    private val line = Color.rgb(227, 230, 235)    // #E3E6EB
    private val card = Color.rgb(247, 248, 250)    // #F7F8FA
    private val paidGreen = Color.rgb(30, 142, 90) // #1E8E5A
    private val paidGreenBg = Color.rgb(228, 245, 236) // #E4F5EC
    private val partialAmber = Color.rgb(138, 90, 18)
    private val partialAmberBg = Color.rgb(251, 240, 221)
    private val unpaidRed = Color.rgb(158, 50, 43)
    private val unpaidRedBg = Color.rgb(250, 232, 230)

    // Geometry
    private val headerHeight = if (compact) 56f else 72f
    private val headerGap = if (compact) 6f else 10f
    private val customerGap = if (compact) 6f else 10f
    private val customerPadH = 12f
    private val customerPadV = 8f
    private val tableHeaderHeight = if (compact) 18f else 22f
    private val rowMinHeight = if (compact) 18f else 22f
    private val padH = 3.5f
    private val padV = 4.5f
    private val summaryWidth = if (compact) 210f else 200f
    private val summaryGap = if (compact) 14f else 18f
    private val normalRowHeight = if (compact) 11.5f else 12.5f
    private val grandRowHeight = if (compact) 22f else 28f
    private val signatureSpace = if (compact) 16f else 14f
    private val signatureOffset = if (compact) 6f else 14f
    private val qrSize = if (compact) 58f else 72f
    private val qrFramePad = 5f
    private val footerHeight = if (compact) 20f else 26f
    private val footerGap = if (compact) 5f else 6f
    private val statusHeight = if (compact) 15f else 18f
    private val continuationHeaderHeight = if (compact) 24f else 28f
    private val tailTopGap = if (compact) 6f else 8f

    private fun paint(
        size: Float,
        bold: Boolean = false,
        serif: Boolean = false,
        color: Int = ink,
        align: Paint.Align = Paint.Align.LEFT
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = when {
            serif && bold -> typefaces.serifBold
            bold -> typefaces.bold
            else -> typefaces.regular
        }
        isSubpixelText = true
        isLinearText = true
        textAlign = align
        // No custom letterSpacing/wordSpacing — bundled static fonts keep
        // natural spacing and measurement stable in the PDF.
    }

    // Minimums per spec: body 9pt, labels 7.5pt, store name 21pt, INVOICE 22pt, Grand Total 13pt.
    private val headerShopPaint = paint(if (compact) 21f else 22f, bold = true, serif = true, color = Color.WHITE)
    private val headerSubPaint = paint(7.8f, bold = false, color = gold)
    private val headerTitlePaint = paint(if (compact) 22f else 24f, bold = true, serif = true, color = gold)
    private val headerMetaPaint = paint(7.8f, bold = false, color = Color.WHITE)
    private val customerLabelPaint = paint(7.5f, bold = true, color = gold)
    private val customerNamePaint = paint(10.5f, bold = true)
    private val customerMetaPaint = paint(8.5f, bold = false, color = mute)
    private val statusPaint = paint(7.5f, bold = true)
    private val copyLabelPaint = paint(7.5f, bold = true, color = mute)
    private val tableHeaderPaint = paint(7.5f, bold = true, color = Color.WHITE)
    private val productPaint = paint(9f, bold = true)
    private val cellPaint = paint(9f)
    private val imeiPaint = paint(7.5f, bold = false)
    private val numericPaint = paint(9f)
    private val amountPaint = paint(9f, bold = true, color = navy)
    private val serialPaint = paint(8.5f, color = mute)
    private val termsHeaderPaint = paint(7.5f, bold = true, color = gold)
    private val termsPaint = paint(8.5f, color = mute)
    private val summaryLabelPaint = paint(9f, color = mute)
    private val summaryValuePaint = paint(9f, bold = true)
    private val summaryGrandLabelPaint = paint(9f, bold = true, color = gold)
    private val summaryGrandValuePaint = paint(13f, bold = true, color = Color.WHITE)
    private val qrLabelPaint = paint(7.5f, bold = true, color = gold)
    private val qrTitlePaint = paint(9.5f, bold = true)
    private val qrSubPaint = paint(8f, color = mute)
    private val upiPaint = paint(8.5f, bold = true)
    private val forPaint = paint(8.5f, color = mute)
    private val signatureNamePaint = paint(10.5f, bold = false, serif = true, color = ink)
    private val signatureLabelPaint = paint(7.5f, color = mute)
    private val footerPaint = paint(9f, bold = true, color = navy)
    private val footerSubPaint = paint(8f, color = mute)
    private val pagePaint = paint(7.5f, color = mute)
    private val continuationNamePaint = paint(10.5f, bold = true, color = Color.WHITE)
    private val continuationNumberPaint = paint(9.5f, bold = true, color = gold)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    // Fixed column widths (points). Tuned so RAM/STORAGE and 15-digit IMEIs fit.
    private val columnWidths: FloatArray = if (compact) {
        // Half-A4 (contentW ~ 563)
        floatArrayOf(20f, 118f, 76f, 38f, 78f, 78f, 22f, 44f, 26f, contentW - 500f)
    } else {
        // A5 (contentW ~ 380)
        floatArrayOf(14f, 76f, 52f, 26f, 62f, 62f, 18f, 30f, 18f, contentW - 358f)
    }
    private val columnLefts: FloatArray = FloatArray(columnWidths.size).also { lefts ->
        var x = margin
        for (i in columnWidths.indices) { lefts[i] = x; x += columnWidths[i] }
        // Stretch last column to exact right edge to avoid rounding gaps.
        columnWidths[columnWidths.lastIndex] = contentRight - lefts[lefts.lastIndex]
    }

    private val tableHeaderLines: List<List<String>> = listOf(
        listOf("#"),
        listOf("PRODUCT"),
        listOf("RAM / STORAGE"),
        listOf("COLOUR"),
        listOf("IMEI 1"),
        listOf("IMEI 2"),
        listOf("QTY"),
        listOf("RATE"),
        listOf("DISC."),
        listOf("AMOUNT")
    )

    internal data class Cell(val lines: List<String>, val paint: Paint, val align: Paint.Align)

    /** One item drawn as a receipt-style block (A5 layout). */
    internal data class StackedRow(
        val number: String,
        val productLines: List<String>,
        val metaLines: List<String>,
        val imeiLines: List<String>,
        val qtyRate: String,
        val discount: String?,
        val amount: String
    )

    internal data class RowLayout(
        val cells: List<Cell>,
        val height: Float,
        val stacked: StackedRow? = null
    )
    internal data class PagePlan(val rows: List<RowLayout>, val isFirst: Boolean, val tableStartY: Float)

    private data class TailLayout(
        val height: Float,
        val termsLines: List<String>,
        val leftWidth: Float,
        val summaryHeight: Float,
        val qrRowHeight: Float,
        val forLines: List<String>,
        val signatureText: String
    )

    private val rows: List<RowLayout> = invoice.items.mapIndexed { index, item -> buildRow(index, item) }
    private val customerHeight: Float = measureCustomerHeight()
    private val tail: TailLayout = measureTail()

    private fun buildRow(index: Int, item: InvoiceItem): RowLayout =
        if (compact) buildTableRow(index, item) else buildStackedRow(index, item)

    private fun buildTableRow(index: Int, item: InvoiceItem): RowLayout {
        val productText = buildString {
            append(item.brand.trim())
            if (item.model.isNotBlank()) {
                if (isNotEmpty()) append(' ')
                append(item.model.trim())
            }
        }.ifBlank { "—" }
        val ramStorage = listOf(item.ram.trim(), item.storage.trim())
            .filter { it.isNotBlank() }
            .joinToString(" / ")
            .ifBlank { "—" }
        val cells = listOf(
            Cell(listOf((index + 1).toString()), serialPaint, Paint.Align.CENTER),
            cell(productText, productPaint, 1, Paint.Align.LEFT),
            cell(ramStorage, cellPaint, 2, Paint.Align.LEFT),
            cell(item.color.trim().ifBlank { "—" }, cellPaint, 3, Paint.Align.LEFT),
            cell(item.imei1.trim().ifBlank { "—" }, imeiPaint, 4, Paint.Align.LEFT),
            cell(item.imei2.trim().ifBlank { "—" }, imeiPaint, 5, Paint.Align.LEFT),
            cell(item.quantity.toString(), numericPaint, 6, Paint.Align.CENTER),
            cell(Money.formatShort(item.unitPricePaise), numericPaint, 7, Paint.Align.RIGHT),
            cell(if (item.discountPaise > 0) Money.formatShort(item.discountPaise) else "—", numericPaint, 8, Paint.Align.RIGHT),
            cell(Money.formatShort(item.amountPaise), amountPaint, 9, Paint.Align.RIGHT)
        )
        val contentHeight = cells.maxOf { PdfText.blockHeight(it.lines, it.paint) }
        return RowLayout(cells = cells, height = max(rowMinHeight, contentHeight + padV * 2f))
    }

    private fun buildStackedRow(index: Int, item: InvoiceItem): RowLayout {
        val productText = buildString {
            append(item.brand.trim())
            if (item.model.isNotBlank()) { if (isNotEmpty()) append(' '); append(item.model.trim()) }
        }.ifBlank { "Item ${index + 1}" }
        val productLines = PdfText.wrap(productText, productPaint, contentW - padH * 2f - 26f).take(2)

        val metaParts = buildList {
            val ram = item.ram.trim()
            val storage = item.storage.trim()
            if (ram.isNotBlank() || storage.isNotBlank()) {
                add(listOf(ram, storage).filter { it.isNotBlank() }.joinToString(" / "))
            }
            item.color.trim().takeIf { it.isNotBlank() }?.let { add(it) }
        }
        val metaLines = if (metaParts.isEmpty()) emptyList() else
            PdfText.wrap(metaParts.joinToString("  ·  "), cellPaint, contentW - padH * 2f - 26f)

        val imeiParts = buildList {
            item.imei1.trim().takeIf { it.isNotBlank() }?.let { add("IMEI 1: $it") }
            item.imei2.trim().takeIf { it.isNotBlank() }?.let { add("IMEI 2: $it") }
        }
        val imeiWidth = contentW - padH * 2f - 26f
        val imeiLines = imeiParts.flatMap { PdfText.wrap(it, imeiPaint, imeiWidth) }.take(2)

        val qtyRate = "Qty ${item.quantity}  ×  ${Money.formatShort(item.unitPricePaise)}"
        val discount = if (item.discountPaise > 0) "-${Money.formatShort(item.discountPaise)}" else null
        val amount = Money.formatShort(item.amountPaise)

        val stacked = StackedRow(
            number = (index + 1).toString(),
            productLines = productLines,
            metaLines = metaLines,
            imeiLines = imeiLines,
            qtyRate = qtyRate,
            discount = discount,
            amount = amount
        )
        val height = 3.5f + PdfText.blockHeight(productLines, productPaint) +
            (if (metaLines.isEmpty()) 0f else 1f + PdfText.blockHeight(metaLines, cellPaint)) +
            (if (imeiLines.isEmpty()) 0f else 0.5f + PdfText.blockHeight(imeiLines, imeiPaint)) +
            1.5f + PdfText.lineHeight(numericPaint) + 3.5f
        return RowLayout(cells = emptyList(), height = height, stacked = stacked)
    }

    private fun cell(text: String, paint: Paint, column: Int, align: Paint.Align): Cell =
        Cell(lines = PdfText.wrap(text, paint, columnWidths[column] - padH * 2f), paint = paint, align = align)
    private fun shopName(): String = invoice.shop.name.trim().ifBlank { "Mobile Shop" }
    private fun shopNameUpper(): String = shopName().uppercase()

    private fun headerSubLine(): String {
        val city = invoice.shop.address.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val mobile = invoice.shop.mobile.trim()
        val parts = buildList {
            if (city.isNotBlank()) add(city.uppercase())
            if (mobile.isNotBlank()) add("MOB: $mobile")
            if (isEmpty()) add("MOBILE SHOP INVOICE")
        }
        return parts.joinToString("  •  ")
    }

    private fun customerAddressText(): String = invoice.customerAddress.trim()

    private fun customerMetaText(): String {
        val mobile = invoice.customerMobile.trim().ifBlank { "—" }
        val address = customerAddressText()
        return if (address.isBlank()) {
            "Mobile: $mobile"
        } else {
            "Mobile: $mobile     Address: $address"
        }
    }

    private fun statusWidth(): Float = statusPaint.measureText(invoice.paymentStatus.shortLabel) + 22f

    private fun measureCustomerHeight(): Float {
        val statusW = statusWidth()
        val nameWidth = contentW - customerPadH * 2f - statusW - 10f
        val nameLines = PdfText.wrap(invoice.customerName, customerNamePaint, nameWidth)
        val copyReserve = if (compact) 84f else 0f
        val metaLines = PdfText.wrap(customerMetaText(), customerMetaPaint, contentW - customerPadH * 2f - copyReserve)
        val labelH = PdfText.lineHeight(customerLabelPaint)
        val nameH = PdfText.blockHeight(nameLines, customerNamePaint)
        val metaH = if (metaLines.isEmpty()) 0f else 3f + PdfText.blockHeight(metaLines, customerMetaPaint)
        val bodyH = max(nameH, statusHeight)
        return customerPadV * 2f + labelH + 4f + bodyH + 2f + metaH
    }

    private fun measureTail(): TailLayout {
        // The A5 layout stacks: terms, then a full-width totals card, then the
        // QR + signature row. The A4 two-up layout keeps the side-by-side form.
        val leftWidth = if (compact) contentW - summaryWidth - summaryGap else contentW
        val termsText = invoice.shop.terms.trim()
        val termsLines = PdfText.wrap(termsText, termsPaint, leftWidth)
        val termsHeaderH = PdfText.lineHeight(termsHeaderPaint)
        val termsH = PdfText.blockHeight(termsLines, termsPaint)
        val frameSize = qrSize + qrFramePad * 2f
        val termsBlockH = if (termsLines.isEmpty()) 0f else termsHeaderH + 2f + termsH

        val summaryHeight = normalRowHeight * 4f + grandRowHeight
        val forLines = PdfText.wrap("For ${shopNameUpper()}", forPaint, summaryWidth)
        val signatureText = invoice.shop.signatureName.trim()
        val signatureNameH = if (signatureText.isBlank()) 0f else PdfText.lineHeight(signatureNamePaint)
        val signatureHeight = PdfText.blockHeight(forLines, forPaint) +
            3f + signatureSpace + (if (signatureText.isBlank()) 0f else signatureNameH + 2f) +
            2f + PdfText.lineHeight(signatureLabelPaint)

        if (compact) {
            val qrGap = if (termsLines.isEmpty()) 0f else 8f
            val leftHeight = termsBlockH + qrGap + frameSize
            val rightHeight = summaryHeight + 8f + signatureOffset + signatureHeight
            val contentHeight = max(leftHeight, rightHeight)
            return TailLayout(
                height = contentHeight + footerGap + footerHeight,
                termsLines = termsLines,
                leftWidth = leftWidth,
                summaryHeight = summaryHeight,
                qrRowHeight = 0f,
                forLines = forLines,
                signatureText = signatureText
            )
        }

        // A5: terms, full-width totals card, then QR (left) + signature (right).
        val qrRowHeight = max(frameSize, signatureOffset + signatureHeight)
        val termsGap = if (termsLines.isEmpty()) 0f else 6f
        val height = termsBlockH + termsGap + summaryHeight + 6f + qrRowHeight
        return TailLayout(
            height = height + footerGap + footerHeight,
            termsLines = termsLines,
            leftWidth = leftWidth,
            summaryHeight = summaryHeight,
            qrRowHeight = qrRowHeight,
            forLines = forLines,
            signatureText = signatureText
        )
    }

    private fun pageFirstTableTop(): Float = margin + headerHeight + headerGap + customerHeight + customerGap
    private fun pageContinuationTableTop(): Float = margin + continuationHeaderHeight + 6f

    fun pagePlans(): List<PagePlan> {
        if (rows.isEmpty()) {
            // Still render header + empty table + tail.
            return listOf(PagePlan(emptyList(), isFirst = true, tableStartY = pageFirstTableTop()))
        }
        val plans = mutableListOf<PagePlan>()
        var rowIndex = 0
        var pageIndex = 0
        while (rowIndex < rows.size) {
            val first = pageIndex == 0
            val tableTop = if (first) pageFirstTableTop() else pageContinuationTableTop()
            val availableBottom = pageHeight - margin
            // Reserve space for tail only when this might be the last page.
            // We don't know yet; be greedy: try to fit remaining rows + tail.
            val remainingRows = rows.subList(rowIndex, rows.size)
            val remainingRowsHeight = remainingRows.sumOf { it.height.toDouble() }.toFloat()
            val fullHeightNeeded = tableHeaderHeight + remainingRowsHeight + tailTopGap + tail.height
            val allRemainingFitWithTail = (tableTop + fullHeightNeeded) <= availableBottom

            val selected = mutableListOf<RowLayout>()
            var y = tableTop + tableHeaderHeight
            if (allRemainingFitWithTail) {
                // Put everything on this page.
                while (rowIndex < rows.size) {
                    selected += rows[rowIndex]
                    y += rows[rowIndex].height
                    rowIndex++
                }
            } else {
                // Fill this page with as many rows as possible (no tail here).
                val bottomLimit = availableBottom - 4f
                while (rowIndex < rows.size) {
                    val next = rows[rowIndex]
                    if (selected.isNotEmpty() && y + next.height > bottomLimit) break
                    if (selected.isEmpty() && y + next.height > bottomLimit) {
                        throw PdfContentTooLargeException(
                            if (compact) {
                                "This invoice has content that is too large for a half-A4 copy. Print it as an A5 single instead."
                            } else {
                                "This invoice content is too large for A5. Reduce the number of items or text length."
                            }
                        )
                    }
                    selected += next
                    y += next.height
                    rowIndex++
                }
            }
            plans += PagePlan(selected, first, tableTop)
            pageIndex++
            if (pageIndex > MAX_PAGES) {
                throw PdfContentTooLargeException("This invoice is too long to render safely.")
            }
        }

        // If the last page has rows but no room for tail, move tail to a new page.
        if (plans.isNotEmpty()) {
            val last = plans.last()
            val tableBottom = last.tableStartY + tableHeaderHeight + last.rows.sumOf { it.height.toDouble() }.toFloat()
            val tailTop = tableBottom + tailTopGap
            if (tailTop + tail.height > pageHeight - margin) {
                // Move last row(s) to a new page if possible, else add a tail-only page.
                if (last.rows.size > 1) {
                    // Move the last row to next page so tail can fit
                    val moved = last.rows.last()
                    val trimmed = last.rows.dropLast(1)
                    plans[plans.lastIndex] = last.copy(rows = trimmed)
                    plans += PagePlan(listOf(moved), isFirst = false, tableStartY = pageContinuationTableTop())
                } else {
                    // Add a continuation page for the tail only (table header + no rows won't happen; keep row and put tail below on next page)
                    plans += PagePlan(emptyList(), isFirst = false, tableStartY = pageContinuationTableTop())
                }
            }
        }

        // Final safety: ensure last page can actually fit tail.
        if (plans.isNotEmpty()) {
            val last = plans.last()
            val tableBottom = last.tableStartY + tableHeaderHeight + last.rows.sumOf { it.height.toDouble() }.toFloat()
            if (tableBottom + tailTopGap + tail.height > pageHeight - margin + 0.5f) {
                // One more attempt: if this page has rows, move all rows to a fresh page (rare)
                // or throw.
                if (compact) {
                    throw PdfContentTooLargeException(
                        "This invoice does not fit on a half-A4 copy. Print it as an A5 single instead."
                    )
                }
                // For A5, accept the overflow by allowing tail to be placed (will be tight) - better than crash.
                // But prefer not to overflow; try pushing to next page.
                if (last.rows.isNotEmpty()) {
                    val moved = last.rows
                    plans[plans.lastIndex] = last.copy(rows = emptyList())
                    plans += PagePlan(moved, isFirst = false, tableStartY = pageContinuationTableTop())
                }
            }
        }

        // A4 two-up: everything must fit on one half page.
        if (compact && plans.size > 1) {
            throw PdfContentTooLargeException(
                "This invoice needs more space than a half-A4 copy allows. Print it as an A5 single instead."
            )
        }
        return plans
    }
    fun drawPage(
        canvas: Canvas,
        plan: PagePlan,
        pageNumber: Int,
        totalPages: Int,
        copyLabel: String? = null
    ) {
        canvas.drawColor(Color.WHITE)
        if (plan.isFirst) {
            drawFullHeader(canvas)
            drawCustomer(canvas, margin + headerHeight + headerGap, copyLabel)
        } else {
            drawContinuationHeader(canvas)
        }

        val tableTop = plan.tableStartY
        val tableBottom = drawTable(canvas, tableTop, plan.rows)

        if (pageNumber == totalPages) {
            val tailTop = tableBottom + tailTopGap
            drawTail(canvas, tailTop, pageNumber, totalPages)
        } else if (totalPages > 1) {
            val p = Paint(pagePaint)
            p.textAlign = Paint.Align.RIGHT
            canvas.drawText("Page $pageNumber of $totalPages", contentRight, pageHeight - 8f, p)
        }
    }
    private fun drawFullHeader(canvas: Canvas) {
        val rect = RectF(margin, margin, contentRight, margin + headerHeight)
        fillPaint.color = navy
        canvas.drawRoundRect(rect, 6f, 6f, fillPaint)

        // Gold accent strip on the left edge, clipped to the rounded rect.
        canvas.save()
        val clip = Path().apply { addRoundRect(rect, 6f, 6f, Path.Direction.CW) }
        canvas.clipPath(clip)
        fillPaint.color = gold
        canvas.drawRect(margin, margin, margin + 5f, margin + headerHeight, fillPaint)
        canvas.restore()

        val left = margin + 18f
        val rightReserve = if (compact) 120f else 140f
        val leftWidth = contentW - 18f - rightReserve

        val name = shopNameUpper()
        val namePaint = Paint(headerShopPaint)
        namePaint.textSize = fittedSize(name, namePaint, leftWidth, 14f)
        namePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(PdfText.ellipsize(name, namePaint, leftWidth), left, margin + (if (compact) 24f else 28f), namePaint)

        val subPaint = Paint(headerSubPaint)
        subPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(PdfText.ellipsize(headerSubLine(), subPaint, leftWidth), left, margin + (if (compact) 40f else 46f), subPaint)

        val titlePaint = Paint(headerTitlePaint)
        titlePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("INVOICE", contentRight - 16f, margin + (if (compact) 26f else 30f), titlePaint)

        val meta = "No. ${invoice.invoiceNumber}  |  ${DateUtils.formatReceiptDate(invoice.invoiceDateMillis)}"
        val metaPaint = Paint(headerMetaPaint)
        metaPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(PdfText.ellipsize(meta, metaPaint, contentW - 32f), contentRight - 16f, margin + (if (compact) 41f else 47f), metaPaint)
    }

    private fun drawContinuationHeader(canvas: Canvas) {
        val rect = RectF(margin, margin, contentRight, margin + continuationHeaderHeight)
        fillPaint.color = navy
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
        fillPaint.color = gold
        canvas.drawRect(margin, margin + 5f, margin + 4f, margin + continuationHeaderHeight - 5f, fillPaint)

        val baseline = margin + continuationHeaderHeight / 2f + 3f
        val namePaint = Paint(continuationNamePaint)
        namePaint.textAlign = Paint.Align.LEFT
        val numberPaint = Paint(continuationNumberPaint)
        numberPaint.textAlign = Paint.Align.RIGHT
        val numberText = "INVOICE ${invoice.invoiceNumber}"
        val numberWidth = numberPaint.measureText(numberText)
        canvas.drawText(PdfText.ellipsize(shopNameUpper(), namePaint, contentW - numberWidth - 42f), margin + 14f, baseline, namePaint)
        canvas.drawText(numberText, contentRight - 12f, baseline, numberPaint)
    }
    private fun drawCustomer(canvas: Canvas, top: Float, copyLabel: String?) {
        val rect = RectF(margin, top, contentRight, top + customerHeight)
        fillPaint.color = card
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
        strokePaint.color = line
        strokePaint.strokeWidth = 0.7f
        canvas.drawRoundRect(rect, 5f, 5f, strokePaint)

        val left = margin + customerPadH
        val labelBaseline = top + customerPadV - customerLabelPaint.fontMetrics.ascent
        val labelPaint = Paint(customerLabelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("BILLED TO", left, labelBaseline, labelPaint)

        drawStatusPill(canvas, top + customerPadV - 1f)

        val contentTop = top + customerPadV + PdfText.lineHeight(customerLabelPaint) + 4f
        val nameWidth = contentW - customerPadH * 2f - statusWidth() - 10f
        val nameLines = PdfText.wrap(invoice.customerName, customerNamePaint, nameWidth)
        val nameBottom = PdfText.drawLines(canvas, nameLines, Paint(customerNamePaint).apply { textAlign = Paint.Align.LEFT }, left, contentRight - customerPadH, contentTop, Paint.Align.LEFT)

        val metaLines = PdfText.wrap(customerMetaText(), customerMetaPaint, contentW - customerPadH * 2f - if (compact) 84f else 0f)
        PdfText.drawLines(canvas, metaLines, Paint(customerMetaPaint).apply { textAlign = Paint.Align.LEFT }, left, contentRight - customerPadH, max(nameBottom, contentTop + statusHeight) + 3f, Paint.Align.LEFT)

        if (compact && copyLabel != null) {
            val p = Paint(copyLabelPaint)
            p.textAlign = Paint.Align.RIGHT
            canvas.drawText(copyLabel, contentRight - customerPadH, top + customerHeight - customerPadV - p.fontMetrics.descent, p)
        }
    }

    private fun drawStatusPill(canvas: Canvas, top: Float) {
        val (foreground, background) = when (invoice.paymentStatus) {
            PaymentStatus.PAID -> paidGreen to paidGreenBg
            PaymentStatus.PARTIAL -> partialAmber to partialAmberBg
            PaymentStatus.UNPAID -> unpaidRed to unpaidRedBg
        }
        val width = statusWidth()
        val rect = RectF(contentRight - customerPadH - width, top, contentRight - customerPadH, top + statusHeight)
        fillPaint.color = background
        canvas.drawRoundRect(rect, statusHeight / 2f, statusHeight / 2f, fillPaint)
        strokePaint.color = foreground
        strokePaint.strokeWidth = 0.8f
        strokePaint.style = Paint.Style.STROKE
        canvas.drawRoundRect(rect, statusHeight / 2f, statusHeight / 2f, strokePaint)
        strokePaint.style = Paint.Style.FILL

        val text = invoice.paymentStatus.shortLabel
        val textPaint = Paint(statusPaint)
        textPaint.color = foreground
        textPaint.textAlign = Paint.Align.LEFT
        val textW = textPaint.measureText(text)
        val iconSize = 7f
        val gap = 4f
        val total = iconSize + gap + textW
        val startX = rect.centerX() - total / 2f
        val centerY = rect.centerY()

        // Vector checkmark / dot icon (no glyph dependency).
        if (invoice.paymentStatus == PaymentStatus.PAID) {
            drawCheckIcon(canvas, startX, centerY - iconSize / 2f, iconSize, foreground)
        } else {
            // small dot
            fillPaint.color = foreground
            canvas.drawCircle(startX + iconSize / 2f, centerY, 2.2f, fillPaint)
        }

        val baseline = centerY - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
        canvas.drawText(text, startX + iconSize + gap, baseline, textPaint)
    }

    private fun drawCheckIcon(canvas: Canvas, left: Float, top: Float, size: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(left + size * 0.15f, top + size * 0.52f)
            lineTo(left + size * 0.42f, top + size * 0.78f)
            lineTo(left + size * 0.85f, top + size * 0.22f)
        }
        canvas.drawPath(path, p)
    }
    private fun drawTable(canvas: Canvas, tableTop: Float, pageRows: List<RowLayout>): Float {
        if (!compact) return drawStackedItems(canvas, tableTop, pageRows)
        val headerBottom = tableTop + tableHeaderHeight
        fillPaint.color = navy2
        canvas.drawRoundRect(RectF(margin, tableTop, contentRight, headerBottom), 4f, 4f, fillPaint)

        val maxLines = tableHeaderLines.maxOf { it.size }
        val headerBlockHeight = maxLines * PdfText.lineHeight(tableHeaderPaint)
        val headerTextTop = tableTop + (tableHeaderHeight - headerBlockHeight) / 2f

        tableHeaderLines.forEachIndexed { index, lines ->
            val width = columnWidths[index]
            val align = when (index) {
                0, 6 -> Paint.Align.CENTER
                7, 8, 9 -> Paint.Align.RIGHT
                else -> Paint.Align.LEFT
            }
            val p = Paint(tableHeaderPaint)
            p.textAlign = align
            PdfText.drawLines(canvas, lines, p, columnLefts[index] + padH, columnLefts[index] + width - padH, headerTextTop, align)
        }

        var rowTop = headerBottom
        pageRows.forEach { row ->
            row.cells.forEachIndexed { index, cell ->
                val p = Paint(cell.paint)
                p.textAlign = cell.align
                PdfText.drawLines(canvas, cell.lines, p, columnLefts[index] + padH, columnLefts[index] + columnWidths[index] - padH, rowTop + padV, cell.align)
            }
            rowTop += row.height
            strokePaint.color = line
            strokePaint.strokeWidth = 0.5f
            strokePaint.style = Paint.Style.STROKE
            canvas.drawLine(margin, rowTop, contentRight, rowTop, strokePaint)
            strokePaint.style = Paint.Style.FILL
        }
        // Table outer border (light) for print clarity.
        strokePaint.color = line
        strokePaint.strokeWidth = 0.6f
        strokePaint.style = Paint.Style.STROKE
        val tableRect = RectF(margin, tableTop, contentRight, max(rowTop, headerBottom))
        canvas.drawRoundRect(tableRect, 4f, 4f, strokePaint)
        // Vertical column separators
        for (i in 1 until columnLefts.size) {
            val x = columnLefts[i]
            canvas.drawLine(x, tableTop, x, max(rowTop, headerBottom), strokePaint)
        }
        strokePaint.style = Paint.Style.FILL
        return max(rowTop, headerBottom)
    }

    /** A5 item list: a slim navy strip plus receipt-style rows with clear hierarchy. */
    private fun drawStackedItems(canvas: Canvas, tableTop: Float, pageRows: List<RowLayout>): Float {
        val headerBottom = tableTop + tableHeaderHeight
        fillPaint.color = navy2
        canvas.drawRoundRect(RectF(margin, tableTop, contentRight, headerBottom), 4f, 4f, fillPaint)
        val hp = Paint(tableHeaderPaint)
        hp.textAlign = Paint.Align.LEFT
        val centerY = (tableTop + headerBottom) / 2f
        val baseline = centerY - (hp.fontMetrics.ascent + hp.fontMetrics.descent) / 2f
        canvas.drawText("ITEMS", margin + padH + 4f, baseline, hp)
        val countPaint = Paint(tableHeaderPaint)
        countPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("${pageRows.size} item${if (pageRows.size == 1) "" else "s"}", contentRight - padH - 4f, baseline, countPaint)

        var rowTop = headerBottom
        pageRows.forEachIndexed { index, row ->
            val item = row.stacked ?: return@forEachIndexed
            if (index > 0) {
                strokePaint.color = line
                strokePaint.strokeWidth = 0.5f
                strokePaint.style = Paint.Style.STROKE
                canvas.drawLine(margin + 4f, rowTop, contentRight - 4f, rowTop, strokePaint)
                strokePaint.style = Paint.Style.FILL
            }
            val innerLeft = margin + padH + 4f
            val innerRight = contentRight - padH - 4f

            // Index badge
            val badge = RectF(innerLeft, rowTop + 6f, innerLeft + 13f, rowTop + 19f)
            fillPaint.color = goldLight
            canvas.drawRoundRect(badge, 3f, 3f, fillPaint)
            val badgePaint = Paint(serialPaint)
            badgePaint.color = navy
            badgePaint.textAlign = Paint.Align.CENTER
            val badgeBaseline = badge.centerY() - (badgePaint.fontMetrics.ascent + badgePaint.fontMetrics.descent) / 2f
            canvas.drawText(item.number, badge.centerX(), badgeBaseline, badgePaint)

            val textLeft = innerLeft + 19f
            var y = rowTop + 4f
            y = PdfText.drawLines(canvas, item.productLines, Paint(productPaint).apply { textAlign = Paint.Align.LEFT }, textLeft, innerRight, y, Paint.Align.LEFT)
            if (item.metaLines.isNotEmpty()) {
                y += 1f
                y = PdfText.drawLines(canvas, item.metaLines, Paint(cellPaint).apply { textAlign = Paint.Align.LEFT }, textLeft, innerRight, y, Paint.Align.LEFT)
            }
            if (item.imeiLines.isNotEmpty()) {
                y += 0.5f
                y = PdfText.drawLines(canvas, item.imeiLines, Paint(imeiPaint).apply { textAlign = Paint.Align.LEFT }, textLeft, innerRight, y, Paint.Align.LEFT)
            }
            y += 1.5f
            val qtyPaint = Paint(numericPaint).apply { textAlign = Paint.Align.LEFT }
            canvas.drawText(item.qtyRate, textLeft, y - qtyPaint.fontMetrics.ascent, qtyPaint)

            val amountPaintLocal = Paint(amountPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(item.amount, innerRight, y - amountPaintLocal.fontMetrics.ascent, amountPaintLocal)
            item.discount?.let { discount ->
                val discPaint = Paint(cellPaint).apply { color = paidGreen; textAlign = Paint.Align.RIGHT }
                canvas.drawText(discount, innerRight - amountPaintLocal.measureText(item.amount) - 8f, y - discPaint.fontMetrics.ascent, discPaint)
            }
            rowTop += row.height
        }
        strokePaint.color = line
        strokePaint.strokeWidth = 0.6f
        strokePaint.style = Paint.Style.STROKE
        canvas.drawRoundRect(RectF(margin, tableTop, contentRight, rowTop), 4f, 4f, strokePaint)
        strokePaint.style = Paint.Style.FILL
        return rowTop
    }

    private fun drawTail(canvas: Canvas, top: Float, pageNumber: Int, totalPages: Int) {
        if (!compact) { drawTailStacked(canvas, top); drawFooter(canvas, pageNumber, totalPages); return }

        val leftWidth = tail.leftWidth
        var leftY = top

        if (tail.termsLines.isNotEmpty()) {
            val headerPaint = Paint(termsHeaderPaint)
            headerPaint.textAlign = Paint.Align.LEFT
            PdfText.drawLines(canvas, listOf("TERMS & CONDITIONS"), headerPaint, margin, margin + leftWidth, leftY, Paint.Align.LEFT)
            val underlineY = leftY + PdfText.lineHeight(termsHeaderPaint) + 0.4f
            strokePaint.color = gold
            strokePaint.strokeWidth = 0.8f
            strokePaint.style = Paint.Style.STROKE
            canvas.drawLine(margin, underlineY, margin + 30f, underlineY, strokePaint)
            strokePaint.style = Paint.Style.FILL
            leftY += PdfText.lineHeight(termsHeaderPaint) + 2f
            leftY = PdfText.drawLines(canvas, tail.termsLines, Paint(termsPaint).apply { textAlign = Paint.Align.LEFT }, margin, margin + leftWidth, leftY, Paint.Align.LEFT)
            leftY += 8f
        }

        drawQrBlock(canvas, margin, leftY)

        val summaryLeft = contentRight - summaryWidth
        drawSummary(canvas, summaryLeft, top)
        drawSignature(canvas, summaryLeft, top + tail.summaryHeight + 8f + signatureOffset)
        drawFooter(canvas, pageNumber, totalPages)
    }

    /** A5 tail: terms, a full-width totals card, then a QR + signature row. */
    private fun drawTailStacked(canvas: Canvas, top: Float) {
        var y = top

        if (tail.termsLines.isNotEmpty()) {
            val headerPaint = Paint(termsHeaderPaint)
            headerPaint.textAlign = Paint.Align.LEFT
            PdfText.drawLines(canvas, listOf("TERMS & CONDITIONS"), headerPaint, margin, margin + contentW, y, Paint.Align.LEFT)
            val underlineY = y + PdfText.lineHeight(termsHeaderPaint) + 0.4f
            strokePaint.color = gold
            strokePaint.strokeWidth = 0.8f
            strokePaint.style = Paint.Style.STROKE
            canvas.drawLine(margin, underlineY, margin + 34f, underlineY, strokePaint)
            strokePaint.style = Paint.Style.FILL
            y += PdfText.lineHeight(termsHeaderPaint) + 2f
            y = PdfText.drawLines(canvas, tail.termsLines, Paint(termsPaint).apply { textAlign = Paint.Align.LEFT }, margin, margin + contentW, y, Paint.Align.LEFT)
            y += 6f
        }

        // Totals card (full width)
        val cardTop = y
        val cardHeight = tail.summaryHeight
        fillPaint.color = card
        canvas.drawRoundRect(RectF(margin, cardTop, contentRight, cardTop + cardHeight), 5f, 5f, fillPaint)
        strokePaint.color = line
        strokePaint.strokeWidth = 0.6f
        strokePaint.style = Paint.Style.STROKE
        canvas.drawRoundRect(RectF(margin, cardTop, contentRight, cardTop + cardHeight), 5f, 5f, strokePaint)
        strokePaint.style = Paint.Style.FILL

        drawFooterRowInCard(canvas, cardTop, "Subtotal", Money.formatRupees(invoice.subtotalPaise, showSymbol = true, forceDecimals = true), ink)
        if (invoice.discountPaise > 0) {
            drawFooterRowInCard(canvas, cardTop + normalRowHeight, "Discount", "-${Money.formatRupees(invoice.discountPaise, showSymbol = true, forceDecimals = true)}", paidGreen)
        }

        // Navy grand-total band across the card
        val bandTop = cardTop + (if (invoice.discountPaise > 0) normalRowHeight * 2f else normalRowHeight)
        val band = RectF(margin + 1f, bandTop, contentRight - 1f, bandTop + grandRowHeight)
        fillPaint.color = navy
        canvas.drawRoundRect(band, 4f, 4f, fillPaint)
        val grandLabel = Paint(summaryGrandLabelPaint)
        grandLabel.textAlign = Paint.Align.LEFT
        val grandValue = Paint(summaryGrandValuePaint)
        grandValue.textAlign = Paint.Align.RIGHT
        val gBaseline = band.centerY() - (grandValue.fontMetrics.ascent + grandValue.fontMetrics.descent) / 2f
        canvas.drawText("GRAND TOTAL", margin + 12f, gBaseline, grandLabel)
        canvas.drawText(Money.formatRupees(invoice.grandTotalPaise, showSymbol = true, forceDecimals = true), contentRight - 12f, gBaseline, grandValue)

        val afterBand = bandTop + grandRowHeight
        if (invoice.balancePaise > 0) {
            drawFooterRowInCard(canvas, afterBand, "Balance Due", Money.formatRupees(invoice.balancePaise, showSymbol = true, forceDecimals = true), unpaidRed)
        } else {
            drawFooterRowInCard(canvas, afterBand, "Amount Paid", Money.formatRupees(invoice.paidPaise, showSymbol = true, forceDecimals = true), paidGreen)
        }
        if (invoice.paidPaise > 0 && invoice.balancePaise > 0) {
            drawFooterRowInCard(canvas, afterBand + normalRowHeight, "Amount Paid", Money.formatRupees(invoice.paidPaise, showSymbol = true, forceDecimals = true), paidGreen)
        }

        y = cardTop + cardHeight + 6f
        // QR (left) + signature (right), with the signature sitting slightly
        // lower so it balances the bottom edge of the QR frame.
        val qrRowHeight = tail.qrRowHeight
        drawQrBlock(canvas, margin, y)
        drawSignature(canvas, contentRight - summaryWidth - 10f, y + signatureOffset)
        y += qrRowHeight
    }

    private fun drawFooterRowInCard(canvas: Canvas, top: Float, label: String, value: String, color: Int) {
        val labelPaint = Paint(summaryLabelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
        val valuePaint = Paint(summaryValuePaint)
        valuePaint.color = color
        valuePaint.textAlign = Paint.Align.RIGHT
        val baseline = top + normalRowHeight / 2f - (valuePaint.fontMetrics.ascent + valuePaint.fontMetrics.descent) / 2f
        canvas.drawText(label, margin + 12f, baseline, labelPaint)
        canvas.drawText(value, contentRight - 12f, baseline, valuePaint)
    }

    private fun drawQrBlock(canvas: Canvas, left: Float, top: Float) {
        val frameSize = qrSize + qrFramePad * 2f
        val frame = RectF(left, top, left + frameSize, top + frameSize)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(frame, 4f, 4f, fillPaint)
        strokePaint.color = gold
        strokePaint.strokeWidth = 0.9f
        strokePaint.style = Paint.Style.STROKE
        canvas.drawRoundRect(frame, 4f, 4f, strokePaint)
        strokePaint.style = Paint.Style.FILL

        val upiId = invoice.shop.upiId.trim()
        val amountPaise = if (invoice.balancePaise > 0) invoice.balancePaise else 0L
        // Per spec: add &am=<amount> only when balance due > 0.
        val uri = if (amountPaise > 0) {
            UpiPayment.buildPayeeUri(
                upiId = upiId,
                payeeName = shopName(),
                amountPaise = amountPaise,
                transactionNote = "Invoice ${invoice.invoiceNumber}"
            )
        } else {
            buildUpiUriNoAmount(upiId, shopName())
        }

        val drawn = uri != null && QrCodeRenderer.draw(canvas, uri, left + qrFramePad, top + qrFramePad, qrSize)

        if (!drawn) {
            val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.7f
                color = mute
                pathEffect = DashPathEffect(floatArrayOf(3f, 2f), 0f)
            }
            canvas.drawRect(left + qrFramePad + 2f, top + qrFramePad + 2f, left + frameSize - qrFramePad - 2f, top + frameSize - qrFramePad - 2f, dashed)
            val centerPaint = Paint(qrSubPaint)
            centerPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("UPI QR", left + frameSize / 2f, top + frameSize / 2f + 3f, centerPaint)
        }

        val textLeft = left + frameSize + (if (compact) 10f else 14f)
        // On A5 the signature sits to the right of the QR, so cap the text.
        val textRight = if (compact) left + tail.leftWidth
        else minOf(left + tail.leftWidth, contentRight - summaryWidth - 16f)
        var textY = top + 4f
        val label = Paint(qrLabelPaint); label.textAlign = Paint.Align.LEFT
        textY = PdfText.drawLines(canvas, listOf(if (drawn) "SCAN TO PAY" else "PAYMENT QR"), label, textLeft, textRight, textY, Paint.Align.LEFT)
        textY += 3f
        val title = Paint(qrTitlePaint); title.textAlign = Paint.Align.LEFT
        textY = PdfText.drawLines(canvas, listOf(if (drawn) "Pay via any UPI app" else "UPI not configured"), title, textLeft, textRight, textY, Paint.Align.LEFT)
        textY += 2f
        val sub = Paint(qrSubPaint); sub.textAlign = Paint.Align.LEFT
        val subLine = if (drawn) "GPay  •  PhonePe  •  Paytm" else "Add a UPI ID in Shop settings"
        textY = PdfText.drawLines(canvas, listOf(subLine), sub, textLeft, textRight, textY, Paint.Align.LEFT)
        if (drawn) {
            textY += 4f
            val up = Paint(upiPaint); up.textAlign = Paint.Align.LEFT
            val upiLines = PdfText.wrap("UPI ID: $upiId", up, textRight - textLeft)
            PdfText.drawLines(canvas, upiLines.take(2), up, textLeft, textRight, textY, Paint.Align.LEFT)
        }
    }

    private fun drawSummary(canvas: Canvas, left: Float, top: Float) {
        var rowTop = top
        drawSummaryRow(canvas, left, rowTop, "Subtotal", invoice.subtotalPaise, ink, false)
        rowTop += normalRowHeight
        drawSummaryRow(canvas, left, rowTop, "Discount", invoice.discountPaise, if (invoice.discountPaise > 0) paidGreen else mute, true)
        rowTop += normalRowHeight

        val band = RectF(left, rowTop, contentRight, rowTop + grandRowHeight)
        fillPaint.color = navy
        canvas.drawRoundRect(band, 4f, 4f, fillPaint)
        val grandLabel = Paint(summaryGrandLabelPaint)
        grandLabel.textAlign = Paint.Align.LEFT
        val grandValue = Paint(summaryGrandValuePaint)
        grandValue.textAlign = Paint.Align.RIGHT
        val baseline = band.centerY() - (grandValue.fontMetrics.ascent + grandValue.fontMetrics.descent) / 2f
        canvas.drawText("GRAND TOTAL", left + 8f, baseline, grandLabel)
        canvas.drawText(Money.formatRupees(invoice.grandTotalPaise, showSymbol = true, forceDecimals = true), contentRight - 8f, baseline, grandValue)
        rowTop += grandRowHeight

        drawSummaryRow(canvas, left, rowTop, "Amount Paid", invoice.paidPaise, paidGreen, false)
        rowTop += normalRowHeight
        drawSummaryRow(canvas, left, rowTop, "Balance Due", invoice.balancePaise, if (invoice.balancePaise > 0) unpaidRed else paidGreen, false)
    }

    private fun drawSummaryRow(
        canvas: Canvas,
        left: Float,
        top: Float,
        label: String,
        amountPaise: Long,
        valueColor: Int,
        negative: Boolean
    ) {
        val labelPaint = Paint(summaryLabelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
        val valuePaint = Paint(summaryValuePaint)
        valuePaint.color = valueColor
        valuePaint.textAlign = Paint.Align.RIGHT
        val baseline = top + normalRowHeight / 2f - (valuePaint.fontMetrics.ascent + valuePaint.fontMetrics.descent) / 2f
        canvas.drawText(label, left + 2f, baseline, labelPaint)
        val value = if (negative && amountPaise > 0) {
            "-${Money.formatRupees(amountPaise, showSymbol = true, forceDecimals = true)}"
        } else {
            Money.formatRupees(amountPaise, showSymbol = true, forceDecimals = true)
        }
        canvas.drawText(value, contentRight - 2f, baseline, valuePaint)
    }

    private fun drawSignature(canvas: Canvas, left: Float, top: Float) {
        var y = PdfText.drawLines(canvas, tail.forLines, Paint(forPaint).apply { textAlign = Paint.Align.RIGHT }, left, contentRight, top, Paint.Align.RIGHT)
        y += 3f + signatureSpace
        if (tail.signatureText.isNotBlank()) {
            val sigPaint = Paint(signatureNamePaint)
            sigPaint.textAlign = Paint.Align.RIGHT
            y = PdfText.drawLines(canvas, listOf(PdfText.ellipsize(tail.signatureText, sigPaint, summaryWidth)), sigPaint, left, contentRight, y, Paint.Align.RIGHT)
        }
        strokePaint.color = gold
        strokePaint.strokeWidth = 0.8f
        strokePaint.style = Paint.Style.STROKE
        canvas.drawLine(contentRight - 120f, y + 2f, contentRight, y + 2f, strokePaint)
        strokePaint.style = Paint.Style.FILL
        y += 4f
        val authPaint = Paint(signatureLabelPaint)
        authPaint.textAlign = Paint.Align.RIGHT
        PdfText.drawLines(canvas, listOf("Authorised Signatory"), authPaint, left, contentRight, y, Paint.Align.RIGHT)
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, totalPages: Int) {
        // Footer is pinned to the bottom of the page for a consistent look,
        // but the content (tail) above is placed right after the table (wrap_content).
        val top = pageHeight - margin - footerHeight
        val rect = RectF(margin, top, contentRight, top + footerHeight)
        fillPaint.color = goldLight
        canvas.drawRoundRect(rect, 4f, 4f, fillPaint)

        val baseline = rect.centerY() - (footerPaint.fontMetrics.ascent + footerPaint.fontMetrics.descent) / 2f
        val leftPaint = Paint(footerPaint)
        leftPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Thank you for shopping with us!", margin + 12f, baseline, leftPaint)

        val city = invoice.shop.address.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
        val visit = if (city.isNotBlank()) "Visit again • ${shopName()}, $city" else "Visit again • ${shopName()}"
        val rightText = if (totalPages > 1) "Page $pageNumber of $totalPages  •  $visit" else visit
        val rightPaint = Paint(footerSubPaint)
        rightPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(PdfText.ellipsize(rightText, rightPaint, contentW * 0.55f), contentRight - 12f, baseline, rightPaint)
    }

    fun drawTwoUpCutGuide(canvas: Canvas, cutY: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mute
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
            pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        canvas.drawLine(margin - 8f, cutY, contentRight + 8f, cutY, paint)
        // White backing behind label
        val label = "CUT HERE"
        val lp = Paint(pagePaint)
        lp.textAlign = Paint.Align.LEFT
        val textW = lp.measureText(label)
        val iconSize = 8f
        val gap = 4f
        val totalW = iconSize + gap + textW
        val cx = pageWidth / 2f
        fillPaint.color = Color.WHITE
        canvas.drawRect(cx - totalW / 2f - 6f, cutY - 6f, cx + totalW / 2f + 6f, cutY + 6f, fillPaint)
        // Scissors icon (vector) instead of ✂ glyph
        drawScissorsIcon(canvas, cx - totalW / 2f, cutY - iconSize / 2f, iconSize, mute)
        val baseline = cutY - (lp.fontMetrics.ascent + lp.fontMetrics.descent) / 2f
        lp.color = mute
        canvas.drawText(label, cx - totalW / 2f + iconSize + gap, baseline, lp)
    }

    private fun drawScissorsIcon(canvas: Canvas, left: Float, top: Float, size: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            strokeCap = Paint.Cap.ROUND
        }
        val cx = left + size * 0.45f
        val cy = top + size * 0.5f
        val r = size * 0.18f
        // two loops
        canvas.drawCircle(cx - r * 0.8f, cy - r, r, p)
        canvas.drawCircle(cx - r * 0.8f, cy + r, r, p)
        // blades
        canvas.drawLine(cx, cy - r * 0.5f, left + size, top + size * 0.15f, p)
        canvas.drawLine(cx, cy + r * 0.5f, left + size, top + size * 0.85f, p)
    }

    private fun buildUpiUriNoAmount(upiId: String, payeeName: String): String? {
        val normalized = UpiPayment.normalize(upiId)
        if (!UpiPayment.isValid(normalized)) return null
        val name = payeeName.trim().ifBlank { "Shop" }
        return "upi://pay?pa=${urlEnc(normalized)}&pn=${urlEnc(name)}&cu=INR"
    }

    private fun urlEnc(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun fittedSize(text: String, paint: Paint, maxWidth: Float, minSize: Float): Float {
        val width = paint.measureText(text)
        if (width <= maxWidth || width <= 0f) return paint.textSize
        return max(minSize, paint.textSize * maxWidth / width)
    }

    companion object {
        private const val MAX_PAGES = 50
    }
}
