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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartledger.activator.R
import com.smartledger.activator.core.LicenseProtocol
import com.smartledger.activator.core.WesternDigits
import com.smartledger.activator.data.security.SigningKeyMeta
import com.smartledger.activator.ui.components.DeliveryUtils
import com.smartledger.activator.ui.components.PassphraseDialog

@Composable
fun KeysScreen(
    keys: List<SigningKeyMeta>,
    biometricEnabled: Boolean,
    isBusy: Boolean,
    onGenerateKey: (kid: String) -> Unit,
    onImportPem: (kid: String, pem: String) -> Unit,
    onSetActiveKey: (kid: String) -> Unit,
    onArchiveKey: (kid: String) -> Unit,
    onExportKeyring: ((String) -> Unit) -> Unit,
    onExportEncryptedKey: (kid: String, passphrase: String, onReady: (String) -> Unit) -> Unit,
    onImportEncryptedKey: (envelopeJson: String, passphrase: String) -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onChangePinClick: () -> Unit,
    onLockNowClick: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    var showGenerateDialog by remember { mutableStateOf(false) }
    var showImportPemDialog by remember { mutableStateOf(false) }
    var exportKeyKid by remember { mutableStateOf<String?>(null) }
    var pendingSlkeyContent by remember { mutableStateOf<String?>(null) }
    var pendingImportSlkey by remember { mutableStateOf<String?>(null) }
    var importedPemDraft by remember { mutableStateOf("") }

    val saveSlkeyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingSlkeyContent
        pendingSlkeyContent = null
        if (uri != null && content != null) {
            if (!DeliveryUtils.writeUriText(context, uri, content)) {
                onError(context.getString(R.string.toast_file_error))
            }
        }
    }

    val openSlkeyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = DeliveryUtils.readUriText(context, uri, maxBytes = 256 * 1024)
        if (text.isNullOrBlank()) {
            onError(context.getString(R.string.toast_file_error))
        } else {
            pendingImportSlkey = text
        }
    }

    val openPemLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = DeliveryUtils.readUriText(context, uri, maxBytes = 64 * 1024)
        if (text.isNullOrBlank()) {
            onError(context.getString(R.string.toast_file_error))
        } else {
            importedPemDraft = text
            showImportPemDialog = true
        }
    }

    val suggestedNextKid = remember(keys) {
        val maxNum = keys.mapNotNull {
            Regex("^LOCAL(\\d+)$").find(it.kid)?.groupValues?.get(1)?.toIntOrNull()
        }.maxOrNull() ?: 1
        "LOCAL${maxOf(2, maxNum + 1)}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.keys_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.keys_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
        ) {
            Text(
                text = stringResource(R.string.keys_warning_banner),
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Button(
            onClick = { showGenerateDialog = true },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.keys_generate_btn))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { openPemLauncher.launch(arrayOf("*/*", "text/plain", "application/x-pem-file")) },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Icon(Icons.Default.UploadFile, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.keys_import_pem_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { openSlkeyLauncher.launch(arrayOf("*/*", "application/json", "application/octet-stream")) },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Icon(Icons.Default.EnhancedEncryption, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.keys_import_encrypted_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (keys.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onExportKeyring { pem ->
                            DeliveryUtils.copyText(context, "public_keyring", pem)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.keys_export_keyring_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        onExportKeyring { pem ->
                            DeliveryUtils.shareExportFile(
                                context = context,
                                fileName = "license_local_ec_public.pem",
                                content = pem,
                                mimeType = "text/plain"
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.keys_share_keyring_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (keys.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Text(
                    stringResource(R.string.keys_empty),
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            keys.forEach { keyMeta ->
                KeyCard(
                    meta = keyMeta,
                    onCopyPublic = { DeliveryUtils.copyText(context, keyMeta.kid, keyMeta.keyringSnippet) },
                    onSharePublic = {
                        DeliveryUtils.shareExportFile(
                            context = context,
                            fileName = "license_local_ec_public.pem",
                            content = keyMeta.keyringSnippet,
                            mimeType = "text/plain"
                        )
                    },
                    onBackupPrivate = { exportKeyKid = keyMeta.kid },
                    onSetActive = { onSetActiveKey(keyMeta.kid) },
                    onArchive = { onArchiveKey(keyMeta.kid) }
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 4.dp))

        Text(stringResource(R.string.keys_security_section), style = MaterialTheme.typography.titleLarge)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.keys_biometric_toggle),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = biometricEnabled, onCheckedChange = onBiometricToggle)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onChangePinClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Password, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keys_change_pin))
                    }
                    OutlinedButton(
                        onClick = onLockNowClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keys_lock_now))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showGenerateDialog) {
        KidInputDialog(
            title = stringResource(R.string.keys_kid_dialog_title),
            initialKid = suggestedNextKid,
            pemDraft = null,
            onDismiss = { showGenerateDialog = false },
            onConfirm = { kid, _ ->
                showGenerateDialog = false
                onGenerateKey(kid)
            }
        )
    }

    if (showImportPemDialog) {
        KidInputDialog(
            title = stringResource(R.string.keys_import_pem_title),
            initialKid = suggestedNextKid,
            pemDraft = importedPemDraft,
            onDismiss = { showImportPemDialog = false; importedPemDraft = "" },
            onConfirm = { kid, pem ->
                showImportPemDialog = false
                importedPemDraft = ""
                onImportPem(kid, pem)
            }
        )
    }

    exportKeyKid?.let { kid ->
        PassphraseDialog(
            title = stringResource(R.string.keys_passphrase_export_title),
            requireConfirmation = true,
            onDismiss = { exportKeyKid = null },
            onConfirm = { pass ->
                exportKeyKid = null
                onExportEncryptedKey(kid, pass) { envelope ->
                    pendingSlkeyContent = envelope
                    saveSlkeyLauncher.launch("${kid}_backup.slkey")
                }
            }
        )
    }

    pendingImportSlkey?.let { env ->
        PassphraseDialog(
            title = stringResource(R.string.keys_passphrase_import_title),
            requireConfirmation = false,
            onDismiss = { pendingImportSlkey = null },
            onConfirm = { pass ->
                pendingImportSlkey = null
                onImportEncryptedKey(env, pass)
            }
        )
    }
}

@Composable
private fun KeyCard(
    meta: SigningKeyMeta,
    onCopyPublic: () -> Unit,
    onSharePublic: () -> Unit,
    onBackupPrivate: () -> Unit,
    onSetActive: () -> Unit,
    onArchive: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (meta.isActive) 1.5.dp else 0.8.dp,
            color = if (meta.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Key, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        meta.kid,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                if (meta.isActive || meta.isArchived) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (meta.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (meta.isActive) stringResource(R.string.keys_active_badge) else stringResource(R.string.keys_archived_badge),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (meta.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = WesternDigits.normalize(stringResource(R.string.keys_fingerprint, meta.fingerprint)),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onCopyPublic,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Text(stringResource(R.string.keys_copy_public), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onSharePublic,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Text(stringResource(R.string.keys_share_public), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onBackupPrivate,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Text(stringResource(R.string.keys_backup_private), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (!meta.isActive) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onSetActive, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text(stringResource(R.string.keys_set_active))
                    }
                    if (!meta.isArchived) {
                        TextButton(onClick = onArchive, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Default.Archive, null, Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KidInputDialog(
    title: String,
    initialKid: String,
    pemDraft: String?,
    onDismiss: () -> Unit,
    onConfirm: (kid: String, pem: String) -> Unit
) {
    var kid by remember { mutableStateOf(initialKid) }
    var pem by remember { mutableStateOf(pemDraft.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = kid,
                    onValueChange = { kid = it.uppercase(); err = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.keys_kid_input_label)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(12.dp)
                )
                if (pemDraft != null) {
                    OutlinedTextField(
                        value = pem,
                        onValueChange = { pem = it; err = null },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 5,
                        label = { Text("PKCS#8 PEM") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                if (!err.isNullOrBlank()) {
                    Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val valid = runCatching { LicenseProtocol.validateKid(kid) }
                        .onFailure { err = it.message }
                        .getOrNull()
                    if (valid != null) onConfirm(valid, pem)
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.btn_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
