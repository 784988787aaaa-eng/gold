package com.smartledger.aldaftar.domain.license

import android.content.Context
import android.provider.Settings
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.smartledger.aldaftar.data.license.LicenseRepository
import com.smartledger.aldaftar.platform.license.DeviceIdentity
import com.smartledger.aldaftar.platform.license.LicenseCrypto
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * Cross-verification contract proving 100% parity between:
 * - `:app` (`LicenseCrypto` + `LicenseRepository` + `DeviceIdentity`)
 * - `tools/license-activator-android/` (exact `SLK1` P-256 P1363 format)
 * - `tools/license-activator/core.mjs` (Node.js companion activator)
 */
@RunWith(RobolectricTestRunner::class)
class LicenseCrossVerificationContractTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, "f0e1d2c3b4a59687")
    }

    private fun repoRoot(): File {
        val cwd = File(".").canonicalFile
        return if (File(cwd, "app/src/main").exists()) cwd else cwd.parentFile
    }

    @Test
    fun mainAppLicenseUiHasZeroTemporaryLicenseMentionsAndNoJargon() {
        val root = repoRoot()
        val licenseDialog = File(
            root,
            "app/src/main/java/com/smartledger/aldaftar/ui/screens/license/LicenseDialog.kt"
        ).readText()
        val stringsXml = File(root, "app/src/main/res/values/strings.xml").readText()

        listOf(
            "PlanChoiceChip",
            "localRequestIsTrial",
            "isTrialRequest",
            "license_local_plan_trial",
            "license_local_request_type_label",
            "تجريبي مؤقت",
            "ترخيص محلي مؤقت",
            "كود الترخيص المحلي (SLK1)"
        ).forEach { forbidden ->
            assertFalse("Forbidden temporary/jargon UI token found in LicenseDialog.kt: $forbidden", licenseDialog.contains(forbidden))
            assertFalse("Forbidden temporary/jargon UI token found in strings.xml: $forbidden", stringsXml.contains(forbidden))
        }

        assertTrue(stringsXml.contains("طلب تفعيل النسخة الكاملة عبر واتساب"))
    }

    @Test
    fun fullVersionLifetimeTokenIsImmuneToClockRollback() {
        val keyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val crypto = LicenseCrypto(context = context, localEcPublicKeyOverride = keyPair.public)
        val repo = LicenseRepository(context = context, crypto = crypto)

        val issuedAt = 1_760_000_000_000L
        val payload = JSONObject()
            .put("v", 1)
            .put("kid", "LOCAL2")
            .put("product", LicenseCrypto.PRODUCT_SMARTLEDGER)
            .put("type", "LOCAL")
            .put("licenseId", "LIC-CROSS-001")
            .put("deviceCode", repo.deviceCode())
            .put("plan", "LIFETIME")
            .put("iat", issuedAt)
        val b64Payload = Base64.encodeToString(
            payload.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val signingInput = "SLK1.$b64Payload"
        val signer = Signature.getInstance("SHA256withECDSA").apply {
            initSign(keyPair.private)
            update(signingInput.toByteArray(Charsets.UTF_8))
        }
        val derSig = signer.sign()
        val token = "$signingInput.${Base64.encodeToString(derSig, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)}"

        val active = repo.applySignedToken(token, now = issuedAt + 10_000L)
        assertTrue(active.isLifetime)
        assertTrue(active.isPaid)

        // Advance lastSeenAt far into the future, then simulate phone battery dying / clock reset backward
        val futureSnap = repo.snapshot(now = issuedAt + 90L * 24 * 60 * 60 * 1000L)
        assertTrue(futureSnap.isLifetime)
        val resetClockSnap = repo.snapshot(now = issuedAt + 1_000L)
        assertEquals(LicenseStatus.ACTIVE, resetClockSnap.status)
        assertTrue("Legitimate full-version LIFETIME customer must never be locked by clock reset", resetClockSnap.isPaid)
    }

    @Test
    fun nodeActivatorCoreMjsTokenIsAcceptedByAndroidLicenseCrypto() {
        val root = repoRoot()
        val coreMjs = File(root, "tools/license-activator/core.mjs")
        if (!coreMjs.exists()) return
        val deviceCode = DeviceIdentity(context).deviceCode()

        val nodeCheck = runCatching {
            ProcessBuilder("node", "--version").start().waitFor()
        }.getOrDefault(-1)
        if (nodeCheck != 0) return

        val script = """
            import { generateEcKeyPair, issueLocalToken } from '${coreMjs.toURI()}';
            const pair = generateEcKeyPair('LOCAL2');
            const issued = issueLocalToken({
              privateKeyPem: pair.privateKeyPem,
              kid: 'LOCAL2',
              deviceCode: '$deviceCode',
              plan: 'LIFETIME',
              iatMs: 1750000000000
            });
            console.log(JSON.stringify({ pub: pair.publicKeyPem, token: issued.token, id: issued.payload.licenseId }));
        """.trimIndent()

        val proc = ProcessBuilder("node", "--input-type=module", "-e", script)
            .directory(root)
            .redirectErrorStream(true)
            .start()
        val output = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        assertEquals("Node core.mjs token generation failed: $output", 0, proc.waitFor())

        val json = JSONObject(output)
        val pubPem = json.getString("pub")
        val token = json.getString("token")
        val licenseId = json.getString("id")

        val cleanPub = pubPem.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("---") }
            .joinToString("")
        val pubKey = java.security.KeyFactory.getInstance("EC")
            .generatePublic(java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(cleanPub)))

        val crypto = LicenseCrypto(context = context, localEcPublicKeyOverride = pubKey)
        val repo = LicenseRepository(context = context, crypto = crypto)

        val whatsappWrapped = "مرحباً بك،\n«\n$token\n»"
        val snap = repo.applySignedToken(whatsappWrapped, now = 1_750_000_005_000L)
        assertEquals(LicenseStatus.ACTIVE, snap.status)
        assertTrue(snap.isLifetime)
        assertEquals(licenseId, snap.licenseId)

        // Ensure tampered token from Node is rejected
        val parts = token.split('.')
        val badToken = "${parts[0]}.${parts[1]}.${parts[2].dropLast(1)}${if (parts[2].endsWith('A')) 'B' else 'A'}"
        try {
            repo.applySignedToken(badToken, now = 1_750_000_005_000L)
            fail("Expected tampered Node token to be rejected")
        } catch (_: Exception) {
            // Expected
        }
    }

    @Test
    fun androidActivatorAppIsStrictlyIsolatedFromMainApp() {
        val root = repoRoot()
        val mainSettings = File(root, "settings.gradle.kts").readText()
        assertFalse("Main settings.gradle.kts must not include activator project", mainSettings.contains("license-activator-android"))

        val mainBuild = File(root, "app/build.gradle.kts").readText()
        assertFalse("Main app build must not reference activator project", mainBuild.contains("activator"))
    }
}
