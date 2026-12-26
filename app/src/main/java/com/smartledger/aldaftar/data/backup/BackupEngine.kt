package com.smartledger.aldaftar.data.backup

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.room.withTransaction
import com.smartledger.aldaftar.data.local.AppDatabase
import com.smartledger.aldaftar.data.local.entities.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import android.util.Base64
import java.math.BigDecimal

class BackupEngine(
    private val context: Context,
    private val database: AppDatabase,
    private val crypto: BackupCrypto = BackupCrypto(context),
    private val paths: BackupPathManager = BackupPathManager(context)
) {
    companion object {
        private const val FORMAT_VERSION = 1
        private const val APP_ID = "SMARTLEDGER"
        private const val MIME = "application/vnd.smartledger.backup"
        private const val CURRENT_SCHEMA_VERSION = 1
    }

    suspend fun createAutomatic(): File = create(paths.automaticFile())
    suspend fun createManual(): File = create(paths.manualFile())

    suspend fun create(target: File): File {
        val payload = snapshot().toString().toByteArray(StandardCharsets.UTF_8)
        val hash = sha256(payload)
        val archive = crypto.encryptArchive(payload)
        target.parentFile?.mkdirs()
        val envelope = JSONObject()
            .put("formatVersion", FORMAT_VERSION)
            .put("appId", APP_ID)
            .put("mimeType", MIME)
            .put("createdAt", System.currentTimeMillis())
            .put("schemaVersion", CURRENT_SCHEMA_VERSION)
            .put("appVersion", appVersion())
            .put("payloadSha256", hash)
            .put("encryptionVersion", 2)
            .put("salt", Base64.encodeToString(archive.salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(archive.iv, Base64.NO_WRAP))
            .put("payload", Base64.encodeToString(archive.cipherText, Base64.NO_WRAP))
            .put("keyWrap", archive.keyWrap)
        val temp = File(target.parentFile, ".${target.name}.tmp")
        temp.writeText(envelope.toString(), Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            }.recoverCatching {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }.getOrElse { throw IllegalStateException("تعذر حفظ ملف النسخة", it) }
        } else {
            if (target.exists() && !target.delete()) {
                throw IllegalStateException("تعذر استبدال ملف النسخة")
            }
            if (!temp.renameTo(target)) {
                throw IllegalStateException("تعذر حفظ ملف النسخة")
            }
        }
        return target
    }

    fun validateEnvelope(bytes: ByteArray) {
        val envelope = JSONObject(String(bytes, StandardCharsets.UTF_8))
        require(envelope.optInt("formatVersion", -1) == FORMAT_VERSION) { "إصدار النسخة غير مدعوم" }
        require(envelope.optString("appId") == APP_ID) { "الملف ليس نسخة SMARTLEDGER" }
        require(envelope.optInt("encryptionVersion", -1) == 2) { "إصدار تشفير النسخة غير مدعوم" }
        require(envelope.optString("mimeType") == MIME) { "نوع ملف النسخة غير مدعوم" }
        require(envelope.optInt("schemaVersion", -1) == CURRENT_SCHEMA_VERSION) { "مخطط النسخة غير مدعوم" }
        require(envelope.optString("payloadSha256").matches(Regex("[0-9a-fA-F]{64}"))) { "بصمة النسخة ناقصة أو غير صالحة" }
        require(envelope.optString("salt").isNotBlank() && envelope.optString("iv").isNotBlank() && envelope.optString("payload").isNotBlank()) { "غلاف النسخة ناقص" }
    }

    suspend fun restore(file: File): AppSettings {
        require(file.exists() && file.isFile) { "ملف النسخة غير موجود" }
        return restoreBytes(file.readBytes())
    }

    fun recoveryCode(): String = crypto.localRecoveryCode()

    suspend fun restoreBytes(bytes: ByteArray, recoveryCode: String? = null): AppSettings {
        validateEnvelope(bytes)
        val envelope = JSONObject(String(bytes, StandardCharsets.UTF_8))
        val salt = Base64.decode(envelope.getString("salt"), Base64.DEFAULT)
        val iv = Base64.decode(envelope.getString("iv"), Base64.DEFAULT)
        val cipherText = Base64.decode(envelope.getString("payload"), Base64.DEFAULT)
        val keyWrap = envelope.optStringOrNull("keyWrap")
        val payload = runCatching {
            crypto.decryptArchive(salt, iv, cipherText, keyWrap)
        }.getOrElse { archiveErr ->
            if (!recoveryCode.isNullOrBlank()) {
                crypto.decrypt(salt, iv, cipherText, recoveryCode, keyWrap)
            } else {
                throw archiveErr
            }
        }
        require(sha256(payload).equals(envelope.getString("payloadSha256"), ignoreCase = true)) { "سلامة النسخة غير صحيحة" }
        val root = JSONObject(String(payload, StandardCharsets.UTF_8))
        validatePayload(root)
        // Protect the currently installed state before any destructive restore without
        // overwriting the user's existing daily automatic backup file.
        runCatching {
            val safetyDir = File(context.applicationContext.filesDir, "${BackupPathManager.ROOT_FOLDER}/safety")
            create(File(safetyDir, "pre_restore_latest${BackupPathManager.EXTENSION}"))
        }.onFailure { err ->
            android.util.Log.w("BackupEngine", "Failed to write pre-restore safety snapshot", err)
        }
        val restored = rootToDatabase(root)
        return restored
    }

    private suspend fun snapshot(): JSONObject = database.withTransaction {
        val settings = database.settingsDao().getSettingsDirect() ?: AppSettings(isFirstLaunch = false)
        val categories = database.customCategoryDao().getAllCustomCategoriesDirect()
        val trash = database.trashDao().getAllDeletedItemsDirect()
        val customers = database.habayebDao().getAllCustomersDirect()
        val habayebTransactions = database.habayebDao().getAllTransactionsDirect()
        val pins = database.habayebDao().getAllPinsDirect()
        val profile = database.businessProfileDao().get() ?: BusinessProfile()
        val recurring = database.recurringConfigDao().all()
        JSONObject().apply {
            put("settings", settingsJson(settings))
            put("categories", JSONArray(categories.map(::categoryJson)))
            put("trash", JSONArray(trash.map(::trashJson)))
            put("customers", JSONArray(customers.map(::customerJson)))
            put("habayebTransactions", JSONArray(habayebTransactions.map(::habayebTransactionJson)))
            put("pins", JSONArray(pins.map(::pinJson)))
            put("businessProfile", profileJson(profile))
            put("recurring", JSONArray(recurring.map(::recurringJson)))
        }
    }

    private suspend fun rootToDatabase(root: JSONObject): AppSettings {
        val importedSettings = parseSettings(root.getJSONObject("settings"))
        val currentSettings = database.settingsDao().getSettingsDirect() ?: AppSettings(isFirstLaunch = false)
        // Onboarding is an installation-local lifecycle marker, not user data.
        // Never let a backup or app update reset it and show the welcome dialog
        // again on an already-installed application.
        val settings = importedSettings.copy(
            id = 1,
            isFirstLaunch = currentSettings.isFirstLaunch,
            onboardingShown = currentSettings.onboardingShown,
            isPasscodeEnabled = currentSettings.isPasscodeEnabled,
            passcodeHash = currentSettings.passcodeHash,
            recoveryPhraseHash = currentSettings.recoveryPhraseHash,
            recoveryHint = currentSettings.recoveryHint
        )
        val categories = root.array("categories").map(::parseCategory)
        val trash = root.array("trash").map(::parseTrash)
        val customers = root.array("customers").map(::parseCustomer)
        val habayebTransactions = root.array("habayebTransactions").map(::parseHabayebTransaction)
        val pins = root.array("pins").map(::parsePin)
        val profile = parseProfile(root.getJSONObject("businessProfile"))
        val recurring = root.array("recurring").map(::parseRecurring)
        database.withTransaction {
            database.recurringConfigDao().clear()
            database.habayebDao().clearAllTransactions()
            database.habayebDao().clearAllPins()
            database.habayebDao().clearAllCustomers()
            database.trashDao().clearAllDeletedItems()
            database.customCategoryDao().clearAllCustomCategories()
            database.settingsDao().insertOrUpdateSettings(settings.copy(id = 1))
            database.businessProfileDao().save(profile.copy(id = 1))
            if (categories.isNotEmpty()) {
                categories.chunked(500).forEach { database.customCategoryDao().insertCategoriesBatch(it) }
            }
            if (customers.isNotEmpty()) {
                customers.chunked(500).forEach { database.habayebDao().insertCustomersBatch(it) }
            }
            if (habayebTransactions.isNotEmpty()) {
                habayebTransactions.chunked(500).forEach { database.habayebDao().insertTransactionsBatch(it) }
            }
            if (pins.isNotEmpty()) {
                pins.chunked(500).forEach { database.habayebDao().insertPinnedCustomersBatch(it) }
            }
            if (recurring.isNotEmpty()) {
                recurring.chunked(500).forEach { database.recurringConfigDao().saveAll(it) }
            }
            if (trash.isNotEmpty()) {
                trash.chunked(500).forEach { database.trashDao().insertDeletedItemsBatch(it) }
            }
        }
        return settings
    }

    private fun validatePayload(root: JSONObject) {
        val required = listOf("settings", "categories", "trash", "customers", "habayebTransactions", "pins", "businessProfile", "recurring")
        required.forEach { require(root.has(it)) { "النسخة ناقصة: $it" } }
        require(root.get("settings") is JSONObject) { "بيانات الإعدادات غير صالحة" }
        require(root.get("businessProfile") is JSONObject) { "بيانات الملف التجاري غير صالحة" }
        for (i in 0 until root.getJSONArray("habayebTransactions").length()) {
            val tx = root.getJSONArray("habayebTransactions").getJSONObject(i)
            listOf("id", "customerId", "type", "amount", "timestamp").forEach {
                require(tx.has(it)) { "المعاملة المالية ناقصة: $it" }
            }
            require(tx.optString("amount").toBigDecimalOrNull() != null) { "مبلغ المعاملة غير صالح" }
        }
        for (i in 0 until root.getJSONArray("recurring").length()) {
            val r = root.getJSONArray("recurring").getJSONObject(i)
            listOf("id", "customerId", "amount", "type", "frequency", "startDateMillis").forEach {
                require(r.has(it)) { "قالب التكرار ناقص: $it" }
            }
            require(r.optString("amount").toBigDecimalOrNull() != null) { "مبلغ قالب التكرار غير صالح" }
            if (r.optBoolean("isRateCalculated", false)) {
                require(r.optString("currencyCode").isNotBlank() && r.optString("currencyCode") != "DEFAULT") { "قالب التكرار المصروف بلا عملة أصلية" }
                require(r.optString("exchangeRate").toBigDecimalOrNull()?.signum() == 1) { "سعر قالب التكرار غير صالح" }
            }
        }
    }

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    } catch (_: PackageManager.NameNotFoundException) { "1.0.0" }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun JSONObject.array(name: String) = getJSONArray(name).let { array -> (0 until array.length()).map { array.getJSONObject(it) } }

    private fun settingsJson(v: AppSettings) = JSONObject().apply {
        put("id", v.id)
        put("currencySymbol", v.currencySymbol)
        put("schoolExpensesEnabled", v.schoolExpensesEnabled)
        put("themeMode", v.themeMode)
        put("doubleCheckExit", v.doubleCheckExit)
        put("isFirstLaunch", v.isFirstLaunch)
        put("onboardingShown", v.onboardingShown)
        put("trashAutoCleanupPeriod", v.trashAutoCleanupPeriod)
        put("exchangeRatesJson", v.exchangeRatesJson)
    }
    private fun categoryJson(v: CustomCategory) = JSONObject().apply { put("id", v.id); put("name", v.name); put("tabType", v.tabType); put("iconEmoji", v.iconEmoji); put("displayOrder", v.displayOrder); put("isSystemClosed", v.isSystemClosed) }
    private fun trashJson(v: DeletedItemEntity) = JSONObject().apply { put("id", v.id); put("sourceSystem", v.sourceSystem); put("originalTableName", v.originalTableName); put("jsonData", v.jsonData); put("deletedAt", v.deletedAt); put("searchableText", v.searchableText); put("amount", v.amount.toPlainString()); put("displayName", v.displayName) }
    private fun customerJson(v: HabayebCustomer) = JSONObject().apply { put("id", v.id); put("name", v.name); put("phone", v.phone); put("notes", v.notes); put("createdAt", v.createdAt); put("initialType", v.initialType); put("categoryId", v.categoryId) }
    private fun habayebTransactionJson(v: HabayebTransaction) = JSONObject().apply { put("id", v.id); put("customerId", v.customerId); put("type", v.type); put("amount", v.amount.toPlainString()); put("timestamp", v.timestamp); put("description", v.description); put("linkedMainTxId", v.linkedMainTxId); put("isForeign", v.isForeign); put("currencyCode", v.currencyCode); put("foreignAmount", v.foreignAmount.toPlainString()); put("exchangeRate", v.exchangeRate.toPlainString()); put("isRateCalculated", v.isRateCalculated); put("equivalentAmount", v.equivalentAmount.toPlainString()); put("baseCurrencyCode", v.baseCurrencyCode); put("snapshotVersion", v.snapshotVersion); put("rateContext", v.rateContext) }
    private fun pinJson(v: PinnedCustomer) = JSONObject().apply { put("scopeCategoryId", v.scopeCategoryId); put("customerId", v.customerId) }
    private fun profileJson(v: BusinessProfile) = JSONObject().apply { put("id", v.id); put("name", v.name); put("description", v.description); put("logoPath", v.logoPath); put("phones", JSONArray(v.phones)) }
    private fun recurringJson(v: RecurringConfigEntity) = JSONObject().apply { put("id", v.id); put("originalTxId", v.originalTxId); put("customerId", v.customerId); put("customerName", v.customerName); put("amount", v.amount.toPlainString()); put("type", v.type); put("description", v.description); put("frequency", v.frequency); put("daysOfWeek", JSONArray(v.daysOfWeek)); put("daysOfMonth", JSONArray(v.daysOfMonth)); put("timeHour", v.timeHour); put("timeMinute", v.timeMinute); put("startDateMillis", v.startDateMillis); put("endDateMillis", v.endDateMillis); put("lastExecutedTimestamp", v.lastExecutedTimestamp); put("isActive", v.isActive); put("isForeign", v.isForeign); put("currencyCode", v.currencyCode); put("foreignAmount", v.foreignAmount.toPlainString()); put("exchangeRate", v.exchangeRate.toPlainString()); put("isRateCalculated", v.isRateCalculated); put("equivalentAmount", v.equivalentAmount.toPlainString()); put("baseCurrencyCode", v.baseCurrencyCode); put("snapshotVersion", v.snapshotVersion); put("rateContext", v.rateContext) }

    private fun parseSettings(o: JSONObject) = AppSettings(1, o.optString("currencySymbol", "ر.ي"), o.optBoolean("schoolExpensesEnabled", true), o.optInt("themeMode"), o.optBoolean("doubleCheckExit", true), o.optBoolean("isPasscodeEnabled"), o.optStringOrNull("passcodeHash"), o.optStringOrNull("recoveryPhraseHash"), o.optStringOrNull("recoveryHint"), o.optBoolean("isFirstLaunch", false), o.optBoolean("onboardingShown"), o.optString("trashAutoCleanupPeriod", "NEVER"), o.optString("exchangeRatesJson", "{}"))
    private fun parseCategory(o: JSONObject) = CustomCategory(o.getInt("id"), o.getString("name"), o.getString("tabType"), o.getString("iconEmoji"), o.getInt("displayOrder"), o.optBoolean("isSystemClosed", false))
    private fun parseTrash(o: JSONObject) = DeletedItemEntity(o.getString("id"), o.getString("sourceSystem"), o.getString("originalTableName"), o.optString("jsonData", "{}"), o.getLong("deletedAt"), o.optString("searchableText", ""), o.optString("amount", "0").toBigDecimalOrNull() ?: BigDecimal.ZERO, o.optString("displayName", ""))
    private fun parseCustomer(o: JSONObject) = HabayebCustomer(o.getString("id"), o.getString("name"), o.optString("phone", ""), o.optString("notes", ""), o.getLong("createdAt"), o.optString("initialType", "OWED_BY_THEM"), if (o.isNull("categoryId")) null else o.optInt("categoryId"))
    private fun parseHabayebTransaction(o: JSONObject) = HabayebTransaction(
        o.getString("id"),
        o.getString("customerId"),
        o.getString("type"),
        o.getString("amount").toBigDecimal(),
        o.getLong("timestamp"),
        o.optString("description", ""),
        o.optStringOrNull("linkedMainTxId"),
        o.optBoolean("isForeign"),
        o.optString("currencyCode", "DEFAULT"),
        o.optString("foreignAmount", "0").toBigDecimal(),
        o.optString("exchangeRate", "0").toBigDecimal(),
        o.optBoolean("isRateCalculated"),
        o.optString("equivalentAmount", "0").toBigDecimal(),
        o.optString("baseCurrencyCode", "DEFAULT"),
        o.optInt("snapshotVersion", 1),
        o.optString("rateContext", "")
    )
    private fun parsePin(o: JSONObject) = PinnedCustomer(o.getInt("scopeCategoryId"), o.getString("customerId"))
    private fun parseProfile(o: JSONObject) = BusinessProfile(1, o.optString("name"), o.optString("description"), o.optString("logoPath"), o.optJSONArray("phones")?.let { (0 until it.length()).map(it::getString) } ?: emptyList())
    private fun parseRecurring(o: JSONObject) = RecurringConfigEntity(
        o.getString("id"),
        o.optString("originalTxId", ""),
        o.getString("customerId"),
        o.optString("customerName", ""),
        o.getString("amount").toBigDecimal(),
        o.getString("type"),
        o.optString("description", ""),
        o.getString("frequency"),
        o.optJSONArray("daysOfWeek")?.ints() ?: emptyList(),
        o.optJSONArray("daysOfMonth")?.ints() ?: emptyList(),
        o.optInt("timeHour", 9),
        o.optInt("timeMinute", 0),
        o.getLong("startDateMillis"),
        o.optLong("endDateMillis", 0L),
        o.optLong("lastExecutedTimestamp", 0L),
        o.optBoolean("isActive", true),
        o.optBoolean("isForeign"),
        o.optString("currencyCode", "DEFAULT"),
        o.optString("foreignAmount", "0").toBigDecimal(),
        o.optString("exchangeRate", "0").toBigDecimal(),
        o.optBoolean("isRateCalculated"),
        o.optString("equivalentAmount", "0").toBigDecimal(),
        o.optString("baseCurrencyCode", "DEFAULT"),
        o.optInt("snapshotVersion", 1),
        o.optString("rateContext", "")
    )

    private fun JSONArray.ints() = (0 until length()).map { getInt(it) }
    private fun JSONObject.optStringOrNull(name: String): String? = if (isNull(name)) null else optString(name).takeIf(String::isNotBlank)
}
