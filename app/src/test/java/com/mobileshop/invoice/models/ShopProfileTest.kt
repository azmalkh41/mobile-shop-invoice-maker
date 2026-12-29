package com.mobileshop.invoice.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopProfileTest {

    @Test
    fun `defaults are sensible for a new shop`() {
        assertEquals("INV", ShopProfile.DEFAULT_PREFIX)
        assertTrue(ShopProfile.DEFAULT_TERMS.contains("Warranty"))
        val profile = ShopProfile(shopName = "Sharma Mobile World")
        assertTrue(profile.isConfigured)
        assertFalse(ShopProfile(shopName = " ").isConfigured)
    }

    @Test
    fun `snapshot trims shop details`() {
        val snapshot = ShopProfile(
            shopName = "  Sharma Mobile  ",
            address = " Main Road ",
            mobile = " 9876543210 ",
            signatureName = " R. Sharma "
        ).toSnapshot()
        assertEquals("Sharma Mobile", snapshot.name)
        assertEquals("Main Road", snapshot.address)
        assertEquals("9876543210", snapshot.mobile)
        assertEquals("R. Sharma", snapshot.signatureName)
        assertEquals("Mob: 9876543210", snapshot.contactLine)
    }

    @Test
    fun `initials fall back when shop name is blank`() {
        assertEquals("SI", ShopSnapshot("", "", "", "", "", "").initials)
        assertEquals("SM", ShopSnapshot("Sharma Mobile", "", "", "", "", "").initials)
    }
}
