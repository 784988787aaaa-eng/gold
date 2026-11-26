package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecordsRepository
import com.example.data.local.CalculationRecordEntity
import com.example.data.local.GoldDatabase
import com.example.data.preferences.CalculatorDraft
import com.example.data.preferences.CalculatorPreferencesRepository
import com.example.domain.ArabicNumberNormalizer
import com.example.domain.ConversionMode
import com.example.domain.GoldCalculationInput
import com.example.domain.GoldCalculationResult
import com.example.domain.GoldCalculatorEngine
import com.example.domain.GoldConstants
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PendingGuardAction {
  data object StartNewRecord : PendingGuardAction
  data class LoadRecord(val recordId: Long) : PendingGuardAction
}

sealed interface GoldUiEvent {
  data class ShowMessage(val message: String) : GoldUiEvent
  data object NavigateToCalculator : GoldUiEvent
}

data class GoldUiState(
  val isLoaded: Boolean = false,
  val ouncePriceInput: String = "",
  val usdRateInput: String = "",
  val makingFeeInput: String = "",
  val selectedKarat: Int = GoldConstants.DEFAULT_KARAT,
  val conversionMode: ConversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
  val weightInput: String = "",
  val amountInput: String = "",
  val oldPurchasePriceInput: String = "",
  val activeRecordId: Long? = null,
  val activeRecordTitle: String = "",
  val isDirty: Boolean = false,
  val showSaveDialog: Boolean = false,
  val pendingGuardAction: PendingGuardAction? = null,
  val result: GoldCalculationResult =
    GoldCalculatorEngine.calculate(
      GoldCalculationInput(
        ouncePriceUsd = BigDecimal.ZERO,
        usdRateLocal = BigDecimal.ZERO,
        makingFeePerGram = BigDecimal.ZERO,
        karat = GoldConstants.DEFAULT_KARAT,
        conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
        weightGramsInput = BigDecimal.ZERO,
        amountLocalInput = BigDecimal.ZERO,
        oldPurchasePriceLocal = null,
      )
    ),
) {
  val weightDisplayText: String
    get() =
      when (conversionMode) {
        ConversionMode.WEIGHT_TO_AMOUNT -> weightInput
        ConversionMode.AMOUNT_TO_WEIGHT ->
          if (result.effectiveWeightGrams > BigDecimal.ZERO) {
            ArabicNumberNormalizer.toPlainEditable(result.effectiveWeightGrams, maxScale = 4)
          } else {
            ""
          }
      }

  val amountDisplayText: String
    get() =
      when (conversionMode) {
        ConversionMode.AMOUNT_TO_WEIGHT -> amountInput
        ConversionMode.WEIGHT_TO_AMOUNT ->
          if (result.finalTotalLocal > BigDecimal.ZERO) {
            ArabicNumberNormalizer.toPlainEditable(result.finalTotalLocal, maxScale = 2)
          } else {
            ""
          }
      }
}

class GoldViewModel(application: Application) : AndroidViewModel(application) {

  private val prefsRepo = CalculatorPreferencesRepository(application)
  private val recordsRepo =
    RecordsRepository(GoldDatabase.getInstance(application).calculationRecordDao())

  private val _uiState = MutableStateFlow(GoldUiState())
  val uiState: StateFlow<GoldUiState> = _uiState.asStateFlow()

  val savedRecords: StateFlow<List<CalculationRecordEntity>> =
    recordsRepo.allRecords.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  private val _events = MutableSharedFlow<GoldUiEvent>()
  val events: SharedFlow<GoldUiEvent> = _events.asSharedFlow()

  init {
    viewModelScope.launch {
      val draft = prefsRepo.draftFlow.first()
      val initialState = recalculate(
        GoldUiState(
          isLoaded = true,
          ouncePriceInput = draft.ouncePriceUsd,
          usdRateInput = draft.usdRateLocal,
          makingFeeInput = draft.makingFeePerGram,
          selectedKarat = draft.karat,
          conversionMode = draft.conversionMode,
          weightInput = draft.weightInput,
          amountInput = draft.amountInput,
          oldPurchasePriceInput = draft.oldPurchasePrice,
          activeRecordId = draft.activeRecordId,
          activeRecordTitle = draft.activeRecordTitle,
          isDirty = draft.isDirty,
        )
      )
      _uiState.value = initialState
    }
  }

