package com.smartledger.aldaftar.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Single source of truth for dialog geometry and motion.
 *
 * Dialog 24dp | Inner card 16dp | Actions 12dp
 * Padding 16dp | Header/content gap 16dp
 * Enter/Exit durations derive directly from [MizanAnimationTokens] (160ms / 120ms).
 *
 * Compatibility aliases point to the canonical tokens so screens can migrate
 * without a broad architectural rewrite.
 */
object MizanDialogTokens {
    val maxWidth: Dp = 380.dp
    val compactMaxWidth: Dp = 360.dp

    val dialogRadius: Dp = MizanRadii.xxl
    val innerCardRadius: Dp = MizanRadii.lg
    val actionRadius: Dp = MizanRadii.md

    val dialogHorizontal: Dp = MizanSpacing.lg
    val dialogVertical: Dp = MizanSpacing.lg
    val headerContentGap: Dp = MizanSpacing.lg

    val enterDuration: Int = MizanAnimationTokens.DURATION_DIALOG_ENTER
    val scaleEnterDuration: Int = MizanAnimationTokens.DURATION_CROSSFADE
    val exitDuration: Int = MizanAnimationTokens.DURATION_DIALOG_EXIT
    const val enterScale: Float = 0.94f
    const val exitScale: Float = 0.96f

    val outerPadding: Dp = dialogHorizontal
    val compactPadding: Dp = MizanSpacing.md
    val verticalGap: Dp = MizanSpacing.sm
    val sectionGap: Dp = MizanSpacing.md
    val titleSize = 16.sp
    val bodySize = 13.sp
    val labelSize = 12.sp
    val buttonHeight: Dp = MizanTouchTarget.minimum
    val inputHeight: Dp = 50.dp
    val radius: Dp = dialogRadius
    val sheetTopRadius: Dp = MizanRadii.xl
    val inputRadius: Dp = actionRadius
    val buttonRadius: Dp = actionRadius

    val shape = RoundedCornerShape(dialogRadius)
    val innerCardShape = RoundedCornerShape(innerCardRadius)
    val inputShape = RoundedCornerShape(inputRadius)
    val buttonShape = RoundedCornerShape(actionRadius)
}
