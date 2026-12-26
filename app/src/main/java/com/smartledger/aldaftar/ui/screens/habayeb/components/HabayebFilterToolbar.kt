package com.smartledger.aldaftar.ui.screens.habayeb.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.smartledger.aldaftar.R
import com.smartledger.aldaftar.data.local.entities.CustomCategory
import com.smartledger.aldaftar.presentation.formatters.WesternDigits
import com.smartledger.aldaftar.ui.viewmodel.FinanceConstants
import kotlin.math.abs

private data class CategoryRenameTarget(
    val displayName: String,
    val isSystem: Boolean,
    val customCat: CustomCategory?
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HabayebFilterToolbar(
    selectedCategory: String?,
    customCategories: List<CustomCategory>,
    orderedCategories: List<String>,
    categoryCounts: Map<String, Int>,
    activeCustomersCount: Int,
    financialSortMode: Int,
    onFinancialSortModeChanged: (Int) -> Unit,
    historicalSortMode: Int,
    onHistoricalSortModeChanged: (Int) -> Unit,
    activeThemeColor: Color,
    activeSubColor: Color,
    haptic: HapticFeedback,
    onScrollToTop: () -> Unit,
    onCategorySelected: (String?) -> Unit,
    onAddCategoryClick: () -> Unit,
    onRenameCategory: (CustomCategory, String) -> Unit,
    onDeleteCategory: (CustomCategory, Boolean) -> Unit,
    onMoveCategoryLeft: (String) -> Unit,
    onMoveCategoryRight: (String) -> Unit,
    onReorderCategories: (List<String>) -> Unit,
    closedCategoryName: String,
    onRenameClosedCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isSortMenuExpanded by remember { mutableStateOf(false) }
    var activeCategoryOptions by remember { mutableStateOf<String?>(null) }
    var categoryToDelete by remember { mutableStateOf<CustomCategory?>(null) }
    var renameTarget by remember { mutableStateOf<CategoryRenameTarget?>(null) }

    BackHandler(enabled = activeCategoryOptions != null) {
        activeCategoryOptions = null
    }

    var draggedCategoryKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableStateOf(0f) }
    var pendingCustomOrder by remember { mutableStateOf<List<String>?>(null) }
    val itemPositions = remember { mutableStateMapOf<String, Float>() }
    val itemWidths = remember { mutableStateMapOf<String, Float>() }

    val baseCustomOrder = remember(orderedCategories, customCategories) {
        val customNames = customCategories.map { it.name }.toSet()
        val list = mutableListOf<String>()
        orderedCategories.forEach { if (it in customNames && it !in list) list.add(it) }
        customCategories.forEach { if (it.name !in list) list.add(it.name) }
        list
    }

    val activeCustomOrder = pendingCustomOrder ?: baseCustomOrder
    val fullCategoryList = remember(activeCustomOrder) {
        activeCustomOrder + FinanceConstants.CATEGORY_CLOSED
    }

    // Clear stale options panel if category was deleted or renamed outside
    LaunchedEffect(activeCustomOrder, selectedCategory) {
        val openKey = activeCategoryOptions
        if (openKey != null && openKey != FinanceConstants.CATEGORY_CLOSED && openKey !in baseCustomOrder) {
            activeCategoryOptions = null
        }
    }

    val existingAllNames = remember(customCategories, closedCategoryName) {
        customCategories.map { it.name } + closedCategoryName
    }

    val neutralWhite = MaterialTheme.colorScheme.surface
    val textPrimary = MaterialTheme.colorScheme.onSurface
    val backgroundLight = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 0.dp, end = 6.dp, bottom = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val isAllSelected = selectedCategory == null
            CustomCategoryChip(
                selected = isAllSelected,
                label = WesternDigits.normalize(stringResource(id = R.string.habayeb_filter_all) + " " + activeCustomersCount),
                activeThemeColor = activeThemeColor,
                onClick = {
                    onCategorySelected(null)
                    activeCategoryOptions = null
                    onScrollToTop()
                },
                onLongClick = {}
            )

            val scrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                fullCategoryList.forEach { categoryKey ->
                    key(categoryKey) {
                        val isClosed = categoryKey == FinanceConstants.CATEGORY_CLOSED
                        val displayName = if (isClosed) closedCategoryName else categoryKey
                        val isSelected = selectedCategory == categoryKey
                        val isBeingDragged = draggedCategoryKey == categoryKey
                        val count = categoryCounts[categoryKey] ?: 0
                        val customCat = if (!isClosed) customCategories.find { it.name == categoryKey } else null

                        Box(
                            modifier = Modifier
                                .onGloballyPositioned { coordinates ->
                                    itemPositions[categoryKey] = coordinates.positionInParent().x
                                    itemWidths[categoryKey] = coordinates.size.width.toFloat()
                                }
                                .zIndex(if (isBeingDragged) 10f else 1f)
                                .graphicsLayer {
                                    if (isBeingDragged) {
                                        translationX = dragOffsetX
                                        scaleX = 1.06f
                                        scaleY = 1.06f
                                        shadowElevation = 6f
                                    }
                                }
                                .then(
                                    if (!isClosed && customCat != null) {
                                        Modifier.pointerInput(categoryKey, baseCustomOrder) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggedCategoryKey = categoryKey
                                                    dragOffsetX = 0f
                                                    pendingCustomOrder = baseCustomOrder
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetX += dragAmount.x

                                                    val workingOrder = pendingCustomOrder ?: baseCustomOrder
                                                    val currentIdx = workingOrder.indexOf(categoryKey)
                                                    if (currentIdx < 0) return@detectDragGesturesAfterLongPress

                                                    val selfWidth = itemWidths[categoryKey] ?: 0f
                                                    val selfCenter = (itemPositions[categoryKey] ?: 0f) + selfWidth / 2f + dragOffsetX

                                                    val swapTargetIdx = workingOrder.indices.firstOrNull { idx ->
                                                        if (idx == currentIdx) return@firstOrNull false
                                                        val key = workingOrder[idx]
                                                        val targetPos = itemPositions[key] ?: return@firstOrNull false
                                                        val targetWidth = itemWidths[key] ?: return@firstOrNull false
                                                        val targetCenter = targetPos + targetWidth / 2f
                                                        abs(selfCenter - targetCenter) < targetWidth / 2f
                                                    }

                                                    if (swapTargetIdx != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val mutable = workingOrder.toMutableList()
                                                        mutable.removeAt(currentIdx)
                                                        mutable.add(swapTargetIdx, categoryKey)
                                                        pendingCustomOrder = mutable
                                                        dragOffsetX = 0f
                                                    }
                                                },
                                                onDragEnd = {
                                                    val finalOrder = pendingCustomOrder
                                                    draggedCategoryKey = null
                                                    dragOffsetX = 0f
                                                    pendingCustomOrder = null
                                                    if (finalOrder != null && finalOrder != baseCustomOrder) {
                                                        onReorderCategories(finalOrder)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggedCategoryKey = null
                                                    dragOffsetX = 0f
                                                    pendingCustomOrder = null
                                                }
                                            )
                                        }
                                    } else Modifier
                                )
                        ) {
                            CustomCategoryChip(
                                selected = isSelected,
                                label = WesternDigits.normalize("$displayName $count"),
                                activeThemeColor = activeThemeColor,
                                onClick = {
                                    if (isSelected) {
                                        activeCategoryOptions = if (activeCategoryOptions == categoryKey) null else categoryKey
                                    } else {
                                        onCategorySelected(categoryKey)
                                        activeCategoryOptions = null
                                        onScrollToTop()
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    activeCategoryOptions = categoryKey
                                }
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                IconButton(
                    onClick = onAddCategoryClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(activeThemeColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(id = R.string.habayeb_category_add_desc),
                            tint = activeThemeColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                Box {
                    val isSortActive = financialSortMode != 0 || historicalSortMode != 1
                    val sortBtnBg = if (isSortActive) activeThemeColor else MaterialTheme.colorScheme.surfaceVariant
                    val sortIconTint = if (isSortActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

                    IconButton(
                        onClick = { isSortMenuExpanded = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(sortBtnBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = stringResource(id = R.string.filter_sort_default),
                                tint = sortIconTint,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    HabayebSortDropdownMenu(
                        expanded = isSortMenuExpanded,
                        onDismissRequest = { isSortMenuExpanded = false },
                        financialSortMode = financialSortMode,
                        historicalSortMode = historicalSortMode,
                        onFinancialSortModeChanged = onFinancialSortModeChanged,
                        onHistoricalSortModeChanged = onHistoricalSortModeChanged,
                        onScrollToTop = onScrollToTop,
                        neutralWhite = neutralWhite,
                        textPrimary = textPrimary,
                        backgroundLight = backgroundLight
                    )
                }
            }
        }

        activeCategoryOptions?.let { categoryKey ->
            val customIdx = baseCustomOrder.indexOf(categoryKey)
            val isClosed = categoryKey == FinanceConstants.CATEGORY_CLOSED
            val canMoveRight = !isClosed && customIdx > 0
            val canMoveLeft = !isClosed && customIdx in 0 until baseCustomOrder.lastIndex
            val count = categoryCounts[categoryKey] ?: 0
            Spacer(modifier = Modifier.height(2.dp))
            CategoryOptionsPanel(
                categoryKey = categoryKey,
                closedCategoryName = closedCategoryName,
                customCategories = customCategories,
                activeThemeColor = activeThemeColor,
                accountCount = count,
                canMoveRight = canMoveRight,
                canMoveLeft = canMoveLeft,
                onDismiss = { activeCategoryOptions = null },
                onRequestRename = { _, displayName, isSystem, customCat ->
                    renameTarget = CategoryRenameTarget(
                        displayName = displayName,
                        isSystem = isSystem,
                        customCat = customCat
                    )
                },
                onDelete = { cat -> categoryToDelete = cat },
                onMoveLeft = onMoveCategoryLeft,
                onMoveRight = onMoveCategoryRight
            )
        }
    }

    renameTarget?.let { target ->
        MicroRenameCategoryDialog(
            initialName = target.displayName,
            activeThemeColor = activeThemeColor,
            existingCategoryNames = existingAllNames,
            onDismiss = { renameTarget = null },
            onSave = { newName ->
                val trimmed = newName.trim()
                if (trimmed.isNotBlank()) {
                    if (target.isSystem) {
                        onRenameClosedCategory(trimmed)
                    } else if (target.customCat != null) {
                        onRenameCategory(target.customCat, trimmed)
                    }
                }
                activeCategoryOptions = null
            }
        )
    }

    categoryToDelete?.let { cat ->
        CategoryDeleteConfirmationDialog(
            categoryName = cat.name,
            activeThemeColor = activeThemeColor,
            onDismiss = { categoryToDelete = null },
            onConfirmDelete = { deleteLinkedAccounts ->
                onDeleteCategory(cat, deleteLinkedAccounts)
                categoryToDelete = null
                activeCategoryOptions = null
            }
        )
    }
}
