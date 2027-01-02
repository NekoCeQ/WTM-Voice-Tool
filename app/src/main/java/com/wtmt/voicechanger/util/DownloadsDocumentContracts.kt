package com.wtmt.voicechanger.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts

val ARCHIVE_PICKER_MIME_TYPES: Array<String> = arrayOf(
    "application/zip",
    "application/x-zip-compressed",
    "application/vnd.rar",
    "application/x-rar-compressed",
    "application/octet-stream"
)

internal object DownloadsInitialUri {
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val DOWNLOAD_DOC_ID = "primary:Download"

    fun build(): Uri? = runCatching {
        DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, DOWNLOAD_DOC_ID)
    }.getOrNull()

    fun applyToIntent(intent: Intent): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                build()?.let { initialUri ->
                    intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
                }
            }
        }
        return intent
    }
}

class OpenDocumentInDownloads : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        DownloadsInitialUri.applyToIntent(super.createIntent(context, input))
}

class OpenMultipleDocumentsInDownloads : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        DownloadsInitialUri.applyToIntent(super.createIntent(context, input))
}

class OpenDocumentTreeInDownloads : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        val intent = super.createIntent(context, input)
        return if (input == null) {
            DownloadsInitialUri.applyToIntent(intent)
        } else {
            intent
        }
    }
}
