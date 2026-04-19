package com.fieldexplorer.importexport

import android.os.Build
import android.content.Intent
import android.net.Uri

const val FIELD_EXPLORER_ARCHIVE_MIME_TYPE = "application/x-field-explorer"
const val FIELD_EXPLORER_ARCHIVE_SHARE_MIME_TYPE = "application/zip"
const val FIELD_EXPLORER_ARCHIVE_EXTENSION = ".fex"

val FIELD_EXPLORER_IMPORT_MIME_TYPES = arrayOf(
    FIELD_EXPLORER_ARCHIVE_MIME_TYPE,
    "application/octet-stream",
    "application/zip",
    "*/*",
)

fun Uri.isFieldExplorerArchive(mimeType: String? = null): Boolean {
    val normalizedMimeType = mimeType?.lowercase().orEmpty()
    val path = buildString {
        append(toString())
        append(' ')
        append(lastPathSegment.orEmpty())
        append(' ')
        append(path.orEmpty())
    }.lowercase()
    return normalizedMimeType == FIELD_EXPLORER_ARCHIVE_MIME_TYPE ||
        path.contains(FIELD_EXPLORER_ARCHIVE_EXTENSION)
}

fun Intent.extractArchiveUri(): Uri? =
    data
        ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(Intent.EXTRA_STREAM)
        }
        ?: clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
