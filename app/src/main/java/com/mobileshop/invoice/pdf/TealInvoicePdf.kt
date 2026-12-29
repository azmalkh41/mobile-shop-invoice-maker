package com.mobileshop.invoice.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale

/*
 * TealInvoicePdf: teal A4 invoice design, ported 1:1 from the shared
 * "TealInvoicePdf.kt" reference file.
 *
 * Layout
 *   1 to 4 items : one A4 page, CUSTOMER COPY on top and SHOP COPY below,
 *                  with a dashed cut line in the middle.
 *   5 to 20 items: two A4 pages (page 1 customer copy, page 2 shop copy).
 *
 * Coordinates are in points with a bottom-left origin (as in the reference);
 * Pen converts them to Android's top-left origin with y_android = 842 - y.
 */

internal enum class TealStatus { PAID, PARTIAL, UNPAID }

internal data class TealShop(
    val name: String,
    val addressLine: String,
    val phone: String,
    val upiId: String = "",
    val signatoryName: String = ""
)

internal data class TealItem(
    val name: String,
    val ramStorage: String = "",
    val colour: String = "",
    val imei1: String = "",
    val imei2: String = "",
    val qty: Int = 1,
    val rate: Double = 0.0,
    val discount: Double = 0.0 // per unit
) {
    val amount: Double get() = (rate - discount) * qty
}

internal data class TealInvoice(
    val shop: TealShop,
    val no: String,
    val dateText: String,
    val customerName: String,
    val customerMobile: String = "",
    val customerAddress: String = "",
    val items: List<TealItem>,
    val paid: Double = 0.0,
    val terms: String = DEFAULT_TERMS
) {
    val subtotal: Double get() = items.sumOf { it.rate * it.qty }
    val discount: Double get() = items.sumOf { it.discount * it.qty }
    val total: Double get() = subtotal - discount
    val paidApplied: Double get() = paid.coerceIn(0.0, total)
    val balance: Double get() = (total - paidApplied).coerceAtLeast(0.0)
    val status: TealStatus
        get() = when {
            balance <= 0.004 -> TealStatus.PAID
            paidApplied > 0.0 -> TealStatus.PARTIAL
            else -> TealStatus.UNPAID
        }

    companion object {
        const val DEFAULT_TERMS =
            "Goods once sold will not be taken back or exchanged.\n" +
                "Warranty, if any, is as per the manufacturer's policy."
    }
}

internal object TealInvoicePdf {

    private const val W = 595f
    private const val H = 842f
    private const val L = 28f
    private const val R = W - 28f

    private val INK = Color.parseColor("#14213d")
    private val AC = Color.parseColor("#0f766e")
    private val SOFT = Color.parseColor("#eef6f5")
    private val GREY = Color.parseColor("#5b6472")
    private val RULE = Color.parseColor("#cfd6dd")
    private val AMBER = Color.parseColor("#b45309")
    private val RED = Color.parseColor("#b42318")
    private val GREEN = Color.parseColor("#0f766e")
    private val WHITE = Color.WHITE
    private val BLACK = Color.BLACK

    const val MAX_TWO_UP = 4
    const val MAX_ITEMS = 20

    /** 1-4 items share one A4 sheet (two-up); 5-20 items use two A4 pages. */
    fun pageCount(itemCount: Int): Int = if (itemCount <= MAX_TWO_UP) 1 else 2

    /**
     * @param stamp    optional shop stamp (transparent PNG). Drawn left of the signature. null = none.
     * @param boldBody true = body text in Bold (use this if your printer prints light)
     */
    fun write(ctx: Context, inv: TealInvoice, out: File, stamp: Bitmap? = null, boldBody: Boolean = false) {
        require(inv.items.size <= MAX_ITEMS) { "Maximum $MAX_ITEMS items per invoice" }

        val fonts = Fonts(ctx, boldBody)
        val doc = PdfDocument()
        try {
            if (inv.items.size <= MAX_TWO_UP) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
                drawTwoUpPage(page.canvas, fonts, inv, stamp)
                doc.finishPage(page)
            } else {
                for (label in listOf("CUSTOMER COPY", "SHOP COPY")) {
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
                    drawSingleCopyPage(page.canvas, fonts, inv, label, stamp)
                    doc.finishPage(page)
                }
            }
            out.parentFile?.mkdirs()
            FileOutputStream(out).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }

