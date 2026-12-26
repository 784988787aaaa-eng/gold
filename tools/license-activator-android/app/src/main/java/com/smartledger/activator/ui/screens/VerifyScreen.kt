package com.smartledger.activator.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.smartledger.activator.R
import com.smartledger.activator.core.DeviceCodeValidator
import com.smartledger.activator.core.LicenseProtocol
import com.smartledger.activator.core.WesternDigits
import com.smartledger.activator.ui.components.DeliveryUtils
import com.smartledger.activator.ui.theme.ErrorContainerLight
import com.smartledger.activator.ui.theme.ErrorRed
import com.smartledger.activator.ui.theme.SuccessContainerLight
import com.smartledger.activator.ui.theme.SuccessGreen

@Composable
fun VerifyScreen(
    result: LicenseProtocol.VerificationResult?,
    isBusy: Boolean,
    onVerify: (token: String, expectedDevice: String, externalPublicKeyPem: String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var expectedDevice by rememberSaveable { mutableStateOf("") }
    var externalPubPem by rememberSaveable { mutableStateOf("") }

    val slicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = DeliveryUtils.readUriText(context, uri, maxBytes = 64 * 1024)
        if (text.isNullOrBlank()) {
            onError(context.getString(R.string.toast_file_error))
        } else {
            tokenInput = text.trim()
            onVerify(tokenInput, expectedDevice, externalPubPem)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.verify_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.verify_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    label = { Text(stringResource(R.string.verify_token_label)) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val pasted = DeliveryUtils.readClipboard(context)
                            if (pasted.isNotBlank()) tokenInput = pasted
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.issue_paste))
                    }
                    OutlinedButton(
                        onClick = { slicPicker.launch(arrayOf("*/*", "text/plain", "application/octet-stream")) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.UploadFile, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.verify_import_slic))
                    }
                }

                OutlinedTextField(
                    value = expectedDevice,
                    onValueChange = { expectedDevice = DeviceCodeValidator.normalize(WesternDigits.normalize(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.verify_expected_device_label)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = externalPubPem,
                    onValueChange = { externalPubPem = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    label = { Text(stringResource(R.string.verify_external_key_label)) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = { onVerify(tokenInput, expectedDevice, externalPubPem) },
                    enabled = tokenInput.isNotBlank() && !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.verify_btn))
                }
            }
        }

        if (result != null) {
            val bg = if (result.valid) SuccessContainerLight else ErrorContainerLight
            val accent = if (result.valid) SuccessGreen else ErrorRed
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = bg),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (result.valid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = accent
                        )
                        Text(
                            text = if (result.valid) stringResource(R.string.verify_valid_title) else stringResource(R.string.verify_invalid_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = accent
                        )
                    }
                    if (!result.errorMessage.isNullOrBlank()) {
                        Text(result.errorMessage, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF4A1313))
                    }
                    val details = listOfNotNull(
                        result.licenseId?.let { "معرّف الترخيص: $it" },
                        result.deviceCode?.let { "رمز الجهاز: $it" },
                        result.kid?.let { "معرّف المفتاح: $it" },
                        result.plan?.let { "نوع الباقة: ${if (it == "LIFETIME") "النسخة الكاملة (مدى الحياة)" else it}" },
                        result.issuedAt?.let { "تاريخ الإصدار: ${WesternDigits.formatDateTime(it)}" },
                        result.product?.let { "المنتج: $it" }
                    )
                    details.forEach { line ->
                        Text(
                            text = WesternDigits.normalize(line),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFF1A2824)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
