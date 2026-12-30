package com.phonerescue.app

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log

class MediaScanner(private val context: Context) {

    fun scan(): List<RecoveryItem> {
        val results = mutableListOf<RecoveryItem>()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return results

        scanCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Image", results)
        scanCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Video", results)
        scanCollection(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "Audio", results)

        return results.distinctBy { it.uri }
    }

    private fun scanCollection(
        collection: Uri,
        kind: String,
        results: MutableList<RecoveryItem>
    ) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_ADDED
        )

        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }

        try {
            context.contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val trashedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)
                val modifiedColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val addedColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)

                while (cursor.moveToNext()) {
                    if (cursor.getInt(trashedColumn) != 1) continue

                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: "Unknown"
                    if (id <= 0 || name.isBlank()) continue

                    val size = if (cursor.isNull(sizeColumn)) 0L else cursor.getLong(sizeColumn)
                    val mime = cursor.getString(mimeColumn) ?: kind
                    val modifiedDate = if (modifiedColumn >= 0 && !cursor.isNull(modifiedColumn)) {
                        cursor.getLong(modifiedColumn).takeIf { it > 0L }
                    } else null
                    val addedDate = if (addedColumn >= 0 && !cursor.isNull(addedColumn)) {
                        cursor.getLong(addedColumn).takeIf { it > 0L }
                    } else null

                    val uri = ContentUris.withAppendedId(collection, id)
                    results.add(
                        RecoveryItem(
                            name = name,
                            kind = mime,
                            source = RecoverySource.MEDIASTORE,
                            uri = uri,
                            length = size,
                            confidence = "Android Trash verified",
                            note = "Android MediaStore confirms this item is in Trash. Its contents have not yet been verified as readable.",
                            dateModified = modifiedDate,
                            dateAdded = addedDate
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("ReclaimX", "Failed to scan trashed $kind items", e)
        }
    }
}
