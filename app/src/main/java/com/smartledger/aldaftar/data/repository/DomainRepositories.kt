package com.smartledger.aldaftar.data.repository

import androidx.paging.PagingSource
import androidx.room.withTransaction
import com.smartledger.aldaftar.data.license.LicenseRepository
import com.smartledger.aldaftar.data.local.AppDatabase
import com.smartledger.aldaftar.data.local.CustomCategoryDao
import com.smartledger.aldaftar.data.local.HabayebDao
import com.smartledger.aldaftar.data.local.SettingsDao
import com.smartledger.aldaftar.data.local.TrashDao
import com.smartledger.aldaftar.data.local.entities.AppSettings
import com.smartledger.aldaftar.data.local.entities.CustomCategory
import com.smartledger.aldaftar.data.local.entities.DeletedItemEntity
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.data.local.entities.HabayebTransaction
import com.smartledger.aldaftar.domain.model.FinancialPolicy
import com.smartledger.aldaftar.domain.model.TransactionType
import com.smartledger.aldaftar.ui.screens.habayeb.utils.CurrencyConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONObject
import java.math.BigDecimal

private fun BigDecimal.money() = FinancialPolicy.normalize(this)

class SettingsRepository(private val dao: SettingsDao) {
    val settingsFlow = dao.getSettingsFlow()

    suspend fun getSettingsDirect() = dao.getSettingsDirect()

    suspend fun saveSettings(settings: AppSettings) = dao.insertOrUpdateSettings(settings)
}

class CategoryRepository(private val dao: CustomCategoryDao) {
    val customCategoriesFlow = dao.getAllCustomCategoriesFlow()

    suspend fun saveCustomCategory(v: CustomCategory) = dao.insertCategory(v)

    suspend fun deleteCustomCategory(v: CustomCategory) = dao.deleteCategory(v)

    suspend fun getAllCustomCategoriesDirect() = dao.getAllCustomCategoriesDirect()

    suspend fun clearCustomCategories() = dao.clearAllCustomCategories()

    suspend fun updateCustomCategoriesOrder(categoryIds: List<Int>) {
        val current = dao.getAllCustomCategoriesDirect()
        val distinctIds = categoryIds.distinct()
        val order = distinctIds.withIndex().associate { it.value to it.index }
        val customOrdered = current.filter { it.id in order }
            .sortedBy { order[it.id] ?: Int.MAX_VALUE }
        val remaining = current.filter { it.id !in order }
            .sortedWith(compareBy<CustomCategory> { it.isSystemClosed }.thenBy { it.displayOrder }.thenBy { it.id })
        val normalized = (customOrdered + remaining).mapIndexed { idx, cat ->
            cat.copy(displayOrder = idx)
        }
        dao.updateCategories(normalized)
    }
}