    /** One A4 page with customer copy on top and shop copy below (1–4 items). */
    fun drawTwoUpPage(canvas: Canvas, fonts: Fonts, inv: TealInvoice, stamp: Bitmap?) {
        val p = Pen(canvas)
        val top1 = H - 22f
        val top2 = H / 2 - 20f
        drawCopy(p, fonts, inv, top1, top1 - 374f, "CUSTOMER COPY", stamp)
        drawCopy(p, fonts, inv, top2, top2 - 374f, "SHOP COPY", stamp)
        // cut line
        p.line(14f, H / 2, W - 14f, GREY, 0.7f, dash = true)
        p.rect(W / 2 - 35f, H / 2 - 5f, 70f, 10f, WHITE)
        p.text("\u2702 CUT HERE", W / 2, H / 2 - 2.5f, fonts.r, 7f, GREY, Paint.Align.CENTER)
    }

    /** One full A4 page with a single copy (used when an invoice has 5–20 items). */
    fun drawSingleCopyPage(canvas: Canvas, fonts: Fonts, inv: TealInvoice, label: String, stamp: Bitmap?) {
        drawCopy(Pen(canvas), fonts, inv, H - 22f, 52f, label, stamp)
    }

    // ------------------------------------------------------------------ helpers

    internal class Fonts(ctx: Context, boldBody: Boolean) {
        val r: Typeface = Typeface.createFromAsset(ctx.assets, "fonts/DejaVuSans.ttf")
        val b: Typeface = Typeface.createFromAsset(ctx.assets, "fonts/DejaVuSans-Bold.ttf")
        val body: Typeface = if (boldBody) b else r
    }

    internal class Pen(private val c: Canvas) {
        private fun y(v: Float) = H - v

        fun rect(x: Float, yb: Float, w: Float, h: Float, color: Int, r: Float = 0f) {
            val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
            val rf = RectF(x, y(yb + h), x + w, y(yb))
            if (r > 0f) c.drawRoundRect(rf, r, r, pt) else c.drawRect(rf, pt)
        }

        fun line(x1: Float, yy: Float, x2: Float, color: Int, w: Float = 0.7f, dash: Boolean = false) {
            val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; this.color = color; strokeWidth = w
                if (dash) pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
            }
            c.drawLine(x1, y(yy), x2, y(yy), pt)
        }

