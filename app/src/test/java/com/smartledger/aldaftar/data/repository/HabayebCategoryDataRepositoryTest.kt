package com.smartledger.aldaftar.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.smartledger.aldaftar.data.local.AppDatabase
import com.smartledger.aldaftar.data.local.entities.CustomCategory
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.data.repository.HabayebCategoryDataRepository.CategorySaveResult
import com.smartledger.aldaftar.ui.viewmodel.FinanceConstants
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HabayebCategoryDataRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var repo: HabayebCategoryDataRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        categoryRepository = CategoryRepository(database.customCategoryDao())
        repo = HabayebCategoryDataRepository(database, categoryRepository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun nullCategoryMapsToSingleInternalGlobalScope() {
        assertEquals(HabayebCategoryDataRepository.GLOBAL_SCOPE_CATEGORY_ID, HabayebCategoryDataRepository.scopeCategoryId(null))
    }

    @Test
    fun categoryScopeIsPreserved() {
        assertEquals(17, HabayebCategoryDataRepository.scopeCategoryId(17))
    }

    @Test
    fun createAndRenameRejectEmptyAndNormalizedArabicDuplicates() = runTest {
        assertEquals(CategorySaveResult.EmptyName, repo.createCategory("   ", "ALL", "tag"))
        assertEquals(CategorySaveResult.Success, repo.createCategory("أصدقاء", "ALL", "tag"))
        // Arabic alef normalization treats "اصدقاء" and "أصدقاء" as duplicates
        assertEquals(CategorySaveResult.DuplicateName, repo.createCategory("  اصدقاء  ", "ALL", "tag"))

        assertEquals(CategorySaveResult.Success, repo.createCategory("الموردين", "ALL", "tag"))
        val supplier = categoryRepository.getAllCustomCategoriesDirect().first { it.name == "الموردين" }
        assertEquals(CategorySaveResult.DuplicateName, repo.renameCategory(supplier, "اصدقاء"))
        assertEquals(CategorySaveResult.EmptyName, repo.renameCategory(supplier, "   "))
        assertEquals(CategorySaveResult.Success, repo.renameCategory(supplier, "الموردين"))
        assertEquals(CategorySaveResult.Success, repo.renameCategory(supplier, "موردو الجملة"))
        assertEquals("موردو الجملة", categoryRepository.getAllCustomCategoriesDirect().first { it.id == supplier.id }.name)
    }

    @Test
    fun reorderAndCreateKeepSystemClosedCategoryLastAndContiguous() = runTest {
        categoryRepository.saveCustomCategory(
            CustomCategory(name = FinanceConstants.CATEGORY_CLOSED, tabType = "ALL", iconEmoji = "lock", displayOrder = 0, isSystemClosed = true)
        )
        assertEquals(CategorySaveResult.Success, repo.createCategory("أولى", "ALL", "tag"))
        assertEquals(CategorySaveResult.Success, repo.createCategory("ثانية", "ALL", "tag"))
        assertEquals(CategorySaveResult.Success, repo.createCategory("ثالثة", "ALL", "tag"))

        val before = categoryRepository.getAllCustomCategoriesDirect().sortedBy { it.displayOrder }
        assertTrue(before.last().isSystemClosed)

        val customReversed = before.filter { !it.isSystemClosed }.reversed().map { it.id }
        repo.updateOrder(customReversed)

        val after = categoryRepository.getAllCustomCategoriesDirect().sortedBy { it.displayOrder }
        assertEquals(customReversed, after.filter { !it.isSystemClosed }.map { it.id })
        assertTrue(after.last().isSystemClosed)
        assertEquals(listOf(0, 1, 2, 3), after.map { it.displayOrder })
    }

    @Test
    fun customerCreatedWithActiveCategoryIdIsImmediatelyLinked() = runTest {
        assertEquals(CategorySaveResult.Success, repo.createCategory("تجار السوق", "ALL", "tag"))
        val cat = categoryRepository.getAllCustomCategoriesDirect().first { it.name == "تجار السوق" }

        database.habayebDao().insertCustomer(
            HabayebCustomer(
                id = "c-linked-1",
                name = "عميل جديد",
                phone = "",
                notes = "",
                createdAt = 1L,
                categoryId = cat.id
            )
        )

        val linked = database.habayebDao().getCustomersByCategoryDirect(cat.id)
        assertEquals(1, linked.size)
        assertEquals("c-linked-1", linked.first().id)
        assertEquals("تجار السوق", repo.customerCategoryName("c-linked-1"))
    }
}
