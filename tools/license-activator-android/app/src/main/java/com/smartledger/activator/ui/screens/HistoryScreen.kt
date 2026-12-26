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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartledger.activator.R
import com.smartledger.activator.core.WesternDigits
import com.smartledger.activator.data.local.IssuedLicenseEntity
import com.smartledger.activator.ui.components.DeliveryUtils
import com.smartledger.activator.ui.components.PassphraseDialog
import com.smartledger.activator.ui.components.QrCodeDialog
import com.smartledger.activator.ui.theme.WhatsAppGreen

@Composable
fun HistoryScreen(
    records: List<IssuedLicenseEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onDelete: (String) -> Unit,
    onExportRegistry: (passphrase: String, onReady: (Int, String) -> Unit) -> Unit,
    onImportRegistry: (envelopeJson: String, passphrase: String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    var qrRecord by remember { mutableStateOf<IssuedLicenseEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<IssuedLicenseEntity?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingImportEnvelope by remember { mutableStateOf<String?>(null) }
    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingExportContent
        pendingExportContent = null
        if (uri != null && content != null) {
            if (!DeliveryUtils.writeUriText(context, uri, content)) {
                onError(context.getString(R.string.toast_file_error))
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = DeliveryUtils.readUriText(context, uri, maxBytes = 10 * 1024 * 1024)
        if (text.isNullOrBlank()) {
            onError(context.getString(R.string.toast_file_error))
        } else {
            pendingImportEnvelope = text
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineMedium)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = WesternDigits.normalize(stringResource(R.string.history_count, records.size)),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, null)
                    }
                }
            },
            placeholder = {
                Text(
                    stringResource(R.string.history_search_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            shape = RoundedCornerShape(14.dp)
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showExportDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.FileUpload, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.history_export_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { openBackupLauncher.launch(arrayOf("*/*", "application/json", "application/octet-stream")) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.FileDownload, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.history_import_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (records.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Text(
                    text = if (searchQuery.isBlank()) stringResource(R.string.history_empty) else stringResource(R.string.history_search_empty),
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(records, key = { it.licenseId }) { item ->
                    HistoryItemCard(
                        item = item,
                        onCopy = { DeliveryUtils.copyText(context, item.licenseId, item.token) },
                        onWhatsApp = {
                            DeliveryUtils.sendWhatsApp(context, item.token, item.deviceCode, item.customerName, item.phone)
                        },
                        onShareSlic = {
                            DeliveryUtils.shareExportFile(context, "${item.deviceCode}.slic", item.token, "text/plain")
                        },
                        onShowQr = { qrRecord = item },
                        onDelete = { deleteCandidate = item }
                    )
                }
            }
        }
    }

    qrRecord?.let { rec ->
        QrCodeDialog(token = rec.token, deviceCode = rec.deviceCode, licenseId = rec.licenseId, onDismiss = { qrRecord = null })
    }

    deleteCandidate?.let { rec ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(rec.licenseId)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.history_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }, modifier = Modifier.height(48.dp)) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showExportDialog) {
        PassphraseDialog(
            title = stringResource(R.string.keys_passphrase_export_title),
            requireConfirmation = true,
            onDismiss = { showExportDialog = false },
            onConfirm = { pass ->
                showExportDialog = false
                onExportRegistry(pass) { _, envelope ->
                    pendingExportContent = envelope
                    saveBackupLauncher.launch("smartledger_registry_${System.currentTimeMillis() / 1000}.slreg")
                }
            }
        )
    }

    pendingImportEnvelope?.let { env ->
        PassphraseDialog(
            title = stringResource(R.string.keys_passphrase_import_title),
            requireConfirmation = false,
            onDismiss = { pendingImportEnvelope = null },
            onConfirm = { pass ->
                pendingImportEnvelope = null
                onImportRegistry(env, pass)
            }
        )
    }
}

@Composable
private fun HistoryItemCard(
    item: IssuedLicenseEntity,
    onCopy: () -> Unit,
    onWhatsApp: () -> Unit,
    onShareSlic: () -> Unit,
    onShowQr: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.customerName.ifBlank { stringResource(R.string.history_unnamed_customer) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = item.kid,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = WesternDigits.normalize(item.deviceCode),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    textDirection = TextDirection.Ltr
                ),
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = WesternDigits.formatDateTime(item.issuedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = WesternDigits.normalize(item.licenseId),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (item.phone.isNotBlank() || item.receiptRef.isNotBlank()) {
                val meta = listOfNotNull(
                    item.phone.takeIf { it.isNotBlank() },
                    item.receiptRef.takeIf { it.isNotBlank() }?.let { stringResource(R.string.history_ref_prefix, it) }
                ).joinToString(" • ")
                Text(
                    text = WesternDigits.normalize(meta),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.notes.isNotBlank()) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentCopy, stringResource(R.string.issue_action_copy), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onWhatsApp, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.issue_action_whatsapp), tint = WhatsAppGreen)
                }
                IconButton(onClick = onShareSlic, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Share, stringResource(R.string.issue_action_slic), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onShowQr, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.QrCode2, stringResource(R.string.issue_action_qr), tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, stringResource(R.string.history_delete), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
