package com.smartledger.aldaftar.platform.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class AppSecurityManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val securePrefs: SharedPreferences by lazy { initEncryptedPreferences() }

    private val _lockoutUntilMs = MutableStateFlow(0L)
    val lockoutUntilMs: StateFlow<Long> = _lockoutUntilMs.asStateFlow()

    @Volatile
    private var cachedFailedAttempts: Int = 0

    @Volatile
    private var storageWarmedUp: Boolean = false

    private fun initEncryptedPreferences(): SharedPreferences {
        return runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse { err ->
            android.util.Log.w("AppSecurityManager", "Falling back to private SharedPreferences", err)
            appContext.getSharedPreferences(ENCRYPTED_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    /**
     * Pre-warms EncryptedSharedPreferences off the main thread to eliminate UI thread lag.
     */
    suspend fun warmupStorage() {
        withContext(Dispatchers.IO) {
            // Touch securePrefs to trigger lazy initialization on IO dispatcher and hydrate memory cache
            cachedFailedAttempts = securePrefs.getInt(PREF_FAILED_PIN_ATTEMPTS, 0)
            _lockoutUntilMs.value = securePrefs.getLong(PREF_LOCKOUT_UNTIL_TIMESTAMP, 0L)
            storageWarmedUp = true
        }
    }

    fun isBiometricEnabled(): Boolean = securePrefs.getBoolean(PREF_BIOMETRIC_ENABLED, false)
    
    fun setBiometricEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(PREF_BIOMETRIC_ENABLED, enabled).apply()
    }

    fun isFastPasscodeEnabled(): Boolean = securePrefs.getBoolean(PREF_FAST_PASSCODE_ENABLED, false)

    fun setFastPasscodeEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(PREF_FAST_PASSCODE_ENABLED, enabled).apply()
    }

    fun getFailedAttempts(): Int = if (storageWarmedUp) cachedFailedAttempts else {
        securePrefs.getInt(PREF_FAILED_PIN_ATTEMPTS, 0).also { cachedFailedAttempts = it }
    }

    fun incrementFailedAttempts() {
        val next = getFailedAttempts() + 1
        cachedFailedAttempts = next
        securePrefs.edit().putInt(PREF_FAILED_PIN_ATTEMPTS, next).apply()
    }

    fun resetFailedAttempts() {
        val needsWrite = cachedFailedAttempts != 0 || _lockoutUntilMs.value != 0L || !storageWarmedUp
        cachedFailedAttempts = 0
        _lockoutUntilMs.value = 0L
        if (needsWrite) {
            securePrefs.edit().remove(PREF_FAILED_PIN_ATTEMPTS).remove(PREF_LOCKOUT_UNTIL_TIMESTAMP).apply()
        }
    }

    fun getLockoutUntil(): Long = if (storageWarmedUp) _lockoutUntilMs.value else {
        securePrefs.getLong(PREF_LOCKOUT_UNTIL_TIMESTAMP, 0L).also { _lockoutUntilMs.value = it }
    }

    fun setLockoutUntil(timestamp: Long) {
        _lockoutUntilMs.value = timestamp
        securePrefs.edit().putLong(PREF_LOCKOUT_UNTIL_TIMESTAMP, timestamp).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        securePrefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        securePrefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object {
        private const val ENCRYPTED_PREFS_NAME = "mizan_encrypted_sec_prefs"
        const val PREF_FAST_PASSCODE_ENABLED = "fast_passcode_enabled"
        const val PREF_BIOMETRIC_ENABLED = "biometric_enabled"
        const val PREF_FAILED_PIN_ATTEMPTS = "failed_pin_attempts"
        const val PREF_LOCKOUT_UNTIL_TIMESTAMP = "lockout_until_timestamp"

        @Volatile private var INSTANCE: AppSecurityManager? = null

        fun getInstance(context: Context): AppSecurityManager = INSTANCE ?: synchronized(this) {
            INSTANCE ?: AppSecurityManager(context).also { INSTANCE = it }
        }
    }
}
