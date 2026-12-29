package com.mobileshop.invoice.models

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * UPI helpers shared by the settings screen, the offline QR renderer and the
 * unit tests. Everything here is plain Kotlin — no Android or network APIs.
 */
object UpiPayment {
    private val upiIdRegex =
        Regex("^[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?@[A-Za-z][A-Za-z0-9]{1,31}$")

    /**
     * Accepts a bare VPA ("shop@bank") or a pasted UPI payment link and returns
     * the VPA portion. Whitespace is ignored because shop owners often paste
     * IDs from WhatsApp or a bank app.
     */
    fun normalize(input: String): String {
        val compact = input.trim().replace(Regex("\\s+"), "")
        if (compact.isEmpty()) return ""
        if (compact.startsWith("upi://", ignoreCase = true)) {
            val query = compact.substringAfter('?', "")
            query.split('&').forEach { part ->
                val key = part.substringBefore('=', "")
                if (key.equals("pa", ignoreCase = true)) {
                    val value = part.substringAfter('=', "")
                    if (value.isNotBlank()) return decode(value)
                }
            }
        }
        return compact
    }

    fun isValid(input: String): Boolean {
        val normalized = normalize(input)
        return normalized.isNotEmpty() &&
            normalized.length <= 96 &&
            upiIdRegex.matches(normalized)
    }

    /**
     * Extracts a valid UPI ID from QR text. Accepts a standard UPI payment
     * link (upi://pay?pa=...), a bare VPA, or text that embeds a pa= payee
     * parameter. Returns null when the scanned code has no usable UPI ID.
     */
    fun extractUpiId(scanned: String): String? {
        val trimmed = scanned.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("upi://", ignoreCase = true)) {
            val fromLink = normalize(trimmed)
            if (isValid(fromLink)) return fromLink
        }
        // A bare VPA should be a single token. Don't strip whitespace from a
        // sentence, or "Pay khanstore@upi" would become "Paykhanstore@upi".
        if (trimmed.none { it.isWhitespace() } && isValid(trimmed)) {
            return normalize(trimmed)
        }
        val payeeMatch = Regex("(?:[?&]|\\b)pa=([^&\\s\"<>]+)", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (payeeMatch != null) {
            val candidate = normalize(decode(payeeMatch.groupValues[1]))
            if (isValid(candidate)) return candidate
        }
        // Last resort: any whitespace-delimited token that is a valid VPA.
        return trimmed.split(Regex("\\s+"))
            .firstOrNull { it.isNotBlank() && isValid(it) }
            ?.let(::normalize)
    }

    /** Null when the field is acceptable. A blank UPI ID simply disables the QR. */
    fun error(input: String): String? {
        if (input.isBlank()) return null
        return if (isValid(input)) {
            null
        } else {
            "Enter a valid UPI ID like shop@bank"
        }
    }

    /**
     * Builds the exact string encoded in the invoice QR. The amount is always
     * included and always equals the invoice grand total, so the customer
     * cannot edit the payable amount in their UPI app.
     */
    fun buildPayeeUri(
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        transactionNote: String? = null
    ): String? {
        val normalized = normalize(upiId)
        if (!isValid(normalized) || amountPaise <= 0) return null
        val name = payeeName.trim().ifBlank { "Shop" }.take(99)
        val params = mutableListOf(
            "pa=${encode(normalized)}",
            "pn=${encode(name)}",
            "am=${formatAmount(amountPaise)}",
            "cu=INR"
        )
        transactionNote
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { params += "tn=${encode(it.take(50))}" }
        return "upi://pay?" + params.joinToString("&")
    }

    /** 123456 paise -> "1234.56" (UPI requires exactly two decimal places). */
    fun formatAmount(amountPaise: Long): String {
        if (amountPaise < 0) return "0.00"
        val rupees = amountPaise / 100
        val paise = (amountPaise % 100).toInt()
        return "$rupees.${paise.toString().padStart(2, '0')}"
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    } catch (_: Exception) {
        value
    }
}
