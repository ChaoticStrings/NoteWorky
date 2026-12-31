package com.noteworky.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Picked files are copied into the app's own storage. Pitfall avoided: keeping
 * only the picker's Uri breaks as soon as the user deletes or moves the
 * original, or the permission grant expires after a reboot.
 */
class AttachmentStore(private val context: Context) {
    data class Copied(val relativePath: String, val displayName: String, val mimeType: String?)

    private val dir get() = File(context.filesDir, "attachments").apply { mkdirs() }

    suspend fun copy(uris: List<Uri>): List<Copied> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            runCatching {
                val cr = context.contentResolver
                val mime = cr.getType(uri)
                val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: "File"
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                    ?: name.substringAfterLast('.', "").takeIf { it.length in 1..5 } ?: "bin"
                val file = File(dir, "${UUID.randomUUID()}.$ext")
                cr.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                Copied("attachments/${file.name}", name, mime)
            }.getOrNull()
        }
    }

    fun file(relativePath: String) = File(context.filesDir, relativePath)

    fun viewIntent(relativePath: String, mime: String?): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file(relativePath))
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
