package com.smartledger.aldaftar.ui.viewmodel

import android.app.Application
import com.smartledger.aldaftar.data.license.LicenseRepository
import com.smartledger.aldaftar.ui.helper.VibrationHelper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartledger.aldaftar.data.local.entities.*
import com.smartledger.aldaftar.domain.usecase.habayeb.*
import com.smartledger.aldaftar.ui.state.CustomerUiState
import com.smartledger.aldaftar.ui.state.CustomersUiState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.math.BigDecimal

sealed interface HabayebUiEvent {
    data class ScrollToAccount(val accountId: String) : HabayebUiEvent
    object ResetScrollToTop : HabayebUiEvent
}

data class HabayebUiState(
    val customers: List<CustomerUiState> = emptyList(),
    val filteredCustomers: List<CustomerUiState> = emptyList(),
    val totalOwedByThem: BigDecimal = BigDecimal.ZERO,
    val totalOwedToThem: BigDecimal = BigDecimal.ZERO,
    val customCategories: List<CustomCategory> = emptyList(),
    val orderedCategories: List<String> = emptyList(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val closedCategoryName: String = "",
    val searchQuery: String = "",
    val selectedFilterTab: Int = 0,
    val financialSortMode: Int = 0,
    val historicalSortMode: Int = 0,
    val pinnedCustomerIds: Set<String> = emptySet(),
    val selectedCategory: String? = null,
    val selectedCustomerIds: List<String> = emptyList(),
    val activeCustomersCount: Int = 0,
    val isInitialized: Boolean = false,
    val isLoading: Boolean = false
)

@OptIn(FlowPreview::class)
class HabayebFinanceViewModel(
    application: Application,
    private val licenseRepository: LicenseRepository,
    private val categoryUseCase: HabayebCategoryUseCase,
    private val habayebRepository: com.smartledger.aldaftar.data.repository.HabayebRepository,
    private val categoriesRepository: com.smartledger.aldaftar.data.repository.CategoryRepository,
    private val settingsRepository: com.smartledger.aldaftar.data.repository.SettingsRepository,
    private val recurringRepository: com.smartledger.aldaftar.data.repository.RecurringRepository,
    mutationRepository: com.smartledger.aldaftar.data.repository.HabayebMutationRepository,
    private val floatingUiRepository: com.smartledger.aldaftar.data.repository.FloatingUiPreferencesRepository,
    private val communicationPreferencesRepository: com.smartledger.aldaftar.domain.communication.CustomerCommunicationPreferencesRepository = com.smartledger.aldaftar.domain.communication.CustomerCommunicationPreferencesRepository(application),
    private val autoCommunicationCoordinator: com.smartledger.aldaftar.domain.communication.AutoCommunicationCoordinator = com.smartledger.aldaftar.domain.communication.AutoCommunicationCoordinator(),
    private val businessProfileRepository: com.smartledger.aldaftar.data.repository.BusinessProfileRepository = com.smartledger.aldaftar.data.repository.BusinessProfileRepository(com.smartledger.aldaftar.data.local.AppDatabase.getDatabase(application).businessProfileDao())
) : AndroidViewModel(application) {

    val communicationConfigsState: StateFlow<Map<String, com.smartledger.aldaftar.domain.communication.CustomerCommunicationConfig>> = communicationPreferencesRepository.configsState
    fun getCommunicationConfig(customerId: String): com.smartledger.aldaftar.domain.communication.CustomerCommunicationConfig = communicationPreferencesRepository.getPreferences(customerId)
    fun setCommunicationPreferences(customerId: String, autoWhatsApp: Boolean, autoSms: Boolean) = communicationPreferencesRepository.setPreferences(customerId, autoWhatsApp, autoSms)
    val pendingCommunicationRequest: StateFlow<com.smartledger.aldaftar.domain.communication.PendingCommunicationRequest?> = autoCommunicationCoordinator.pendingRequest
    fun markCommunicationChannelLaunched() = autoCommunicationCoordinator.markCurrentChannelLaunched()
    fun onActivityResumed() = autoCommunicationCoordinator.onActivityResumed()
    fun dismissCommunication() = autoCommunicationCoordinator.dismiss()

    fun floatingAddState() = floatingUiRepository.add()
    fun saveFloatingAddState(state: com.smartledger.aldaftar.data.repository.FloatingAddState) = floatingUiRepository.saveAdd(state)

    fun isEligibleToCreate(): Boolean = licenseRepository.isEligibleToCreate(totalTransactionsCount.value)
    fun triggerLicensePrompt() = licenseRepository.triggerLicenseRequired()

    private val transactionUseCase = HabayebTransactionUseCase(habayebRepository, mutationRepository)

    private val _uiEventChannel = Channel<HabayebUiEvent>(Channel.BUFFERED)
    val uiEventFlow: Flow<HabayebUiEvent> = _uiEventChannel.receiveAsFlow()

    fun emitScrollToAccount(accountId: String) {
        _uiEventChannel.trySend(HabayebUiEvent.ScrollToAccount(accountId))
    }

    fun emitResetScrollToTop() {
        _uiEventChannel.trySend(HabayebUiEvent.ResetScrollToTop)
    }

    val searchQuery = MutableStateFlow("")
    val selectedFilterTab = MutableStateFlow(0)
    val financialSortMode = MutableStateFlow(0)
    val historicalSortMode = MutableStateFlow(1)
    val selectedCategoryFilter = MutableStateFlow<String?>(null)
    val selectedCustomerIdsState = MutableStateFlow<List<String>>(emptyList())

    val customerCategoryMapState: StateFlow<Map<String, String>> = categoryUseCase.categoryMapFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val selectedCategoryIdFlow: Flow<Int?> = combine(selectedCategoryFilter, categoriesRepository.customCategoriesFlow) { name, categories ->
        name?.let { selected -> categories.firstOrNull { it.name == selected }?.id }
    }

    val pinnedCustomerIds: StateFlow<Set<String>> = selectedCategoryIdFlow
        .flatMapLatest { categoryUseCase.pinnedCustomerIdsFlow(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    suspend fun recurringByOriginalTransaction(id: String) = recurringRepository.byOriginalTransaction(id)
    suspend fun saveRecurring(config: com.smartledger.aldaftar.domain.model.RecurringConfig) = recurringRepository.save(config)
    suspend fun deleteRecurring(id: String) = recurringRepository.delete(id)
    suspend fun deleteRecurringForTransaction(id: String) = recurringRepository.deleteForTransaction(id)
    suspend fun activeRecurringOriginalIds(customerId: String, existingIds: Set<String>): Set<String> = recurringRepository.all().filter { it.isActive && it.customerId == customerId && it.originalTxId in existingIds }.map { it.originalTxId }.toSet()

    fun processRecurringTransactions(onExecuted: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val count = recurringRepository.executeDue()
            if (count > 0) onExecuted(count)
        }
    }
    init {
        viewModelScope.launch(Dispatchers.IO) {
            categoryUseCase.ensureClosedCategoryExists()
        }
    }

    val settingsState: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .map { it ?: AppSettings() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val habayebCustomersState: StateFlow<List<HabayebCustomer>> = habayebRepository.customersFlow
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalTransactionsCount: StateFlow<Int> = habayebRepository.getHabayebTransactionsCountFlow()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        viewModelScope.launch {
            totalTransactionsCount.collect { count ->
                licenseRepository.syncTrialUsedWithCount(count)
            }
        }
    }



    fun getTransactionsForCustomerFlow(customerId: String): Flow<List<HabayebTransaction>> =
        habayebRepository.getTransactionsForCustomerFlow(customerId)


    fun getTransactionsForCustomerWithLimitFlow(customerId: String, limit: Int): Flow<List<HabayebTransaction>> =
        habayebRepository.getTransactionsForCustomerWithLimitFlow(customerId, limit)

    suspend fun getTransactionsForCustomerPaged(customerId: String, limit: Int, offset: Int): List<HabayebTransaction> =
        habayebRepository.getTransactionsForCustomerPaged(customerId, limit, offset)

    fun resetFiltersToDefault(resetCategory: Boolean = true) {
        if (searchQuery.value.isNotEmpty()) searchQuery.value = ""
        if (selectedFilterTab.value != 0) selectedFilterTab.value = 0
        if (financialSortMode.value != 0) financialSortMode.value = 0
        if (historicalSortMode.value != 1) historicalSortMode.value = 1
        if (resetCategory && selectedCategoryFilter.value != null) {
            selectedCategoryFilter.value = null
        }
    }

    fun updateSelectedCustomerIds(ids: List<String>) { selectedCustomerIdsState.value = ids }
    fun updateSearchQuery(query: String) {
        searchQuery.value = query
        emitResetScrollToTop()
    }
    fun updateSelectedFilterTab(tab: Int) {
        selectedFilterTab.value = tab
        emitResetScrollToTop()
    }
    fun updateFinancialSortMode(mode: Int) {
        financialSortMode.value = mode
        emitResetScrollToTop()
    }
    fun updateHistoricalSortMode(mode: Int) {
        historicalSortMode.value = mode
        emitResetScrollToTop()
    }

    fun updateSelectedCategoryFilter(category: String?) {
        selectedCategoryFilter.value = category
        emitResetScrollToTop()
    }

    fun togglePinCustomer(customerId: String) {
        viewModelScope.launch {
            val isCurrentlyPinned = pinnedCustomerIds.value.contains(customerId)
            val categoryId = selectedCategoryFilter.value?.let { selected -> categoriesRepository.getAllCustomCategoriesDirect().firstOrNull { it.name == selected }?.id }
            val success = categoryUseCase.togglePinCustomer(customerId, categoryId)
            if (success && !isCurrentlyPinned) {
                emitScrollToAccount(customerId)
            }
        }
    }

    fun assignCategoryToCustomers(customerIds: List<String>, category: String?) {
        viewModelScope.launch {
            val categoryId = category?.let { selected ->
                categoriesRepository.getAllCustomCategoriesDirect().firstOrNull { it.name == selected }?.id
            }
            categoryUseCase.assignCategoryToCustomers(customerIds, categoryId)
        }
    }

    fun getCustomerCategory(customerId: String): String? = customerCategoryMapState.value[customerId]

    val customCategoriesState: StateFlow<List<CustomCategory>> = categoriesRepository.customCategoriesFlow
        .map { list -> list.filter { !it.isSystemClosed } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val orderedCategoriesState: StateFlow<List<String>> = categoriesRepository.customCategoriesFlow
        .map { all -> all.sortedBy { it.displayOrder }.map { if (it.isSystemClosed) "CLOSED" else it.name } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf("CLOSED"))

    val closedCategoryNameState: StateFlow<String> = categoriesRepository.customCategoriesFlow
        .map { all -> 
            all.find { it.isSystemClosed }?.name 
                ?: getApplication<Application>().getString(com.smartledger.aldaftar.R.string.category_system_closed)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, 
            getApplication<Application>().getString(com.smartledger.aldaftar.R.string.category_system_closed))

    fun renameClosedCategory(newName: String) {
        viewModelScope.launch {
            val result = categoryUseCase.renameClosedCategory(newName)
            if (result is com.smartledger.aldaftar.data.repository.HabayebCategoryDataRepository.CategorySaveResult.DuplicateName) {
                android.widget.Toast.makeText(
                    getApplication(),
                    getApplication<Application>().getString(com.smartledger.aldaftar.R.string.habayeb_category_error_duplicate),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun saveCustomCategory(name: String) {
        viewModelScope.launch {
            val result = categoryUseCase.saveCustomCategory(name)
            if (result is com.smartledger.aldaftar.data.repository.HabayebCategoryDataRepository.CategorySaveResult.DuplicateName) {
                android.widget.Toast.makeText(
                    getApplication(),
                    getApplication<Application>().getString(com.smartledger.aldaftar.R.string.habayeb_category_error_duplicate),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun renameCustomCategory(category: CustomCategory, newName: String) {
        viewModelScope.launch {
            val trimmed = newName.trim()
            val result = categoryUseCase.renameCustomCategory(category, trimmed)
            when (result) {
                com.smartledger.aldaftar.data.repository.HabayebCategoryDataRepository.CategorySaveResult.Success -> {
                    if (selectedCategoryFilter.value == category.name && trimmed.isNotBlank()) {
                        selectedCategoryFilter.value = trimmed
                    }
                }
                com.smartledger.aldaftar.data.repository.HabayebCategoryDataRepository.CategorySaveResult.DuplicateName -> {
                    android.widget.Toast.makeText(
                        getApplication(),
                        getApplication<Application>().getString(com.smartledger.aldaftar.R.string.habayeb_category_error_duplicate),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                com.smartledger.aldaftar.data.repository.HabayebCategoryDataRepository.CategorySaveResult.EmptyName -> Unit
            }
        }
    }

    fun deleteCustomCategoryWithChoice(category: CustomCategory, deleteLinked: Boolean) {
        viewModelScope.launch {
            categoryUseCase.deleteCustomCategoryWithChoice(category, deleteLinked)
            if (selectedCategoryFilter.value == category.name) {
                selectedCategoryFilter.value = null
            }
        }
    }

    fun moveCategoryLeft(categoryName: String) {
        viewModelScope.launch {
            val customOnly = customCategoriesState.value.sortedBy { it.displayOrder }
            val id = customOnly.firstOrNull { it.name == categoryName }?.id ?: return@launch
            categoryUseCase.moveCategoryRight(customOnly.map { it.id }, id)
        }
    }

    fun moveCategoryRight(categoryName: String) {
        viewModelScope.launch {
            val customOnly = customCategoriesState.value.sortedBy { it.displayOrder }
            val id = customOnly.firstOrNull { it.name == categoryName }?.id ?: return@launch
            categoryUseCase.moveCategoryLeft(customOnly.map { it.id }, id)
        }
    }

    fun reorderCategories(newList: List<String>) {
        viewModelScope.launch {
            val all = customCategoriesState.value.ifEmpty {
                categoriesRepository.getAllCustomCategoriesDirect().filter { !it.isSystemClosed }
            }
            val ids = newList.mapNotNull { name -> all.firstOrNull { it.name == name }?.id }.distinct()
            if (ids.isNotEmpty()) {
                categoryUseCase.reorderCategories(ids)
            }
        }
    }

    val customersUiState: StateFlow<CustomersUiState> = combine(
        habayebRepository.customersFlow,
        settingsState
    ) { customers, settings -> customers to settings }
        .flatMapLatest { (customers, settings) ->
            habayebRepository.customerBalancesFlow(settings.currencySymbol)
                .map { customerBalances ->
                    HabayebFinancialCalculator.calculateCustomersUiState(
                        customers = customers,
                        customerBalances = customerBalances,
                        settings = settings
                    )
                }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            CustomersUiState(isLoading = true, isInitialized = false)
        )

    val isInitialDataReady: StateFlow<Boolean> = customersUiState
        .map { it.isInitialized }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val debouncedSearchQuery = searchQuery
        .debounce { query ->
            if (query.isEmpty()) 0L else 120L
        }

    private val filterGroup1Flow = combine(
        debouncedSearchQuery,
        selectedFilterTab,
        financialSortMode,
        historicalSortMode
    ) { q, t, f, h -> HabayebFilterGroup1(q, t, f, h) }
    private val filterGroup2Flow = combine(
        selectedCategoryFilter,
        pinnedCustomerIds
    ) { cat, pin -> HabayebFilterGroup2(emptySet(), cat, pin) }
    private val filterParametersFlow = combine(filterGroup1Flow, filterGroup2Flow) { g1, g2 ->
        HabayebFilterParameters(g1.query, g1.tab, g1.finSort, g1.histSort, g2.hiddenIds, g2.selectedCat, g2.pinnedIds)
    }

    private data class CategoryUiData(
        val customCategories: List<CustomCategory>,
        val orderedCategories: List<String>,
        val closedCategoryName: String
    )

    private val categoryUiDataFlow = combine(
        customCategoriesState,
        orderedCategoriesState,
        closedCategoryNameState
    ) { customCategories, orderedCategories, closedCategoryName ->
        CategoryUiData(customCategories, orderedCategories, closedCategoryName)
    }

    val uiState: StateFlow<HabayebUiState> = combine(
        customersUiState,
        filterParametersFlow,
        categoryUseCase.categoryMapFlow,
        categoryUiDataFlow,
        selectedCustomerIdsState
    ) { currentCustomersUi, filterParams, categoryMap, categoryData, selectedIds ->
        val filteredRes = HabayebFinancialCalculator.calculateFilteredResult(
            currentCustomersUi,
            filterParams,
            categoryMap
        )
        HabayebUiState(
            customers = currentCustomersUi.customers,
            filteredCustomers = filteredRes.filteredCustomers,
            totalOwedByThem = filteredRes.totalOwedByThem,
            totalOwedToThem = filteredRes.totalOwedToThem,
            customCategories = categoryData.customCategories,
            orderedCategories = categoryData.orderedCategories,
            categoryCounts = filteredRes.categoryCounts,
            closedCategoryName = categoryData.closedCategoryName,
            searchQuery = filterParams.query,
            selectedFilterTab = filterParams.tab,
            financialSortMode = filterParams.finSort,
            historicalSortMode = filterParams.histSort,
            pinnedCustomerIds = filterParams.pinnedIds,
            selectedCategory = filterParams.selectedCat,
            selectedCustomerIds = selectedIds,
            activeCustomersCount = filteredRes.activeCustomersCount,
            isInitialized = currentCustomersUi.isInitialized,
            isLoading = currentCustomersUi.isLoading
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            HabayebUiState(isInitialized = false, isLoading = true)
        )

    val filteredCustomersState: StateFlow<List<CustomerUiState>> = uiState
        .map { it.filteredCustomers }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    suspend fun saveHabayebCustomer(
        customer: HabayebCustomer, initialAmount: BigDecimal, initialType: String,
        customTimestamp: Long = System.currentTimeMillis() / 1000, initialDetails: String = "",
        isForeign: Boolean = false, currencyCode: String = "DEFAULT", foreignAmount: BigDecimal = BigDecimal.ZERO,
        exchangeRate: BigDecimal = BigDecimal.ZERO, isRateCalculated: Boolean = false, equivalentAmount: BigDecimal = BigDecimal.ZERO
    ): Boolean = withContext(Dispatchers.IO) {
        val created = transactionUseCase.saveHabayebCustomer(
            customer, initialAmount, initialType, customTimestamp, initialDetails, isForeign, currencyCode,
            foreignAmount, exchangeRate, isRateCalculated, equivalentAmount, null, settingsState.value
        )
        if (!created) return@withContext false
        resetFiltersToDefault(resetCategory = false)
        VibrationHelper.triggerSuccessVibration(getApplication())
        emitScrollToAccount(customer.id)
        true
    }

    suspend fun addHabayebTransaction(
        customerId: String, type: String, amount: BigDecimal, desc: String,
        timestamp: Long = System.currentTimeMillis() / 1000, editingTxId: String? = null, linkedMainTxId: String? = null,
        isForeign: Boolean = false, currencyCode: String = "DEFAULT", foreignAmount: BigDecimal = BigDecimal.ZERO,
        exchangeRate: BigDecimal = BigDecimal.ZERO, isRateCalculated: Boolean = false, equivalentAmount: BigDecimal = BigDecimal.ZERO,
        baseCurrencySymbol: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val historicalOrCurrentBase = baseCurrencySymbol?.takeIf { it.isNotBlank() && it != "DEFAULT" } ?: settingsState.value.currencySymbol
        val isEditing = editingTxId != null
        if (isEditing) {
            val updated = transactionUseCase.addHabayebTransaction(
                customerId, type, amount, desc, timestamp, editingTxId, linkedMainTxId, isForeign, currencyCode,
                foreignAmount, exchangeRate, isRateCalculated, equivalentAmount, historicalOrCurrentBase
            )
            if (!updated) return@withContext false
            VibrationHelper.triggerSuccessVibration(getApplication())
            emitScrollToAccount(customerId)
            return@withContext true
        }
        val createdTxId = transactionUseCase.addHabayebTransactionReturningId(
            customerId, type, amount, desc, timestamp, editingTxId, linkedMainTxId, isForeign, currencyCode,
            foreignAmount, exchangeRate, isRateCalculated, equivalentAmount, historicalOrCurrentBase
        ) ?: return@withContext false
        resetFiltersToDefault(resetCategory = false)
        VibrationHelper.triggerSuccessVibration(getApplication())
        emitScrollToAccount(customerId)

        // Dispatch instant auto communication if configured
        val commConfig = communicationPreferencesRepository.getPreferences(customerId)
        if (commConfig.hasAnyEnabled) {
            try {
                val customer = habayebRepository.getCustomerByIdDirect(customerId)
                if (customer != null && com.smartledger.aldaftar.domain.communication.CustomerPhoneHelper.isValidDestination(customer.phone)) {
                    val allTxs = habayebRepository.getTransactionsForCustomerDirect(customerId)
                    val profile = businessProfileRepository.profileFlow.first()
                    val bName = profile?.name?.takeIf { it.isNotBlank() }
                    val newTx = allTxs.firstOrNull { it.id == createdTxId } ?: HabayebTransaction(
                        id = createdTxId,
                        customerId = customerId,
                        type = type,
                        amount = amount,
                        timestamp = timestamp,
                        description = desc,
                        isForeign = isForeign,
                        currencyCode = currencyCode,
                        foreignAmount = foreignAmount,
                        exchangeRate = exchangeRate,
                        isRateCalculated = isRateCalculated,
                        equivalentAmount = equivalentAmount,
                        baseCurrencyCode = historicalOrCurrentBase
                    )
                    val channels = mutableListOf<com.smartledger.aldaftar.domain.communication.CommunicationChannelType>()
                    if (commConfig.autoWhatsApp) {
                        val waMsg = com.smartledger.aldaftar.domain.notifications.TransactionNotificationBuilder.buildWhatsAppNotification(
                            tx = newTx,
                            customer = customer,
                            netDebt = null,
                            currencySymbol = historicalOrCurrentBase,
                            allCustomerTxs = allTxs,
                            businessName = bName
                        )
                        channels.add(com.smartledger.aldaftar.domain.communication.CommunicationChannelType.WhatsApp(waMsg))
                    }
                    if (commConfig.autoSms) {
                        val smsMsg = com.smartledger.aldaftar.domain.notifications.TransactionNotificationBuilder.buildSmsNotification(
                            tx = newTx,
                            customer = customer,
                            netDebt = null,
                            currencySymbol = historicalOrCurrentBase,
                            allCustomerTxs = allTxs,
                            businessName = bName
                        )
                        channels.add(com.smartledger.aldaftar.domain.communication.CommunicationChannelType.SMS(smsMsg))
                    }
                    autoCommunicationCoordinator.enqueue(
                        transactionId = newTx.id,
                        customerId = customerId,
                        customerPhone = customer.phone,
                        channels = channels
                    )
                }
            } catch (e: Exception) {
                android.util.Log.w("HabayebFinanceVM", "Failed to enqueue auto-communication notice", e)
            }
        }

        true
    }

    fun submitHabayebTransaction(
        customerId: String, type: String, amount: BigDecimal, desc: String,
        timestamp: Long = System.currentTimeMillis() / 1000, editingTxId: String? = null, linkedMainTxId: String? = null,
        isForeign: Boolean = false, currencyCode: String = "DEFAULT", foreignAmount: BigDecimal = BigDecimal.ZERO,
        exchangeRate: BigDecimal = BigDecimal.ZERO, isRateCalculated: Boolean = false, equivalentAmount: BigDecimal = BigDecimal.ZERO,
        baseCurrencySymbol: String? = null,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val success = addHabayebTransaction(
                customerId = customerId,
                type = type,
                amount = amount,
                desc = desc,
                timestamp = timestamp,
                editingTxId = editingTxId,
                linkedMainTxId = linkedMainTxId,
                isForeign = isForeign,
                currencyCode = currencyCode,
                foreignAmount = foreignAmount,
                exchangeRate = exchangeRate,
                isRateCalculated = isRateCalculated,
                equivalentAmount = equivalentAmount,
                baseCurrencySymbol = baseCurrencySymbol
            )
            onComplete(success)
        }
    }

    fun updateTransactionExchangeRate(txId: String, newRate: BigDecimal, calculateRate: Boolean) {
        viewModelScope.launch { transactionUseCase.updateTransactionExchangeRate(txId, newRate, calculateRate, settingsState.value.currencySymbol) }
    }

    fun revalueHistoricalTransactions(baseCurrencyCode: String, targetCurrencyCode: String, newRate: BigDecimal) {
        viewModelScope.launch { transactionUseCase.revalueHistoricalTransactions(baseCurrencyCode, targetCurrencyCode, newRate) }
    }

    fun revalueHistoricalPairs(baseCurrencyCode: String, pairs: List<Pair<String, BigDecimal>>) {
        viewModelScope.launch { transactionUseCase.revalueHistoricalTransactionsBatch(baseCurrencyCode, pairs) }
    }

    fun updateHabayebCustomerName(customerId: String, newName: String) { viewModelScope.launch { transactionUseCase.updateCustomerName(customerId, newName) } }
    fun updateHabayebCustomer(customer: HabayebCustomer) { viewModelScope.launch { transactionUseCase.updateCustomer(customer) } }
    fun deleteHabayebCustomer(customerId: String) {
        viewModelScope.launch {
            transactionUseCase.deleteCustomer(customerId)
            VibrationHelper.triggerDeleteVibration(getApplication())
        }
    }
    fun deleteMultipleHabayebCustomers(customerIds: List<String>) {
        viewModelScope.launch {
            transactionUseCase.deleteMultipleCustomers(customerIds)
            VibrationHelper.triggerDeleteVibration(getApplication())
        }
    }
    fun deleteHabayebTransaction(txId: String, isEdit: Boolean = false) {
        viewModelScope.launch {
            transactionUseCase.deleteTransaction(txId, isEdit)
            if (!isEdit) {
                VibrationHelper.triggerDeleteVibration(getApplication())
            }
        }
    }
    fun deleteMultipleHabayebTransactions(txIds: List<String>) {
        viewModelScope.launch {
            transactionUseCase.deleteMultipleTransactions(txIds)
            VibrationHelper.triggerDeleteVibration(getApplication())
        }
    }
    fun saveSettings(settings: AppSettings) { viewModelScope.launch(Dispatchers.IO) { settingsRepository.saveSettings(settings) } }
    suspend fun transactionsForReport(customerIds: Collection<String>): Map<String, List<com.smartledger.aldaftar.data.local.entities.HabayebTransaction>> =
        customerIds.associateWith { id -> habayebRepository.getTransactionsForCustomerDirect(id) }

}
