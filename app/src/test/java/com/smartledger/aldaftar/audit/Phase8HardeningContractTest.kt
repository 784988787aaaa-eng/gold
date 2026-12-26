package com.smartledger.aldaftar.audit

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.smartledger.aldaftar.TrashCleanupWorker
import com.smartledger.aldaftar.data.backup.PublicBackupStore
import com.smartledger.aldaftar.data.local.entities.BusinessProfile
import com.smartledger.aldaftar.data.local.entities.HabayebCustomer
import com.smartledger.aldaftar.data.local.entities.HabayebTransaction
import com.smartledger.aldaftar.data.serialization.excel.AllCustomersExcelEngine
import com.smartledger.aldaftar.data.serialization.excel.SingleCustomerExcelEngine
import com.smartledger.aldaftar.domain.model.TransactionType
import com.smartledger.aldaftar.domain.notifications.BusinessNamePrefixer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.math.BigDecimal
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class Phase8HardeningContractTest {

    private fun repoRoot(): File {
        val cwd = File(".").canonicalFile
        return if (File(cwd, "app/src/main").exists()) cwd else cwd.parentFile
    }

    private fun readZipEntry(file: File, entryName: String): String {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry(entryName)
                ?: error("Entry $entryName not found in ${file.name}")
            return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }

    @Test
    fun singleCustomerExcel_totalsRowBalanceSubtractsTotalsCellsNotLastDataRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val customer = HabayebCustomer(id = "c1", name = "عميل اختبار", phone = "770000000", notes = "", createdAt = 1_750_000_000L)
        val txs = listOf(
            HabayebTransaction(
                id = "t1",
                customerId = "c1",
                type = TransactionType.OWED_BY_THEM.value,
                amount = BigDecimal("1000"),
                timestamp = 1_750_000_000L,
                description = "حركة أولى",
                currencyCode = "ر.ي",
                baseCurrencyCode = "ر.ي"
            ),
            HabayebTransaction(
                id = "t2",
                customerId = "c1",
                type = TransactionType.PAYMENT_BY_THEM.value,
                amount = BigDecimal("400"),
                timestamp = 1_750_000_100L,
                description = "حركة ثانية",
                currencyCode = "ر.ي",
                baseCurrencyCode = "ر.ي"
            )
        )
        val file = SingleCustomerExcelEngine.generate(
            context = context,
            customer = customer,
            transactions = txs,
            businessProfile = BusinessProfile(name = "متجر اختبار"),
            currencySymbol = "ر.ي"
        )
        assertNotNull(file)
        val sheetXml = readZipEntry(file!!, "xl/worksheets/sheet1.xml")
        // Rows 8 and 9 are the 2 transactions; row 10 is the totals row.
        assertTrue(
            "Expected totals row J10 formula to be H10-I10, not H9-I9",
            sheetXml.contains("<f>H10-I10</f>")
        )
        assertFalse(
            "Totals row must not subtract last data row H9-I9",
            sheetXml.contains("<f>H9-I9</f>")
        )
        file.delete()
    }

    @Test
    fun allCustomersExcel_emptyListAvoidsInvertedRanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = AllCustomersExcelEngine.generate(
            context = context,
            customers = emptyList(),
            businessProfile = BusinessProfile(name = "متجر اختبار"),
            currencySymbol = "ر.ي"
        )
        assertNotNull(file)
        val accountsSheet = readZipEntry(file!!, "xl/worksheets/sheet2.xml")
        assertFalse("Must not emit inverted range E8:E7", accountsSheet.contains("E8:E7"))
        assertFalse("Must not emit autoFilter on empty sheet", accountsSheet.contains("<autoFilter"))
        assertTrue("Expected safe zero formula on empty summary", accountsSheet.contains("<f>0</f>"))
        file.delete()
    }

    @Test
    fun trashCleanupWorker_periodDurationsMatchToolbarKeys() {
        val day = 24 * 60 * 60 * 1000L
        assertEquals(7 * day, TrashCleanupWorker.getPeriodDurationMillis("week"))
        assertEquals(30 * day, TrashCleanupWorker.getPeriodDurationMillis("month"))
        assertEquals(90L * day, TrashCleanupWorker.getPeriodDurationMillis("3months"))
        assertEquals(180L * day, TrashCleanupWorker.getPeriodDurationMillis("6months"))
        assertEquals(365L * day, TrashCleanupWorker.getPeriodDurationMillis("year"))
        assertEquals(0L, TrashCleanupWorker.getPeriodDurationMillis("never"))
        assertEquals(0L, TrashCleanupWorker.getPeriodDurationMillis("NEVER"))
    }

    @Test
    fun publicBackupStore_monthFolderNameIncludesYear() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PublicBackupStore(context)
        val cal2026 = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { set(2026, Calendar.DECEMBER, 15) }
        val cal2027 = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { set(2027, Calendar.DECEMBER, 15) }
        assertEquals("2026-12", store.monthFolderName(cal2026.time))
        assertEquals("2027-12", store.monthFolderName(cal2027.time))
    }

    @Test
    fun businessNamePrefixer_distinguishesRichTextAndPlainSms() {
        assertEquals("*متجر الأمل:*\nتفاصيل", BusinessNamePrefixer.prefix("تفاصيل", "متجر الأمل", isRichText = true))
        assertEquals("متجر الأمل:\nتفاصيل", BusinessNamePrefixer.prefix("تفاصيل", "متجر الأمل", isRichText = false))
    }

    @Test
    fun phase8StaticSecurityAndConsistencyContracts() {
        val root = repoRoot()
        val privacyHtml = File(root, "app/src/main/assets/privacy.html").readText()
        assertFalse("privacy.html must work 100% offline", privacyHtml.contains("fonts.googleapis.com"))

        val hapticHelper = File(root, "app/src/main/java/com/smartledger/aldaftar/ui/screens/security/lock/LockHapticHelper.kt").readText()
        assertFalse("Dead && false branch must be removed", hapticHelper.contains("&& false"))
        assertTrue("API 29+ must keep EFFECT_TICK", hapticHelper.contains("EFFECT_TICK"))

        val generalSettings = File(root, "app/src/main/java/com/smartledger/aldaftar/ui/screens/settings/components/GeneralSettingsCard.kt").readText()
        assertFalse("Default currency must not be free-text OutlinedTextField", generalSettings.contains("OutlinedTextField"))

        val licenseDialog = File(root, "app/src/main/java/com/smartledger/aldaftar/ui/screens/license/LicenseDialog.kt").readText()
        assertFalse("Support phone must come from strings.xml", licenseDialog.contains("774004399"))

        val devFooter = File(root, "app/src/main/java/com/smartledger/aldaftar/ui/screens/settings/components/SettingsDeveloperFooter.kt").readText()
        assertFalse("Support phone must come from strings.xml", devFooter.contains("774004399"))

        val habayebVm = File(root, "app/src/main/java/com/smartledger/aldaftar/ui/viewmodel/HabayebFinanceViewModel.kt").readText()
        assertFalse(
            "Auto-communication must not pick maxByOrNull { it.timestamp }",
            habayebVm.contains("maxByOrNull { it.timestamp }")
        )

        val trashWorker = File(root, "app/src/main/java/com/smartledger/aldaftar/TrashCleanupWorker.kt").readText()
        assertFalse("Must use canonical Arabic term سلة المحذوفات", trashWorker.contains("سلة المهملات"))

        val activatorUi = File(root, "tools/license-activator/ui/index.html").readText()
        assertTrue("Activator UI must escape dynamic HTML values", activatorUi.contains("function escapeHtml("))
        assertTrue("Activator UI must escape customerName", activatorUi.contains("escapeHtml(r.customerName"))

        val cloudflareIndex = File(root, "cloudflare/src/index.js").readText()
        assertTrue(
            "Cloudflare DRIVE_ROOT must match PublicBackupStore.ROOT_FOLDER",
            cloudflareIndex.contains("const DRIVE_ROOT = \"${PublicBackupStore.ROOT_FOLDER}\";")
        )
    }
}
