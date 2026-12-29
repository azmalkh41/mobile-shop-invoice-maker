package com.mobileshop.invoice.models

import org.junit.Assert.assertEquals
import org.junit.Test

class InvoiceCalculatorTest {

    private fun item(
        price: Long,
        quantity: Int = 1,
        discount: Long = 0,
        imei: String = "356789012345678"
    ) = InvoiceItem(
        brand = "Samsung",
        model = "Galaxy S24",
        ram = "8 GB",
        storage = "256 GB",
        color = "Black",
        imei1 = imei,
        quantity = quantity,
        unitPricePaise = price,
        discountPaise = discount
    )

    @Test
    fun `totals sum gross, discount and quantity`() {
        val totals = InvoiceCalculator.totals(
            listOf(
                item(price = 5_000_000L, quantity = 2, discount = 100_000L),
                item(price = 1_250_000L, discount = 50_000L, imei = "356789012345679")
            )
        )
        assertEquals(11_250_000L, totals.subtotalPaise)
        assertEquals(150_000L, totals.discountPaise)
        assertEquals(11_100_000L, totals.grandTotalPaise)
        assertEquals(3, totals.totalQuantity)
    }

    @Test
    fun `line amount is gross minus discount`() {
        val line = item(price = 1_000_000L, quantity = 3, discount = 250_000L)
        assertEquals(3_000_000L, line.grossPaise)
        assertEquals(2_750_000L, line.amountPaise)
    }

    @Test
    fun `payment status follows balance and paid amount`() {
        assertEquals(PaymentStatus.PAID, PaymentStatus.from(balancePaise = 0, paidPaise = 100))
        assertEquals(PaymentStatus.PAID, PaymentStatus.from(balancePaise = -1, paidPaise = 100))
        assertEquals(PaymentStatus.PARTIAL, PaymentStatus.from(balancePaise = 50, paidPaise = 50))
        assertEquals(PaymentStatus.UNPAID, PaymentStatus.from(balancePaise = 100, paidPaise = 0))
    }

    @Test
    fun `item labels combine optional fields`() {
        val line = item(price = 100L)
        assertEquals("Samsung Galaxy S24", line.productLabel)
        assertEquals("8 GB / 256 GB", line.ramStorageLabel)
        assertEquals(listOf("356789012345678"), line.allImeis())
    }
}
