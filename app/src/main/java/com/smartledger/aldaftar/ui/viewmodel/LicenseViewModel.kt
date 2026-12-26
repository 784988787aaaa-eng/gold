package com.smartledger.aldaftar.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartledger.aldaftar.data.account.UnifiedAccountSession
import com.smartledger.aldaftar.data.account.UnifiedAccountSessionRepository
import com.smartledger.aldaftar.data.license.LicenseRepository
import com.smartledger.aldaftar.data.repository.HabayebRepository
import com.smartledger.aldaftar.domain.license.LicenseSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LicenseViewModel(
    application: Application,
    private val repository: LicenseRepository,
    private val unifiedAccountRepository: UnifiedAccountSessionRepository,
    private val habayebRepository: HabayebRepository
) : AndroidViewModel(application) {

    val session: StateFlow<UnifiedAccountSession> = unifiedAccountRepository.session

    private val _snapshot = MutableStateFlow(repository.snapshot())
    val snapshot: StateFlow<LicenseSnapshot> = _snapshot.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    val licenseRequiredEvent: SharedFlow<Unit> = repository.onLicenseRequired

    init {
        viewModelScope.launch {
            unifiedAccountRepository.session.collect { session ->
                _snapshot.value = session.licenseSnapshot
            }
        }

        viewModelScope.launch {
            habayebRepository.getHabayebTransactionsCountFlow().collect { count ->
                repository.syncTrialUsedWithCount(count)
                val snap = repository.snapshot()
                _snapshot.value = snap
                unifiedAccountRepository.updateLicenseSnapshot(snap)
            }
        }
    }

    fun isEligibleToCreate(): Boolean = repository.isEligibleToCreate()

    fun triggerLicensePrompt() {
        repository.triggerLicenseRequired()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = repository.snapshot()
            _snapshot.value = snap
            unifiedAccountRepository.updateLicenseSnapshot(snap)
        }
    }

    fun deviceCode(): String = repository.deviceCode()
    fun deviceFingerprint(): String = repository.deviceFingerprint()

    fun sanitizeToken(rawToken: String): String = repository.sanitizeToken(rawToken)

    fun applyToken(token: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _message.value = null
            try {
                val newSnap = repository.applySignedToken(token)
                _snapshot.value = newSnap
                unifiedAccountRepository.updateLicenseSnapshot(newSnap)
                _message.value = "تم تفعيل النسخة الكاملة بنجاح"
                onDone(true)
            } catch (e: Exception) {
                _message.value = e.message ?: "رمز التفعيل غير صالح أو غير مكتمل"
                onDone(false)
            } finally {
                _busy.value = false
            }
        }
    }

    fun supportCodes() = repository.supportCodes()
    fun clearMessage() { _message.value = null }
}