class HabayebRepository(
    private val database: AppDatabase,
    private val dao: HabayebDao,
    private val licenseRepository: LicenseRepository? = null
) {
    val customersFlow = dao.getAllCustomersFlow()

    fun customerBalancesFlow(defaultCurrencySymbol: String) =
        dao.getAllCustomerBalancesFlow(defaultCurrencySymbol)

    fun getTransactionsForCustomerFlow(id: String) =
        dao.getTransactionsForCustomerFlow(id)

    fun getTransactionsPagingSourceForCustomer(id: String): PagingSource<Int, HabayebTransaction> {
        return dao.getTransactionsPagingSourceForCustomer(id)
    }

    fun getForeignTransactionsFlow() = dao.getForeignTransactionsFlow()

    fun getTransactionsForCustomerWithLimitFlow(id: String, l: Int) =
        dao.getTransactionsForCustomerWithLimitFlow(id, l)

    private fun addTrashBundleCosts(baseCount: Int, deletedItems: List<DeletedItemEntity>): Int {
        var count = baseCount
        for (item in deletedItems) {
            when (item.originalTableName) {
                "habayeb_customers", "habayeb_transactions" -> count += 1
                "habayeb_bundle" -> {
                    try {
                        val json = JSONObject(item.jsonData)
                        val txCount = json.optInt(
                            "totalTransactions",
                            json.optJSONArray("transactions")?.length() ?: 0
                        )
                        count += 1 + txCount
                    } catch (_: Exception) {
                        count += 1
                    }
                }
            }
        }
        return count
    }

    fun getHabayebTransactionsCountFlow(): Flow<Int> =
        combine(
            dao.getBaseOperationsCountFlow(),
            database.trashDao().getAllDeletedItemsFlow()
        ) { baseCount, deletedItems -> addTrashBundleCosts(baseCount, deletedItems) }

    suspend fun getHabayebTransactionsCountDirect(): Int =
        addTrashBundleCosts(dao.getBaseOperationsCountDirect(), database.trashDao().getAllDeletedItemsDirect())

    suspend fun insertCustomer(v: HabayebCustomer): Boolean =
        if (licenseRepository == null) {
            dao.insertCustomer(v)
            true
        } else {
            licenseRepository.runAuthorizedCreation(::getHabayebTransactionsCountDirect, 1) {
                dao.insertCustomer(v)
            } != null
        }

    suspend fun updateCustomer(v: HabayebCustomer) = database.withTransaction {
        val old = dao.getCustomerByIdDirect(v.id)
        dao.updateCustomer(v)
        if (old != null && old.initialType != v.initialType &&
            (v.initialType == TransactionType.OWED_BY_THEM.value || v.initialType == TransactionType.OWED_TO_THEM.value) &&
            (old.initialType == TransactionType.OWED_BY_THEM.value || old.initialType == TransactionType.OWED_TO_THEM.value)
        ) {
            dao.invertTransactionsForCustomer(v.id)
        }
    }

    suspend fun insertCustomerWithOpeningTransaction(c: HabayebCustomer, t: HabayebTransaction?): Boolean {
        val normalized = t?.let {
            it.copy(
                amount = it.amount.money(),
                foreignAmount = it.foreignAmount.money(),
                exchangeRate = FinancialPolicy.normalizeRate(it.exchangeRate),
                equivalentAmount = it.equivalentAmount.money()
            )
        }
        val slots = 1 + if (normalized != null) 1 else 0
        return if (licenseRepository == null) {
            dao.insertCustomerWithOpeningTransaction(c, normalized)
            true
        } else {
            licenseRepository.runAuthorizedCreation(::getHabayebTransactionsCountDirect, slots) {
                dao.insertCustomerWithOpeningTransaction(c, normalized)
            } != null
        }
    }

    suspend fun deleteCustomerAndTransactions(id: String) = database.withTransaction {
        database.recurringConfigDao().deleteForCustomer(id)
        dao.deleteCustomerAndTransactions(id)
    }

    suspend fun updateCustomerName(id: String, n: String) = dao.updateCustomerName(id, n)

    private fun normalizeTransaction(v: HabayebTransaction): HabayebTransaction {
        val canonicalCurr = if (v.currencyCode.isNotBlank() && v.currencyCode != FinancialPolicy.DEFAULT_CURRENCY_CODE) {
            FinancialPolicy.canonicalCurrencySymbol(v.currencyCode)
        } else {
            FinancialPolicy.canonicalCurrencySymbol(
                v.baseCurrencyCode.takeIf {
                    it.isNotBlank() && it != FinancialPolicy.DEFAULT_CURRENCY_CODE
                } ?: FinancialPolicy.FALLBACK_CURRENCY_SYMBOL
            )
        }
        val canonicalBase = if (v.baseCurrencyCode.isNotBlank() && v.baseCurrencyCode != FinancialPolicy.DEFAULT_CURRENCY_CODE) {
            FinancialPolicy.canonicalCurrencySymbol(v.baseCurrencyCode)
        } else {
            canonicalCurr
        }

        val normAmount = v.amount.money()
        val normForeign = v.foreignAmount.money()
        val normRate = FinancialPolicy.normalizeRate(v.exchangeRate)
        val normEquiv = v.equivalentAmount.money()

        FinancialPolicy.validateTransactionSnapshot(
            currencyCode = canonicalCurr,
            baseCurrencyCode = canonicalBase,
            isRateCalculated = v.isRateCalculated,
            exchangeRate = normRate,
            amount = normAmount,
            foreignAmount = normForeign,
            equivalentAmount = normEquiv
        )

        return v.copy(
            currencyCode = canonicalCurr,
            baseCurrencyCode = canonicalBase,
            amount = normAmount,
            foreignAmount = normForeign,
            exchangeRate = normRate,
            equivalentAmount = normEquiv
        )
    }

    suspend fun insertHabayebTransaction(v: HabayebTransaction): Boolean {
        val norm = normalizeTransaction(v)
        return if (licenseRepository == null) {
            dao.insertTransaction(norm)
            true
        } else {
            licenseRepository.runAuthorizedCreation(::getHabayebTransactionsCountDirect, 1) {
                dao.insertTransaction(norm)
            } != null
        }
    }

    suspend fun updateHabayebTransaction(v: HabayebTransaction) =
        dao.insertTransaction(normalizeTransaction(v))

    suspend fun deleteHabayebTransaction(v: HabayebTransaction) = dao.deleteTransaction(v)

    suspend fun deleteHabayebTransactionById(id: String) = dao.deleteTransactionById(id)

    suspend fun getHabayebTransactionById(id: String) = dao.getTransactionById(id)

    suspend fun getCustomerByIdDirect(id: String) = dao.getCustomerByIdDirect(id)

    suspend fun revalueHistoricalTransactions(
        baseCurrencyCode: String,
        targetCurrencyCode: String,
        newRate: BigDecimal
    ) = revalueHistoricalTransactionsBatch(
        baseCurrencyCode = baseCurrencyCode,
        pairs = listOf(targetCurrencyCode to newRate)
    )

    suspend fun revalueHistoricalTransactionsBatch(
        baseCurrencyCode: String,
        pairs: List<Pair<String, BigDecimal>>
    ) = database.withTransaction {
        val canonicalBase = FinancialPolicy.canonicalCurrencySymbol(baseCurrencyCode)
        val normalizedPairs = pairs
            .map { (target, rate) ->
                FinancialPolicy.canonicalCurrencySymbol(target) to FinancialPolicy.normalizeRate(rate)
            }
            .filter { (canonicalTarget, rate) ->
                canonicalTarget.isNotBlank() &&
                    canonicalTarget != FinancialPolicy.DEFAULT_CURRENCY_CODE &&
                    canonicalTarget != canonicalBase &&
                    rate > BigDecimal.ZERO
            }
            .toMap()
        if (normalizedPairs.isEmpty()) return@withTransaction

        val allTxs = dao.getAllTransactionsDirect()
        for (tx in allTxs) {
            if (!tx.isRateCalculated) continue
            val txTarget = FinancialPolicy.canonicalCurrencySymbol(tx.currencyCode)
            val txBase = FinancialPolicy.canonicalCurrencySymbol(tx.baseCurrencyCode)
            if (txBase != canonicalBase) continue
            val rate = normalizedPairs[txTarget] ?: continue
            val source = if (tx.foreignAmount.compareTo(BigDecimal.ZERO) > 0) tx.foreignAmount else tx.amount
            val equivalent = CurrencyConfig.convertDirectedAmount(
                amount = source,
                sourceCurrency = txTarget,
                targetCurrency = canonicalBase,
                rate = rate,
                rateSourceCurrency = txTarget,
                rateTargetCurrency = canonicalBase
            )
            dao.insertTransaction(
                tx.copy(
                    currencyCode = txTarget,
                    baseCurrencyCode = canonicalBase,
                    foreignAmount = FinancialPolicy.normalize(source),
                    exchangeRate = rate,
                    equivalentAmount = equivalent,
                    amount = equivalent
                )
            )
        }
    }

    suspend fun getAllCustomersDirect() = dao.getAllCustomersDirect()

    suspend fun getAllTransactionsDirect() = dao.getAllTransactionsDirect()

    suspend fun getTransactionsForCustomerDirect(id: String) = dao.getTransactionsForCustomerDirect(id)

    suspend fun clearAllCustomers() = database.withTransaction {
        database.recurringConfigDao().clear()
        dao.clearAllTransactions()
        dao.clearAllPins()
        dao.clearAllCustomers()
    }

    suspend fun clearAllTransactions() = dao.clearAllTransactions()

    suspend fun getTransactionsForCustomerPaged(id: String, l: Int, o: Int) =
        dao.getTransactionsForCustomerPaged(id, l, o)
}