  fun onOuncePriceChanged(raw: String) {
    val normalized = ArabicNumberNormalizer.normalizeDecimalInput(raw)
    updateAndPersist {
      copy(
        ouncePriceInput = normalized,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(ounce = normalized),
      )
    }
  }

  fun onUsdRateChanged(raw: String) {
    val normalized = ArabicNumberNormalizer.normalizeDecimalInput(raw)
    updateAndPersist {
      copy(
        usdRateInput = normalized,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(usd = normalized),
      )
    }
  }

  fun onMakingFeeChanged(raw: String) {
    val normalized = ArabicNumberNormalizer.normalizeDecimalInput(raw)
    updateAndPersist {
      copy(
        makingFeeInput = normalized,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(fee = normalized),
      )
    }
  }

  fun onKaratSelected(karat: Int) {
    if (karat !in GoldConstants.SUPPORTED_KARATS) return
    updateAndPersist {
      copy(
        selectedKarat = karat,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(),
      )
    }
  }

  fun onWeightChanged(raw: String) {
    val normalized = ArabicNumberNormalizer.normalizeDecimalInput(raw)
    updateAndPersist {
      val nextWeight = normalized
      copy(
        conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
        weightInput = nextWeight,
        amountInput = if (nextWeight.isEmpty()) "" else amountInput,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(weight = nextWeight),
      )
    }
  }

  fun onAmountChanged(raw: String) {
    val normalized = ArabicNumberNormalizer.normalizeDecimalInput(raw)
    updateAndPersist {
      val nextAmount = normalized
      copy(
        conversionMode = ConversionMode.AMOUNT_TO_WEIGHT,
        amountInput = nextAmount,
        weightInput = if (nextAmount.isEmpty()) "" else weightInput,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(amount = nextAmount),
      )
    }
  }

  fun onOldPurchasePriceChanged(raw: String) {
    val normalized = ArabicNumberNormalizer.normalizeDecimalInput(raw)
    updateAndPersist {
      copy(
        oldPurchasePriceInput = normalized,
        isDirty = activeRecordId != null || hasSubstantiveCalculationData(oldPurchase = normalized),
      )
    }
  }

  fun onSwapConversionMode() {
    updateAndPersist {
      when (conversionMode) {
        ConversionMode.WEIGHT_TO_AMOUNT -> {
          val seedAmount =
            if (result.finalTotalLocal > BigDecimal.ZERO) {
              ArabicNumberNormalizer.toPlainEditable(result.finalTotalLocal, maxScale = 2)
            } else {
              amountInput
            }
          copy(
            conversionMode = ConversionMode.AMOUNT_TO_WEIGHT,
            amountInput = seedAmount,
          )
        }

        ConversionMode.AMOUNT_TO_WEIGHT -> {
          val seedWeight =
            if (result.effectiveWeightGrams > BigDecimal.ZERO) {
              ArabicNumberNormalizer.toPlainEditable(result.effectiveWeightGrams, maxScale = 4)
            } else {
              weightInput
            }
          copy(
            conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
            weightInput = seedWeight,
          )
        }
      }
    }
  }

  fun openSaveDialog() {
    _uiState.update { it.copy(showSaveDialog = true) }
  }

  fun dismissSaveDialog() {
    _uiState.update { it.copy(showSaveDialog = false) }
  }

  fun saveCurrentRecord(customTitle: String) {
    viewModelScope.launch {
      performSaveRecord(customTitle)
      _uiState.update { it.copy(showSaveDialog = false) }
      _events.emit(GoldUiEvent.ShowMessage("تم حفظ السجل بنجاح"))
    }
  }

  fun requestNewRecord() {
    val state = _uiState.value
    if (state.isDirty) {
      _uiState.update { it.copy(pendingGuardAction = PendingGuardAction.StartNewRecord) }
    } else {
      startNewRecordInternal()
    }
  }

  fun requestLoadRecord(recordId: Long) {
    val state = _uiState.value
    if (state.isDirty) {
      _uiState.update { it.copy(pendingGuardAction = PendingGuardAction.LoadRecord(recordId)) }
    } else {
      viewModelScope.launch {
        loadRecordInternal(recordId)
        _events.emit(GoldUiEvent.NavigateToCalculator)
      }
    }
  }

