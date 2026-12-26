package com.smartledger.aldaftar.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartledger.aldaftar.data.local.entities.BusinessProfile
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.domain.model.TransactionType
import com.smartledger.aldaftar.ui.screens.habayeb.HabayebDialogHost
import com.smartledger.aldaftar.ui.screens.habayeb.HabayebDialogState
import com.smartledger.aldaftar.ui.screens.habayeb.HabayebFabHost
import com.smartledger.aldaftar.ui.screens.habayeb.components.CustomerHistoryOverlay
import com.smartledger.aldaftar.ui.screens.habayeb.components.CustomerMultiSelectFloatingBar
import com.smartledger.aldaftar.ui.screens.habayeb.components.HabayebFilterToolbar
import com.smartledger.aldaftar.ui.screens.habayeb.components.HabayebFinanceHeader
import com.smartledger.aldaftar.ui.screens.habayeb.components.HabayebListSection
import com.smartledger.aldaftar.ui.state.CustomerUiState
import com.smartledger.aldaftar.ui.viewmodel.HabayebFinanceViewModel
import com.smartledger.aldaftar.ui.viewmodel.HabayebUiEvent
import com.smartledger.aldaftar.ui.viewmodel.SecurityViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HabayebScreen(
    viewModel: HabayebFinanceViewModel,
    securityViewModel: SecurityViewModel,
    businessProfile: BusinessProfile,
    onMenuClick: () -> Unit,
    onClose: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
    isDrawerOpen: Boolean = false,
    onHeaderDoubleClick: () -> Unit = {},
    isFloatingSearchActive: Boolean = false,
    onFloatingSearchActiveChanged: (Boolean) -> Unit = {},
    isSearchActive: Boolean = false,
    onSearchActiveChanged: (Boolean) -> Unit = {},
    isHistoryOverlayActive: Boolean = false,
    onHistoryOverlayActiveChanged: (Boolean) -> Unit = {},
    isHistorySearchActive: Boolean = false,
    onHistorySearchActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current

    val activeThemeColor = MaterialTheme.colorScheme.primary
    val activeSubColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceBackgroundColor = MaterialTheme.colorScheme.background

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val isPrivacyMode by securityViewModel.isPrivacyModeEnabled.collectAsStateWithLifecycle()
    val currencySymbol = settingsState.currencySymbol

    val selectedCustomerIds = remember { mutableStateListOf<String>() }
    var isMultiSelectActive by remember { mutableStateOf(false) }
    var isHistoryTxMultiSelectActive by remember { mutableStateOf(false) }

    LaunchedEffect(selectedCustomerIds.toList()) {
        viewModel.updateSelectedCustomerIds(selectedCustomerIds.toList())
    }

    var activeDialogState by remember { mutableStateOf<HabayebDialogState>(HabayebDialogState.None) }
    var activeCustomerForHistory by remember { mutableStateOf<HabayebCustomer?>(null) }
    var stableCustomer by remember { mutableStateOf<HabayebCustomer?>(null) }

    LaunchedEffect(activeCustomerForHistory) {
        if (activeCustomerForHistory != null) {
            stableCustomer = activeCustomerForHistory
            viewModel.updateSearchQuery("")
            onSearchActiveChanged(false)
            focusManager.clearFocus()
        } else {
            isHistoryTxMultiSelectActive = false
            onHistorySearchActiveChanged(false)
        }
        onHistoryOverlayActiveChanged(activeCustomerForHistory != null)
    }

    // Auto Communication Lifecycle & Intent Launching
    val pendingComm by viewModel.pendingCommunicationRequest.collectAsStateWithLifecycle()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.onActivityResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(pendingComm) {
        val request = pendingComm ?: return@LaunchedEffect
        if (!request.isLaunched) {
            viewModel.markCommunicationChannelLaunched()
            when (val channel = request.currentChannel) {
                is com.smartledger.aldaftar.domain.communication.CommunicationChannelType.WhatsApp -> {
                    com.smartledger.aldaftar.domain.communication.CommunicationIntentLauncher.openWhatsApp(
                        context = context,
                        phone = request.customerPhone,
                        message = channel.message
                    )
                }
                is com.smartledger.aldaftar.domain.communication.CommunicationChannelType.SMS -> {
                    com.smartledger.aldaftar.domain.communication.CommunicationIntentLauncher.openSms(
                        context = context,
                        phone = request.customerPhone,
                        message = channel.message
                    )
                }
            }
        }
    }


    val listState = remember(uiState.selectedCategory, uiState.selectedFilterTab, uiState.financialSortMode, uiState.historicalSortMode) {
        LazyListState(0, 0)
    }
    var highlightedCustomerId by remember { mutableStateOf<String?>(null) }
    var pendingTargetAccountId by remember { mutableStateOf<String?>(null) }
    var pendingTargetToken by remember { mutableStateOf(0L) }

    val coroutineScope = rememberCoroutineScope()

    val jumpToAccount: (String) -> Unit = remember(coroutineScope, listState) {
        { accountId ->
            highlightedCustomerId = accountId
            pendingTargetAccountId = accountId
            pendingTargetToken = System.currentTimeMillis()
            if (isSearchActive) {
                viewModel.updateSearchQuery("")
                onSearchActiveChanged(false)
            }
            coroutineScope.launch {
                listState.scrollToItem(0, 0)
            }
        }
    }

    LaunchedEffect(highlightedCustomerId) {
        if (highlightedCustomerId != null) {
            delay(1800)
            highlightedCustomerId = null
        }
    }

    LaunchedEffect(uiState.searchQuery) {
        if (uiState.searchQuery.isNotEmpty() && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.scrollToItem(0, 0)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEventFlow.collect { event ->
            when (event) {
                is HabayebUiEvent.ScrollToAccount -> jumpToAccount(event.accountId)
                is HabayebUiEvent.ResetScrollToTop -> listState.scrollToItem(0, 0)
            }
        }
    }

    LaunchedEffect(uiState.filteredCustomers, pendingTargetToken) {
        val targetId = pendingTargetAccountId
        if (targetId != null) {
            val targetIdx = uiState.filteredCustomers.indexOfFirst { it.id == targetId }
            if (targetIdx >= 0) {
                listState.scrollToItem(targetIdx, 0)
            }
        }
    }

    LaunchedEffect(pendingTargetToken) {
        if (pendingTargetToken > 0L) {
            delay(2000)
            pendingTargetAccountId = null
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = !isDrawerOpen) {
        if (activeDialogState !is HabayebDialogState.None) {
            activeDialogState = HabayebDialogState.None
        } else if (isMultiSelectActive) {
            selectedCustomerIds.clear()
            isMultiSelectActive = false
        } else if (isSearchActive) {
            viewModel.updateSearchQuery("")
            onSearchActiveChanged(false)
        } else if (activeCustomerForHistory != null) {
            activeCustomerForHistory = null
        } else if (uiState.selectedCategory != null) {
            viewModel.updateSelectedCategoryFilter(null)
        } else if (uiState.selectedFilterTab != 0) {
            viewModel.updateSelectedFilterTab(0)
        } else {
            onClose()
        }
    }

    val onCustomerClickRemembered: (CustomerUiState) -> Unit = remember(isMultiSelectActive) {
        { customer: CustomerUiState ->
            if (isMultiSelectActive) {
                if (selectedCustomerIds.contains(customer.id)) {
                    selectedCustomerIds.remove(customer.id)
                    if (selectedCustomerIds.isEmpty()) isMultiSelectActive = false
                } else {
                    selectedCustomerIds.add(customer.id)
                }
            } else {
                activeCustomerForHistory = customer.originalCustomer
            }
            Unit
        }
    }

    val onCustomerLongClickRemembered = remember(isMultiSelectActive, uiState.filteredCustomers) {
        { customerId: String ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (isMultiSelectActive) {
                if (!selectedCustomerIds.contains(customerId)) selectedCustomerIds.add(customerId)
            } else {
                val cust = uiState.filteredCustomers.find { it.id == customerId }
                if (cust != null) activeDialogState = HabayebDialogState.ContextMenu(cust)
            }
        }
    }

    val onQuickAddRemembered = remember(viewModel) {
        { customer: CustomerUiState ->
            if (!viewModel.isEligibleToCreate()) {
                viewModel.triggerLicensePrompt()
            } else {
                val defaultType = if (customer.defaultCurrencyTotal.compareTo(BigDecimal.ZERO) >= 0) {
                    TransactionType.OWED_BY_THEM.value
                } else {
                    TransactionType.OWED_TO_THEM.value
                }
                activeDialogState = HabayebDialogState.AddTransaction(customer.originalCustomer, defaultType)
            }
        }
    }

    val onScrollToTopRemembered = remember(listState, coroutineScope) {
        {
            coroutineScope.launch { listState.animateScrollToItem(0) }
            Unit
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(surfaceBackgroundColor)
                .testTag("habayeb_screen_root")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(surfaceBackgroundColor)
                ) {
                    HabayebFinanceHeader(
                        isSearchActive = isSearchActive,
                        onSearchActiveChanged = onSearchActiveChanged,
                        searchQuery = uiState.searchQuery,
                        onSearchQueryChanged = viewModel::updateSearchQuery,
                        onMenuClick = onMenuClick,
                        haptic = haptic,
                        totalOwedByThem = uiState.totalOwedByThem,
                        totalOwedToThem = uiState.totalOwedToThem,
                        selectedFilterTab = uiState.selectedFilterTab,
                        onFilterTabSelected = viewModel::updateSelectedFilterTab,
                        isPrivacyMode = isPrivacyMode,
                        onTogglePrivacy = securityViewModel::togglePrivacyMode,
                        currencySymbol = currencySymbol,
                        onHeaderDoubleClick = onHeaderDoubleClick,
                        isFloatingActive = isFloatingSearchActive,
                        onToggleFloatingClick = { onFloatingSearchActiveChanged(!isFloatingSearchActive) },
                        activeThemeColor = activeThemeColor
                    )

                    HabayebFilterToolbar(
                        selectedCategory = uiState.selectedCategory,
                        customCategories = uiState.customCategories,
                        orderedCategories = uiState.orderedCategories,
                        categoryCounts = uiState.categoryCounts,
                        activeCustomersCount = uiState.activeCustomersCount,
                        financialSortMode = uiState.financialSortMode,
                        onFinancialSortModeChanged = viewModel::updateFinancialSortMode,
                        historicalSortMode = uiState.historicalSortMode,
                        onHistoricalSortModeChanged = viewModel::updateHistoricalSortMode,
                        activeThemeColor = activeThemeColor,
                        activeSubColor = activeSubColor,
                        haptic = haptic,
                        onScrollToTop = onScrollToTopRemembered,
                        onCategorySelected = viewModel::updateSelectedCategoryFilter,
                        onAddCategoryClick = { activeDialogState = HabayebDialogState.AddCategory },
                        onRenameCategory = viewModel::renameCustomCategory,
                        onDeleteCategory = viewModel::deleteCustomCategoryWithChoice,
                        onMoveCategoryLeft = viewModel::moveCategoryLeft,
                        onMoveCategoryRight = viewModel::moveCategoryRight,
                        onReorderCategories = viewModel::reorderCategories,
                        closedCategoryName = uiState.closedCategoryName,
                        onRenameClosedCategory = viewModel::renameClosedCategory
                    )
                }

                HabayebListSection(
                    listState = listState,
                    filteredCustomers = uiState.filteredCustomers,
                    isInitialized = uiState.isInitialized,
                    isLoading = uiState.isLoading,
                    selectedFilterTab = uiState.selectedFilterTab,
                    selectedCategory = uiState.selectedCategory,
                    selectedCustomerIds = selectedCustomerIds,
                    isPrivacyMode = isPrivacyMode,
                    pinnedCustomerIds = uiState.pinnedCustomerIds,
                    isMultiSelectActive = isMultiSelectActive,
                    activeThemeColor = activeThemeColor,
                    activeSubColor = activeSubColor,
                    currencySymbol = currencySymbol,
                    haptic = haptic,
                    onCustomerClick = onCustomerClickRemembered,
                    onCustomerLongClick = onCustomerLongClickRemembered,
                    onQuickAdd = onQuickAddRemembered,
                    getCustomerCategory = viewModel::getCustomerCategory,
                    onRemoveFromCategory = { customerId -> viewModel.assignCategoryToCustomers(listOf(customerId), null) },
                    highlightedCustomerId = highlightedCustomerId,
                    modifier = Modifier.weight(1f)
                )
            }

            HabayebFabHost(
                targetCustomer = if (activeCustomerForHistory != null) (stableCustomer ?: activeCustomerForHistory) else null,
                contentPadding = contentPadding,
                activeThemeColor = activeThemeColor,
                activeSubColor = activeSubColor,
                haptic = haptic,
                isMultiSelectActive = isMultiSelectActive,
                isHistoryTxMultiSelectActive = isHistoryTxMultiSelectActive,
                onAddCustomerClick = {
                    if (!viewModel.isEligibleToCreate()) {
                        viewModel.triggerLicensePrompt()
                    } else {
                        val activeCustomCat = uiState.selectedCategory
                            ?.takeIf { it != com.smartledger.aldaftar.ui.viewmodel.FinanceConstants.CATEGORY_CLOSED }
                            ?.let { catName -> uiState.customCategories.firstOrNull { it.name == catName } }
                        activeDialogState = HabayebDialogState.AddCustomer(
                            initialCategoryId = activeCustomCat?.id,
                            initialCategoryName = activeCustomCat?.name
                        )
                    }
                },
                onAddTransactionForCustomer = { c ->
                    if (!viewModel.isEligibleToCreate()) {
                        viewModel.triggerLicensePrompt()
                    } else {
                        activeDialogState = HabayebDialogState.AddTransaction(c)
                    }
                },
                persisted = viewModel.floatingAddState(),
                onPersist = viewModel::saveFloatingAddState
            )

            if (isMultiSelectActive && selectedCustomerIds.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    CustomerMultiSelectFloatingBar(
                        selectedCount = selectedCustomerIds.size,
                        totalCount = uiState.filteredCustomers.size,
                        activeThemeColor = activeThemeColor,
                        onBulkDelete = { activeDialogState = HabayebDialogState.DeleteConfirm },
                        onBulkAssignCategory = { activeDialogState = HabayebDialogState.BulkAssignCategory },
                        onCancelSelection = {
                            selectedCustomerIds.clear()
                            isMultiSelectActive = false
                        },
                        onToggleSelectAll = {
                            val ids = uiState.filteredCustomers.map { it.id }
                            if (selectedCustomerIds.size == ids.size) {
                                selectedCustomerIds.clear()
                                isMultiSelectActive = false
                            } else {
                                selectedCustomerIds.clear()
                                selectedCustomerIds.addAll(ids)
                                isMultiSelectActive = ids.isNotEmpty()
                            }
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = activeCustomerForHistory != null,
                enter = slideInHorizontally(initialOffsetX = { -it / 4 }, animationSpec = tween(160, easing = FastOutSlowInEasing)) + fadeIn(animationSpec = tween(140)),
                exit = slideOutHorizontally(targetOffsetX = { -it / 4 }, animationSpec = tween(140, easing = FastOutSlowInEasing)) + fadeOut(animationSpec = tween(120)),
                modifier = Modifier.zIndex(10f)
            ) {
                stableCustomer?.let { customer ->
                    CustomerHistoryOverlay(
                        customer = customer,
                        viewModel = viewModel,
                        businessProfile = businessProfile,
                        onDismiss = { activeCustomerForHistory = null },
                        activeThemeColor = activeThemeColor,
                        activeSubColor = activeSubColor,
                        currencySymbol = currencySymbol,
                        contentPadding = contentPadding,
                        isSearchActive = isHistorySearchActive,
                        onSearchActiveChanged = onHistorySearchActiveChanged,
                        onTxMultiSelectActiveChanged = { isHistoryTxMultiSelectActive = it }
                    )
                }
            }

            HabayebDialogHost(
                activeDialogState = activeDialogState,
                viewModel = viewModel,
                securityViewModel = securityViewModel,
                activeThemeColor = activeThemeColor,
                activeSubColor = activeSubColor,
                selectedCategory = uiState.selectedCategory,
                customCategories = uiState.customCategories,
                selectedCustomerIds = selectedCustomerIds,
                onMultiSelectActiveChanged = { isMultiSelectActive = it },
                listState = listState,
                coroutineScope = coroutineScope,
                isSearchActive = isSearchActive,
                onSearchActiveChanged = onSearchActiveChanged,
                onJumpToAccount = jumpToAccount,
                onDismissDialog = { activeDialogState = HabayebDialogState.None },
                onOpenEditCustomer = { customer ->
                    activeDialogState = HabayebDialogState.EditCustomer(customer)
                },
                onOpenDeleteConfirm = {
                    activeDialogState = HabayebDialogState.DeleteConfirm
                }
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
            )
        }
    }
}
