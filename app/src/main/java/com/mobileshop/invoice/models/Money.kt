package com.mobileshop.invoice.models

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Currency is stored and calculated in paise (Long) so that no floating point
 * rounding error can ever alter an invoice total.
 */
object Money {
    const val MAX_AMOUNT_PAISE: Long = 999_999_999_999L // ₹99,99,99,999.99
    const val MAX_QUANTITY: Int = 99

    /** Parses a user-entered rupee value. Returns null for invalid / negative / over-precise input. */
    fun parseToPaise(input: String): Long? {
        val cleaned = input
            .trim()
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (!cleaned.matches(Regex("^\\d{1,12}(\\.\\d{1,2})?$"))) return null
        return try {
            val amount = BigDecimal(cleaned)
            if (amount < BigDecimal.ZERO) return null
            val paise = amount.setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
            if (paise < 0 || paise > MAX_AMOUNT_PAISE) null else paise
        } catch (_: Exception) {
            null
        }
    }

    /** True when the typed text is an acceptable partial money entry (used by text fields). */
    fun isAcceptableMoneyInput(input: String): Boolean {
        if (input.isEmpty()) return true
        return input.matches(Regex("^\\d{0,10}(\\.\\d{0,2})?$"))
    }

    /** "12500" / "12500.5" / "12500.50" — suitable for editing text fields. */
    fun toPlainInput(paise: Long): String {
        val rupees = paise / 100
        val fraction = (paise % 100).toInt()
        return if (fraction == 0) rupees.toString()
        else "$rupees.${fraction.toString().padStart(2, '0')}"
    }

    /** ₹1,23,456.00 */
    fun formatRupees(paise: Long, showSymbol: Boolean = true, forceDecimals: Boolean = true): String {
        val negative = paise < 0
        val absolute = kotlin.math.abs(paise)
        val rupees = absolute / 100
        val fraction = (absolute % 100).toInt()
        val whole = groupIndian(rupees.toString())
        val decimalPart = when {
            forceDecimals -> ".${fraction.toString().padStart(2, '0')}"
            fraction == 0 -> ""
            else -> ".${fraction.toString().padStart(2, '0')}"
        }
        val prefix = if (negative) "-" else ""
        val symbol = if (showSymbol) "₹" else ""
        return "$prefix$symbol$whole$decimalPart"
    }

    /** Compact amount for dense PDF table cells: 12,345 or 12,345.50 */
    fun formatShort(paise: Long): String {
        val negative = paise < 0
        val absolute = kotlin.math.abs(paise)
        val rupees = absolute / 100
        val fraction = (absolute % 100).toInt()
        val whole = groupIndian(rupees.toString())
        val suffix = if (fraction == 0) "" else ".${fraction.toString().padStart(2, '0')}"
        return (if (negative) "-" else "") + whole + suffix
    }

    fun groupIndian(number: String): String {
        if (number.length <= 3) return number
        val lastThree = number.takeLast(3)
        val rest = number.dropLast(3)
        val grouped = buildString {
            var index = rest.length
            var count = 0
            while (index > 0) {
                val start = maxOf(0, index - 2)
                if (length > 0) insert(0, ',')
                insert(0, rest.substring(start, index))
                index = start
                count++
            }
        }
        return "$grouped,$lastThree"
    }

    fun lineAmountPaise(unitPricePaise: Long, quantity: Int, discountPaise: Long): Long =
        unitPricePaise * quantity.toLong() - discountPaise
}
