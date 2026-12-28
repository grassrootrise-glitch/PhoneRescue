package com.phonerescue.app
import android.provider.MediaStore
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.DecimalFormat
import java.util.concurrent.Executors

/** Modern, dependency-free PhoneRescue interface. Recovery actions remain deliberately honest. */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var resultsList: LinearLayout
    private lateinit var rootStatus: TextView
    private lateinit var resultCount: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private val recovered = mutableListOf<RecoveryItem>()
    private val pickImage = 101
    private val pickBackup = 102
    private val createExport = 103
    private val mediaPermissionRequest = 201
    private val restoreRequest = 202
    private var pendingExport: File? = null

    private val navy = Color.rgb(13, 24, 48)
    private val ink = Color.rgb(27, 39, 61)
    private val muted = Color.rgb(111, 125, 148)
    private val blue = Color.rgb(54, 105, 238)
    private val pale = Color.rgb(242, 246, 252)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        render()
        refreshRootStatus()
    }

    private fun render() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pale)
        }
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
        }
        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // Hero header
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = rounded(navy, 24)
        }
        val brandRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val mark = TextView(this).apply {
            text = "PR"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(0xFF315FE0.toInt(), 14)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        brandRow.addView(mark)
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brandText.addView(label("PhoneRescue", 21f, Color.WHITE, true))
        brandText.addView(label("SMART RECOVERY TOOLKIT", 10f, 0xFFB8C7E6.toInt(), true).apply { letterSpacing = 0.12f })
        brandRow.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        hero.addView(brandRow)
        val tagline = label("Find what may still be recoverable.", 16f, Color.WHITE, true)
        tagline.setPadding(0, dp(22), 0, dp(5))
        hero.addView(tagline)
        hero.addView(label("Scan accessible media or analyse a read-only SD-card image.", 12f, 0xFFD2DCF0.toInt(), false))
        val rootPill = TextView(this).apply {
            text = "Checking device access…"
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(0xFF263A61.toInt(), 30)
        }
        rootStatus = rootPill
        val pillParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(18) }
        hero.addView(rootPill, pillParams)
        content.addView(hero)

        // Clear limitations notice
        val notice = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = rounded(0xFFFFF3D8.toInt(), 16, 0xFFFFD98B.toInt())
        }
        val noticeTitle = label("Important recovery limitation", 13f, 0xFF704A00.toInt(), true)
        notice.addView(noticeTitle)
        val noticeBody = label(
            "Android normally encrypts internal storage. This app cannot promise recovery of permanently deleted internal files. SD-card carving only works when readable data remains and may return incomplete files.",
            11f, 0xFF795A24.toInt(), false
        )
        noticeBody.setPadding(0, dp(5), 0, 0)
        notice.addView(noticeBody)
        content.addView(notice, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })

        sectionTitle(content, "Recovery tools", "Choose what you want to examine")
        actionCard(content, "01", "Scan accessible media", "List media Android currently allows this app to see", "OPEN MEDIA SCAN", blue) {
            scanAccessibleMedia()
        }
        actionCard(content, "02", "Recover from SD-card image", "Carve possible photos, videos and documents from a raw image", "SELECT IMAGE", 0xFF087E75.toInt()) {
            chooseRawImage()
        }
        actionCard(content, "03", "Inspect backup folder", "Select a folder to inspect; encrypted app backups are not decrypted", "CHOOSE FOLDER", 0xFF7352C7.toInt()) {
            chooseBackup()
        }

        // Status / results panel
        sectionTitle(content, "Scan activity", "Live progress and candidate files")
        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(Color.WHITE, 18, 0xFFE3E9F2.toInt())
        }
        status = label("Ready. Choose a recovery tool above.", 13f, ink, true)
        statusCard.addView(status)
        resultCount = label("0 candidate files", 11f, muted, false).apply { setPadding(0, dp(8), 0, 0) }
        statusCard.addView(resultCount)
        content.addView(statusCard)

        resultsList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(resultsList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val export = Button(this).apply {
            text = "Export recovered candidate"
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            background = rounded(blue, 14)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { exportAllCarved() }
        }
        content.addView(export, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(16) })
        content.addView(label("PhoneRescue • Recovery results are candidates, not guaranteed restored files.", 10f, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })

        setContentView(page)
    }

    private fun sectionTitle(parent: LinearLayout, title: String, subtitle: String) {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(22), 0, dp(10))
        }
        block.addView(label(title, 18f, ink, true))
        block.addView(label(subtitle, 11f, muted, false).apply { setPadding(0, dp(3), 0, 0) })
        parent.addView(block)
    }

    private fun actionCard(parent: LinearLayout, number: String, title: String, detail: String, buttonText: String, accent: Int, action: () -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(14))
            background = rounded(Color.WHITE, 18, 0xFFE3E9F2.toInt())
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val badge = TextView(this).apply {
            text = number
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            gravity = Gravity.CENTER
            background = rounded(tint(accent, 0.88f), 10)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(34))
        }
        top.addView(badge)
        val heading = label(title, 15f, ink, true)
        heading.setPadding(dp(11), 0, 0, 0)
        top.addView(heading)
        card.addView(top)
        card.addView(label(detail, 11f, muted, false).apply { setPadding(0, dp(9), 0, dp(12)) })
        val button = TextView(this).apply {
            text = buttonText
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.08f
            setTextColor(accent)
            gravity = Gravity.CENTER
            background = rounded(tint(accent, 0.90f), 10)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { action() }
        }
        card.addView(button)
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean): TextView = TextView(this).apply {
        text = textValue
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun tint(color: Int, amount: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * amount).toInt()
        val g = (Color.green(color) + (255 - Color.green(color)) * amount).toInt()
        val b = (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt()
        return Color.rgb(r, g, b)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun refreshRootStatus() {
        executor.execute {
            val report = RootAccess.inspect()
            runOnUiThread {
                rootStatus.text = if (report.rootAvailable) "ROOT ACCESS DETECTED" else "ROOT NOT AVAILABLE • STANDARD ACCESS"
            }
        }
    }

    private fun chooseRawImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, pickImage)
    }

    private fun chooseBackup() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), pickBackup)
    }

   
