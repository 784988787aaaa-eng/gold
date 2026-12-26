package com.smartledger.activator

import android.app.Application
import com.smartledger.activator.core.WesternDigits
import com.smartledger.activator.data.local.ActivatorDatabase
import com.smartledger.activator.data.repository.ActivatorRepository
import com.smartledger.activator.data.security.OwnerAuthStore
import com.smartledger.activator.data.security.SigningKeyStore

class ActivatorApp : Application() {
    val authStore by lazy { OwnerAuthStore(this) }
    val keyStore by lazy { SigningKeyStore(this) }
    val database by lazy { ActivatorDatabase.getInstance(this) }
    val repository by lazy { ActivatorRepository(database.issuedLicenseDao(), keyStore) }

    override fun onCreate() {
        super.onCreate()
        WesternDigits.applyWesternLocale()
    }
}
