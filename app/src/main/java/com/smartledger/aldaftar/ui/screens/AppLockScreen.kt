package com.smartledger.aldaftar.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartledger.aldaftar.R
import com.smartledger.aldaftar.domain.HashUtils
import com.smartledger.aldaftar.platform.security.BiometricAuthHelper
import com.smartledger.aldaftar.ui.components.MizanAnimatedDialog
import com.smartledger.aldaftar.ui.components.MizanDialogCard
import com.smartledger.aldaftar.ui.screens.security.lock.LockHapticHelper
import com.smartledger.aldaftar.ui.screens.security.lock.LockHapticType
import com.smartledger.aldaftar.ui.screens.security.lock.PasscodeKeypadContent
import com.smartledger.aldaftar.ui.screens.security.lock.RecoveryPhraseContent
import com.smartledger.aldaftar.ui.theme.mizanColors
import com.smartledger.aldaftar.ui.viewmodel.SecurityViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppLockScreen(
    viewModel: SecurityViewModel,
    onUnlockSuccess: () -> Unit,
    onUnlockBypassedAndDisabled: () -> Unit,
    initialSettings: com.smartledger.aldaftar.data.local.entities.AppSettings? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val vibrator = remember(context) { LockHapticHelper.getVibrator(context) }
    val mizanColors = androidx.compose.material3.MaterialTheme.mizanColors

    val vmSettings by viewModel.settingsState.collectAsStateWithLifecycle()
    val settings = if (vmSettings.passcodeHash.isNullOrBlank() && initialSettings != null) initialSettings else vmSettings
    val isBiometricEnabled by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()
    val isBiometricSupported = remember(context) { BiometricAuthHelper.isBiometricAvailable(context) }

    var enteredPasscode by remember { mutableStateOf("") }
    var isCheckingPasscode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showRecoveryView by remember { mutableStateOf(false) }
    var recoveryPhraseInput by remember { mutableStateOf("") }
    var recoveryErrorMessage by remember { mutableStateOf<String?>(null) }
    var showHintText by remember { mutableStateOf(false) }
    val recoveryHint = settings.recoveryHint

    val shakeOffset = remember { Animatable(0f) }

    val currentEnteredPasscode by rememberUpdatedState(enteredPasscode)
    val currentIsCheckingPasscode by rememberUpdatedState(isCheckingPasscode)
    val currentPasscodeHash by rememberUpdatedState(settings.passcodeHash.orEmpty())

    val lockoutUntilMs by viewModel.lockoutUntilMs.collectAsStateWithLifecycle()
    var lockoutTimeRemainingSec by remember { mutableStateOf(0L) }

    LaunchedEffect(lockoutUntilMs) {
        while (true) {
            val remainingMs = lockoutUntilMs - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                lockoutTimeRemainingSec = 0L
                break
            }
            lockoutTimeRemainingSec = (remainingMs + 999L) / 1000L
            delay(1000L)
        }
    }

    val isLockedOut = lockoutTimeRemainingSec > 0L

    val triggerErrorAnimationAndHaptic = {
        scope.launch {
            LockHapticHelper.performLockHaptic(vibrator, LockHapticType.ERROR)
            shakeOffset.animateTo(14f, tween(50))
            shakeOffset.animateTo(-14f, tween(50))
            shakeOffset.animateTo(10f, tween(50))
            shakeOffset.animateTo(-6f, tween(50))
            shakeOffset.animateTo(0f, tween(50))
        }
        Unit
    }

    val triggerBiometricPrompt = {
        val activity = context as? FragmentActivity
        if (activity != null && isBiometricSupported && !isLockedOut) {
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = context.getString(R.string.lock_ledger_locked),
                subtitle = context.getString(R.string.lock_enter_pin_prompt),
                negativeButtonText = context.getString(R.string.lock_cancel_btn),
                onSuccess = {
                    LockHapticHelper.performLockHaptic(vibrator, LockHapticType.SUCCESS)
                    onUnlockSuccess()
                    viewModel.resetFailedAttempts()
                },
                onError = { _, _ -> },
                onFailed = {
                    LockHapticHelper.performLockHaptic(vibrator, LockHapticType.ERROR)
                }
            )
        }
    }

    LaunchedEffect(isBiometricSupported, isBiometricEnabled, isLockedOut, showRecoveryView) {
        if (isBiometricSupported && isBiometricEnabled && !showRecoveryView && !isLockedOut) {
            triggerBiometricPrompt()
        }
    }

    val onKeyPress = remember(vibrator) {
        { key: String ->
            if (lockoutTimeRemainingSec > 0L) {
                triggerErrorAnimationAndHaptic()
            } else if (!currentIsCheckingPasscode && currentEnteredPasscode.length < 4) {
                errorMessage = null
                LockHapticHelper.performLockHaptic(vibrator, LockHapticType.KEYPRESS)
                val nextPasscode = currentEnteredPasscode + key
                enteredPasscode = nextPasscode

                if (nextPasscode.length == 4) {
                    isCheckingPasscode = true
                    scope.launch {
                        val passChars = nextPasscode.toCharArray()
                        val isMatch = withContext(Dispatchers.Default) {
                            try {
                                HashUtils.verifyPin(String(passChars), currentPasscodeHash)
                            } finally {
                                HashUtils.wipeCharArray(passChars)
                            }
                        }
                        if (isMatch) {
                            LockHapticHelper.performLockHaptic(vibrator, LockHapticType.SUCCESS)
                            onUnlockSuccess()
                            viewModel.resetFailedAttempts()
                        } else {
                            // Immediately clear passcode & unlock keypad before running 250ms shake
                            enteredPasscode = ""
                            isCheckingPasscode = false
                            viewModel.handleFailedAttempt()
                            errorMessage = context.getString(R.string.lock_incorrect_pin)
                            triggerErrorAnimationAndHaptic()
                        }
                    }
                }
            }
        }
    }

    val onDeleteClick = {
        if (!isCheckingPasscode) {
            errorMessage = null
            LockHapticHelper.performLockHaptic(vibrator, LockHapticType.KEYPRESS)
            if (enteredPasscode.isNotEmpty()) {
                enteredPasscode = enteredPasscode.dropLast(1)
            }
        }
    }

    val onForgotClick = {
        LockHapticHelper.performLockHaptic(vibrator, LockHapticType.KEYPRESS)
        recoveryErrorMessage = null
        showRecoveryView = true
    }

    val onVerifyRecoveryPhrase = {
        scope.launch {
            val recoveryChars = recoveryPhraseInput.trim().toCharArray()
            val isCorrect = withContext(Dispatchers.Default) {
                try {
                    HashUtils.verifyPin(String(recoveryChars), settings.recoveryPhraseHash)
                } finally {
                    HashUtils.wipeCharArray(recoveryChars)
                }
            }
            if (isCorrect) {
                viewModel.resetFailedAttempts()
                LockHapticHelper.performLockHaptic(vibrator, LockHapticType.SUCCESS)
                keyboardController?.hide()
                focusManager.clearFocus()
                showRecoveryView = false
                Toast.makeText(context, context.getString(R.string.lock_recovery_matched), Toast.LENGTH_SHORT).show()
                onUnlockBypassedAndDisabled()
            } else {
                LockHapticHelper.performLockHaptic(vibrator, LockHapticType.ERROR)
                recoveryErrorMessage = context.getString(R.string.lock_recovery_wrong)
                Toast.makeText(context, context.getString(R.string.lock_recovery_wrong), Toast.LENGTH_SHORT).show()
            }
        }
        Unit
    }

    val onReturnToKeypadClick = {
        LockHapticHelper.performLockHaptic(vibrator, LockHapticType.KEYPRESS)
        keyboardController?.hide()
        focusManager.clearFocus()
        recoveryPhraseInput = ""
        recoveryErrorMessage = null
        showRecoveryView = false
    }

    val bgGradient = remember(mizanColors.securityBackground) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(
                com.smartledger.aldaftar.ui.theme.SecurityGradientTop,
                mizanColors.securityBackground,
                com.smartledger.aldaftar.ui.theme.SecurityGradientBottom
            )
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = mizanColors.securityBackground
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgGradient)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            PasscodeKeypadContent(
                enteredPasscode = enteredPasscode,
                isCheckingPasscode = isCheckingPasscode,
                shakeOffsetPx = shakeOffset.value,
                isBiometricSupported = isBiometricSupported,
                errorMessage = errorMessage,
                onKeyPress = onKeyPress,
                onDeleteClick = onDeleteClick,
                onForgotClick = onForgotClick,
                onBiometricClick = {
                    LockHapticHelper.performLockHaptic(vibrator, LockHapticType.KEYPRESS)
                    triggerBiometricPrompt()
                },
                lockoutTimeRemainingSec = lockoutTimeRemainingSec
            )

            if (showRecoveryView) {
                MizanAnimatedDialog(onDismissRequest = onReturnToKeypadClick) { dismissWithAnimation ->
                    MizanDialogCard {
                        RecoveryPhraseContent(
                            recoveryPhraseInput = recoveryPhraseInput,
                            onRecoveryPhraseChange = {
                                recoveryPhraseInput = it
                                recoveryErrorMessage = null
                            },
                            recoveryHint = recoveryHint,
                            showHintText = showHintText,
                            onToggleHint = { showHintText = !showHintText },
                            onVerifyClick = onVerifyRecoveryPhrase,
                            onReturnToKeypadClick = { dismissWithAnimation() },
                            recoveryErrorMessage = recoveryErrorMessage,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}
