package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ConversionMode
import com.example.domain.GoldConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.calculatorDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "gold_calculator_prefs")

data class CalculatorDraft(
  val ouncePriceUsd: String = "",
  val usdRateLocal: String = "",
  val makingFeePerGram: String = "",
  val karat: Int = GoldConstants.DEFAULT_KARAT,
  val conversionMode: ConversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
  val weightInput: String = "",
  val amountInput: String = "",
  val oldPurchasePrice: String = "",
  val activeRecordId: Long? = null,
  val activeRecordTitle: String = "",
  val isDirty: Boolean = false,
)

class CalculatorPreferencesRepository(private val context: Context) {

  private object Keys {
    val OUNCE_PRICE_USD = stringPreferencesKey("ounce_price_usd")
    val USD_RATE_LOCAL = stringPreferencesKey("usd_rate_local")
    val MAKING_FEE_PER_GRAM = stringPreferencesKey("making_fee_per_gram")
    val SELECTED_KARAT = intPreferencesKey("selected_karat")
    val CONVERSION_MODE = stringPreferencesKey("conversion_mode")
    val WEIGHT_INPUT = stringPreferencesKey("weight_input")
    val AMOUNT_INPUT = stringPreferencesKey("amount_input")
    val OLD_PURCHASE_PRICE = stringPreferencesKey("old_purchase_price")
    val ACTIVE_RECORD_ID = longPreferencesKey("active_record_id")
    val ACTIVE_RECORD_TITLE = stringPreferencesKey("active_record_title")
    val IS_DIRTY = booleanPreferencesKey("is_dirty")
  }

  val draftFlow: Flow<CalculatorDraft> =
    context.calculatorDataStore.data.map { prefs ->
      val rawKarat = prefs[Keys.SELECTED_KARAT] ?: GoldConstants.DEFAULT_KARAT
      val validKarat =
        if (rawKarat in GoldConstants.SUPPORTED_KARATS) rawKarat else GoldConstants.DEFAULT_KARAT
      val modeName = prefs[Keys.CONVERSION_MODE] ?: ConversionMode.WEIGHT_TO_AMOUNT.name
      val mode =
        ConversionMode.entries.firstOrNull { it.name == modeName }
          ?: ConversionMode.WEIGHT_TO_AMOUNT
      val rawRecordId = prefs[Keys.ACTIVE_RECORD_ID] ?: -1L
      CalculatorDraft(
        ouncePriceUsd = prefs[Keys.OUNCE_PRICE_USD] ?: "",
        usdRateLocal = prefs[Keys.USD_RATE_LOCAL] ?: "",
        makingFeePerGram = prefs[Keys.MAKING_FEE_PER_GRAM] ?: "",
        karat = validKarat,
        conversionMode = mode,
        weightInput = prefs[Keys.WEIGHT_INPUT] ?: "",
        amountInput = prefs[Keys.AMOUNT_INPUT] ?: "",
        oldPurchasePrice = prefs[Keys.OLD_PURCHASE_PRICE] ?: "",
        activeRecordId = if (rawRecordId > 0L) rawRecordId else null,
        activeRecordTitle = prefs[Keys.ACTIVE_RECORD_TITLE] ?: "",
        isDirty = prefs[Keys.IS_DIRTY] ?: false,
      )
    }

  suspend fun saveDraft(draft: CalculatorDraft) {
    context.calculatorDataStore.edit { prefs ->
      prefs[Keys.OUNCE_PRICE_USD] = draft.ouncePriceUsd
      prefs[Keys.USD_RATE_LOCAL] = draft.usdRateLocal
      prefs[Keys.MAKING_FEE_PER_GRAM] = draft.makingFeePerGram
      prefs[Keys.SELECTED_KARAT] = draft.karat
      prefs[Keys.CONVERSION_MODE] = draft.conversionMode.name
      prefs[Keys.WEIGHT_INPUT] = draft.weightInput
      prefs[Keys.AMOUNT_INPUT] = draft.amountInput
      prefs[Keys.OLD_PURCHASE_PRICE] = draft.oldPurchasePrice
      prefs[Keys.ACTIVE_RECORD_ID] = draft.activeRecordId ?: -1L
      prefs[Keys.ACTIVE_RECORD_TITLE] = draft.activeRecordTitle
      prefs[Keys.IS_DIRTY] = draft.isDirty
    }
  }
}
