package com.mobileshop.invoice.utils

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateUtils {
    private val receiptDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a", Locale.ENGLISH)
    private val weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun todayMillis(): Long = LocalDate.now(zone()).atStartOfDay(zone()).toInstant().toEpochMilli()

    fun startOfDay(date: LocalDate): Long =
        date.atStartOfDay(zone()).toInstant().toEpochMilli()

    fun endOfDay(date: LocalDate): Long =
        date.plusDays(1).atStartOfDay(zone()).toInstant().toEpochMilli() - 1

    fun toLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate()

    fun toLocalDateTime(millis: Long): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone()).toLocalDateTime()

    fun formatReceiptDate(millis: Long): String =
        receiptDateFormatter.format(toLocalDate(millis))

    fun formatShortDate(millis: Long): String =
        receiptDateFormatter.format(toLocalDate(millis))

    fun formatDateTime(millis: Long): String =
        dateTimeFormatter.format(toLocalDateTime(millis))

    fun formatWeekday(millis: Long): String =
        weekdayFormatter.format(toLocalDate(millis))

    fun formatMonthYear(millis: Long): String =
        monthYearFormatter.format(toLocalDate(millis))

    fun greeting(): String {
        val hour = LocalDateTime.now(zone()).hour
        return when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    fun relativeDayLabel(millis: Long): String {
        val date = toLocalDate(millis)
        val today = LocalDate.now(zone())
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> formatShortDate(millis)
        }
    }

    fun fromPickerMillis(millis: Long): Long {
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.of("UTC")).toLocalDate()
        return startOfDay(date)
    }

    fun toPickerMillis(localStartOfDayMillis: Long): Long =
        toLocalDate(localStartOfDayMillis)
            .atStartOfDay(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
}
