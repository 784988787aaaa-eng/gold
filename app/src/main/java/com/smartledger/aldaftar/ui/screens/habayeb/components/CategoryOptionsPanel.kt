package com.smartledger.aldaftar.ui.screens.habayeb.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartledger.aldaftar.R
import com.smartledger.aldaftar.data.local.entities.CustomCategory
import com.smartledger.aldaftar.ui.theme.CairoFontFamily

@Composable
fun CategoryOptionsPanel(
    categoryKey: String,
    closedCategoryName: String,
    customCategories: List<CustomCategory>,
    activeThemeColor: Color,
    accountCount: Int = 0,
    canMoveRight: Boolean = true,
    canMoveLeft: Boolean = true,
    onDismiss: () -> Unit,
    onRequestRename: (categoryKey: String, displayName: String, isSystem: Boolean, customCat: CustomCategory?) -> Unit,
    onDelete: (CustomCategory) -> Unit,
    onMoveLeft: (String) -> Unit,
    onMoveRight: (String) -> Unit
) {
    val isSystem = categoryKey == "CLOSED"
    val customCat = remember(customCategories, categoryKey) {
        customCategories.find { it.name == categoryKey }
    }
    val displayName = remember(isSystem, closedCategoryName, categoryKey) {
        if (isSystem) closedCategoryName else categoryKey
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(activeThemeColor, CircleShape)
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(R.string.habayeb_category_edit_prefix, displayName),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CairoFontFamily,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = com.smartledger.aldaftar.presentation.formatters.WesternDigits.format(
                            stringResource(R.string.habayeb_category_count_label),
                            accountCount
                        ),
                        fontSize = 10.sp,
                        fontFamily = CairoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (!isSystem) {
                    OptionCircularIconButton(
                        onClick = { onMoveRight(categoryKey) },
                        enabled = canMoveRight,
                        icon = Icons.Default.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.habayeb_category_desc_move_right),
                        tint = if (canMoveRight) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )

                    OptionCircularIconButton(
                        onClick = { onMoveLeft(categoryKey) },
                        enabled = canMoveLeft,
                        icon = Icons.Default.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.habayeb_category_desc_move_left),
                        tint = if (canMoveLeft) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }

                OptionCircularIconButton(
                    onClick = { onRequestRename(categoryKey, displayName, isSystem, customCat) },
                    icon = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.habayeb_category_edit_title),
                    tint = activeThemeColor
                )

                if (!isSystem && customCat != null) {
                    OptionCircularIconButton(
                        onClick = { onDelete(customCat) },
                        icon = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.habayeb_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }

                OptionCircularIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.desc_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OptionCircularIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}
