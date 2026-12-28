
package com.phonerescue.app

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

class MediaScanner(private val context: Context) {

    fun scan(): List<RecoveryItem> {
        val results = mutableListOf<RecoveryItem>()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return results
        }

        scanCollection(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            "Image",
            results
        )

        scanCollection(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            "Video",
            results
        )

        scanCollection(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            "Audio",
            results
        )

        return results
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
            MediaStore.MediaColumns.IS_TRASHED
        )

        val queryArgs = android.os.Bundle().apply {
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                MediaStore.MATCH_ONLY
            )
        }

        try {
            context.contentResolver.query(
                collection,
                projection,
                queryArgs,
                null
            )?.use { cursor ->

                val idColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns._ID
                )
                val nameColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.DISPLAY_NAME
                )
                val sizeColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.SIZE
                )
                val mimeColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.MIME_TYPE
                )

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: "Unknown"
                    val size = cursor.getLong(sizeColumn)
                    val mime = cursor.getString(mimeColumn) ?: kind

                    val uri = ContentUris.withAppendedId(
                        collection, id
                    )

                    results.add(
                        RecoveryItem(
                            name = name,
                            kind = mime,
                            source = RecoverySource.MEDIASTORE,
                            uri = uri,
                            length = size,
                            confidence = "Trash candidate",
                            note = "Android reports this item as trashed. Original file may still be accessible."
                        )
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e(
                "PhoneRescue",
                "Trash scan failed for $kind",
                e
            )
        }
    }
}
