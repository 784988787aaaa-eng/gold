package com.smartledger.aldaftar.ui.screens.license

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartledger.aldaftar.R
import com.smartledger.aldaftar.domain.license.LicenseSnapshot
import com.smartledger.aldaftar.domain.license.LicenseStatus
import com.smartledger.aldaftar.domain.license.RevocationReason
import com.smartledger.aldaftar.presentation.formatters.WesternDigits
import com.smartledger.aldaftar.ui.components.MizanAnimatedDialog
import com.smartledger.aldaftar.ui.components.MizanDialogCard
import com.smartledger.aldaftar.ui.components.RequestFocusAndShowKeyboard
import com.smartledger.aldaftar.ui.theme.CairoFontFamily
import com.smartledger.aldaftar.ui.theme.MizanDialogTokens
import com.smartledger.aldaftar.ui.theme.WhatsAppGreen
import com.smartledger.aldaftar.ui.viewmodel.LicenseViewModel
import kotlinx.coroutines.delay

@Composable
fun LicenseDialog(
    viewModel: LicenseViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.snapshot.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val busy by viewModel.isBusy.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var signedToken by rememberSaveable { mutableStateOf("") }
    val deviceCode = remember { WesternDigits.normalize(viewModel.deviceCode()) }

    val slicFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var tooLarge = false
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > 64 * 1024) {
                    tooLarge = true
                    ""
                } else {
                    String(bytes, Charsets.UTF_8).trim()
                }
            }.orEmpty()
        }.onSuccess { content ->
            when {
                tooLarge -> Toast.makeText(
                    context,
                    context.getString(R.string.license_toast_slic_too_large),
                    Toast.LENGTH_SHORT
                ).show()
                content.isBlank() -> Toast.makeText(
                    context,
                    context.getString(R.string.license_toast_slic_empty),
                    Toast.LENGTH_SHORT
                ).show()
                else -> {
                    val cleaned = viewModel.sanitizeToken(content)
                    signedToken = cleaned
                    viewModel.applyToken(cleaned)
                }
            }
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.license_toast_slic_read_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val title = when {
        state.isLifetime -> stringResource(R.string.license_title_lifetime)
        state.isTrialActive -> stringResource(R.string.license_title_active)
        state.isTrialExpired -> stringResource(R.string.license_title_expired)
        state.status == LicenseStatus.VERIFICATION_REQUIRED -> stringResource(R.string.license_title_verification_required)
        state.status == LicenseStatus.REVOKED -> stringResource(R.string.license_title_revoked)
        else -> stringResource(R.string.license_title_activate)
    }

    MizanAnimatedDialog(
        onDismissRequest = onDismiss
    ) { dismiss ->
        MizanDialogCard(
            maxWidth = 420.dp,
            maxHeight = 690.dp,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                CompactLicenseHeader(
                    title = title,
                    active = state.isPaid,
                    onDismiss = dismiss
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.isPaid) {
                        ActiveLicenseCompactCard(snapshot = state)
                    } else {
                        CompactStateBanner(
                            snapshot = state,
                            isExpired = state.isTrialExpired,
                            isRevoked = state.status == LicenseStatus.REVOKED,
                            isVerification = state.status == LicenseStatus.VERIFICATION_REQUIRED
                        )

                        SignedTokenCompactSection(
                            deviceCode = deviceCode,
                            token = signedToken,
                            busy = busy,
                            onCopyDeviceCode = {
                                clipboard.setText(AnnotatedString(deviceCode))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.license_toast_device_code_copied),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onTokenChange = { raw -> signedToken = raw },
                            onPasteFromClipboard = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isBlank()) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.license_toast_clipboard_empty),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    signedToken = viewModel.sanitizeToken(pasted)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.license_toast_token_pasted),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onImportSlicFile = {
                                slicFileLauncher.launch(arrayOf("*/*", "application/octet-stream", "text/plain"))
                            },
                            onRequestWhatsAppActivation = {
                                openLocalActivationWhatsApp(
                                    context = context,
                                    deviceCode = deviceCode
                                )
                            },
                            onActivate = {
                                val cleaned = viewModel.sanitizeToken(signedToken)
                                signedToken = cleaned
                                viewModel.applyToken(cleaned)
                            }
                        )
                    }

                    AnimatedVisibility(visible = busy) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (!message.isNullOrBlank()) {
                        CompactMessageBanner(
                            message = WesternDigits.normalize(message!!),
                            isError = !state.isPaid
                        )
                    }

                    if (state.isPaid) {
                        Button(
                            onClick = dismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = MizanDialogTokens.buttonShape
                        ) {
                            Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.btn_close),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = CairoFontFamily
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = dismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = MizanDialogTokens.buttonShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        ) {
                            Text(
                                stringResource(R.string.license_continue_later),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = CairoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactLicenseHeader(
    title: String,
    active: Boolean,
    onDismiss: () -> Unit
) {
    val headerBrush = Brush.linearGradient(
        colors = if (active) {
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.06f)
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.05f)
            )
        }
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBrush)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (active) Icons.Default.VerifiedUser else Icons.Default.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CairoFontFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (active) {
                            stringResource(R.string.license_subtitle_active)
                        } else {
                            stringResource(R.string.license_subtitle_inactive)
                        },
                        fontSize = 11.5.sp,
                        fontFamily = CairoFontFamily,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.desc_close),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
}

