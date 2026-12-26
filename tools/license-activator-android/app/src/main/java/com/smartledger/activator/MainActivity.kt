package com.smartledger.activator

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartledger.activator.ui.screens.HistoryScreen
import com.smartledger.activator.ui.screens.IssueScreen
import com.smartledger.activator.ui.screens.KeysScreen
import com.smartledger.activator.ui.screens.LockScreen
import com.smartledger.activator.ui.screens.VerifyScreen
import com.smartledger.activator.ui.theme.ActivatorTheme
import com.smartledger.activator.ui.viewmodel.ActivatorViewModel

class MainActivity : FragmentActivity() {
    private val viewModel: ActivatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Strict protection against screenshots, screen recording, and recents thumbnail leakage.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        setContent {
            ActivatorTheme {
                ActivatorRoot(viewModel = viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Re-lock whenever the app leaves the foreground (skipping transient configuration changes).
        if (!isChangingConfigurations) {
            viewModel.lockApp()
        }
    }
}

private data class NavTab(val labelRes: Int, val icon: ImageVector)

@Composable
private fun ActivatorRoot(viewModel: ActivatorViewModel) {
    val isPinConfigured by viewModel.isPinConfigured.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val biometricEnabled by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val lastIssued by viewModel.lastIssued.collectAsStateWithLifecycle()
    val verifyResult by viewModel.verifyResult.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var changingPin by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg.first,
            duration = SnackbarDuration.Short
        )
        viewModel.clearStatus()
    }

    if (!isPinConfigured || isLocked || changingPin) {
        LockScreen(
            isPinConfigured = isPinConfigured,
            biometricEnabled = biometricEnabled,
            onSetupPin = { pin ->
                if (changingPin) {
                    viewModel.changePin(pin).also { if (it.isSuccess) changingPin = false }
                } else {
                    viewModel.setupPin(pin)
                }
            },
            onVerifyPin = viewModel::verifyPin,
            onBiometricSuccess = viewModel::unlockWithBiometric,
            remainingLockoutSeconds = viewModel::remainingLockoutSeconds,
            isChangePinMode = changingPin,
            onCancelChangePin = { changingPin = false }
        )
        return
    }

    val tabs = listOf(
        NavTab(R.string.nav_issue, Icons.Default.VpnKey),
        NavTab(R.string.nav_history, Icons.Default.History),
        NavTab(R.string.nav_verify, Icons.Default.VerifiedUser),
        NavTab(R.string.nav_keys, Icons.Default.Key)
    )
    val activeKey = keys.firstOrNull { it.isActive } ?: keys.firstOrNull { !it.isArchived }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                val isErr = statusMessage?.second == true
                Snackbar(
                    snackbarData = data,
                    containerColor = if (isErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = if (isErr) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> IssueScreen(
                    activeKey = activeKey,
                    lastIssued = lastIssued,
                    isBusy = isBusy,
                    onGoToKeys = { selectedTab = 3 },
                    onIssue = { dev, name, phone, ref, notes ->
                        viewModel.issueFullLicense(dev, name, phone, ref, notes)
                    },
                    onClearLastIssued = viewModel::clearLastIssued
                )
                1 -> HistoryScreen(
                    records = history,
                    searchQuery = searchQuery,
                    onSearchChange = viewModel::updateSearchQuery,
                    onDelete = viewModel::deleteLicenseRecord,
                    onExportRegistry = viewModel::exportEncryptedRegistry,
                    onImportRegistry = viewModel::importEncryptedRegistry,
                    onError = { viewModel.emitStatus(it, true) }
                )
                2 -> VerifyScreen(
                    result = verifyResult,
                    isBusy = isBusy,
                    onVerify = viewModel::verifyToken,
                    onError = { viewModel.emitStatus(it, true) }
                )
                3 -> KeysScreen(
                    keys = keys,
                    biometricEnabled = biometricEnabled,
                    isBusy = isBusy,
                    onGenerateKey = viewModel::generateKey,
                    onImportPem = viewModel::importPrivateKeyPem,
                    onSetActiveKey = viewModel::setActiveKey,
                    onArchiveKey = viewModel::archiveKey,
                    onExportKeyring = viewModel::exportPublicKeyringPem,
                    onExportEncryptedKey = viewModel::exportEncryptedKeyBackup,
                    onImportEncryptedKey = viewModel::importEncryptedKeyBackup,
                    onBiometricToggle = viewModel::setBiometricEnabled,
                    onChangePinClick = { changingPin = true },
                    onLockNowClick = viewModel::lockApp,
                    onError = { viewModel.emitStatus(it, true) }
                )
            }
        }
    }
}
