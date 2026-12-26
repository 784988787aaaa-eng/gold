package com.smartledger.aldaftar.data.license

import android.content.Context
import com.smartledger.aldaftar.domain.license.LicensePlan
import com.smartledger.aldaftar.domain.license.LicenseSnapshot
import com.smartledger.aldaftar.domain.license.LicenseStatus
import com.smartledger.aldaftar.domain.license.LicenseType
import com.smartledger.aldaftar.domain.license.RevocationReason
import com.smartledger.aldaftar.platform.license.DeviceIdentity
import com.smartledger.aldaftar.platform.license.LicenseCrypto
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

/**
 * Local offline-only licensing repository.
 * Verifies compact ECDSA P-256 (`SLK1`) tokens bound to the device's `SLD-XXXX-XXXX-XXXX` code.
 * Zero network or cloud licensing dependency; Google Sign-In is reserved solely for Drive backup.
 */
class LicenseRepository(
    private val context: Context,
    private val crypto: LicenseCrypto = LicenseCrypto(context)
) {
    companion object {
        const val TRIAL_LIMIT = 100
        private const val CLOCK_ROLLBACK_TOLERANCE_MS = 5L * 60 * 1000
    }

    private val store = LicenseStore(context)
    private val device = DeviceIdentity(context)
    private val creationMutex = Mutex()

    private val _onLicenseRequired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val onLicenseRequired: SharedFlow<Unit> = _onLicenseRequired.asSharedFlow()

    fun triggerLicenseRequired() {
        _onLicenseRequired.tryEmit(Unit)
    }

    fun syncTrialUsedWithCount(dbCount: Int) {
        if (store.trialUsed != dbCount) {
            store.trialUsed = dbCount
        }
    }

    fun isEligibleToCreate(currentUsed: Int? = null): Boolean {
        val state = snapshot()
        if (state.status == LicenseStatus.REVOKED ||
            state.status == LicenseStatus.VERIFICATION_REQUIRED ||
            state.status == LicenseStatus.TRIAL_EXPIRED
        ) return false
        if (state.isPaid) return true
        val used = currentUsed ?: store.trialUsed
        return used < TRIAL_LIMIT
    }

    fun snapshot(now: Long = System.currentTimeMillis()): LicenseSnapshot {
        val planEnum = when (store.plan?.uppercase()) {
            "TRIAL" -> LicensePlan.TRIAL
            else -> LicensePlan.LIFETIME
        }

        val token = store.token ?: return LicenseSnapshot(
            type = LicenseType.LOCAL,
            plan = planEnum,
            status = LicenseStatus.TRIAL,
            deviceCode = device.deviceCode(),
            trialUsed = store.trialUsed
        )

        return runCatching {
            parse(crypto.verify(token), now)
        }.getOrElse {
            LicenseSnapshot(
                type = LicenseType.LOCAL,
                status = LicenseStatus.REVOKED,
                deviceCode = device.deviceCode(),
                trialUsed = store.trialUsed
            )
        }
    }

    fun deviceCode(): String = device.deviceCode()

    fun deviceFingerprint(): String = device.fingerprint()

    fun sanitizeToken(rawToken: String): String = crypto.sanitizeToken(rawToken)

    fun applySignedToken(token: String, now: Long = System.currentTimeMillis()): LicenseSnapshot {
        val cleanToken = crypto.sanitizeToken(token)
        val body = crypto.verify(cleanToken)
        require(body.optString("product") == LicenseCrypto.PRODUCT_SMARTLEDGER) {
            "الترخيص يخص منتجاً آخر"
        }

        val rawType = body.optString("type").trim().uppercase()
        require(rawType == LicenseType.LOCAL.name) {
            "النظام السحابي غير معتمد في هذا الإصدار. يرجى استخدام كود أو ملف ترخيص محلي (SLK1)."
        }

        val planStr = body.optString("plan", body.optString("licenseType")).trim().uppercase()
        require(planStr == "LIFETIME" || planStr == "TRIAL") {
            "خطة الترخيص غير صالحة"
        }
        val planEnum = if (planStr == "TRIAL") LicensePlan.TRIAL else LicensePlan.LIFETIME

        val version = body.optInt("v", 0)
        val licenseId = body.optString("licenseId").trim()
        val iat = body.optLong("iat", 0L)

        require(version >= 1) { "إصدار الترخيص غير مدعوم أو ناقص" }
        require(licenseId.isNotBlank()) { "معرف الترخيص مفقود" }
        require(iat > 0L) { "تاريخ إصدار الترخيص مفقود أو غير صالح" }

        val rawTokenDeviceCode = body.optString("deviceCode")
        require(rawTokenDeviceCode.isNotBlank()) { "رمز الجهاز مفقود في ملف أو كود الترخيص" }
        val normalizedTokenDevice = DeviceIdentity.normalizeDeviceCode(rawTokenDeviceCode)
        val currentDeviceCode = DeviceIdentity.normalizeDeviceCode(device.deviceCode())
        require(DeviceIdentity.isValidDeviceCode(normalizedTokenDevice)) {
            "صيغة رمز الجهاز داخل الترخيص غير صالحة"
        }
        require(normalizedTokenDevice == currentDeviceCode) {
            "الترخيص لا يخص هذا الجهاز. رمز جهازك: $currentDeviceCode"
        }

        val trialEndsAt = body.optLong("trialEndsAt", 0L).takeIf { it > 0L }
        if (planEnum == LicensePlan.TRIAL) {
            require(trialEndsAt != null) { "تاريخ انتهاء الفترة التجريبية مفقود" }
            require(trialEndsAt > iat) { "تاريخ انتهاء الفترة التجريبية غير صالح" }
            require(now < trialEndsAt) { "انتهت مدة هذا الترخيص التجريبي ولا يمكن تفعيله" }
        }

        val clockRolledBack = planEnum == LicensePlan.TRIAL &&
            store.lastSeenAt > 0L && now + CLOCK_ROLLBACK_TOLERANCE_MS < store.lastSeenAt
        check(!clockRolledBack) { "تم اكتشاف تراجع في ساعة الجهاز. يرجى ضبط التاريخ والوقت الصحيحين ثم المحاولة مجدداً" }

        val active = body.optBoolean("active", true)
        val revoked = body.optBoolean("revoked", false)
        require(active && !revoked) { "هذا الترخيص موقوف أو ملغى" }

        val maxDev = body.optInt("maxDevices", 1).coerceAtLeast(1)

        // All validation passed before mutating persistent state so an invalid/tampered token
        // never overwrites an existing valid license.
        store.token = cleanToken
        store.serverRevoked = false
        store.revocationReason = null
        store.revocationMessage = null
        store.activationRequired = false
        store.plan = planStr
        store.maxDevices = maxDev
        store.trialEndsAt = trialEndsAt ?: 0L
        store.accountCode = null
        store.email = null
        store.lastVerifiedAt = now

        return parse(body, now)
    }

    /**
     * Authorizes a database creation against the authoritative live DB count.
     * `trialUsed` is only a UI/cache mirror and is never used to grant capacity
     * when a live count is supplied. The mutex closes the check/insert race for
     * concurrent creation requests in the app process.
     */
    suspend fun <T> runAuthorizedCreation(
        currentUsed: suspend () -> Int,
        slots: Int = 1,
        block: suspend () -> T
    ): T? = creationMutex.withLock {
        require(slots > 0) { "slots must be positive" }
        val state = snapshot()
        if (state.status == LicenseStatus.REVOKED ||
            state.status == LicenseStatus.VERIFICATION_REQUIRED ||
            state.status == LicenseStatus.TRIAL_EXPIRED
        ) {
            _onLicenseRequired.tryEmit(Unit)
            return@withLock null
        }
        if (state.isPaid) return@withLock block()

        val used = currentUsed()
        if (used + slots > TRIAL_LIMIT) {
            store.trialUsed = used.coerceAtMost(TRIAL_LIMIT)
            _onLicenseRequired.tryEmit(Unit)
            return@withLock null
        }

        store.trialUsed = used + slots
        try {
            val result = block()
            // Reconcile from the DB immediately after a successful mutation.
            store.trialUsed = currentUsed().coerceAtMost(TRIAL_LIMIT)
            result
        } catch (t: Throwable) {
            store.trialUsed = currentUsed().coerceAtMost(TRIAL_LIMIT)
            throw t
        }
    }

    fun supportCodes(): Pair<String, String> {
        val code = device.deviceCode()
        val request = "RQ-" + UUID.randomUUID().toString().replace("-", "").take(4).uppercase() + "-" +
            UUID.randomUUID().toString().replace("-", "").take(2).uppercase()
        return code to request
    }

    fun signOutAccount() {
        // Signing out of Google Drive backup never removes a local offline license.
        val token = store.token
        val isLocal = token != null && runCatching {
            crypto.verify(token).optString("type").trim().equals(LicenseType.LOCAL.name, ignoreCase = true)
        }.getOrDefault(false)
        if (isLocal) {
            store.clearAccountMetadataOnly()
        } else {
            store.clearAccountMetadataOnly()
            store.serverRevoked = false
            store.revocationReason = null
            store.revocationMessage = null
            store.activationRequired = false
        }
    }

    private fun parse(body: JSONObject, now: Long): LicenseSnapshot {
        require(body.optString("product") == LicenseCrypto.PRODUCT_SMARTLEDGER) {
            "الترخيص يخص منتجاً آخر"
        }
        val type = LicenseType.valueOf(body.getString("type").trim().uppercase())
        require(type == LicenseType.LOCAL) { "الترخيص المحلي فقط مدعوم" }

        val planStr = body.optString("plan", body.optString("licenseType", "")).trim().uppercase()
        require(planStr == "LIFETIME" || planStr == "TRIAL") { "خطة الترخيص غير صالحة" }
        val planEnum = if (planStr == "TRIAL") LicensePlan.TRIAL else LicensePlan.LIFETIME

        require(body.optInt("v", 0) >= 1) { "إصدار الترخيص غير مدعوم" }
        require(body.optString("licenseId").isNotBlank()) { "معرف الترخيص مفقود" }
        val iat = body.optLong("iat", 0L)
        require(iat > 0L) { "تاريخ إصدار الترخيص غير صالح" }
        val normalizedTokenDevice = DeviceIdentity.normalizeDeviceCode(body.optString("deviceCode"))
        val currentDevice = DeviceIdentity.normalizeDeviceCode(device.deviceCode())
        require(DeviceIdentity.isValidDeviceCode(normalizedTokenDevice) && normalizedTokenDevice == currentDevice) {
            "الترخيص لا يخص هذا الجهاز"
        }

        val active = body.optBoolean("active", true)
        val maxDevices = body.optInt("maxDevices", 1).coerceAtLeast(1)
        val trialEndsAt = body.optLong("trialEndsAt", 0L).takeIf { it > 0L }
        if (planEnum == LicensePlan.TRIAL) {
            require(trialEndsAt != null) { "تاريخ انتهاء الفترة التجريبية مفقود" }
            require(trialEndsAt > iat) { "تاريخ انتهاء الفترة التجريبية غير صالح" }
        }

        val offlineUntil = body.optLong("offlineUntil", Long.MAX_VALUE)
        val revoked = body.optBoolean("revoked", false)
        val isExpired = planEnum == LicensePlan.TRIAL && trialEndsAt != null && now >= trialEndsAt

        // Full-version LIFETIME licenses are permanently immune to clock rollback / dead battery resets.
        val clockRolledBack = planEnum == LicensePlan.TRIAL &&
            store.lastSeenAt > 0L && now + CLOCK_ROLLBACK_TOLERANCE_MS < store.lastSeenAt
        if (now >= store.lastSeenAt) store.lastSeenAt = now

        val status = when {
            revoked || !active -> LicenseStatus.REVOKED
            isExpired -> LicenseStatus.TRIAL_EXPIRED
            clockRolledBack -> LicenseStatus.VERIFICATION_REQUIRED
            else -> LicenseStatus.ACTIVE
        }

        val revocationReason = when {
            revoked -> RevocationReason.ADMIN_REVOKED
            isExpired -> RevocationReason.TRIAL_EXPIRED
            clockRolledBack -> RevocationReason.CLOCK_ROLLED_BACK
            else -> RevocationReason.NONE
        }

        val revocationMessage = when (revocationReason) {
            RevocationReason.CLOCK_ROLLED_BACK ->
                "تم اكتشاف تراجع في ساعة الجهاز. يرجى ضبط التاريخ والوقت الصحيحين للمتابعة."
            RevocationReason.TRIAL_EXPIRED ->
                "انتهت الفترة التجريبية لهذا الترخيص."
            else -> null
        }

        return LicenseSnapshot(
            type = LicenseType.LOCAL,
            plan = planEnum,
            status = status,
            licenseId = body.optString("licenseId").takeIf { it.isNotBlank() },
            deviceCode = normalizedTokenDevice,
            lastVerifiedAt = store.lastVerifiedAt,
            offlineUntil = offlineUntil,
            trialEndsAt = trialEndsAt,
            remainingDays = if (planEnum == LicensePlan.TRIAL && trialEndsAt != null) {
                Math.max(0, Math.ceil((trialEndsAt - now).toDouble() / (24.0 * 60 * 60 * 1000)).toInt())
            } else null,
            maxDevices = maxDevices,
            active = active,
            revocationReason = revocationReason,
            revocationMessage = revocationMessage,
            trialUsed = store.trialUsed
        )
    }
}
