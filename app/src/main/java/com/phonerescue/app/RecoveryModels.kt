package com.phonerescue.app

import android.net.Uri

enum class RecoverySource { MEDIASTORE, RAW_IMAGE, BACKUP_ARCHIVE }

data class RecoveryItem(
    val name: String,
    val kind: String,
    val source: RecoverySource,
    val uri: Uri? = null,
    val offset: Long? = null,
    val length: Long? = null,
    val confidence: String,
    val note: String,
    val dateModified: Long? = null,
    val dateAdded: Long? = null
)

data class ScanReport(
    val items: List<RecoveryItem>,
    val bytesScanned: Long,
    val warnings: List<String>
)
