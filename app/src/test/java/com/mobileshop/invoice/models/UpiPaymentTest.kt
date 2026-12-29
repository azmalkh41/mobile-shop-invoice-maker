package com.mobileshop.invoice.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiPaymentTest {

    @Test
    fun `normalizes whitespace and accepts common VPA shapes`() {
        assertEquals("khanstore@upi", UpiPayment.normalize(" khanstore@upi "))
        assertEquals("shop.name-01@okhdfcbank", UpiPayment.normalize("shop.name-01 @ okhdfcbank"))
        assertTrue(UpiPayment.isValid("sharma.mobile@okicici"))
        assertTrue(UpiPayment.isValid("9876543210@paytm"))
        assertTrue(UpiPayment.isValid("shop_1@ybl"))
    }

    @Test
    fun `extracts the payee from a pasted UPI link`() {
        assertEquals(
            "khanstore@upi",
            UpiPayment.normalize("upi://pay?pa=khanstore@upi&pn=Khan%20Store&cu=INR")
        )
    }

    @Test
    fun `rejects malformed UPI IDs`() {
        assertFalse(UpiPayment.isValid(""))
        assertFalse(UpiPayment.isValid("khanstore"))
        assertFalse(UpiPayment.isValid("@upi"))
        // Stray spaces are stripped, so this pasted value is recoverable.
        assertEquals("khanstore@upi", UpiPayment.normalize("khan store@upi"))
        assertTrue(UpiPayment.isValid("khan store@upi"))
        assertFalse(UpiPayment.isValid("khanstore@"))
        assertFalse(UpiPayment.isValid("khanstore@u"))
        assertFalse(UpiPayment.isValid("khanstore@@upi"))
        assertEquals("Enter a valid UPI ID like shop@bank", UpiPayment.error("khanstore"))
        assertNull(UpiPayment.error(""))
        assertNull(UpiPayment.error("khanstore@upi"))
    }

    @Test
    fun `extracts a UPI ID from scanned QR payloads`() {
        assertEquals(
            "khanstore@upi",
            UpiPayment.extractUpiId("upi://pay?pa=khanstore@upi&pn=Khan%20Store&cu=INR")
        )
        assertEquals(
            "khanstore@upi",
            UpiPayment.extractUpiId("UPI://PAY?pa=khanstore%40upi&am=500.00&cu=INR")
        )
        assertEquals("khanstore@upi", UpiPayment.extractUpiId("  khanstore@upi  "))
        assertEquals(
            "khanstore@upi",
            UpiPayment.extractUpiId("Scan to pay khanstore@upi at Khan Store")
        )
        assertEquals(
            "khanstore@upi",
            UpiPayment.extractUpiId("Pay khanstore@upi")
        )
        assertEquals(
            "khanstore@upi",
            UpiPayment.extractUpiId("https://example.com/pay?pa=khanstore@upi&cu=INR")
        )
    }

    @Test
    fun `rejects QR payloads without a valid UPI ID`() {
        assertNull(UpiPayment.extractUpiId(""))
        assertNull(UpiPayment.extractUpiId("https://example.com"))
        assertNull(UpiPayment.extractUpiId("khanstore"))
        assertNull(UpiPayment.extractUpiId("khanstore@"))
        assertNull(UpiPayment.extractUpiId("upi://pay?pn=Khan%20Store&cu=INR"))
    }

    @Test
    fun `payment URI always carries the exact invoice amount`() {
        val uri = UpiPayment.buildPayeeUri(
            upiId = "khanstore@upi",
            payeeName = "Khan Store",
            amountPaise = 1_234_56,
            transactionNote = "Invoice INV12"
        )
        assertEquals(
            "upi://pay?pa=khanstore%40upi&pn=Khan%20Store&am=1234.56&cu=INR&tn=Invoice%20INV12",
            uri
        )
    }

    @Test
    fun `payment URI is null without a valid UPI ID or amount`() {
        assertNull(UpiPayment.buildPayeeUri("", "Shop", 10_000))
        assertNull(UpiPayment.buildPayeeUri("broken", "Shop", 10_000))
        assertNull(UpiPayment.buildPayeeUri("shop@upi", "Shop", 0))
        assertNull(UpiPayment.buildPayeeUri("shop@upi", "Shop", -500))
    }

    @Test
    fun `amount formatting keeps two decimals`() {
        assertEquals("0.05", UpiPayment.formatAmount(5))
        assertEquals("10.00", UpiPayment.formatAmount(1000))
        assertEquals("999.99", UpiPayment.formatAmount(99999))
        assertEquals("123456.70", UpiPayment.formatAmount(12_345_670))
    }

    @Test
    fun `snapshot keeps the UPI ID so old invoices keep their QR`() {
        val profile = ShopProfile(shopName = "Khan Store", upiId = " khanstore@upi ")
        assertEquals("khanstore@upi", profile.toSnapshot().upiId)
    }
}
