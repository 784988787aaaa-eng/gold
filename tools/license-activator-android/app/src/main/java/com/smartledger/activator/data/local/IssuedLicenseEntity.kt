package com.smartledger.activator.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "issued_licenses")
data class IssuedLicenseEntity(
    @PrimaryKey val licenseId: String,
    val kid: String,
    val deviceCode: String,
    val customerName: String = "",
    val phone: String = "",
    val receiptRef: String = "",
    val notes: String = "",
    val token: String,
    val issuedAt: Long
)
