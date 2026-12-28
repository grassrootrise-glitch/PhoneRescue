
package com.phonerescue.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

class MediaScanner(private val context: Context) {

    fun scan(): ScanReport {
        val items = mutableListOf<RecoveryItem>()
        val warnings = mutableListOf<String>()

        scanImages(items, warnings)
        scanVideos(items, warnings)
        scanAudio(items, warnings)

        return ScanReport(
            items = items,
            bytesScanned = items.sumOf { it.length ?: 0L },
            warnings = warnings
        )
    }

    private fun hasPermission(permission: String): Boolean {
        return Build.VERSION.SDK_INT < 23 ||
            context.checkSelfPermission(permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun canReadImages(): Boolean {
        return if (Build.VERSION.SDK_INT >= 34) {
            hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
            hasPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        } else if (Build.VERSION.SDK_INT >= 33) {
            hasPermission(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun canReadVideos(): Boolean {
        return if (Build.VERSION.SDK_INT >= 34) {
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO) ||
            hasPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        } else if (Build.VERSION.SDK_INT >= 33) {
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun canReadAudio(): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            hasPermission(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun scanImages(
        items: MutableList<RecoveryItem>,
        warnings: MutableList<String>
    ) {
        if (!canReadImages()) {
            warnings.add("Image permission not granted.")
            return
        }

        queryMedia(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            "Photo",
            items,
            warnings
        )
    }

    private fun scanVideos(
        items: MutableList<RecoveryItem>,
        warnings: MutableList<String>
    ) {
        if (!canReadVideos()) {
            warnings.add("Video permission not granted.")
            return
        }

        queryMedia(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            "Video",
            items,
            warnings
        )
    }

    private fun scanAudio(
        items: MutableList<RecoveryItem>,
        warnings: MutableList<String>
    ) {
        if (!canReadAudio()) {
            warnings.add("Audio permission not granted.")
            return
        }

        queryMedia(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            "Audio",
            items,
            warnings
        )
    }

    private fun queryMedia(
        collection: Uri,
        kind: String,
        items: MutableList<RecoveryItem>,
        warnings: MutableList<String>
    ) {
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        try {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->

                val nameColumn = cursor.getColumnIndex(
                    MediaStore.MediaColumns.DISPLAY_NAME
                )
                val sizeColumn = cursor.getColumnIndex(
                    MediaStore.MediaColumns.SIZE
                )
                val mimeColumn = cursor.getColumnIndex(
                    MediaStore.MediaColumns.MIME_TYPE
                )

                if (nameColumn < 0 || sizeColumn < 0) {
                    warnings.add("$kind: required media columns unavailable.")
                    return
                }

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameColumn)
                        ?: "unknown_file"

                    val size = cursor.getLong(sizeColumn)
                        .coerceAtLeast(0L)

                    val mime = if (mimeColumn >= 0 &&
                        !cursor.isNull(mimeColumn)) {
                        cursor.getString(mimeColumn)
                    } else {
                        "application/octet-stream"
                    }

                    val uri = Uri.withAppendedPath(
                        collection,
                        cursor.getLong(
                            cursor.getColumnIndexOrThrow(
                                MediaStore.MediaColumns._ID
                            )
                        ).toString()
                    )

                    items.add(
                        RecoveryItem(
                            name = name,
                            kind = "$kind ($mime)",
                            source = RecoverySource.MEDIASTORE,
                            uri = uri,
                            length = size,
                            confidence = "Accessible file",
                            note = "Existing media file visible to Android. " +
                                "This is not a permanently deleted file."
                        )
                    )
                }
            } ?: warnings.add("$kind: Android returned no media cursor.")

        } catch (e: SecurityException) {
            warnings.add("$kind: permission denied.")
        } catch (e: Exception) {
            warnings.add("$kind: scan error: ${e.message}")
        }
    }
}