private fun scanAccessibleMedia() {
    val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )

        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )

        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }

    val missing = permissions.filter {
        checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
    }

    if (missing.isNotEmpty()) {
        requestPermissions(
            missing.toTypedArray(),
            mediaPermissionRequest
        )
    } else {
        startDeletedMediaScan()
    }
}

override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray
) {
    super.onRequestPermissionsResult(
        requestCode,
        permissions,
        grantResults
    )

    if (requestCode == mediaPermissionRequest) {
        if (grantResults.any {
                it == PackageManager.PERMISSION_GRANTED
            }) {
            startDeletedMediaScan()
        } else {
            status.text = "Media permission denied. Cannot inspect Trash items."
        }
    }
}

private fun startDeletedMediaScan() {
    status.text = "Searching for trashed media..."
    resultCount.text = "Scanning..."
    resultsList.removeAllViews()

    executor.execute {
        try {
            val items = MediaScanner(this).scan()

            recovered.clear()
            recovered.addAll(items)

            runOnUiThread {
                resultsList.removeAllViews()

                status.text = if (items.isEmpty()) {
                    "No trashed media items were exposed by Android."
                } else {
                    "Trash scan complete."
                }

                resultCount.text =
                    "${items.size} trashed media candidates found"

                items.forEach { item ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = rounded(
                            Color.WHITE,
                            14,
                            0xFFE3E9F2.toInt()
                        )
                    }

                    row.addView(label(item.name, 13f, ink, true))

                    row.addView(
                        label(
                            "${item.kind} • ${item.confidence}",
                            10f,
                            blue,
                            true
                        ).apply {
                            setPadding(0, dp(4), 0, 0)
                        }
                    )

                    row.addView(
                        label(item.note, 10f, muted, false).apply {
                            setPadding(0, dp(4), 0, 0)
                        }
                    )
val actions = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

val previewButton = Button(this).apply {
    text = "Preview"
    isAllCaps = false
    setOnClickListener {
        previewTrashedItem(item)
    }
}

val restoreButton = Button(this).apply {
    text = "Restore"
    isAllCaps = false
    setOnClickListener {
        restoreTrashedItem(item)
    }
}

actions.addView(
    previewButton,
    LinearLayout.LayoutParams(0, dp(48), 1f)
)

actions.addView(
    restoreButton,
    LinearLayout.LayoutParams(0, dp(48), 1f)
)

row.addView(actions)
                    resultsList.addView(
                        row,
                        LinearLayout.LayoutParams(-1, -2).apply {
                            bottomMargin = dp(8)
                        }
                    )
                }

                if (items.isEmpty()) {
                    resultsList.addView(
                        label(
                            "No deleted candidates available. This does not mean no files were ever deleted.",
                            12f,
                            muted,
                            false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            runOnUiThread {
                status.text = "Trash scan failed: ${e.message}"
                resultCount.text = "Scan failed"
            }
        }
    }
}

private fun previewTrashedItem(item: RecoveryItem) {
    val uri = item.uri

    if (uri == null) {
        Toast.makeText(
            this,
            "File location is unavailable.",
            Toast.LENGTH_LONG
        ).show()
        return
    }

    try {
        val mimeType = if (item.kind.contains("/")) {
            item.kind
        } else {
            "*/*"
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        startActivity(Intent.createChooser(intent, "Open file"))

    } catch (e: Exception) {
        Toast.makeText(
            this,
            "This trashed file cannot be previewed yet. Try Restore first.",
            Toast.LENGTH_LONG
        ).show()
    }
}

private fun restoreTrashedItem(item: RecoveryItem) {
    val uri = item.uri

    if (uri == null) {
        Toast.makeText(
            this,
            "File location is unavailable.",
            Toast.LENGTH_LONG
        ).show()
        return
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        Toast.makeText(
            this,
            "Restore through MediaStore requires Android 11 or newer.",
            Toast.LENGTH_LONG
        ).show()
        return
    }

    try {
        val request = MediaStore.createTrashRequest(
            contentResolver,
            listOf(uri),
            false
        )

        startIntentSenderForResult(
            request.intentSender,
            restoreRequest,
            null,
            0,
            0,
            0
        )

    } catch (e: Exception) {
        Toast.makeText(
            this,
            "Could not request restore: ${e.message}",
            Toast.LENGTH_LONG
        ).show()
    }
}

    private fun exportAllCarved() {
        val files = recovered.mapNotNull { item ->
            if (item.source == RecoverySource.RAW_IMAGE) File(getExternalFilesDir(null), "PhoneRescueRecovered/${item.name}") else null
        }.filter { it.exists() }
        if (files.isEmpty()) {
            Toast.makeText(this, "No carved files ready to export.", Toast.LENGTH_LONG).show()
            return
        }
        pendingExport = files.first()
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_TITLE, files.first().name)
        }
        startActivityForResult(intent, createExport)
    }

   
@Deprecated("Activity result API kept simple for starter")
override fun onActivityResult(
    requestCode: Int,
    resultCode: Int,
    data: Intent?
) {
    super.onActivityResult(requestCode, resultCode, data)

    // Handle Restore separately because Android may return no data Intent.
    if (requestCode == restoreRequest) {
        if (resultCode == RESULT_OK) {
            Toast.makeText(
                this,
                "Restore approved. Refreshing results...",
                Toast.LENGTH_LONG
            ).show()
            startDeletedMediaScan()
        } else {
            Toast.makeText(
                this,
                "Restore was cancelled.",
                Toast.LENGTH_LONG
            ).show()
        }
        return
    }

    if (resultCode != RESULT_OK || data == null) return

    when (requestCode) {
        pickImage -> {
            val uri = data.data ?: return
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            runCarver(uri)
        }

        pickBackup -> {
            status.text =
                "Folder selected. Backup parsing is not included yet; encrypted app backups cannot be decrypted by this tool."
        }

        createExport -> {
            val file = pendingExport ?: return
            val destination = data.data ?: return

            try {
                contentResolver.openOutputStream(destination).use { output ->
                    file.inputStream().use { input ->
                        if (output != null) input.copyTo(output)
                    }
                }
                status.text = "Exported ${file.name}"
            } catch (e: Exception) {
                status.text = "Export failed: ${e.message}"
            }
        }
    }
}


    private fun runCarver(uri: Uri) {
        runOnUiThread {
            status.text = "Scanning raw image… Large images may take some time."
            resultsList.removeAllViews()
            resultCount.text = "Scanning…"
        }
        executor.execute {
            try {
                val output = File(getExternalFilesDir(null), "PhoneRescueRecovered")
                val items = SignatureCarver(this).carve(uri, output) { bytes ->
                    if (bytes % (32L * 1024 * 1024) < 256 * 1024) {
                        runOnUiThread { status.text = "Scanned ${human(bytes)}…" }
                    }
                }
                recovered.clear()
                recovered.addAll(items)
                runOnUiThread {
                    status.text = "Scan finished. Review each candidate; some may be incomplete or corrupt."
                    resultCount.text = "${items.size} candidate files found"
                    items.forEach { item ->
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(14), dp(12), dp(14), dp(12))
                            background = rounded(Color.WHITE, 14, 0xFFE3E9F2.toInt())
                        }
                        row.addView(label(item.name, 13f, ink, true))
                        row.addView(label("${item.kind} • ${item.confidence}", 10f, blue, true).apply { setPadding(0, dp(4), 0, 0) })
                        row.addView(label(item.note, 10f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
                        resultsList.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    }
                    if (items.isEmpty()) {
                        resultsList.addView(label("No file signatures were found in this image.", 12f, muted, false))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Scan failed: ${e.message}"
                    resultCount.text = "Scan failed"
                }
            }
        }
    }

    private fun human(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return "${DecimalFormat("#,##0.0").format(mb)} MB"
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
