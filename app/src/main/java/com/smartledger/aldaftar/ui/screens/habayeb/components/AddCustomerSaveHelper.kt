package com.smartledger.aldaftar.ui.screens.habayeb.components

import android.content.Context
import android.widget.Toast
import com.smartledger.aldaftar.R
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.domain.model.FinancialPolicy
import com.smartledger.aldaftar.ui.helper.HabayebMathHelper
import com.smartledger.aldaftar.ui.screens.habayeb.utils.CurrencyConfig
import com.smartledger.aldaftar.ui.screens.habayeb.utils.ExchangeRateHelper
import com.smartledger.aldaftar.ui.viewmodel.HabayebFinanceViewModel
import kotlinx.coroutines.CancellationException
import java.math.BigDecimal
import java.util.Calendar
import java.util.UUID

data class AddCustomerFormData(
    val nameStr: String,
    val phoneStr: String,
    val notesStr: String,
    val initialAmountStr: String,
    val initialType: String?,
    val selectedTransactionCurrency: String,
    val currencySymbol: String,
    val applyExchangeRate: Boolean,
    val selectedCalendar: Calendar,
    val settingsRate: BigDecimal,
    val isDuplicateName: Boolean,
    val categoryId: Int? = null
)

object AddCustomerSaveHelper {
    suspend fun handleSave(
        context: Context,
        viewModel: HabayebFinanceViewModel,
        formData: AddCustomerFormData,
        onIsSavingChange: (Boolean) -> Unit,
        onShowRateSetup: (String) -> Unit,
        onSuccess: (String) -> Unit,
        onDismiss: () -> Unit
    ) {
        val nameStr = formData.nameStr
        val phoneStr = formData.phoneStr
        val notesStr = formData.notesStr
        val initialAmountStr = formData.initialAmountStr
        val currentType = formData.initialType
        val selectedTransactionCurrency = formData.selectedTransactionCurrency
        val currencySymbol = formData.currencySymbol
        val applyExchangeRate = formData.applyExchangeRate
        val selectedCalendar = formData.selectedCalendar
        val settingsRate = formData.settingsRate
        val isDuplicateName = formData.isDuplicateName

        if (nameStr.trim().isBlank()) {
            Toast.makeText(context, context.getString(R.string.habayeb_toast_enter_name), Toast.LENGTH_SHORT).show()
            return
        }
        if (isDuplicateName) {
            Toast.makeText(context, context.getString(R.string.habayeb_error_duplicate_name), Toast.LENGTH_SHORT).show()
            return
        }
        if (currentType == null) {
            Toast.makeText(context, context.getString(R.string.habayeb_toast_select_type), Toast.LENGTH_SHORT).show()
            return
        }
        val cleanAmountStr = HabayebMathHelper.normalizeAmountDigits(initialAmountStr).trim()
        if (cleanAmountStr.isBlank()) {
            Toast.makeText(context, context.getString(R.string.habayeb_required_field), Toast.LENGTH_SHORT).show()
            return
        }
        val actualInitialAmountBd = CurrencyConfig.parseBigDecimalOrNull(cleanAmountStr)?.let { FinancialPolicy.normalize(it) }
        if (actualInitialAmountBd == null) {
            Toast.makeText(context, context.getString(R.string.habayeb_toast_valid_amount), Toast.LENGTH_SHORT).show()
            return
        }
        if (actualInitialAmountBd < BigDecimal.ZERO) {
            Toast.makeText(context, context.getString(R.string.habayeb_toast_initial_amount_negative), Toast.LENGTH_SHORT).show()
            return
        }

        val isForeignSelected = selectedTransactionCurrency != currencySymbol
        if (isForeignSelected && applyExchangeRate) {
            val settings = viewModel.settingsState.value
            val hasStoredRate = ExchangeRateHelper.hasRate(settings.exchangeRatesJson, selectedTransactionCurrency, currencySymbol) ||
                settingsRate.compareTo(BigDecimal.ZERO) > 0
            if (!hasStoredRate) {
                onShowRateSetup("")
                return
            }
        }

        onIsSavingChange(true)
        val transactionTimestamp = selectedCalendar.timeInMillis / 1000
        val newCustomerId = "cust_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"

        try {
                    val newCustomer = HabayebCustomer(
                        id = newCustomerId,
                        name = nameStr.trim(),
                        phone = phoneStr.trim(),
                        notes = notesStr.trim(),
                        createdAt = transactionTimestamp,
                        initialType = currentType,
                        categoryId = formData.categoryId
                    )
                    val exchangeRateBd = if (isForeignSelected && applyExchangeRate) {
                        settingsRate
                    } else {
                        BigDecimal.ZERO
                    }
                    val finalEquivalentAmountBd = if (isForeignSelected && applyExchangeRate) {
                        CurrencyConfig.convertDirectedAmount(actualInitialAmountBd, selectedTransactionCurrency, currencySymbol, exchangeRateBd, selectedTransactionCurrency, currencySymbol)
                    } else {
                        BigDecimal.ZERO
                    }
                    val finalAmountBd = if (isForeignSelected && applyExchangeRate) finalEquivalentAmountBd else actualInitialAmountBd
                    val finalDetails = if (notesStr.trim().isBlank()) context.getString(R.string.habayeb_opening_balance_default_desc) else notesStr.trim()

                    val saved = viewModel.saveHabayebCustomer(
                        customer = newCustomer,
                        initialAmount = finalAmountBd,
                        initialType = currentType,
                        customTimestamp = transactionTimestamp,
                        initialDetails = CurrencyConfig.formatDescriptionWithCurrency(finalDetails, selectedTransactionCurrency),
                        isForeign = isForeignSelected,
                        currencyCode = selectedTransactionCurrency,
                        foreignAmount = actualInitialAmountBd,
                        exchangeRate = exchangeRateBd,
                        isRateCalculated = isForeignSelected && applyExchangeRate,
                        equivalentAmount = finalEquivalentAmountBd
                    )

                    if (saved) {
                        Toast.makeText(context, context.getString(R.string.habayeb_toast_save_success), Toast.LENGTH_SHORT).show()
                        onSuccess(newCustomerId)
                        onDismiss()
                    } else {
                        onIsSavingChange(false)
                    }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onIsSavingChange(false)
        }
    }
}
