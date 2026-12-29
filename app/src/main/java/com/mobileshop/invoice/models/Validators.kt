package com.mobileshop.invoice.models

import java.util.Locale

object Validators {
    private val mobileRegex = Regex("^[6-9]\\d{9}$")
    private val prefixRegex = Regex("^[A-Z0-9][A-Z0-9/_-]{0,9}$")

    fun normalizePhone(input: String): String {
        var digits = input.filter { it.isDigit() }
        if (digits.startsWith("91") && digits.length == 12) digits = digits.drop(2)
        if (digits.startsWith("0") && digits.length == 11) digits = digits.drop(1)
        return digits
    }

    fun isValidMobile(input: String): Boolean = mobileRegex.matches(normalizePhone(input))

    fun mobileError(input: String): String? = when {
        input.isBlank() -> "Mobile number is required"
        !isValidMobile(input) -> "Enter a valid 10-digit mobile number"
        else -> null
    }

    fun normalizeImei(input: String): String = input.filter { it.isDigit() }

    fun isValidImei(input: String): Boolean = normalizeImei(input).length == 15

    fun imeiError(input: String, required: Boolean): String? {
        val normalized = normalizeImei(input)
        if (normalized.isBlank()) return if (required) "IMEI number is required" else null
        if (normalized.length != 15) return "IMEI must be exactly 15 digits"
        return null
    }

    fun normalizePrefix(input: String): String =
        input.trim().uppercase(Locale.ENGLISH).replace(" ", "")

    fun isValidPrefix(input: String): Boolean {
        val prefix = normalizePrefix(input)
        return prefix.isNotEmpty() && prefixRegex.matches(prefix) && prefix.any { it.isLetterOrDigit() }
    }

    fun prefixError(input: String): String? = when {
        input.isBlank() -> "Invoice prefix is required"
        !isValidPrefix(input) -> "Use 1–10 letters/numbers ( - / _ allowed, no spaces)"
        else -> null
    }

    fun isDuplicateImei(list: List<String>): Boolean =
        list.size != list.distinct().size

    /**
     * The second IMEI of a dual-SIM phone shares its leading digits with the
     * first IMEI and only the tail differs. A shop may type just that tail
     * (5 or more digits) and the rest is completed from IMEI 1.
     */
    fun expandImei2(imei1: String, imei2: String): String {
        val second = normalizeImei(imei2)
        if (second.isBlank() || second.length == 15) return second
        val first = normalizeImei(imei1)
        if (first.length != 15 || second.length < 5) return second
        return first.take(15 - second.length) + second
    }

    fun imei2Error(imei1: String, imei2: String): String? {
        val raw = normalizeImei(imei2)
        if (raw.isBlank()) return null
        if (raw.length in 5..14 && normalizeImei(imei1).length != 15) {
            return "Enter IMEI 1 first, or type the full 15-digit IMEI 2"
        }
        if (raw.length < 5) return "Enter at least the last 5 digits of IMEI 2"
        return null
    }
}
