package com.mobileshop.invoice.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {

    @Test
    fun `normalizes common Indian mobile formats`() {
        assertEquals("9876543210", Validators.normalizePhone("+91 98765 43210"))
        assertEquals("9876543210", Validators.normalizePhone("09876543210"))
        assertEquals("9876543210", Validators.normalizePhone("98765 43210"))
        assertTrue(Validators.isValidMobile("9876543210"))
        assertTrue(Validators.isValidMobile("+91 98765 43210"))
        assertFalse(Validators.isValidMobile("12345"))
        assertFalse(Validators.isValidMobile("5876543210"))
    }

    @Test
    fun `validates exactly fifteen digit IMEIs`() {
        assertTrue(Validators.isValidImei("356789012345678"))
        assertTrue(Validators.isValidImei("356 789 012 345 678"))
        assertFalse(Validators.isValidImei("35678901234567"))
        assertFalse(Validators.isValidImei("3567890123456789"))
        assertEquals("IMEI number is required", Validators.imeiError("", required = true))
        assertNull(Validators.imeiError("", required = false))
        assertEquals("IMEI must be exactly 15 digits", Validators.imeiError("123", required = true))
    }

    @Test
    fun `normalizes and validates invoice prefixes`() {
        assertEquals("INV", Validators.normalizePrefix(" inv "))
        assertTrue(Validators.isValidPrefix("INV"))
        assertTrue(Validators.isValidPrefix("MS/2026"))
        assertTrue(Validators.isValidPrefix("A_1"))
        assertFalse(Validators.isValidPrefix(""))
        assertFalse(Validators.isValidPrefix("TWO@WORDS"))
        assertFalse(Validators.isValidPrefix("/START"))
        assertEquals("Invoice prefix is required", Validators.prefixError(" "))
    }

    @Test
    fun `detects duplicated IMEIs in a list`() {
        assertTrue(Validators.isDuplicateImei(listOf("1", "2", "1")))
        assertFalse(Validators.isDuplicateImei(listOf("1", "2", "3")))
    }

    @Test
    fun `completes a short IMEI 2 from IMEI 1`() {
        val imei1 = "356789012345678"
        // Only the differing tail is typed; the shared prefix comes from IMEI 1.
        assertEquals("356789012300129", Validators.expandImei2(imei1, "00129"))
        assertEquals("356789012311234", Validators.expandImei2(imei1, "11234"))
        // Fewer than 5 digits is not trusted and is left as typed.
        assertEquals("1234", Validators.expandImei2(imei1, "1234"))
        // A full IMEI is kept as-is.
        assertEquals("111111111111111", Validators.expandImei2(imei1, "111111111111111"))
        // Blank stays blank, and a short tail without a valid IMEI 1 is not guessed.
        assertEquals("", Validators.expandImei2(imei1, ""))
        assertEquals("00129", Validators.expandImei2("123", "00129"))
        assertNull(Validators.imei2Error(imei1, "00129"))
        assertEquals(
            "Enter at least the last 5 digits of IMEI 2",
            Validators.imei2Error(imei1, "123")
        )
        assertEquals(
            "Enter IMEI 1 first, or type the full 15-digit IMEI 2",
            Validators.imei2Error("", "00129")
        )
        assertNull(Validators.imei2Error(imei1, ""))
    }
}
