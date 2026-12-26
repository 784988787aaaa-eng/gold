package com.smartledger.activator.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.smartledger.activator.R
import com.smartledger.activator.core.WesternDigits
import com.smartledger.activator.ui.theme.GoldAccentLight
import com.smartledger.activator.ui.theme.LockGradientBottom
import com.smartledger.activator.ui.theme.LockGradientTop
import kotlinx.coroutines.delay

@Composable
fun LockScreen(
    isPinConfigured: Boolean,
    biometricEnabled: Boolean,
    onSetupPin: (String) -> Result<Unit>,
    onVerifyPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
    remainingLockoutSeconds: () -> Long,
    isChangePinMode: Boolean = false,
    onCancelChangePin: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = context as? FragmentActivity

    var pin by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var lockoutSec by remember { mutableLongStateOf(remainingLockoutSeconds()) }

    val canUseBiometric = remember(activity, biometricEnabled, isPinConfigured, isChangePinMode) {
        if (!isPinConfigured || isChangePinMode || !biometricEnabled || activity == null) return@remember false
        val bm = BiometricManager.from(activity)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun launchBiometric() {
        val act = activity ?: return
        val executor = ContextCompat.getMainExecutor(act)
        val prompt = BiometricPrompt(
            act,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onBiometricSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(act.getString(R.string.lock_biometric_title))
            .setSubtitle(act.getString(R.string.lock_biometric_subtitle))
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric && lockoutSec == 0L) {
            delay(250)
            launchBiometric()
        }
    }

    LaunchedEffect(lockoutSec) {
        if (lockoutSec > 0L) {
            delay(1000)
            lockoutSec = remainingLockoutSeconds()
        }
    }

    val isSettingUp = !isPinConfigured || isChangePinMode
    val title = when {
        isSettingUp && firstSetupPin != null -> stringResource(R.string.lock_setup_confirm_title)
        isSettingUp -> stringResource(R.string.lock_setup_title)
        else -> stringResource(R.string.lock_enter_title)
    }
    val subtitle = when {
        isSettingUp && firstSetupPin != null -> stringResource(R.string.lock_setup_confirm_subtitle)
        isSettingUp -> stringResource(R.string.lock_setup_subtitle)
        else -> stringResource(R.string.lock_enter_subtitle)
    }

    fun submit() {
        errorMsg = null
        if (pin.length < 4) {
            errorMsg = context.getString(R.string.lock_pin_too_short)
            return
        }
        if (isSettingUp) {
            if (firstSetupPin == null) {
                firstSetupPin = pin
                pin = ""
            } else if (firstSetupPin != pin) {
                errorMsg = context.getString(R.string.lock_pin_mismatch)
                firstSetupPin = null
                pin = ""
            } else {
                onSetupPin(pin).onFailure { err ->
                    errorMsg = err.message
                }
            }
        } else {
            val left = remainingLockoutSeconds()
            if (left > 0L) {
                lockoutSec = left
                errorMsg = WesternDigits.normalize(context.getString(R.string.lock_lockout_msg, left))
                return
            }
            if (!onVerifyPin(pin)) {
                pin = ""
                val newLeft = remainingLockoutSeconds()
                lockoutSec = newLeft
                errorMsg = if (newLeft > 0L) {
                    WesternDigits.normalize(context.getString(R.string.lock_lockout_msg, newLeft))
                } else {
                    context.getString(R.string.lock_pin_wrong)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(LockGradientTop, LockGradientBottom)))
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = GoldAccentLight.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldAccentLight.copy(alpha = 0.55f)),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSettingUp) Icons.Default.Shield else Icons.Default.Lock,
                            contentDescription = null,
                            tint = GoldAccentLight,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val dotsCount = maxOf(4, pin.length)
                    for (i in 0 until dotsCount.coerceAtMost(8)) {
                        val filled = i < pin.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) GoldAccentLight else Color.White.copy(alpha = 0.25f)
                                )
                        )
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        color = Color(0xFFFF9E94),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                } else if (lockoutSec > 0L) {
                    Text(
                        text = WesternDigits.normalize(stringResource(R.string.lock_lockout_msg, lockoutSec)),
                        color = Color(0xFFFF9E94),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        row.forEach { digit ->
                            KeypadButton(
                                label = digit,
                                enabled = lockoutSec == 0L && pin.length < 8,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    errorMsg = null
                                    pin += digit
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(enabled = pin.isNotEmpty()) {
                                pin = pin.dropLast(1)
                            },
                        color = Color.White.copy(alpha = 0.08f),
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = if (pin.isNotEmpty()) 0.95f else 0.35f)
                            )
                        }
                    }
                    KeypadButton(
                        label = "0",
                        enabled = lockoutSec == 0L && pin.length < 8,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            errorMsg = null
                            pin += "0"
                        }
                    )
                    Surface(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(enabled = lockoutSec == 0L && pin.length >= 4) { submit() },
                        color = if (pin.length >= 4 && lockoutSec == 0L) GoldAccentLight else Color.White.copy(alpha = 0.12f),
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = if (pin.length >= 4 && lockoutSec == 0L) Color(0xFF0A2E29) else Color.White.copy(alpha = 0.4f)
                            )
                        }
                    }
                }

                if (canUseBiometric) {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { launchBiometric() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f))
                    ) {
                        Icon(Icons.Default.Fingerprint, null, tint = GoldAccentLight)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.lock_biometric_btn), color = Color.White)
                    }
                }

                if (isChangePinMode) {
                    OutlinedButton(
                        onClick = onCancelChangePin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                    ) {
                        Text(stringResource(R.string.btn_cancel), color = Color.White)
                    }
                }

                Text(
                    text = stringResource(R.string.lock_offline_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.58f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        color = Color.White.copy(alpha = 0.11f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
        shape = CircleShape
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = WesternDigits.normalize(label),
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.45f)
            )
        }
    }
}