class TrashRepository(private val dao: TrashDao) {
    val deletedItemsFlow = dao.getAllDeletedItemsFlow()

    suspend fun getAllDeletedItemsDirect() = dao.getAllDeletedItemsDirect()

    suspend fun saveDeletedItem(v: DeletedItemEntity) = dao.insertDeletedItem(v)

    suspend fun removeDeletedItem(v: DeletedItemEntity) = dao.deleteItem(v)

    suspend fun removeDeletedItemById(id: String) = dao.deleteItemById(id)

    suspend fun clearDeletedItems() = dao.clearAllDeletedItems()

    suspend fun restoreDeletedItem(v: DeletedItemEntity) = dao.restoreDeletedItem(v)

    suspend fun restoreSingleTransactionFromBundle(i: String, t: String) =
        dao.restoreSingleTransactionFromBundle(i, t)

    fun getPagedTrashItems(query: String, tableFilter: String) =
        dao.getDeletedItemsPagingSource(query, tableFilter)

    suspend fun removeExpiredBefore(threshold: Long): Int =
        dao.removeExpiredBefore(threshold)

    suspend fun softDeleteHabayebCustomerToTrash(v: HabayebCustomer) = saveDeletedItem(
        DeletedItemEntity(
            id = "cust_${v.id}",
            sourceSystem = "الحبايب",
            originalTableName = "habayeb_customers",
            jsonData = TrashJsonSerializer.serializeHabayebCustomer(v),
            searchableText = "${v.name} ${v.phone} ${v.notes}",
            displayName = v.name,
            amount = BigDecimal.ZERO
        )
    )

