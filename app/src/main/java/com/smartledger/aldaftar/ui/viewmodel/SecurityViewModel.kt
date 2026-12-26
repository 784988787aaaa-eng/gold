package com.smartledger.aldaftar.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartledger.aldaftar.data.local.entities.AppSettings
import com.smartledger.aldaftar.domain.HashUtils
import com.smartledger.aldaftar.platform.security.AppSecurityManager
import com.smartledger.aldaftar.platform.security.BiometricAuthHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SecurityViewModel(
    application: Application,
    private val repository: com.smartledger.aldaftar.data.repository.SettingsRepository
) : AndroidViewModel(application) {

    private val securityManager = AppSecurityManager.getInstance(application)

    val settingsState: StateFlow<AppSettings> = repository.settingsFlow
        .map { it ?: AppSettings() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val isBiometricSupported: Boolean = BiometricAuthHelper.isBiometricAvailable(application)

    private val _isBiometricEnabled = MutableStateFlow(false)
    val isBiometricEnabled: StateFlow<Boolean> = _isBiometricEnabled.asStateFlow()

    val lockoutUntilMs: StateFlow<Long> = securityManager.lockoutUntilMs

    val isPrivacyModeEnabled = MutableStateFlow(true)

    init {
        // Pre-warm security storage on IO thread asynchronously to eliminate main-thread keystore stalls
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.warmupStorage()
            _isBiometricEnabled.value = securityManager.isBiometricEnabled()
        }
    }

    fun toggleBiometric(enabled: Boolean) {
        _isBiometricEnabled.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.setBiometricEnabled(enabled)
        }
    }

    fun togglePrivacyMode() {
        isPrivacyModeEnabled.value = !isPrivacyModeEnabled.value
    }

    fun saveSettings(settings: AppSettings) {
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.setFastPasscodeEnabled(settings.isPasscodeEnabled)
            repository.saveSettings(settings)
        }
    }

    suspend fun saveSettingsSync(settings: AppSettings) {
        withContext(Dispatchers.IO) {
            securityManager.setFastPasscodeEnabled(settings.isPasscodeEnabled)
            repository.saveSettings(settings)
        }
    }

    fun getLockoutTimeRemainingMs(): Long {
        val until = securityManager.lockoutUntilMs.value
        val now = System.currentTimeMillis()
        return if (until > now) until - now else 0L
    }

    fun handleFailedAttempt() {
        val attempts = securityManager.incrementFailedAttemptsInMemory()
        val lockoutUntil = if (attempts >= 5) {
            val lockoutDurationMs = when (attempts) {
                5 -> 30_000L
                6 -> 60_000L
                else -> 300_000L
            }
            (System.currentTimeMillis() + lockoutDurationMs).also {
                securityManager.setLockoutUntilInMemory(it)
            }
        } else {
            null
        }
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.persistFailedAttempts(attempts)
            if (lockoutUntil != null) {
                securityManager.persistLockoutUntil(lockoutUntil)
            }
        }
    }

    fun resetFailedAttempts() {
        val needsWrite = securityManager.clearLockoutStateInMemory()
        if (needsWrite) {
            viewModelScope.launch(Dispatchers.IO) {
                securityManager.persistClearedLockoutState()
            }
        }
    }

    fun verifyCredentials(input: String): Boolean {
        val inputChars = input.trim().toCharArray()
        return try {
            val value = String(inputChars)
            val settings = settingsState.value
            val isFourDigitPin = value.length == 4 && value.all { it.isDigit() }
            if (isFourDigitPin) {
                HashUtils.verifyPin(value, settings.passcodeHash) ||
                    HashUtils.verifyPin(value, settings.recoveryPhraseHash)
            } else {
                HashUtils.verifyPin(value, settings.recoveryPhraseHash) ||
                    HashUtils.verifyPin(value, settings.passcodeHash)
            }
        } finally {
            HashUtils.wipeCharArray(inputChars)
        }
    }

    suspend fun verifyCredentialsAsync(input: String, preferRecoveryOnly: Boolean = false): Boolean =
        withContext(Dispatchers.Default) {
            val inputChars = input.trim().toCharArray()
            try {
                val value = String(inputChars)
                val settings = settingsState.value
                if (preferRecoveryOnly) {
                    HashUtils.verifyPin(value, settings.recoveryPhraseHash)
                } else if (value.length == 4 && value.all { it.isDigit() }) {
                    HashUtils.verifyPin(value, settings.passcodeHash)
                } else {
                    verifyCredentials(value)
                }
            } finally {
                HashUtils.wipeCharArray(inputChars)
            }
        }
}
