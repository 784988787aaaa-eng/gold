package com.smartledger.activator.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class ActivatorCoreTest {

    private fun makeDeviceCode(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return DeviceCodeValidator.formatFromDigest(digest)
    }

    @Test
    fun deviceCodeValidationNormalizesWhatsappAndDetectsTypos() {
        val code = makeDeviceCode("merchant-phone-1")
        assertTrue(code.matches(Regex("^SLD-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$")))
        assertTrue(DeviceCodeValidator.isValid(code))
        assertTrue(DeviceCodeValidator.isValid("\u200F  ${code.lowercase()}  \u200E"))
        assertTrue(DeviceCodeValidator.isValid("رمز الجهاز: $code"))

        val mutated = code.dropLast(1) + if (code.endsWith('A')) 'B' else 'A'
        assertFalse(DeviceCodeValidator.isValid(mutated))
        assertFalse(DeviceCodeValidator.isValid("SLD-0000-0000-0000"))
    }

    @Test
    fun keygenImportDerivesIdenticalPublicKeyAndFingerprint() {
        val generated = LicenseProtocol.generateKeyPair("LOCAL2")
        val imported = LicenseProtocol.importPrivateKeyPem("LOCAL2", generated.privateKeyPem)

        assertArrayEquals(generated.publicKeySpki, imported.publicKeySpki)
        assertEquals(generated.publicKeyPem, imported.publicKeyPem)
        assertEquals(generated.fingerprint, imported.fingerprint)
        assertTrue(imported.keyringSnippet.startsWith("# kid: LOCAL2\n-----BEGIN PUBLIC KEY-----"))

        // Reject forbidden legacy kid
        try {
            LicenseProtocol.validateKid("LOCAL1")
            fail("Expected LOCAL1 to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun issuedFullVersionTokenPassesSelfVerifyAndRejectsTampering() {
        val pair = LicenseProtocol.generateKeyPair("LOCAL2")
        val otherPair = LicenseProtocol.generateKeyPair("LOCAL2")
        val pubKey = LicenseProtocol.parsePublicKeyPem(pair.publicKeyPem)
        val privKey = LicenseProtocol.parsePrivateKeyPkcs8(pair.privateKeyPkcs8)
        val devA = makeDeviceCode("device-A")
        val devB = makeDeviceCode("device-B")

        val issued = LicenseProtocol.issueFullVersionToken(
            privateKey = privKey,
            publicKey = pubKey,
            kid = "LOCAL2",
            deviceCode = devA,
            issuedAtMs = 1_750_000_000_000L
        )
        assertTrue(issued.token.startsWith("SLK1."))
        assertEquals("LIFETIME", issued.plan)
        assertTrue("Expected compact token (< 360 chars), got ${issued.token.length}", issued.token.length < 360)

        // WhatsApp wrapper + bidi marks + newlines are cleaned automatically
        val waMsg = LicenseProtocol.formatWhatsAppMessage(issued.token, devA, "بقالة الأمانة")
        assertTrue(waMsg.contains("النسخة الكاملة"))
        assertFalse(waMsg.contains("مؤقت"))
        val waVerified = LicenseProtocol.verifyToken(waMsg, mapOf("LOCAL2" to pubKey), devA)
        assertTrue(waVerified.valid)
        assertEquals("LIFETIME", waVerified.plan)
        assertEquals(issued.licenseId, waVerified.licenseId)

        // Rejection cases
        assertFalse(LicenseProtocol.verifyToken(issued.token, mapOf("LOCAL2" to pubKey), devB).valid)
        assertFalse(LicenseProtocol.verifyToken(issued.token, mapOf("LOCAL2" to LicenseProtocol.parsePublicKeyPem(otherPair.publicKeyPem)), devA).valid)
        assertFalse(LicenseProtocol.verifyToken("SLK1.broken", mapOf("LOCAL2" to pubKey), devA).valid)

        val parts = issued.token.split('.')
        val badPayload = parts[1].substring(0, 3) + (if (parts[1][3] == 'A') 'B' else 'A') + parts[1].substring(4)
        assertFalse(LicenseProtocol.verifyToken("${parts[0]}.$badPayload.${parts[2]}", mapOf("LOCAL2" to pubKey), devA).valid)

        val badSig = parts[2].substring(0, 6) + (if (parts[2][6] == 'A') 'B' else 'A') + parts[2].substring(7)
        assertFalse(LicenseProtocol.verifyToken("${parts[0]}.${parts[1]}.$badSig", mapOf("LOCAL2" to pubKey), devA).valid)
    }

    @Test
    fun backupEnvelopeEncryptsDecryptsAndRejectsWrongPasswordOrTamper() {
        val secret = """{"kid":"LOCAL2","privateKeyPem":"TEST-SECRET"}"""
        val envelope = BackupEnvelopeCrypto.encrypt(
            format = BackupEnvelopeCrypto.FORMAT_KEY_BACKUP,
            plaintext = secret,
            passphrase = "StrongOwnerPassword!2026"
        )
        assertFalse(envelope.contains("TEST-SECRET"))

        val decrypted = BackupEnvelopeCrypto.decrypt(
            expectedFormat = BackupEnvelopeCrypto.FORMAT_KEY_BACKUP,
            envelopeJson = envelope,
            passphrase = "StrongOwnerPassword!2026"
        )
        assertEquals(secret, decrypted)

        // Wrong passphrase must fail clearly
        try {
            BackupEnvelopeCrypto.decrypt(
                expectedFormat = BackupEnvelopeCrypto.FORMAT_KEY_BACKUP,
                envelopeJson = envelope,
                passphrase = "WrongPassword!2026"
            )
            fail("Expected wrong passphrase to fail")
        } catch (ex: IllegalArgumentException) {
            assertTrue(ex.message.orEmpty().contains("كلمة المرور"))
        }

        // Wrong format tag must fail clearly
        try {
            BackupEnvelopeCrypto.decrypt(
                expectedFormat = BackupEnvelopeCrypto.FORMAT_REGISTRY_BACKUP,
                envelopeJson = envelope,
                passphrase = "StrongOwnerPassword!2026"
            )
            fail("Expected format mismatch to fail")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun pinHasherVerifiesAndRejectsInvalidPins() {
        val record = PinHasher.hash("482915")
        assertTrue(PinHasher.verify("482915", record.saltBase64, record.hashBase64))
        assertFalse(PinHasher.verify("482916", record.saltBase64, record.hashBase64))
        assertFalse(PinHasher.verify("", record.saltBase64, record.hashBase64))

        try {
            PinHasher.hash("12")
            fail("Expected short PIN to fail")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun activatorManifestHasZeroInternetPermissionAndNoBackup() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() } ?: error("AndroidManifest.xml not found")
        val xml = manifestFile.readText()
        assertTrue("Manifest must explicitly remove INTERNET", xml.contains("android.permission.INTERNET\" tools:node=\"remove\""))
        assertTrue("Manifest must set allowBackup=false", xml.contains("android:allowBackup=\"false\""))
    }
}