    suspend fun softDeleteHabayebTransactionToTrash(v: HabayebTransaction) = saveDeletedItem(
        DeletedItemEntity(
            id = v.id,
            sourceSystem = "الحبايب",
            originalTableName = "habayeb_transactions",
            jsonData = TrashJsonSerializer.serializeHabayebTransaction(v),
            searchableText = v.description,
            displayName = v.description,
            amount = v.amount
        )
    )

    suspend fun softDeleteHabayebBundleToTrash(c: HabayebCustomer, tx: List<HabayebTransaction>) {
        saveDeletedItem(
            DeletedItemEntity(
                id = "bundle_${c.id}",
                sourceSystem = "الحبايب",
                originalTableName = "habayeb_bundle",
                jsonData = TrashJsonSerializer.serializeHabayebBundle(c, tx, null, emptySet()),
                searchableText = "${c.name} ${c.phone} ${c.notes}",
                displayName = c.name,
                amount = BigDecimal.ZERO
            )
        )
    }
}

class DataMaintenanceRepository(
    private val database: AppDatabase,
    private val settings: SettingsDao,
    private val categories: CustomCategoryDao,
    private val trash: TrashDao,
    private val habayeb: HabayebDao
) {
    suspend fun deleteAllData() = database.withTransaction {
        database.recurringConfigDao().clear()
        habayeb.clearAllTransactions()
        habayeb.clearAllPins()
        habayeb.clearAllCustomers()
        trash.clearAllDeletedItems()
        categories.clearAllCustomCategories()
        settings.insertOrUpdateSettings(AppSettings(isFirstLaunch = false))
    }
}
