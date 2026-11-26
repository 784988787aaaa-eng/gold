package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.CalculationRecordEntity
import com.example.domain.ArabicNumberNormalizer
import com.example.ui.components.AutoFitNumberText
import com.example.ui.theme.LocalGoldSemanticColors
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordsScreen(
  records: List<CalculationRecordEntity>,
  activeRecordId: Long?,
  snackbarHostState: SnackbarHostState,
  onBackClick: () -> Unit,
  onRecordClick: (Long) -> Unit,
  onShareRecord: (CalculationRecordEntity) -> Unit,
  onDeleteRecord: (Long) -> Unit,
) {
  val semanticColors = LocalGoldSemanticColors.current

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding(),
      )
    },
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
      ) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              IconButton(
                onClick = onBackClick,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("records_back_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = stringResource(R.string.action_back),
                )
              }
              Text(
                text = stringResource(R.string.records_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.padding(end = 8.dp),
            ) {
              Text(
                text = records.size.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
          HorizontalDivider(color = semanticColors.hairlineBorder)
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (records.isEmpty()) {
        Column(
          modifier =
            Modifier
              .fillMaxSize()
              .padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = stringResource(R.string.records_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.records_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = semanticColors.mutedText,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(records, key = { it.id }) { record ->
            SavedRecordCard(
              record = record,
              isActive = record.id == activeRecordId,
              onClick = { onRecordClick(record.id) },
              onShareClick = { onShareRecord(record) },
              onDeleteClick = { onDeleteRecord(record.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SavedRecordCard(
  record: CalculationRecordEntity,
  isActive: Boolean,
  onClick: () -> Unit,
  onShareClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val semanticColors = LocalGoldSemanticColors.current
  val borderColor =
    if (isActive) MaterialTheme.colorScheme.primary else semanticColors.hairlineBorder

  val dateText = formatRecordTimestamp(record.updatedAtMillis)
  val weightFormatted = safeFormatWeight(record.weightGrams)
  val totalFormatted = safeFormatCurrency(record.finalTotalLocal)
  val profitDiff = safeParseBigDecimal(record.profitLossLocal)
  val profitPercent = safeParseBigDecimal(record.profitLossPercent)

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("saved_record_card_${record.id}"),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
    tonalElevation = if (isActive) 3.dp else 1.dp,
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = record.title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (isActive) {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = stringResource(R.string.record_active_badge),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
              text = dateText,
              style = MaterialTheme.typography.labelSmall,
              color = semanticColors.mutedText,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onShareClick,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("share_record_${record.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = stringResource(R.string.action_share),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = onDeleteClick,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("delete_record_${record.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = stringResource(R.string.action_delete),
              tint = semanticColors.mutedText,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        RecordMetaChip(
          label = stringResource(R.string.label_karat),
          value = record.karat.toString(),
          modifier = Modifier.weight(1f),
        )
        RecordMetaChip(
          label = stringResource(R.string.label_weight_grams),
          value = weightFormatted,
          modifier = Modifier.weight(1f),
        )
        RecordMetaChip(
          label = stringResource(R.string.summary_final_total),
          value = totalFormatted,
          modifier = Modifier.weight(1.35f),
        )
      }

      if (profitDiff != null && profitPercent != null) {
        val isProfit = profitDiff > BigDecimal.ZERO
        val isLoss = profitDiff < BigDecimal.ZERO
        val bg =
          when {
            isProfit -> semanticColors.profitContainer
            isLoss -> semanticColors.lossContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
          }
        val fg =
          when {
            isProfit -> semanticColors.profitText
            isLoss -> semanticColors.lossText
            else -> MaterialTheme.colorScheme.onSurface
          }
        val sign = if (isProfit) "+" else ""

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.small,
          color = bg,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.profit_result_label),
              style = MaterialTheme.typography.labelMedium,
              color = fg,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Text(
                text =
                  "$sign${ArabicNumberNormalizer.formatCurrency(profitDiff)} ($sign${
                    ArabicNumberNormalizer.formatPercent(profitPercent)
                  }%)",
                style = MaterialTheme.typography.labelLarge,
                color = fg,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RecordMetaChip(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val semanticColors = LocalGoldSemanticColors.current
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = semanticColors.mutedText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      AutoFitNumberText(
        text = value,
        baseStyle = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxFontSize = 13.5.sp,
        minFontSize = 9.sp,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

private fun formatRecordTimestamp(millis: Long): String {
  val formatter = SimpleDateFormat("yyyy/MM/dd · HH:mm", Locale.US)
  return formatter.format(Date(millis))
}

private fun safeParseBigDecimal(raw: String?): BigDecimal? {
  if (raw.isNullOrBlank()) return null
  return try {
    BigDecimal(raw)
  } catch (_: NumberFormatException) {
    null
  }
}

private fun safeFormatCurrency(raw: String): String {
  val bd = safeParseBigDecimal(raw) ?: return raw
  return ArabicNumberNormalizer.formatCurrency(bd)
}

private fun safeFormatWeight(raw: String): String {
  val bd = safeParseBigDecimal(raw) ?: return raw
  return ArabicNumberNormalizer.formatWeight(bd)
}
