package com.smartledger.activator.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.smartledger.activator.core.BackupEnvelopeCrypto
import com.smartledger.activator.core.LicenseProtocol
import org.json.JSONArray
import org.json.JSONObject
import java.security.PrivateKey
import java.security.PublicKey
import java.util.Base64

data class SigningKeyMeta(
    val kid: String,
    val publicKeyPem: String,
    val fingerprint: String,
    val createdAt: Long,
    val isActive: Boolean,
    val isArchived: Boolean
) {
    val keyringSnippet: String
        get() = LicenseProtocol.formatKeyringEntry(kid, publicKeyPem)
}

class SigningKeyStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun readRawRecords(): MutableList<JSONObject> {
        val raw = prefs.getString(KEY_RECORDS_JSON, null) ?: return mutableListOf()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return mutableListOf()
        val out = mutableListOf<JSONObject>()
        for (i in 0 until array.length()) {
            array.optJSONObject(i)?.let(out::add)
        }
        return out
    }

    private fun writeRawRecords(records: List<JSONObject>) {
        val array = JSONArray()
        records.forEach(array::put)
        prefs.edit().putString(KEY_RECORDS_JSON, array.toString()).apply()
    }

    fun listKeys(): List<SigningKeyMeta> =
        readRawRecords()
            .map { obj ->
                SigningKeyMeta(
                    kid = obj.getString("kid"),
                    publicKeyPem = obj.getString("publicKeyPem"),
                    fingerprint = obj.getString("fingerprint"),
                    createdAt = obj.optLong("createdAt", 0L),
                    isActive = obj.optBoolean("isActive", false),
                    isArchived = obj.optBoolean("isArchived", false)
                )
            }
            .sortedWith(compareByDescending<SigningKeyMeta> { it.isActive }.thenBy { it.isArchived }.thenByDescending { it.createdAt })

    fun saveKeyPair(pair: LicenseProtocol.GeneratedKeyPair): SigningKeyMeta {
        val validKid = LicenseProtocol.validateKid(pair.kid)
        val records = readRawRecords()
        require(records.none { it.optString("kid") == validKid }) {
            "المفتاح $validKid موجود مسبقاً؛ اختر معرّفاً جديداً (مثل LOCAL3)"
        }
        // Deactivate previous active keys so the newly added key becomes active cleanly.
        records.forEach { it.put("isActive", false) }
        val entry = JSONObject()
            .put("kid", validKid)
            .put("publicKeyPem", pair.publicKeyPem)
            .put("privateKeyPkcs8", Base64.getEncoder().encodeToString(pair.privateKeyPkcs8))
            .put("fingerprint", pair.fingerprint)
            .put("createdAt", pair.createdAt)
            .put("isActive", true)
            .put("isArchived", false)
        records.add(entry)
        writeRawRecords(records)
        return SigningKeyMeta(
            kid = validKid,
            publicKeyPem = pair.publicKeyPem,
            fingerprint = pair.fingerprint,
            createdAt = pair.createdAt,
            isActive = true,
            isArchived = false
        )
    }

    fun getActiveKeyOrNull(): SigningKeyMeta? =
        listKeys().firstOrNull { it.isActive } ?: listKeys().firstOrNull { !it.isArchived }

    fun getPrivateKey(kid: String): PrivateKey {
        val validKid = LicenseProtocol.validateKid(kid)
        val entry = readRawRecords().firstOrNull { it.optString("kid") == validKid }
            ?: throw IllegalStateException("المفتاح $validKid غير موجود")
        val pkcs8 = Base64.getDecoder().decode(entry.getString("privateKeyPkcs8"))
        return LicenseProtocol.parsePrivateKeyPkcs8(pkcs8)
    }

    fun getPublicKey(kid: String): PublicKey {
        val validKid = LicenseProtocol.validateKid(kid)
        val entry = readRawRecords().firstOrNull { it.optString("kid") == validKid }
            ?: throw IllegalStateException("المفتاح $validKid غير موجود")
        return LicenseProtocol.parsePublicKeyPem(entry.getString("publicKeyPem"))
    }

    fun getPublicKeyringMap(): Map<String, PublicKey> =
        listKeys().associate { it.kid to LicenseProtocol.parsePublicKeyPem(it.publicKeyPem) }

    fun setActiveKey(kid: String) {
        val validKid = LicenseProtocol.validateKid(kid)
        val records = readRawRecords()
        require(records.any { it.optString("kid") == validKid }) { "المفتاح $validKid غير موجود" }
        records.forEach {
            val isTarget = it.optString("kid") == validKid
            it.put("isActive", isTarget)
            if (isTarget) it.put("isArchived", false)
        }
        writeRawRecords(records)
    }

    fun archiveKey(kid: String) {
        val validKid = LicenseProtocol.validateKid(kid)
        val records = readRawRecords()
        val target = records.firstOrNull { it.optString("kid") == validKid }
            ?: throw IllegalArgumentException("المفتاح $validKid غير موجود")
        target.put("isArchived", true)
        target.put("isActive", false)
        writeRawRecords(records)
    }

    fun exportPublicKeyringPem(): String {
        val entries = listKeys().map { it.kid to it.publicKeyPem }
        require(entries.isNotEmpty()) { "لا توجد مفاتيح عامة محفوظة" }
        return LicenseProtocol.formatCombinedKeyring(entries)
    }

    fun exportEncryptedKeyBackup(kid: String, passphrase: String): String {
        val validKid = LicenseProtocol.validateKid(kid)
        val entry = readRawRecords().firstOrNull { it.optString("kid") == validKid }
            ?: throw IllegalArgumentException("المفتاح $validKid غير موجود")
        val pkcs8 = Base64.getDecoder().decode(entry.getString("privateKeyPkcs8"))
        val privateKeyPem = LicenseProtocol.encodePem("PRIVATE KEY", pkcs8)
        val payload = JSONObject()
            .put("kid", validKid)
            .put("privateKeyPem", privateKeyPem)
            .put("publicKeyPem", entry.getString("publicKeyPem"))
            .put("createdAt", entry.optLong("createdAt", System.currentTimeMillis()))
            .toString()
        return BackupEnvelopeCrypto.encrypt(
            format = BackupEnvelopeCrypto.FORMAT_KEY_BACKUP,
            plaintext = payload,
            passphrase = passphrase
        )
    }

    fun importEncryptedKeyBackup(envelopeJson: String, passphrase: String): SigningKeyMeta {
        val plain = BackupEnvelopeCrypto.decrypt(
            expectedFormat = BackupEnvelopeCrypto.FORMAT_KEY_BACKUP,
            envelopeJson = envelopeJson,
            passphrase = passphrase
        )
        val obj = JSONObject(plain)
        val kid = obj.getString("kid")
        val pem = obj.getString("privateKeyPem")
        val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
        val pair = LicenseProtocol.importPrivateKeyPem(kid, pem, createdAt)
        return saveKeyPair(pair)
    }

    companion object {
        private const val PREFS_NAME = "activator_signing_keys_prefs"
        private const val KEY_RECORDS_JSON = "signing_keys_json"
    }
}
