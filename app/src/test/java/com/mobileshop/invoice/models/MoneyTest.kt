package com.mobileshop.invoice.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {

    @Test
    fun `parses plain and formatted rupee input`() {
        assertEquals(123_456L, Money.parseToPaise("1,234.56"))
        assertEquals(123_456L, Money.parseToPaise("₹1,234.56"))
        assertEquals(123_456L, Money.parseToPaise("Rs. 1234.56"))
        assertEquals(100L, Money.parseToPaise("1"))
        assertEquals(0L, Money.parseToPaise("0"))
    }

    @Test
    fun `rejects invalid, negative and over-precise amounts`() {
        assertNull(Money.parseToPaise(""))
        assertNull(Money.parseToPaise("-1"))
        assertNull(Money.parseToPaise("1.234"))
        assertNull(Money.parseToPaise("12."))
        assertNull(Money.parseToPaise("abc"))
        assertNull(Money.parseToPaise("10000000000.00"))
        assertEquals(Money.MAX_AMOUNT_PAISE, Money.parseToPaise("9999999999.99"))
    }

    @Test
    fun `formats amounts with Indian digit grouping`() {
        assertEquals("₹1,23,456.00", Money.formatRupees(12_345_600L))
        assertEquals("₹12,34,567.89", Money.formatRupees(123_456_789L))
        assertEquals("₹9,99,99,99,999.99", Money.formatRupees(Money.MAX_AMOUNT_PAISE))
        assertEquals("₹0", Money.formatRupees(0L, forceDecimals = false))
        assertEquals("-₹1.50", Money.formatRupees(-150L))
    }

    @Test
    fun `short format keeps decimals only when needed`() {
        assertEquals("12,34,567.89", Money.formatShort(123_456_789L))
        assertEquals("12,34,568", Money.formatShort(123_456_800L))
    }

    @Test
    fun `plain input round trips`() {
        assertEquals("1234.50", Money.toPlainInput(123_450L))
        assertEquals("1234", Money.toPlainInput(123_400L))
        assertEquals("0", Money.toPlainInput(0L))
    }

    @Test
    fun `money text input accepts partial entries`() {
        assertTrue(Money.isAcceptableMoneyInput(""))
        assertTrue(Money.isAcceptableMoneyInput("12."))
        assertTrue(Money.isAcceptableMoneyInput("12.30"))
        assertFalse(Money.isAcceptableMoneyInput("-1"))
        assertFalse(Money.isAcceptableMoneyInput("12.345"))
        assertFalse(Money.isAcceptableMoneyInput("1,000"))
    }
}