        private fun tp(tf: Typeface, size: Float, color: Int, align: Paint.Align) =
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = tf; textSize = size; this.color = color; textAlign = align
            }

        fun text(s: String, x: Float, yb: Float, tf: Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT) {
            c.drawText(s, x, y(yb), tp(tf, size, color, align))
        }

        fun width(s: String, tf: Typeface, size: Float): Float =
            tp(tf, size, BLACK, Paint.Align.LEFT).measureText(s)

        fun fit(s: String, tf: Typeface, size: Float, maxW: Float): String {
            if (width(s, tf, size) <= maxW) return s
            var t = s
            while (t.isNotEmpty() && width("$t\u2026", tf, size) > maxW) t = t.dropLast(1)
            return "$t\u2026"
        }

        fun image(bmp: Bitmap, x: Float, yb: Float, w: Float, h: Float) {
            c.drawBitmap(bmp, null, RectF(x, y(yb + h), x + w, y(yb)), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
    }

    private fun money(v: Double) = "\u20b9" + String.format(Locale.US, "%,.2f", v)
    private fun cellNum(v: Double) =
        if (v % 1.0 == 0.0) String.format(Locale.US, "%,.0f", v) else String.format(Locale.US, "%,.2f", v)

    private class Col(val title: String, val x: Float, val align: Paint.Align, val maxW: Float)

    // ------------------------------------------------------------------ one copy

    private fun drawCopy(p: Pen, f: Fonts, inv: TealInvoice, top: Float, footerLine: Float, label: String, stamp: Bitmap?) {
        val shop = inv.shop
        val n = inv.items.size

        // ---- top accent bar + header
        p.rect(L, top - 6, R - L, 6f, AC, 2f)

        var nameSize = 22f
        val nameUp = shop.name.uppercase()
        while (nameSize > 12f && p.width(nameUp, f.b, nameSize) > 300f) nameSize -= 1f
        p.text(nameUp, L, top - 34, f.b, nameSize, INK)
        val contactBits = buildList {
            if (shop.addressLine.isNotBlank()) add(shop.addressLine)
            if (shop.phone.isNotBlank()) add("Mob: ${shop.phone}")
        }
        p.text(
            p.fit(contactBits.joinToString("  |  ").ifBlank { "Mobile Shop" }, f.r, 8.5f, 330f),
            L, top - 49, f.r, 8.5f, GREY
        )
        p.text("INVOICE", R, top - 29, f.b, 17f, AC, Paint.Align.RIGHT)
        p.text("No. ${inv.no}  |  ${inv.dateText}", R, top - 43, f.r, 8.5f, INK, Paint.Align.RIGHT)
        p.text(label, R, top - 55, f.b, 7.5f, GREY, Paint.Align.RIGHT)

        // ---- billed-to card
        val cy = top - 112
        p.rect(L, cy, R - L, 48f, SOFT, 4f)
        p.text("BILLED TO", L + 10, cy + 35, f.b, 7f, AC)

        val (stLabel, stColor) = when (inv.status) {
            TealStatus.PAID -> "PAID" to GREEN
            TealStatus.PARTIAL -> "PARTIAL" to AMBER
            TealStatus.UNPAID -> "UNPAID" to RED
        }
        val pillW = maxOf(50f, p.width(stLabel, f.b, 8.5f) + 24f)
        p.rect(R - 12 - pillW, cy + 15, pillW, 18f, stColor, 9f)
        p.text(stLabel, R - 12 - pillW / 2, cy + 21, f.b, 8.5f, WHITE, Paint.Align.CENTER)

        val textMaxW = (R - 12 - pillW - 10) - (L + 10)
        p.text(p.fit(inv.customerName, f.b, 11.5f, textMaxW), L + 10, cy + 21, f.b, 11.5f, INK)
        val meta = listOfNotNull(
            inv.customerMobile.takeIf { it.isNotBlank() }?.let { "Mobile: $it" },
            inv.customerAddress.takeIf { it.isNotBlank() }
        ).joinToString("  |  ")
        if (meta.isNotEmpty()) {
            p.text(p.fit(meta, f.r, 8f, textMaxW), L + 10, cy + 8, f.r, 8f, GREY)
        }

        // ---- items table
        val ty = top - 138
        p.rect(L, ty, R - L, 18f, INK, 3f)
        val cols = listOf(
            Col("#", L + 7, Paint.Align.LEFT, 14f),
            Col("PRODUCT", L + 24, Paint.Align.LEFT, 82f),
            Col("RAM / STORAGE", L + 112, Paint.Align.LEFT, 78f),
            Col("COLOUR", L + 196, Paint.Align.LEFT, 38f),
            Col("IMEI 1", L + 240, Paint.Align.LEFT, 82f),
            Col("IMEI 2", L + 328, Paint.Align.LEFT, 88f),
            Col("QTY", L + 430, Paint.Align.CENTER, 30f),
            Col("RATE", L + 476, Paint.Align.RIGHT, 60f),
            Col("AMOUNT", R - 7, Paint.Align.RIGHT, 70f)
        )
        for (c in cols) p.text(c.title, c.x, ty + 6, f.b, 6.5f, WHITE, c.align)

        inv.items.forEachIndexed { i, it ->
            val base = ty - 14 - 22f * i
            val vals = listOf(
                "${i + 1}",
                it.name,
                it.ramStorage.ifBlank { "\u2014" },
                it.colour.ifBlank { "\u2014" },
                it.imei1.ifBlank { "\u2014" },
                it.imei2.ifBlank { "\u2014" },
                "${it.qty}",
                cellNum(it.rate),
                cellNum(it.amount)
            )
            cols.forEachIndexed { k, c ->
                val s = if (c.align == Paint.Align.LEFT) p.fit(vals[k], f.body, 8f, c.maxW) else vals[k]
                p.text(s, c.x, base, f.body, 8f, INK, c.align)
            }
            p.line(L, ty - 22 - 22f * i, R, RULE, 0.7f)
        }

        // ---- terms (left) and totals (right)
        val y = if (n == 0) top - 154f else top - 176 - 22f * (n - 1)

        p.text("Subtotal", R - 190, y, f.body, 8.5f, GREY)
        p.text(money(inv.subtotal), R - 8, y, f.body, 8.5f, INK, Paint.Align.RIGHT)
        p.text("Discount", R - 190, y - 13, f.body, 8.5f, GREY)
        p.text(
            if (inv.discount > 0.004) "-" + money(inv.discount) else money(0.0),
            R - 8, y - 13, f.body, 8.5f, INK, Paint.Align.RIGHT
        )
        p.rect(R - 200, y - 42, 200f, 21f, AC, 4f)
        p.text("GRAND TOTAL", R - 190, y - 35, f.b, 9f, WHITE)
        p.text(money(inv.total), R - 8, y - 36, f.b, 12f, WHITE, Paint.Align.RIGHT)
        p.text("Amount Paid", R - 190, y - 56, f.body, 8.5f, GREY)
        p.text(money(inv.paidApplied), R - 8, y - 56, f.body, 8.5f, INK, Paint.Align.RIGHT)
        p.text("Balance Due", R - 190, y - 69, f.body, 8.5f, GREY)
        p.text(
            money(inv.balance), R - 8, y - 69, f.body, 8.5f,
            if (inv.balance > 0.004) RED else INK, Paint.Align.RIGHT
        )

        val termsLines = inv.terms.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2).toList()
        if (termsLines.isNotEmpty()) {
            p.text("TERMS & CONDITIONS", L, y, f.b, 7f, AC)
            termsLines.forEachIndexed { index, line ->
                p.text(p.fit(line, f.body, 7.5f, 330f), L, y - 12 - 11f * index, f.body, 7.5f, GREY)
            }
        }

        // ---- UPI QR (vector) + texts
        val upi = shop.upiId.trim()
        if (upi.isNotEmpty()) {
            val pn = URLEncoder.encode(shop.name.trim(), "UTF-8").replace("+", "%20")
            var link = "upi://pay?pa=$upi&pn=$pn&cu=INR"
            if (inv.balance > 0.004) {
                link += "&am=" + String.format(Locale.US, "%.2f", inv.balance) + "&tn=Invoice%20" + inv.no
            }
            drawQr(p, link, L, y - 108, 74f)
            p.text("SCAN TO PAY", L + 84, y - 52, f.b, 7f, AC)
            p.text("Pay via any UPI app", L + 84, y - 66, f.b, 10f, INK)
            p.text("GPay \u2022 PhonePe \u2022 Paytm", L + 84, y - 79, f.body, 7.5f, GREY)
            p.text(p.fit("UPI ID: $upi", f.b, 7f, 230f), L + 84, y - 93, f.b, 7f, INK)
        }

        // ---- signature (anchored to the footer so it never collides with the table)
        val sigLine = footerLine + 20
        p.text("For ${shop.name.trim().uppercase()}", R, footerLine + 52, f.b, 8f, INK, Paint.Align.RIGHT)
        if (shop.signatoryName.isNotBlank()) {
            p.text(p.fit(shop.signatoryName, f.b, 10f, 114f), R - 4, sigLine + 5, f.b, 10f, INK, Paint.Align.RIGHT)
        }
        p.line(R - 120, sigLine, R, INK, 0.7f)
        p.text("Authorised Signatory", R, footerLine + 9, f.body, 7.5f, GREY, Paint.Align.RIGHT)
        stamp?.let { p.image(it, R - 170f, sigLine - 4f, 56f, 56f) }

        // ---- footer
        p.line(L, footerLine, R, AC, 1f)
        p.text("Thank you for shopping with us! Visit again", W / 2, footerLine - 13, f.b, 8.5f, AC, Paint.Align.CENTER)
    }

    /** UPI QR drawn as vector squares, with the same 2-module quiet zone as the original qr.png. */
    private fun drawQr(p: Pen, link: String, x: Float, yb: Float, size: Float) {
        val hints = mapOf(
            EncodeHintType.MARGIN to 0,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val m = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 1, 1, hints)
        val mod = size / (m.width + 4)
        for (row in 0 until m.height) {
            for (col in 0 until m.width) {
                if (m.get(col, row)) {
                    p.rect(x + (col + 2) * mod, yb + size - (row + 3) * mod, mod + 0.25f, mod + 0.25f, BLACK)
                }
            }
        }
    }
}
