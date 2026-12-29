package com.mobileshop.invoice.repository

import com.mobileshop.invoice.database.ShopDao
import com.mobileshop.invoice.database.toDomain
import com.mobileshop.invoice.database.toEntity
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.models.UpiPayment
import com.mobileshop.invoice.models.Validators
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ShopRepository(private val shopDao: ShopDao) {

    fun observeProfile(): Flow<ShopProfile?> =
        shopDao.observeProfile().map { it?.toDomain() }

    suspend fun getProfile(): ShopProfile? = shopDao.getProfile()?.toDomain()

    /**
     * Saves the shop profile. Shop details are copied onto each new invoice as a
     * snapshot, so editing this profile never changes previously issued invoices.
     */
    suspend fun saveProfile(profile: ShopProfile): ShopProfile {
        require(profile.shopName.isNotBlank()) { "Shop name is required" }
        require(Validators.isValidPrefix(profile.invoicePrefix)) { "Invalid invoice prefix" }
        require(profile.upiId.isBlank() || UpiPayment.isValid(profile.upiId)) {
            "Enter a valid UPI ID like shop@bank"
        }
        val normalized = profile.copy(
            shopName = profile.shopName.trim(),
            address = profile.address.trim(),
            mobile = Validators.normalizePhone(profile.mobile),
            altMobile = Validators.normalizePhone(profile.altMobile),
            invoicePrefix = Validators.normalizePrefix(profile.invoicePrefix),
            signatureName = profile.signatureName.trim(),
            terms = profile.terms.trim(),
            upiId = UpiPayment.normalize(profile.upiId),
            updatedAtMillis = System.currentTimeMillis()
        )
        shopDao.upsert(normalized.toEntity())
        return normalized
    }
}
