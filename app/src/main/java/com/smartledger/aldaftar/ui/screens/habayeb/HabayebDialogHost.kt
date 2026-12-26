package com.smartledger.aldaftar.ui.screens.habayeb

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartledger.aldaftar.data.local.entities.CustomCategory
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.ui.screens.habayeb.components.AddCustomerPopup
import com.smartledger.aldaftar.ui.screens.habayeb.components.AddTransactionPopup
import com.smartledger.aldaftar.ui.screens.habayeb.components.CustomerContextBottomSheet
import com.smartledger.aldaftar.ui.screens.habayeb.components.DeleteConfirmDialog
import com.smartledger.aldaftar.ui.screens.habayeb.components.EditCustomerDialog
import com.smartledger.aldaftar.ui.screens.habayeb.components.HabayebBulkAssignDialog
import com.smartledger.aldaftar.ui.screens.habayeb.components.MicroAddCategoryDialog
import com.smartledger.aldaftar.ui.viewmodel.HabayebFinanceViewModel
import com.smartledger.aldaftar.ui.viewmodel.SecurityViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun HabayebDialogHost(
    activeDialogState: HabayebDialogState,
    viewModel: HabayebFinanceViewModel,
    securityViewModel: SecurityViewModel,
    activeThemeColor: Color,
    activeSubColor: Color,
    selectedCategory: String?,
    customCategories: List<CustomCategory>,
    selectedCustomerIds: MutableList<String>,
    onMultiSelectActiveChanged: (Boolean) -> Unit,
    listState: LazyListState,
    coroutineScope: CoroutineScope,
    isSearchActive: Boolean,
    onSearchActiveChanged: (Boolean) -> Unit,
    onJumpToAccount: (String) -> Unit,
    onDismissDialog: () -> Unit,
    onOpenEditCustomer: (HabayebCustomer) -> Unit,
    onOpenDeleteConfirm: () -> Unit
) {
    when (val dialogState = activeDialogState) {
        is HabayebDialogState.None -> {}
        is HabayebDialogState.AddCustomer -> {
            AddCustomerPopup(
                viewModel = viewModel,
                initialCategoryId = dialogState.initialCategoryId,
                customCategories = customCategories,
                onDismiss = onDismissDialog,
                onCustomerAdded = { newCustomerId ->
                    onJumpToAccount(newCustomerId)
                },
                activeThemeColor = activeThemeColor,
                activeSubColor = activeSubColor
            )
        }
        is HabayebDialogState.AddTransaction -> {
            AddTransactionPopup(
                customer = dialogState.customer,
                viewModel = viewModel,
                initialSelectedType = dialogState.defaultType,
                editingTransaction = dialogState.editingTx,
                onDismiss = onDismissDialog,
                onTransactionSaved = {
                    onJumpToAccount(dialogState.customer.id)
                    onDismissDialog()
                },
                activeThemeColor = activeThemeColor,
                activeSubColor = activeSubColor
            )
        }
        is HabayebDialogState.EditCustomer -> {
            EditCustomerDialog(
                customer = dialogState.customer,
                viewModel = viewModel,
                activeThemeColor = activeThemeColor,
                onDismiss = onDismissDialog,
                onCustomerUpdated = {
                    onJumpToAccount(dialogState.customer.id)
                }
            )
        }
        is HabayebDialogState.DeleteConfirm -> {
            DeleteConfirmDialog(
                selectedCustomerIds = selectedCustomerIds.toList(),
                viewModel = viewModel,
                onDismiss = onDismissDialog,
                onSuccessBulkDelete = {
                    selectedCustomerIds.clear()
                    onMultiSelectActiveChanged(false)
                    onDismissDialog()
                }
            )
        }
        is HabayebDialogState.AddCategory -> {
            MicroAddCategoryDialog(
                activeThemeColor = activeThemeColor,
                existingCategoryNames = customCategories.map { it.name },
                onDismiss = onDismissDialog,
                onSave = { categoryName ->
                    viewModel.saveCustomCategory(categoryName)
                }
            )
        }
        is HabayebDialogState.BulkAssignCategory -> {
            HabayebBulkAssignDialog(
                customCategories = customCategories,
                currentSelectedCategory = selectedCategory,
                activeThemeColor = activeThemeColor,
                onDismiss = onDismissDialog,
                onAssign = { categoryName ->
                    viewModel.assignCategoryToCustomers(selectedCustomerIds.toList(), categoryName)
                    onMultiSelectActiveChanged(false)
                    selectedCustomerIds.clear()
                    onDismissDialog()
                }
            )
        }
        is HabayebDialogState.ContextMenu -> {
            val pinnedSet by viewModel.pinnedCustomerIds.collectAsStateWithLifecycle()
            val isPinned = pinnedSet.contains(dialogState.customer.id)
            val commConfigs by viewModel.communicationConfigsState.collectAsStateWithLifecycle()
            val customerCommConfig = commConfigs[dialogState.customer.id] ?: viewModel.getCommunicationConfig(dialogState.customer.id)

            CustomerContextBottomSheet(
                customer = dialogState.customer,
                customCategories = customCategories,
                isPinned = isPinned,
                activeThemeColor = activeThemeColor,
                communicationConfig = customerCommConfig,
                onToggleWhatsApp = { enabled ->
                    viewModel.setCommunicationPreferences(
                        customerId = dialogState.customer.id,
                        autoWhatsApp = enabled,
                        autoSms = customerCommConfig.autoSms
                    )
                },
                onToggleSms = { enabled ->
                    viewModel.setCommunicationPreferences(
                        customerId = dialogState.customer.id,
                        autoWhatsApp = customerCommConfig.autoWhatsApp,
                        autoSms = enabled
                    )
                },
                onRequestEditPhone = {
                    onOpenEditCustomer(dialogState.customer.originalCustomer)
                },
                onDismiss = onDismissDialog,
                onTogglePin = {
                    val targetId = dialogState.customer.id
                    val wasPinned = isPinned
                    viewModel.togglePinCustomer(targetId)
                    if (wasPinned) {
                        coroutineScope.launch {
                            listState.scrollToItem(0, 0)
                        }
                    }
                },
                onAssignCategory = { category ->
                    viewModel.assignCategoryToCustomers(listOf(dialogState.customer.id), category)
                },
                onEnableMultiSelect = {
                    onMultiSelectActiveChanged(true)
                    selectedCustomerIds.add(dialogState.customer.id)
                    onDismissDialog()
                },
                onDelete = {
                    selectedCustomerIds.clear()
                    selectedCustomerIds.add(dialogState.customer.id)
                    onOpenDeleteConfirm()
                },
                onEditClick = {
                    onOpenEditCustomer(dialogState.customer.originalCustomer)
                },
                onUpdateCustomerType = { newType ->
                    viewModel.updateHabayebCustomer(dialogState.customer.originalCustomer.copy(initialType = newType))
                },
                currentActiveCategory = selectedCategory
            )
        }
    }
}
