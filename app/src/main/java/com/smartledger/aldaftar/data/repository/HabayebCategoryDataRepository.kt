package com.smartledger.aldaftar.data.repository

import androidx.room.withTransaction
import com.smartledger.aldaftar.data.local.AppDatabase
import com.smartledger.aldaftar.data.local.entities.CustomCategory
import com.smartledger.aldaftar.data.local.entities.DeletedItemEntity
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.data.local.entities.PinnedCustomer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** عمليات بيانات التصنيفات المركبة والذرية. */
class HabayebCategoryDataRepository(
    private val database: AppDatabase,
    private val categories: CategoryRepository
) {
    private val dao = database.habayebDao()
    val categoryMapFlow: Flow<Map<String, String>> = combine(dao.getAllCustomersFlow(), categories.customCategoriesFlow) { customers, list ->
        val names = list.associate { it.id to it.name }
        customers.mapNotNull { c -> c.categoryId?.let { id -> names[id]?.let { c.id to it } } }.toMap()
    }

    fun pinnedCustomerIdsFlow(categoryId: Int?): Flow<Set<String>> =
        dao.getPinnedCustomerIdsFlow(scopeCategoryId(categoryId)).map { it.toSet() }

    suspend fun togglePinCustomer(customerId: String, categoryId: Int?): Boolean = database.withTransaction {
        if (dao.getCustomerByIdDirect(customerId) == null) return@withTransaction false
        if (categoryId != null && categories.getAllCustomCategoriesDirect().none { it.id == categoryId }) return@withTransaction false
        val scope = scopeCategoryId(categoryId)
        val pinned = dao.getPinnedCustomerIdsDirect(scope)
        if (customerId in pinned) {
            dao.deletePinnedCustomer(scope, customerId)
            true
        } else if (pinned.size >= MAX_PINNED_COUNT) false
        else dao.insertPinnedCustomer(PinnedCustomer(scope, customerId)) != -1L
    }

    suspend fun assignCategory(customerIds: List<String>, categoryId: Int?) = database.withTransaction {
        if (customerIds.isEmpty()) return@withTransaction
        if (categoryId != null && categories.getAllCustomCategoriesDirect().none { it.id == categoryId }) return@withTransaction
        dao.assignCustomersToCategory(customerIds, categoryId)
    }

    suspend fun deleteCategory(category: CustomCategory, deleteLinkedAccounts: Boolean) = database.withTransaction {
        val linked = dao.getCustomersByCategoryDirect(category.id)
        if (deleteLinkedAccounts) {
            linked.forEach { customer ->
                val transactions = dao.getTransactionsForCustomerDirect(customer.id)
                val pins = dao.getPinScopeCategoryIdsForCustomer(customer.id).toSet()
                database.trashDao().insertDeletedItem(
                    DeletedItemEntity(
                        id = "bundle_${customer.id}",
                        sourceSystem = "الحبايب",
                        originalTableName = "habayeb_bundle",
                        jsonData = TrashJsonSerializer.serializeHabayebBundle(customer, transactions, category.name, pins)
                    )
                )
                dao.deleteTransactionsByCustomer(customer.id)
                dao.deletePinsForCustomer(customer.id)
                dao.deleteCustomerById(customer.id)
            }
        } else {
            dao.clearCategoryFromCustomers(category.id)
        }
        dao.deletePinsForScope(scopeCategoryId(category.id))
        categories.deleteCustomCategory(category)
    }

    suspend fun saveCategory(category: CustomCategory) = database.withTransaction {
        categories.saveCustomCategory(category)
    }

    suspend fun createCategory(name: String, tabType: String, icon: String): CategorySaveResult = database.withTransaction {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return@withTransaction CategorySaveResult.EmptyName
        val normalizedTarget = normalizeCategoryName(trimmed)
        val existing = categories.getAllCustomCategoriesDirect()
        if (existing.any { normalizeCategoryName(it.name) == normalizedTarget }) {
            return@withTransaction CategorySaveResult.DuplicateName
        }
        val nextOrder = (existing.filter { !it.isSystemClosed }.maxOfOrNull { it.displayOrder } ?: -1) + 1
        categories.saveCustomCategory(
            CustomCategory(name = trimmed, tabType = tabType, iconEmoji = icon, displayOrder = nextOrder)
        )
        // Re-index so system CLOSED remains after custom categories cleanly
        val updated = categories.getAllCustomCategoriesDirect()
        val customIds = updated.filter { !it.isSystemClosed }.sortedBy { it.displayOrder }.map { it.id }
        categories.updateCustomCategoriesOrder(customIds)
        CategorySaveResult.Success
    }

    suspend fun renameCategory(category: CustomCategory, newName: String): CategorySaveResult = database.withTransaction {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return@withTransaction CategorySaveResult.EmptyName
        val normalizedTarget = normalizeCategoryName(trimmed)
        val existing = categories.getAllCustomCategoriesDirect()
        if (existing.any { it.id != category.id && normalizeCategoryName(it.name) == normalizedTarget }) {
            return@withTransaction CategorySaveResult.DuplicateName
        }
        if (category.name != trimmed) {
            categories.saveCustomCategory(category.copy(name = trimmed))
        }
        CategorySaveResult.Success
    }

    suspend fun updateOrder(categoryIds: List<Int>) = database.withTransaction {
        categories.updateCustomCategoriesOrder(categoryIds)
    }

    suspend fun customerCategoryId(customerId: String): Int? = dao.getCustomerByIdDirect(customerId)?.categoryId
    suspend fun customerCategoryName(customerId: String): String? {
        val id = customerCategoryId(customerId) ?: return null
        return categories.getAllCustomCategoriesDirect().firstOrNull { it.id == id }?.name
    }

    sealed interface CategorySaveResult {
        data object Success : CategorySaveResult
        data object EmptyName : CategorySaveResult
        data object DuplicateName : CategorySaveResult
    }

    companion object {
        const val GLOBAL_SCOPE_CATEGORY_ID = 0
        const val MAX_PINNED_COUNT = 3
        fun scopeCategoryId(categoryId: Int?): Int = categoryId ?: GLOBAL_SCOPE_CATEGORY_ID
        fun normalizeCategoryName(name: String): String =
            com.smartledger.aldaftar.platform.contacts.StringUtils.normalizeArabic(name.trim()).lowercase()
    }
}
