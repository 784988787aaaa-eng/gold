package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.GoldConstants
import com.example.ui.theme.LocalGoldSemanticColors

@Composable
fun EngineeringSectionCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val semanticColors = LocalGoldSemanticColors.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
      content = content,
    )
  }
}

@Composable
fun PrecisionNumericField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  testTag: String,
  modifier: Modifier = Modifier,
  placeholder: String = "0",
  isActiveHighlight: Boolean = false,
  imeAction: ImeAction = ImeAction.Next,
) {
  val semanticColors = LocalGoldSemanticColors.current
  val focusManager = LocalFocusManager.current
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()

  val borderColor =
    when {
      isFocused -> MaterialTheme.colorScheme.primary
      isActiveHighlight -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
      else -> semanticColors.hairlineBorder
    }

  val containerColor =
    when {
      isFocused -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)
      isActiveHighlight -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f)
      else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    }

  Surface(
    modifier = modifier.fillMaxWidth().height(50.dp),
    shape = MaterialTheme.shapes.small,
    color = containerColor,
    border = BorderStroke(if (isFocused || isActiveHighlight) 1.25.dp else 1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = label,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontSize = 10.5.sp,
              lineHeight = 12.sp,
            ),
          color =
            if (isFocused || isActiveHighlight) {
              MaterialTheme.colorScheme.primary
            } else {
              semanticColors.mutedText
            },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.CenterStart,
        ) {
          if (value.isEmpty()) {
            Text(
              text = placeholder,
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontSize = 15.sp,
                  lineHeight = 18.sp,
                  fontWeight = FontWeight.Medium,
                  textDirection = TextDirection.Ltr,
                ),
              color = semanticColors.mutedText.copy(alpha = 0.45f),
            )
          }

          BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().testTag(testTag),
            singleLine = true,
            interactionSource = interactionSource,
            textStyle =
              MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                textDirection = TextDirection.Ltr,
                color = MaterialTheme.colorScheme.onSurface,
              ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = imeAction,
              ),
            keyboardActions =
              KeyboardActions(
                onDone = { focusManager.clearFocus() },
              ),
          )
        }
      }

      if (value.isNotEmpty()) {
        Box(
          modifier =
            Modifier
              .size(width = 30.dp, height = 48.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable { onValueChange("") }
              .testTag("${testTag}_clear"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_clear_field),
            modifier = Modifier.size(16.dp),
            tint = semanticColors.mutedText,
          )
        }
      }
    }
  }
}

@Composable
fun KaratSegmentedSelector(
  selectedKarat: Int,
  onKaratSelected: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val semanticColors = LocalGoldSemanticColors.current
  Column(
    modifier =
      modifier
        .height(50.dp)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        .border(1.dp, semanticColors.hairlineBorder, MaterialTheme.shapes.small)
        .padding(3.dp),
    verticalArrangement = Arrangement.Center,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GoldConstants.SUPPORTED_KARATS.forEach { karat ->
        val isSelected = karat == selectedKarat
        val containerColor by
          animateColorAsState(
            targetValue =
              if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
            label = "karat_bg",
          )
        val contentColor by
          animateColorAsState(
            targetValue =
              if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
              } else {
                MaterialTheme.colorScheme.onSurface
              },
            label = "karat_fg",
          )

        Box(
          modifier =
            Modifier
              .weight(1f)
              .fillMaxHeight()
              .clip(RoundedCornerShape(7.dp))
              .background(containerColor)
              .clickable { onKaratSelected(karat) }
              .testTag("karat_button_$karat"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = karat.toString(),
            style =
              MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              ),
            color = contentColor,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
fun CompactMetricCell(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  val semanticColors = LocalGoldSemanticColors.current
  val bgColor =
    if (highlighted) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    }
  val borderColor =
    if (highlighted) {
      MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
      semanticColors.hairlineBorder
    }
  val valueColor =
    if (highlighted) {
      MaterialTheme.colorScheme.onPrimaryContainer
    } else {
      MaterialTheme.colorScheme.onSurface
    }

  Column(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.small)
        .background(bgColor)
        .border(1.dp, borderColor, MaterialTheme.shapes.small)
        .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontSize = 10.sp,
          lineHeight = 12.sp,
        ),
      color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else semanticColors.mutedText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = value,
        style =
          MaterialTheme.typography.titleSmall.copy(
            fontSize = if (highlighted) 15.sp else 13.5.sp,
            fontWeight = FontWeight.Bold,
          ),
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
