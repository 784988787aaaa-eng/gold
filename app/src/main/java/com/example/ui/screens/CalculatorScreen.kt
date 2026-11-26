package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.ArabicNumberNormalizer
import com.example.domain.ConversionMode
import com.example.ui.components.AutoFitNumberText
import com.example.ui.components.CompactMetricCell
import com.example.ui.components.EngineeringSectionCard
import com.example.ui.components.KaratSegmentedSelector
import com.example.ui.components.PrecisionNumericField
import com.example.ui.state.GoldUiState
import com.example.ui.theme.LocalGoldSemanticColors
import java.math.BigDecimal

@Composable
fun CalculatorScreen(
  uiState: GoldUiState,
  snackbarHostState: SnackbarHostState,
  onOuncePriceChanged: (String) -> Unit,
  onUsdRateChanged: (String) -> Unit,
  onMakingFeeChanged: (String) -> Unit,
  onKaratSelected: (Int) -> Unit,
  onWeightChanged: (String) -> Unit,
  onAmountChanged: (String) -> Unit,
  onSwapMode: () -> Unit,
  onOldPurchaseChanged: (String) -> Unit,
  onNewRecordClick: () -> Unit,
  onSaveClick: () -> Unit,
  onRecordsClick: () -> Unit,
  onShareClick: () -> Unit,
) {
  val semanticColors = LocalGoldSemanticColors.current

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding().imePadding(),
      )
    },
    topBar = {
      CompactCalculatorTopBar(
        isDirty = uiState.isDirty,
        onNewRecordClick = onNewRecordClick,
        onSaveClick = onSaveClick,
        onRecordsClick = onRecordsClick,
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding()
          .imePadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // 1. Base Inputs Card (2 compact rows: Ounce+USD, MakingFee+Karat)
        EngineeringSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PrecisionNumericField(
              value = uiState.ouncePriceInput,
              onValueChange = onOuncePriceChanged,
              label = stringResource(R.string.label_ounce_usd),
              testTag = "ounce_price_input",
              modifier = Modifier.weight(1f),
            )
            PrecisionNumericField(
              value = uiState.usdRateInput,
              onValueChange = onUsdRateChanged,
              label = stringResource(R.string.label_dollar_local),
              testTag = "usd_rate_input",
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            PrecisionNumericField(
              value = uiState.makingFeeInput,
              onValueChange = onMakingFeeChanged,
              label = stringResource(R.string.label_making_fee),
              testTag = "making_fee_input",
              modifier = Modifier.weight(0.40f),
            )
            KaratSegmentedSelector(
              selectedKarat = uiState.selectedKarat,
              onKaratSelected = onKaratSelected,
              modifier = Modifier.weight(0.60f),
            )
          }
        }

        // 2. Bidirectional Conversion & Wide Non-Truncating Summary Readouts Card
        EngineeringSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            PrecisionNumericField(
              value = uiState.weightDisplayText,
              onValueChange = onWeightChanged,
              label = stringResource(R.string.label_weight_grams),
              testTag = "weight_grams_input",
              isActiveHighlight = uiState.conversionMode == ConversionMode.WEIGHT_TO_AMOUNT,
              modifier = Modifier.weight(0.39f),
            )

            Surface(
              modifier =
                Modifier
                  .size(width = 36.dp, height = 46.dp)
                  .clip(MaterialTheme.shapes.small)
                  .clickable(onClick = onSwapMode)
                  .testTag("swap_conversion_button"),
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.SwapHoriz,
                  contentDescription = stringResource(R.string.action_swap_mode),
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            PrecisionNumericField(
              value = uiState.amountDisplayText,
              onValueChange = onAmountChanged,
              label = stringResource(R.string.label_amount_local),
              testTag = "amount_local_input",
              isActiveHighlight = uiState.conversionMode == ConversionMode.AMOUNT_TO_WEIGHT,
              modifier = Modifier.weight(0.61f),
            )
          }

          // Two wide gram price cells (50% / 50%) so neither label nor amount ever clips
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CompactMetricCell(
              label = stringResource(R.string.summary_raw_gram),
              value = ArabicNumberNormalizer.formatCurrency(uiState.result.rawGramPriceLocal),
              modifier = Modifier.weight(1f),
            )
            CompactMetricCell(
              label = stringResource(R.string.summary_gram_with_fee),
              value = ArabicNumberNormalizer.formatCurrency(uiState.result.gramPriceWithFeeLocal),
              modifier = Modifier.weight(1f),
            )
          }

          // Full-width Hero Final Total row + Share button
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              modifier = Modifier.weight(1f).height(42.dp),
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.summary_final_total),
                  style =
                    MaterialTheme.typography.labelMedium.copy(
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.SemiBold,
                    ),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  maxLines = 1,
                )
                Spacer(modifier = Modifier.width(8.dp))
                AutoFitNumberText(
                  text = ArabicNumberNormalizer.formatCurrency(uiState.result.finalTotalLocal),
                  baseStyle =
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  maxFontSize = 17.sp,
                  minFontSize = 10.sp,
                  alignment = Alignment.CenterStart,
                  modifier = Modifier.weight(1f),
                )
              }
            }

            Surface(
              modifier =
                Modifier
                  .size(width = 42.dp, height = 42.dp)
                  .clip(MaterialTheme.shapes.small)
                  .clickable(onClick = onShareClick)
                  .testTag("share_current_button"),
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, semanticColors.hairlineBorder),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = stringResource(R.string.action_share),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        // 3. Profit & Loss Difference Row Card (Input + Instant Auto-Fit Result)
        EngineeringSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            PrecisionNumericField(
              value = uiState.oldPurchasePriceInput,
              onValueChange = onOldPurchaseChanged,
              label = stringResource(R.string.label_old_purchase_price),
              testTag = "old_purchase_price_input",
              imeAction = ImeAction.Done,
              modifier = Modifier.weight(0.45f),
            )

            val profitLoss = uiState.result.profitLoss
            if (profitLoss != null) {
              val isProfit = profitLoss.differenceLocal > BigDecimal.ZERO
              val isLoss = profitLoss.differenceLocal < BigDecimal.ZERO
              val containerColor =
                when {
                  isProfit -> semanticColors.profitContainer
                  isLoss -> semanticColors.lossContainer
                  else -> MaterialTheme.colorScheme.surfaceVariant
                }
              val textColor =
                when {
                  isProfit -> semanticColors.profitText
                  isLoss -> semanticColors.lossText
                  else -> MaterialTheme.colorScheme.onSurface
                }
              val badgeText =
                when {
                  isProfit -> stringResource(R.string.profit_badge)
                  isLoss -> stringResource(R.string.loss_badge)
                  else -> stringResource(R.string.breakeven_badge)
                }
              val signPrefix = if (isProfit) "+" else ""

              Surface(
                modifier =
                  Modifier
                    .weight(0.55f)
                    .height(46.dp)
                    .testTag("profit_loss_summary_card"),
                shape = MaterialTheme.shapes.small,
                color = containerColor,
                border = BorderStroke(1.dp, textColor.copy(alpha = 0.3f)),
              ) {
                Column(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 3.dp),
                  verticalArrangement = Arrangement.Center,
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = badgeText,
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold,
                        ),
                      color = textColor,
                    )
                    AutoFitNumberText(
                      text =
                        "$signPrefix${
                          ArabicNumberNormalizer.formatPercent(profitLoss.percentChange)
                        }%",
                      baseStyle =
                        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = textColor,
                      maxFontSize = 10.5.sp,
                      minFontSize = 8.5.sp,
                      alignment = Alignment.CenterStart,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  AutoFitNumberText(
                    text =
                      "$signPrefix${
                        ArabicNumberNormalizer.formatCurrency(profitLoss.differenceLocal)
                      }",
                    baseStyle =
                      MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = textColor,
                    maxFontSize = 14.sp,
                    minFontSize = 9.sp,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            } else {
              Surface(
                modifier = Modifier.weight(0.55f).height(46.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, semanticColors.hairlineBorder),
              ) {
                Column(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 3.dp),
                  verticalArrangement = Arrangement.Center,
                ) {
                  Text(
                    text = stringResource(R.string.summary_raw_total),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = semanticColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  AutoFitNumberText(
                    text = ArabicNumberNormalizer.formatCurrency(uiState.result.rawTotalLocal),
                    baseStyle =
                      MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 14.sp,
                    minFontSize = 9.sp,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CompactCalculatorTopBar(
  isDirty: Boolean,
  onNewRecordClick: () -> Unit,
  onSaveClick: () -> Unit,
  onRecordsClick: () -> Unit,
) {
  val semanticColors = LocalGoldSemanticColors.current

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
      Row(
        modifier = Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
          )
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CompactTopAction(
            text = stringResource(R.string.action_new_record),
            icon = Icons.Rounded.Add,
            onClick = onNewRecordClick,
            isPrimary = false,
            modifier = Modifier.testTag("new_record_button"),
          )
          CompactTopAction(
            text = stringResource(R.string.action_save),
            icon = Icons.Rounded.BookmarkBorder,
            showDot = isDirty,
            onClick = onSaveClick,
            isPrimary = true,
            modifier = Modifier.testTag("save_record_button"),
          )
          CompactTopAction(
            text = stringResource(R.string.action_records),
            icon = Icons.Rounded.History,
            onClick = onRecordsClick,
            isPrimary = false,
            modifier = Modifier.testTag("open_records_button"),
          )
        }
      }
      HorizontalDivider(color = semanticColors.hairlineBorder)
    }
  }
}

@Composable
private fun CompactTopAction(
  text: String,
  icon: ImageVector,
  onClick: () -> Unit,
  isPrimary: Boolean,
  modifier: Modifier = Modifier,
  showDot: Boolean = false,
) {
  val bg =
    if (isPrimary) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }
  val fg =
    if (isPrimary) {
      MaterialTheme.colorScheme.onPrimary
    } else {
      MaterialTheme.colorScheme.onSurface
    }

  Box(
    modifier =
      modifier
        .height(44.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier.height(34.dp),
      shape = RoundedCornerShape(8.dp),
      color = bg,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
          text = text,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            ),
          color = fg,
          maxLines = 1,
        )
        if (showDot) {
          Spacer(modifier = Modifier.width(3.dp))
          Box(
            modifier =
              Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(fg),
          )
        }
      }
    }
  }
}