  fun confirmGuardSaveAndProceed() {
    val action = _uiState.value.pendingGuardAction ?: return
    viewModelScope.launch {
      performSaveRecord(_uiState.value.activeRecordTitle)
      _uiState.update { it.copy(pendingGuardAction = null) }
      executePendingAction(action)
    }
  }

  fun discardGuardChangesAndProceed() {
    val action = _uiState.value.pendingGuardAction ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(pendingGuardAction = null, isDirty = false) }
      executePendingAction(action)
    }
  }

  fun dismissDirtyGuard() {
    _uiState.update { it.copy(pendingGuardAction = null) }
  }

  fun deleteRecord(recordId: Long) {
    viewModelScope.launch {
      recordsRepo.deleteById(recordId)
      if (_uiState.value.activeRecordId == recordId) {
        updateAndPersist {
          copy(activeRecordId = null, activeRecordTitle = "", isDirty = false)
        }
      }
      _events.emit(GoldUiEvent.ShowMessage("تم حذف السجل"))
    }
  }

  fun buildShareTextForCurrent(): String {
    val state = _uiState.value
    val title = state.activeRecordTitle.ifBlank { "حساب الذهب" }
    return buildShareSummary(
      title = title,
      karat = state.result.karat,
      ounceUsd = state.ouncePriceInput.ifBlank { "0" },
      usdRate = state.usdRateInput.ifBlank { "0" },
      makingFee = state.makingFeeInput.ifBlank { "0" },
      rawGramPrice = ArabicNumberNormalizer.formatCurrency(state.result.rawGramPriceLocal),
      gramWithFeePrice = ArabicNumberNormalizer.formatCurrency(state.result.gramPriceWithFeeLocal),
      weightGrams = ArabicNumberNormalizer.formatWeight(state.result.effectiveWeightGrams),
      finalTotal = ArabicNumberNormalizer.formatCurrency(state.result.finalTotalLocal),
      rawTotal = ArabicNumberNormalizer.formatCurrency(state.result.rawTotalLocal),
      oldPurchase = state.oldPurchasePriceInput,
      profitDiff = state.result.profitLoss?.differenceLocal?.let { diff ->
        val sign = if (diff > BigDecimal.ZERO) "+" else ""
        "$sign${ArabicNumberNormalizer.formatCurrency(diff)}"
      },
      profitPercent = state.result.profitLoss?.percentChange?.let { pct ->
        val sign = if (pct > BigDecimal.ZERO) "+" else ""
        "$sign${ArabicNumberNormalizer.formatPercent(pct)}%"
      },
    )
  }

  fun buildShareTextForRecord(record: CalculationRecordEntity): String {
    val diffDecimal = record.profitLossLocal?.let { ArabicNumberNormalizer.parseNonNegative(it.removePrefix("-")) }
    val rawDiff = record.profitLossLocal?.let {
      try {
        BigDecimal(it)
      } catch (_: NumberFormatException) {
        null
      }
    }
    val rawPct = record.profitLossPercent?.let {
      try {
        BigDecimal(it)
      } catch (_: NumberFormatException) {
        null
      }
    }
    val diffText =
      rawDiff?.let {
        val sign = if (it > BigDecimal.ZERO) "+" else ""
        "$sign${ArabicNumberNormalizer.formatCurrency(it)}"
      }
    val pctText =
      rawPct?.let {
        val sign = if (it > BigDecimal.ZERO) "+" else ""
        "$sign${ArabicNumberNormalizer.formatPercent(it)}%"
      }
    val weightText =
      try {
        ArabicNumberNormalizer.formatWeight(BigDecimal(record.weightGrams))
      } catch (_: NumberFormatException) {
        record.weightGrams
      }
    val rawGramText =
      try {
        ArabicNumberNormalizer.formatCurrency(BigDecimal(record.rawGramPriceLocal))
      } catch (_: NumberFormatException) {
        record.rawGramPriceLocal
      }
    val feeGramText =
      try {
        ArabicNumberNormalizer.formatCurrency(BigDecimal(record.gramPriceWithFeeLocal))
      } catch (_: NumberFormatException) {
        record.gramPriceWithFeeLocal
      }
    val rawTotalText =
      try {
        ArabicNumberNormalizer.formatCurrency(BigDecimal(record.rawTotalLocal))
      } catch (_: NumberFormatException) {
        record.rawTotalLocal
      }
    val finalTotalText =
      try {
        ArabicNumberNormalizer.formatCurrency(BigDecimal(record.finalTotalLocal))
      } catch (_: NumberFormatException) {
        record.finalTotalLocal
      }

    // Keep diffDecimal unused warning away cleanly without relying on it
    diffDecimal?.let {}

    return buildShareSummary(
      title = record.title,
      karat = record.karat,
      ounceUsd = record.ouncePriceUsd.ifBlank { "0" },
      usdRate = record.usdRateLocal.ifBlank { "0" },
      makingFee = record.makingFeePerGram.ifBlank { "0" },
      rawGramPrice = rawGramText,
      gramWithFeePrice = feeGramText,
      weightGrams = weightText,
      finalTotal = finalTotalText,
      rawTotal = rawTotalText,
      oldPurchase = record.oldPurchasePriceLocal,
      profitDiff = diffText,
      profitPercent = pctText,
    )
  }

  private fun buildShareSummary(
    title: String,
    karat: Int,
    ounceUsd: String,
    usdRate: String,
    makingFee: String,
    rawGramPrice: String,
    gramWithFeePrice: String,
    weightGrams: String,
    finalTotal: String,
    rawTotal: String,
    oldPurchase: String,
    profitDiff: String?,
    profitPercent: String?,
  ): String = buildString {
    appendLine("حاسبة الذهب — $title")
    appendLine("━━━━━━━━━━━━━━")
    appendLine("العيار: $karat")
    appendLine("الأونصة: $ounceUsd $ | الدولار: $usdRate")
    appendLine("الزيادة/المصنعية: $makingFee")
    appendLine("سعر الجرام (صافي): $rawGramPrice")
    appendLine("سعر الجرام (شامل الزيادة): $gramWithFeePrice")
    appendLine("الوزن: $weightGrams جم")
    appendLine("الإجمالي النهائي: $finalTotal")
    if (profitDiff != null && profitPercent != null && oldPurchase.isNotBlank()) {
      appendLine("━━━━━━━━━━━━━━")
      appendLine("صافي القيمة اليوم: $rawTotal")
      appendLine("سعر الشراء القديم: $oldPurchase")
      appendLine("صافي الفارق: $profitDiff ($profitPercent)")
    }
  }.trim()

  private suspend fun executePendingAction(action: PendingGuardAction) {
    when (action) {
      is PendingGuardAction.StartNewRecord -> startNewRecordInternal()
      is PendingGuardAction.LoadRecord -> {
        loadRecordInternal(action.recordId)
        _events.emit(GoldUiEvent.NavigateToCalculator)
      }
    }
  }

  private fun startNewRecordInternal() {
    updateAndPersist {
      copy(
        selectedKarat = GoldConstants.DEFAULT_KARAT,
        conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
        weightInput = "",
        amountInput = "",
        oldPurchasePriceInput = "",
        activeRecordId = null,
        activeRecordTitle = "",
        isDirty = false,
      )
    }
    viewModelScope.launch {
      _events.emit(GoldUiEvent.ShowMessage("تم فتح سجل جديد (عيار 21)"))
    }
  }

  private suspend fun loadRecordInternal(recordId: Long) {
    val record = recordsRepo.getById(recordId) ?: return
    val mode =
      ConversionMode.entries.firstOrNull { it.name == record.conversionMode }
        ?: ConversionMode.WEIGHT_TO_AMOUNT

    val weightEditable =
      try {
        val bd = BigDecimal(record.weightGrams)
        if (bd > BigDecimal.ZERO) ArabicNumberNormalizer.toPlainEditable(bd, maxScale = 4) else ""
      } catch (_: NumberFormatException) {
        ""
      }

    val amountEditable =
      try {
        val bd = BigDecimal(record.finalTotalLocal)
        if (bd > BigDecimal.ZERO) ArabicNumberNormalizer.toPlainEditable(bd, maxScale = 2) else ""
      } catch (_: NumberFormatException) {
        ""
      }

    updateAndPersist {
      copy(
        ouncePriceInput = record.ouncePriceUsd,
        usdRateInput = record.usdRateLocal,
        makingFeeInput = record.makingFeePerGram,
        selectedKarat = record.karat,
        conversionMode = mode,
        weightInput = weightEditable,
        amountInput = amountEditable,
        oldPurchasePriceInput = record.oldPurchasePriceLocal,
        activeRecordId = record.id,
        activeRecordTitle = record.title,
        isDirty = false,
      )
    }
    _events.emit(GoldUiEvent.ShowMessage("تم تحميل السجل"))
  }

  private suspend fun performSaveRecord(requestedTitle: String) {
    val state = _uiState.value
    val now = System.currentTimeMillis()
    val resolvedTitle =
      requestedTitle.trim().ifEmpty {
        generateDefaultTitle(now)
      }

    val existingCreated =
      state.activeRecordId?.let { id -> recordsRepo.getById(id)?.createdAtMillis } ?: now

    val entity =
      CalculationRecordEntity(
        id = state.activeRecordId ?: 0L,
        title = resolvedTitle,
        ouncePriceUsd = state.ouncePriceInput,
        usdRateLocal = state.usdRateInput,
        makingFeePerGram = state.makingFeeInput,
        karat = state.result.karat,
        conversionMode = state.conversionMode.name,
        weightGrams = state.result.effectiveWeightGrams.toPlainString(),
        rawGramPriceLocal = state.result.rawGramPriceLocal.toPlainString(),
        gramPriceWithFeeLocal = state.result.gramPriceWithFeeLocal.toPlainString(),
        rawTotalLocal = state.result.rawTotalLocal.toPlainString(),
        finalTotalLocal = state.result.finalTotalLocal.toPlainString(),
        oldPurchasePriceLocal = state.oldPurchasePriceInput,
        profitLossLocal = state.result.profitLoss?.differenceLocal?.toPlainString(),
        profitLossPercent = state.result.profitLoss?.percentChange?.toPlainString(),
        createdAtMillis = existingCreated,
        updatedAtMillis = now,
      )

    val savedId = recordsRepo.saveRecord(entity)
    updateAndPersist {
      copy(
        activeRecordId = savedId,
        activeRecordTitle = resolvedTitle,
        isDirty = false,
      )
    }
  }

  private fun generateDefaultTitle(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
    return "سجل ${formatter.format(Date(timestampMillis))}"
  }

  private fun GoldUiState.hasSubstantiveCalculationData(
    ounce: String = ouncePriceInput,
    usd: String = usdRateInput,
    fee: String = makingFeeInput,
    weight: String = weightInput,
    amount: String = amountInput,
    oldPurchase: String = oldPurchasePriceInput,
  ): Boolean {
    return ounce.isNotBlank() ||
      usd.isNotBlank() ||
      fee.isNotBlank() ||
      weight.isNotBlank() ||
      amount.isNotBlank() ||
      oldPurchase.isNotBlank()
  }

  private fun updateAndPersist(transform: GoldUiState.() -> GoldUiState) {
    val updated = recalculate(_uiState.value.transform())
    _uiState.value = updated
    viewModelScope.launch {
      prefsRepo.saveDraft(
        CalculatorDraft(
          ouncePriceUsd = updated.ouncePriceInput,
          usdRateLocal = updated.usdRateInput,
          makingFeePerGram = updated.makingFeeInput,
          karat = updated.selectedKarat,
          conversionMode = updated.conversionMode,
          weightInput = updated.weightInput,
          amountInput = updated.amountInput,
          oldPurchasePrice = updated.oldPurchasePriceInput,
          activeRecordId = updated.activeRecordId,
          activeRecordTitle = updated.activeRecordTitle,
          isDirty = updated.isDirty,
        )
      )
    }
  }

  private fun recalculate(state: GoldUiState): GoldUiState {
    val input =
      GoldCalculationInput(
        ouncePriceUsd =
          ArabicNumberNormalizer.parseNonNegative(state.ouncePriceInput) ?: BigDecimal.ZERO,
        usdRateLocal =
          ArabicNumberNormalizer.parseNonNegative(state.usdRateInput) ?: BigDecimal.ZERO,
        makingFeePerGram =
          ArabicNumberNormalizer.parseNonNegative(state.makingFeeInput) ?: BigDecimal.ZERO,
        karat = state.selectedKarat,
        conversionMode = state.conversionMode,
        weightGramsInput =
          ArabicNumberNormalizer.parseNonNegative(state.weightInput) ?: BigDecimal.ZERO,
        amountLocalInput =
          ArabicNumberNormalizer.parseNonNegative(state.amountInput) ?: BigDecimal.ZERO,
        oldPurchasePriceLocal =
          ArabicNumberNormalizer.parseNonNegative(state.oldPurchasePriceInput),
      )
    return state.copy(result = GoldCalculatorEngine.calculate(input))
  }
}
