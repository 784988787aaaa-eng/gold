package com.smartledger.activator.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.smartledger.activator.R
import com.smartledger.activator.core.LicenseProtocol
import com.smartledger.activator.core.WesternDigits
import java.io.File

object DeliveryUtils {
    fun copyText(context: Context, label: String, text: String, toastText: String? = null) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastText ?: context.getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
    }

    fun readClipboard(context: Context): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
    }

    fun sendWhatsApp(
        context: Context,
        token: String,
        deviceCode: String,
        customerName: String,
        phone: String
    ) {
        val message = LicenseProtocol.formatWhatsAppMessage(token, deviceCode, customerName)
        val cleanPhone = WesternDigits.normalize(phone).filter { it.isDigit() }
        val encoded = Uri.encode(message)
        val url = if (cleanPhone.length >= 7) {
            "https://api.whatsapp.com/send?phone=$cleanPhone&text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(Intent.createChooser(fallback, context.getString(R.string.btn_share))) }
                .onFailure {
                    Toast.makeText(context, context.getString(R.string.toast_whatsapp_unavailable), Toast.LENGTH_SHORT).show()
                }
        }
    }

    fun shareExportFile(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String = "application/octet-stream",
        chooserTitle: String? = null
    ) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(dir, safeName)
            file.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, chooserTitle ?: context.getString(R.string.btn_share))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.toast_file_error), Toast.LENGTH_SHORT).show()
        }
    }

    fun readUriText(context: Context, uri: Uri, maxBytes: Int = 256 * 1024): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bytes = stream.readBytes()
            if (bytes.size > maxBytes) return@use null
            String(bytes, Charsets.UTF_8)
        }
    }.getOrNull()

    fun writeUriText(context: Context, uri: Uri, content: String): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
        } != null
    }.getOrDefault(false)
}
