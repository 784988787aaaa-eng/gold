package com.smartledger.activator.data.repository

import com.smartledger.activator.core.BackupEnvelopeCrypto
import com.smartledger.activator.core.DeviceCodeValidator
import com.smartledger.activator.core.LicenseProtocol
import com.smartledger.activator.data.local.IssuedLicenseDao
import com.smartledger.activator.data.local.IssuedLicenseEntity
import com.smartledger.activator.data.security.SigningKeyMeta
import com.smartledger.activator.data.security.SigningKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class ActivatorRepository(
    private val dao: IssuedLicenseDao,
    private val keyStore: SigningKeyStore
) {
    fun observeLicenses(query: String): Flow<List<IssuedLicenseEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) dao.observeAll() else dao.search(trimmed)
    }

    suspend fun listKeys(): List<SigningKeyMeta> = withContext(Dispatchers.IO) {
        keyStore.listKeys()
    }

    suspend fun generateAndSaveKey(kid: String): SigningKeyMeta = withContext(Dispatchers.IO) {
        val pair = LicenseProtocol.generateKeyPair(kid)
        keyStore.saveKeyPair(pair)
    }

    suspend fun importPrivateKeyPem(kid: String, pem: String): SigningKeyMeta = withContext(Dispatchers.IO) {
        val pair = LicenseProtocol.importPrivateKeyPem(kid, pem)
        keyStore.saveKeyPair(pair)
    }

    suspend fun setActiveKey(kid: String) = withContext(Dispatchers.IO) {
        keyStore.setActiveKey(kid)
    }

    suspend fun archiveKey(kid: String) = withContext(Dispatchers.IO) {
        keyStore.archiveKey(kid)
    }

    suspend fun exportPublicKeyringPem(): String = withContext(Dispatchers.IO) {
        keyStore.exportPublicKeyringPem()
    }

    suspend fun exportEncryptedKeyBackup(kid: String, passphrase: String): String = withContext(Dispatchers.IO) {
        keyStore.exportEncryptedKeyBackup(kid, passphrase)
    }

    suspend fun importEncryptedKeyBackup(envelopeJson: String, passphrase: String): SigningKeyMeta = withContext(Dispatchers.IO) {
        keyStore.importEncryptedKeyBackup(envelopeJson, passphrase)
    }

    suspend fun issueAndSaveFullLicense(
        deviceCode: String,
        customerName: String,
        phone: String,
        receiptRef: String,
        notes: String
    ): IssuedLicenseEntity = withContext(Dispatchers.IO) {
        val activeKey = keyStore.getActiveKeyOrNull()
            ?: throw IllegalStateException("لا يوجد مفتاح توقيع نشط؛ أنشئ مفتاحاً أو استورده أولاً")
        val privateKey = keyStore.getPrivateKey(activeKey.kid)
        val publicKey = keyStore.getPublicKey(activeKey.kid)
        val issued = LicenseProtocol.issueFullVersionToken(
            privateKey = privateKey,
            publicKey = publicKey,
            kid = activeKey.kid,
            deviceCode = deviceCode
        )
        val entity = IssuedLicenseEntity(
            licenseId = issued.licenseId,
            kid = issued.kid,
            deviceCode = issued.deviceCode,
            customerName = customerName.trim(),
            phone = phone.trim(),
            receiptRef = receiptRef.trim(),
            notes = notes.trim(),
            token = issued.token,
            issuedAt = issued.issuedAt
        )
        dao.upsert(entity)
        entity
    }

    suspend fun deleteRecord(licenseId: String) = withContext(Dispatchers.IO) {
        dao.deleteById(licenseId)
    }

    suspend fun verifyToken(
        rawToken: String,
        expectedDeviceCode: String,
        externalPublicKeyPem: String
    ): LicenseProtocol.VerificationResult = withContext(Dispatchers.IO) {
        val keyring = if (externalPublicKeyPem.isNotBlank()) {
            val parsed = parseExternalKeyring(externalPublicKeyPem)
            if (parsed.isEmpty()) {
                return@withContext LicenseProtocol.VerificationResult(
                    valid = false,
                    errorMessage = "المفتاح العام الخارجي غير صالح"
                )
            }
            parsed
        } else {
            keyStore.getPublicKeyringMap()
        }
        if (keyring.isEmpty()) {
            return@withContext LicenseProtocol.VerificationResult(
                valid = false,
                errorMessage = "لا توجد مفاتيح عامة محفوظة للتحقق؛ أضف مفتاحاً أو الصق مفتاحاً عاماً خارجياً"
            )
        }
        val expected = expectedDeviceCode.takeIf { it.isNotBlank() }?.let(DeviceCodeValidator::normalize)
        LicenseProtocol.verifyToken(rawToken, keyring, expected)
    }

    suspend fun exportEncryptedRegistryBackup(passphrase: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val records = dao.getAllDirect()
        val array = JSONArray()
        records.forEach { rec ->
            array.put(
                JSONObject()
                    .put("licenseId", rec.licenseId)
                    .put("kid", rec.kid)
                    .put("deviceCode", rec.deviceCode)
                    .put("customerName", rec.customerName)
                    .put("phone", rec.phone)
                    .put("receiptRef", rec.receiptRef)
                    .put("notes", rec.notes)
                    .put("token", rec.token)
                    .put("issuedAt", rec.issuedAt)
            )
        }
        val envelope = BackupEnvelopeCrypto.encrypt(
            format = BackupEnvelopeCrypto.FORMAT_REGISTRY_BACKUP,
            plaintext = array.toString(),
            passphrase = passphrase
        )
        records.size to envelope
    }

    suspend fun importEncryptedRegistryBackup(envelopeJson: String, passphrase: String): Int = withContext(Dispatchers.IO) {
        val plain = BackupEnvelopeCrypto.decrypt(
            expectedFormat = BackupEnvelopeCrypto.FORMAT_REGISTRY_BACKUP,
            envelopeJson = envelopeJson,
            passphrase = passphrase
        )
        val array = runCatching { JSONArray(plain) }
            .getOrElse { throw IllegalArgumentException("محتوى ملف السجل غير صالح") }
        val entities = mutableListOf<IssuedLicenseEntity>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val licenseId = obj.optString("licenseId").trim()
            val token = obj.optString("token").trim()
            val kid = obj.optString("kid").trim()
            val deviceCode = obj.optString("deviceCode").trim()
            if (licenseId.isBlank() || token.isBlank() || kid.isBlank() || deviceCode.isBlank()) continue
            entities.add(
                IssuedLicenseEntity(
                    licenseId = licenseId,
                    kid = kid,
                    deviceCode = deviceCode,
                    customerName = obj.optString("customerName"),
                    phone = obj.optString("phone"),
                    receiptRef = obj.optString("receiptRef"),
                    notes = obj.optString("notes"),
                    token = token,
                    issuedAt = obj.optLong("issuedAt", 0L)
                )
            )
        }
        if (entities.isNotEmpty()) {
            dao.upsertAll(entities)
        }
        entities.size
    }

    private fun parseExternalKeyring(pemText: String): Map<String, java.security.PublicKey> {
        val out = linkedMapOf<String, java.security.PublicKey>()
        var pendingKid: String? = null
        var inPem = false
        val current = StringBuilder()
        val kidRegex = Regex("^#\\s*kid\\s*[:=]\\s*(LOCAL[A-Z0-9_-]{1,24})\\s*$", RegexOption.IGNORE_CASE)

        pemText.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (!inPem && line.startsWith("#")) {
                kidRegex.find(line)?.let { pendingKid = it.groupValues[1].uppercase() }
                return@forEach
            }
            if (line.startsWith("-----BEGIN PUBLIC KEY-----")) {
                inPem = true
                current.clear()
                current.append(line).append('\n')
                return@forEach
            }
            if (inPem) {
                current.append(line).append('\n')
                if (line.startsWith("-----END PUBLIC KEY-----")) {
                    runCatching { LicenseProtocol.parsePublicKeyPem(current.toString()) }.getOrNull()?.let { key ->
                        val kid = pendingKid ?: LicenseProtocol.DEFAULT_KID
                        out[kid] = key
                    }
                    pendingKid = null
                    inPem = false
                    current.clear()
                }
            }
        }
        return out
    }
}