@Composable
private fun CompactStateBanner(
    snapshot: LicenseSnapshot,
    isExpired: Boolean,
    isRevoked: Boolean,
    isVerification: Boolean
) {
    val isLimitReached = snapshot.trialUsed >= snapshot.trialLimit
    val isAlert = isExpired || isRevoked || isVerification || isLimitReached
    val bgColor = if (isAlert) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    val borderColor = if (isAlert) MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
    else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val textColor = if (isAlert) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onPrimaryContainer

    val remainingCount = (snapshot.trialLimit - snapshot.trialUsed).coerceAtLeast(0)
    val showQuotaProgress = !isAlert && !snapshot.isTrialPlan && snapshot.trialLimit > 0
    val quotaProgress = if (snapshot.trialLimit > 0) {
        (snapshot.trialUsed.toFloat() / snapshot.trialLimit.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val rawDescription = when {
        isLimitReached -> stringResource(R.string.license_banner_limit_reached, snapshot.trialLimit)
        isExpired -> stringResource(R.string.license_banner_legacy_expired)
        snapshot.revocationReason == RevocationReason.CLOCK_ROLLED_BACK ->
            snapshot.revocationMessage ?: stringResource(R.string.license_banner_clock_rolled_back)
        isRevoked ->
            snapshot.revocationMessage ?: stringResource(R.string.license_banner_revoked)
        isVerification -> stringResource(R.string.license_banner_verification_required)
        snapshot.isTrialPlan && snapshot.trialEndsAt != null -> {
            val days = snapshot.calculateRemainingDays() ?: 0
            stringResource(R.string.license_banner_legacy_active_days, days)
        }
        else -> stringResource(R.string.license_banner_free_remaining, remainingCount, snapshot.trialLimit)
    }
    val description = WesternDigits.normalize(rawDescription)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(0.8.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isAlert) Icons.Default.Info else Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = description,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = CairoFontFamily,
                    color = textColor
                )
            }
            if (showQuotaProgress) {
                LinearProgressIndicator(
                    progress = { quotaProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun SignedTokenCompactSection(
    deviceCode: String,
    token: String,
    busy: Boolean,
    onCopyDeviceCode: () -> Unit,
    onTokenChange: (String) -> Unit,
    onPasteFromClipboard: () -> Unit,
    onImportSlicFile: () -> Unit,
    onRequestWhatsAppActivation: () -> Unit,
    onActivate: () -> Unit
) {
    val tokenFocusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CompactDeviceCodeRow(
            deviceCode = deviceCode,
            onCopy = onCopyDeviceCode
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = token,
                    onValueChange = onTokenChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(tokenFocusRequester)
                        .testTag("license_local_token_input"),
                    minLines = 2,
                    maxLines = 4,
                    enabled = !busy,
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    label = { Text(stringResource(R.string.license_local_token_label), fontSize = 11.5.sp, fontFamily = CairoFontFamily) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.license_local_token_placeholder),
                            fontSize = 11.sp,
                            fontFamily = CairoFontFamily,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (token.isNotEmpty()) {
                            IconButton(
                                onClick = { onTokenChange("") },
                                enabled = !busy
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.backup_search_clear),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onPasteFromClipboard,
                                enabled = !busy
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentPaste,
                                    contentDescription = stringResource(R.string.license_paste_from_clipboard),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.03f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (token.isNotBlank()) onActivate()
                    })
                )

                RequestFocusAndShowKeyboard(focusRequester = tokenFocusRequester, enabled = !busy, autoShow = true)

                Text(
                    text = stringResource(R.string.license_token_hint_whatsapp),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = CairoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPasteFromClipboard,
                        enabled = !busy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("license_paste_btn"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.ContentPaste, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.license_paste_from_clipboard),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = CairoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onImportSlicFile,
                        enabled = !busy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("license_import_slic_btn"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.UploadFile, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.license_import_slic_btn),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = CairoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onActivate,
                    enabled = !busy && token.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("license_activate_local_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.license_activate_token_btn),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CairoFontFamily
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.license_whatsapp_request_hint),
                    fontSize = 11.5.sp,
                    lineHeight = 16.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = CairoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onRequestWhatsAppActivation,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("license_whatsapp_local_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, null, Modifier.size(18.dp), tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.license_whatsapp_local_request),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CairoFontFamily,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactDeviceCodeRow(
    deviceCode: String,
    onCopy: () -> Unit
) {
    var justCopied by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1800)
            justCopied = false
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                justCopied = true
                onCopy()
            },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
        border = BorderStroke(
            0.8.dp,
            if (justCopied) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PhoneAndroid,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.license_device_code_label),
                    fontSize = 10.5.sp,
                    fontFamily = CairoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = WesternDigits.normalize(deviceCode),
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    justCopied = true
                    onCopy()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("license_copy_device_code_btn")
            ) {
                Icon(
                    imageVector = if (justCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.license_copy_desc),
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ActiveLicenseCompactCard(snapshot: LicenseSnapshot) {
    val isLifetime = snapshot.isLifetime
    val isTrial = snapshot.isTrialPlan

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Verified,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = if (isLifetime) {
                            stringResource(R.string.license_status_lifetime_active)
                        } else {
                            stringResource(R.string.license_status_legacy_active)
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CairoFontFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isTrial) {
                        val remaining = snapshot.calculateRemainingDays() ?: snapshot.remainingDays ?: 0
                        Text(
                            text = WesternDigits.normalize(stringResource(R.string.license_remaining_days, remaining)),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = CairoFontFamily,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            if (!snapshot.deviceCode.isNullOrBlank()) {
                Text(
                    text = WesternDigits.normalize(snapshot.deviceCode),
                    style = LocalTextStyle.current.copy(
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        textDirection = TextDirection.Ltr
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = stringResource(R.string.license_active_protection_note),
                fontSize = 10.5.sp,
                fontFamily = CairoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactMessageBanner(
    message: String,
    isError: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
        else MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
        border = BorderStroke(
            0.8.dp,
            if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Text(
                text = WesternDigits.normalize(message),
                fontSize = 11.5.sp,
                fontFamily = CairoFontFamily,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

private fun openLocalActivationWhatsApp(
    context: Context,
    deviceCode: String
) {
    val msg = WesternDigits.normalize(
        context.getString(R.string.license_whatsapp_local_msg, deviceCode)
    )
    launchWhatsApp(context, msg)
}

private fun launchWhatsApp(context: Context, message: String) {
    val supportWhatsApp = context.getString(R.string.support_whatsapp_number)
    val uri = Uri.parse("https://api.whatsapp.com/send?phone=$supportWhatsApp&text=${Uri.encode(message)}")
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.license_whatsapp_unavailable),
                Toast.LENGTH_SHORT
            ).show()
        }
}
