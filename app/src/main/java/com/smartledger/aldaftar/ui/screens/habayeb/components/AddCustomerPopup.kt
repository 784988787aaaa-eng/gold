package com.smartledger.aldaftar.ui.screens.habayeb.components

import com.smartledger.aldaftar.ui.theme.MizanDialogTokens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartledger.aldaftar.R
import com.smartledger.aldaftar.platform.contacts.StringUtils
import com.smartledger.aldaftar.domain.model.FinancialPolicy
import com.smartledger.aldaftar.domain.model.TransactionType
import com.smartledger.aldaftar.ui.helper.HabayebMathHelper
import com.smartledger.aldaftar.ui.helper.rememberContactPicker
import com.smartledger.aldaftar.ui.screens.CalculatorDialog
import com.smartledger.aldaftar.ui.screens.habayeb.utils.ExchangeRateHelper
import com.smartledger.aldaftar.ui.theme.CairoFontFamily
import com.smartledger.aldaftar.ui.theme.mizanColors
import com.smartledger.aldaftar.ui.viewmodel.HabayebFinanceViewModel
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.smartledger.aldaftar.ui.screens.habayeb.utils.CurrencyConfig
import java.math.BigDecimal
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AddCustomerPopup(
    viewModel: HabayebFinanceViewModel,
    onDismiss: () -> Unit,
    onCustomerAdded: (String) -> Unit = {},
    activeThemeColor: Color,
    activeSubColor: Color,
    initialCategoryId: Int? = null,
    customCategories: List<com.smartledger.aldaftar.data.local.entities.CustomCategory> = emptyList()
) {
    val mizanColors = MaterialTheme.mizanColors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var nameStr by rememberSaveable { mutableStateOf("") }
    var phoneStr by rememberSaveable { mutableStateOf("") }
    var notesStr by rememberSaveable { mutableStateOf("") }
    var initialAmountStr by rememberSaveable { mutableStateOf("") }
    var initialType by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategoryId by rememberSaveable(initialCategoryId) { mutableStateOf(initialCategoryId) }

    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val debtRed = mizanColors.debt
    val creditGreen = mizanColors.credit
    val defaultPrimary = MaterialTheme.colorScheme.primary

    val dynamicThemeColor = remember(initialType, debtRed, creditGreen, defaultPrimary) {
        when (initialType) {
            TransactionType.OWED_BY_THEM.value -> debtRed     // عند اختيار "عليه": يتلون بالأحمر المالي الجذاب
            TransactionType.OWED_TO_THEM.value -> creditGreen // عند اختيار "له": يتلون بالأخضر المالي الجذاب
            else -> defaultPrimary // أرجواني افتراضي قبل تحديد النوع
        }
    }
    val currencySymbol = settings.currencySymbol
    var selectedTransactionCurrency by rememberSaveable { mutableStateOf(currencySymbol) }
    var applyExchangeRate by rememberSaveable { mutableStateOf(false) }
    var showRateSetupOverlay by rememberSaveable { mutableStateOf(false) }
    var tempRateStr by rememberSaveable { mutableStateOf("") }
    var manualEditedRateStr by rememberSaveable(selectedTransactionCurrency) { mutableStateOf<String?>(null) }

    val manualOverrideRate = manualEditedRateStr?.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }
    val settingsRate = remember(settings.exchangeRatesJson, currencySymbol, selectedTransactionCurrency, manualOverrideRate) {
        manualOverrideRate ?: ExchangeRateHelper.getRate(settings.exchangeRatesJson, selectedTransactionCurrency, currencySymbol)
    }

    var showCalculator by rememberSaveable { mutableStateOf(false) }
    var isSavingCustomer by rememberSaveable { mutableStateOf(false) }

    val existingCustomers by viewModel.habayebCustomersState.collectAsStateWithLifecycle()
    val normalizedExistingNames = remember(existingCustomers) {
        val set = HashSet<String>(existingCustomers.size)
        for (i in existingCustomers.indices) {
            val norm = StringUtils.normalizeArabic(existingCustomers[i].name.trim()).lowercase(Locale.ROOT)
            if (norm.isNotEmpty()) {
                set.add(norm)
            }
        }
        set
    }
    val normalizedInputName = remember(nameStr) {
        StringUtils.normalizeArabic(nameStr.trim()).lowercase(Locale.ROOT)
    }
    val isDuplicateName = remember(normalizedInputName, normalizedExistingNames, isSavingCustomer) {
        !isSavingCustomer && normalizedInputName.isNotEmpty() && normalizedExistingNames.contains(normalizedInputName)
    }

    var selectedCalendar by remember { mutableStateOf(Calendar.getInstance()) }
    var showCustomDatePicker by remember { mutableStateOf(false) }

    if (showCustomDatePicker) {
        CustomDateTimePickerDialog(
            initialMillis = selectedCalendar.timeInMillis,
            onDismiss = { showCustomDatePicker = false },
            onDateTimeSelected = { millis ->
                selectedCalendar = (selectedCalendar.clone() as Calendar).apply { timeInMillis = millis }
                showCustomDatePicker = false
            }
        )
    }

    val haptic = LocalHapticFeedback.current
    val focusRequester = remember { FocusRequester() }
    val phoneFocusRequester = remember { FocusRequester() }
    val initialAmountFocusRequester = remember { FocusRequester() }
    val notesFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current

    val onSanitizedInitialAmountChange: (String) -> Unit = { raw ->
        HabayebMathHelper.sanitizeAmountInput(raw)?.let { cleaned ->
            initialAmountStr = cleaned
        }
    }

    val launchContactPicker = rememberContactPicker { name, phone ->
        if (name.isNotBlank()) nameStr = name
        if (phone.isNotBlank()) phoneStr = phone
    }

    com.smartledger.aldaftar.ui.components.MizanAnimatedDialog(
        onDismissRequest = onDismiss
    ) { dismissDialog ->
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                shape = MizanDialogTokens.shape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .widthIn(max = MizanDialogTokens.compactMaxWidth)
                    .fillMaxWidth(0.94f)
                    .imePadding()
                    .padding(2.dp)
            ) {
                Crossfade(
                    targetState = showRateSetupOverlay,
                    label = "CustomerFormTransition",
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = com.smartledger.aldaftar.ui.theme.MizanAnimationTokens.DURATION_CROSSFADE,
                        easing = com.smartledger.aldaftar.ui.theme.MizanAnimationTokens.easeInOut
                    )
                ) { isSetup ->
                    if (isSetup) {
                        BackHandler {
                            showRateSetupOverlay = false
                            applyExchangeRate = false
                        }
                        ExchangeRateSetupContent(
                            selectedCurrency = selectedTransactionCurrency,
                            rateTargetCurrency = currencySymbol,
                            initialRateStr = tempRateStr,
                            activeThemeColor = dynamicThemeColor,
                            onDismiss = {
                                showRateSetupOverlay = false
                                applyExchangeRate = false
                            },
                            onConfirm = { newRate ->
                                manualEditedRateStr = FinancialPolicy.normalizeRate(newRate).toPlainString()
                                val newSettings = settings.copy(
                                    exchangeRatesJson = ExchangeRateHelper.setRate(settings.exchangeRatesJson, selectedTransactionCurrency, currencySymbol, newRate)
                                )
                                viewModel.saveSettings(newSettings)
                                applyExchangeRate = true
                                showRateSetupOverlay = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = dismissDialog, modifier = Modifier.size(48.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(id = R.string.desc_close),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(id = R.string.dialog_title_add_account),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    fontFamily = CairoFontFamily,
                                    color = dynamicThemeColor,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.size(48.dp))
                            }

                            val performSave: () -> Unit = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val formData = AddCustomerFormData(
                                    nameStr = nameStr,
                                    phoneStr = phoneStr,
                                    notesStr = notesStr,
                                    initialAmountStr = initialAmountStr,
                                    initialType = initialType,
                                    selectedTransactionCurrency = selectedTransactionCurrency,
                                    currencySymbol = currencySymbol,
                                    applyExchangeRate = applyExchangeRate,
                                    selectedCalendar = selectedCalendar,
                                    settingsRate = settingsRate,
                                    isDuplicateName = isDuplicateName,
                                    categoryId = selectedCategoryId
                                )
                                coroutineScope.launch {
                                    AddCustomerSaveHelper.handleSave(
                                        context = context,
                                        viewModel = viewModel,
                                        formData = formData,
                                        onIsSavingChange = { isSavingCustomer = it },
                                        onShowRateSetup = { rate ->
                                            tempRateStr = rate
                                            showRateSetupOverlay = true
                                        },
                                        onSuccess = onCustomerAdded,
                                        onDismiss = dismissDialog
                                    )
                                }
                            }

                            AddCustomerFormFields(
                                nameStr = nameStr,
                                onNameChange = { nameStr = it },
                                phoneStr = phoneStr,
                                onPhoneChange = { phoneStr = it },
                                notesStr = notesStr,
                                onNotesChange = { notesStr = it },
                                initialAmountStr = initialAmountStr,
                                onInitialAmountChange = onSanitizedInitialAmountChange,
                                isDuplicateName = isDuplicateName,
                                selectedTransactionCurrency = selectedTransactionCurrency,
                                activeThemeColor = dynamicThemeColor,
                                onCalculatorClick = { showCalculator = true },
                                onCalendarClick = {
                                    focusManager.clearFocus()
                                    softwareKeyboardController?.hide()
                                    showCustomDatePicker = true
                                },
                                onContactPickerClick = { launchContactPicker() },
                                onDone = {
                                    focusManager.clearFocus()
                                    softwareKeyboardController?.hide()
                                },
                                focusRequester = focusRequester,
                                initialAmountFocusRequester = initialAmountFocusRequester,
                                notesFocusRequester = notesFocusRequester,
                                phoneFocusRequester = phoneFocusRequester
                            )

                            if (customCategories.isNotEmpty()) {
                                AddCustomerCategoryRow(
                                    categories = customCategories,
                                    selectedCategoryId = selectedCategoryId,
                                    activeThemeColor = dynamicThemeColor,
                                    onSelectCategory = { selectedCategoryId = it }
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            AddCustomerTypeAndCurrencySelector(
                                currencySymbol = currencySymbol,
                                selectedTransactionCurrency = selectedTransactionCurrency,
                                onCurrencySelected = {
                                    selectedTransactionCurrency = it
                                    applyExchangeRate = false
                                    manualEditedRateStr = null
                                },
                                applyExchangeRate = applyExchangeRate,
                                onApplyExchangeRateChange = { applyExchangeRate = it },
                                initialType = initialType,
                                onTypeSelected = { initialType = it },
                                isSavingCustomer = isSavingCustomer,
                                onSaveClick = performSave,
                                activeThemeColor = dynamicThemeColor,
                                exchangeRatesJson = settings.exchangeRatesJson,
                                onRequestRateSetup = { rate ->
                                    tempRateStr = rate
                                    showRateSetupOverlay = true
                                },
                                manualOverrideRate = manualOverrideRate
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCalculator) {
        CalculatorDialog(
            onDismiss = { showCalculator = false },
            onValueConfirmed = { value ->
                val normalized = FinancialPolicy.normalize(value).stripTrailingZeros()
                initialAmountStr = if (normalized.compareTo(BigDecimal.ZERO) == 0) {
                    "0"
                } else if (normalized.scale() <= 0) {
                    normalized.toBigInteger().toString()
                } else {
                    normalized.toPlainString()
                }
                showCalculator = false
            },
            activeThemeColor = dynamicThemeColor,
            activeSubColor = activeSubColor
        )
    }
}

@Composable
private fun AddCustomerCategoryRow(
    categories: List<com.smartledger.aldaftar.data.local.entities.CustomCategory>,
    selectedCategoryId: Int?,
    activeThemeColor: Color,
    onSelectCategory: (Int?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(id = R.string.habayeb_category_assign_label),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = CairoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                val isSelected = selectedCategoryId == null
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectCategory(null) },
                    label = {
                        Text(
                            text = stringResource(id = R.string.habayeb_category_none),
                            fontSize = 11.sp,
                            fontFamily = CairoFontFamily,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activeThemeColor.copy(alpha = 0.16f),
                        selectedLabelColor = activeThemeColor
                    ),
                    modifier = Modifier.height(48.dp)
                )
            }
            items(categories.size, key = { categories[it].id }) { idx ->
                val cat = categories[idx]
                val isSelected = selectedCategoryId == cat.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectCategory(cat.id) },
                    label = {
                        Text(
                            text = cat.name,
                            fontSize = 11.sp,
                            fontFamily = CairoFontFamily,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activeThemeColor.copy(alpha = 0.16f),
                        selectedLabelColor = activeThemeColor
                    ),
                    modifier = Modifier.height(48.dp)
                )
            }
        }
    }
}
