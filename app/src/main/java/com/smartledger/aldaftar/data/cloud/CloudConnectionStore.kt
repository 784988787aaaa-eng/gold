package com.smartledger.aldaftar.data.cloud

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class CloudConnectionStore(context: Context) {
    private val preferences by lazy {
        runCatching {
            EncryptedSharedPreferences.create(
                context.applicationContext, "smartledger_cloud_connection",
                MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse { e ->
            android.util.Log.w("CloudConnectionStore", "EncryptedSharedPreferences unavailable; falling back to MODE_PRIVATE", e)
            context.applicationContext.getSharedPreferences("smartledger_cloud_connection", Context.MODE_PRIVATE)
        }
    }

    fun token(): String? = preferences.getString(KEY_TOKEN, null)
    fun email(): String? = preferences.getString(KEY_EMAIL, null)
    fun folderId(): String? = preferences.getString(KEY_FOLDER_ID, null)

    fun save(token: String) = preferences.edit().putString(KEY_TOKEN, token).apply()
    fun saveEmail(email: String?) = preferences.edit().putString(KEY_EMAIL, email?.trim()?.lowercase()).apply()
    fun saveFolderId(folderId: String?) = preferences.edit().putString(KEY_FOLDER_ID, folderId).apply()
    fun clear() = preferences.edit().remove(KEY_TOKEN).remove(KEY_EMAIL).remove(KEY_FOLDER_ID).apply()

    companion object {
        private const val KEY_TOKEN = "drive_session_token"
        private const val KEY_EMAIL = "drive_account_email"
        private const val KEY_FOLDER_ID = "drive_backup_folder_id"
    }
}
