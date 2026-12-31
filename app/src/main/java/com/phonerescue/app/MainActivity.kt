package com.phonerescue.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var resultCount: TextView
    private lateinit var rootStatus: TextView
    private lateinit var resultsList: LinearLayout
    private lateinit var progress: ProgressBar
    private lateinit var pageScroll: ScrollView
    private lateinit var dateFilterContainer: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private val recovered = mutableListOf<RecoveryItem>()

    // A file must be previewed successfully before its Restore action is allowed.
    private val previewedItems = mutableSetOf<String>()

    private val pickImage = 101
    private val pickBackup = 102
    private val createExport = 103
    private val mediaPermissionRequest = 201
    private val restoreRequest = 202

    private var pendingExport: File? = null
    private var selectedFilter = "All"
    private var selectedDateFilter = "Any Time"

    private val bg = Color.rgb(9, 16, 32)
    private val panel = Color.rgb(19, 30, 52)
    private val panel2 = Color.rgb(26, 40, 66)
    private val blue = Color.rgb(69, 125, 255)
    private val cyan = Color.rgb(49, 207, 224)
    private val white = Color.WHITE
    private val muted = Color.rgb(155, 171, 199)
    private val green = Color.rgb(62, 205, 146)
    private val orange = Color.rgb(255, 184, 83)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = bg
        window.navigationBarColor = bg

        buildInterface()
        refreshRootStatus()
    }

    private fun buildInterface() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }

        pageScroll = ScrollView(this).apply {
            clipToPadding = false
        }

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(30))
        }

        pageScroll.addView(content)
        page.addView(pageScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        buildHeader()
        buildWelcomeCard()
        buildStats()
        buildRecoveryTools()
        buildScanPanel()
        buildResultsPanel()
        buildFooter()

        setContentView(page)
    }

    private fun buildHeader() {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logo = TextView(this).apply {
            text = "↻"
            textSize = 32f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cyan)
            gravity = Gravity.CENTER
            background = rounded(0xFF193B58.toInt(), 15)
        }

        header.addView(logo, LinearLayout.LayoutParams(dp(50), dp(50)))

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }

        brand.addView(label("ReclaimX", 23f, white, true))
        brand.addView(label("RECOVER • RESTORE • RECLAIM", 9f, cyan, true))

        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))

        val beta = label("BETA", 10f, cyan, true).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(panel2, 20)
        }

        header.addView(beta)
        content.addView(header)
    }

    private fun buildWelcomeCard() {
        val device = DeviceInfo.detect()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(19), dp(20), dp(19), dp(20))
            background = gradient()
        }

        card.addView(label("YOUR FILES. YOUR CONTROL.", 10f, cyan, true))

        card.addView(
            label(
                "Explore Android Trash, inspect readable storage images and review recovery candidates.",
                12f,
                0xFFD2DDF0.toInt(),
                false
            ).apply {
                setPadding(0, dp(8), 0, dp(15))
            }
        )

        val deviceDetails = """
            Manufacturer: ${device.manufacturer}
            Model: ${device.model}
            Android: ${device.androidVersion} (SDK ${device.sdkVersion})
            Processor: ${device.processor}
            Compatibility: ${if (device.supported) "Version supported" else "Check compatibility"}
            Root access: ${if (device.rootAvailable) "Detected" else "Not detected"}
        """.trimIndent()

        card.addView(label(deviceDetails, 11f, white, false))

        rootStatus = label(
            if (device.rootAvailable) "ROOT ACCESS DETECTED"
            else "STANDARD ACCESS • NO ROOT",
            10f,
            white,
            true
        ).apply {
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(0xFF263C64.toInt(), 30)
        }

        card.addView(
            rootStatus,
            LinearLayout.LayoutParams(-2, -2).apply {
                topMargin = dp(15)
            }
        )

        content.addView(
            card,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(22)
            }
        )
    }

    private fun buildStats() {
        section("OVERVIEW", "Your recovery workspace")

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        row.addView(
            statCard("0", "CANDIDATES", blue),
            LinearLayout.LayoutParams(0, dp(90), 1f)
        )

        row.addView(
            statCard("3", "TOOLS", cyan),
            LinearLayout.LayoutParams(0, dp(90), 1f).apply {
                leftMargin = dp(9)
            }
        )

        row.addView(
            statCard("Ready", "STATUS", green),
            LinearLayout.LayoutParams(0, dp(90), 1f).apply {
                leftMargin = dp(9)
            }
        )

        content.addView(row)
    }

    private fun statCard(value: String, caption: String, accent: Int): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(12), dp(8), dp(10))
            background = rounded(panel, 15)
        }

        card.addView(label(value, 18f, accent, true))
        card.addView(
            label(caption, 8f, muted, true).apply {
                setPadding(0, dp(5), 0, 0)
            }
        )

        return card
    }

    private fun buildRecoveryTools() {
        section("RECOVERY CENTER", "Choose a recovery method")

        toolCard(
            "🗑",
            "Android Trash",
            "Find media items that Android still exposes in Trash.",
            "SCAN TRASH",
            blue
        ) {
            scanAccessibleMedia()
        }

        toolCard(
            "📱",
            "SD Card Image Scan",
            "Examine a readable disk image for supported file signatures.",
            "SELECT IMAGE",
            cyan
        ) {
            chooseRawImage()
        }

        toolCard(
            "📁",
            "Backup Inspector",
            "Choose a backup folder. Backup content parsing is not yet implemented.",
            "SELECT FOLDER",
            0xFFAD8BFF.toInt()
        ) {
            chooseBackup()
        }
    }

    private fun toolCard(
        symbol: String,
        title: String,
        detail: String,
        actionText: String,
        accent: Int,
        action: () -> Unit
    ) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(panel, 17)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val icon = label(symbol, 22f, accent, true).apply {
            gravity = Gravity.CENTER
            background = rounded(panel2, 11)
        }

        top.addView(icon, LinearLayout.LayoutParams(dp(45), dp(43)))

        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }

        heading.addView(label(title, 15f, white, true))
        heading.addView(
            label("RECLAIMX RECOVERY TOOL", 8f, muted, true).apply {
                setPadding(0, dp(3), 0, 0)
            }
        )

        top.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(top)

        card.addView(
            label(detail, 11f, muted, false).apply {
                setPadding(0, dp(12), 0, dp(13))
            }
        )

        val button = TextView(this).apply {
            text = actionText
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.08f
            setTextColor(accent)
            gravity = Gravity.CENTER
            background = rounded(panel2, 10)
            setPadding(dp(12), dp(13), dp(12), dp(13))
            setOnClickListener { action() }
        }

        card.addView(button)

        content.addView(
            card,
            LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            }
        )
    }

    private fun buildScanPanel() {
        section("SCAN ACTIVITY", "Live scan information")

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(panel, 17)
        }

        status = label("Ready. Choose a recovery tool.", 13f, white, true)
        card.addView(status)

        progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            isIndeterminate = true
            visibility = View.GONE
        }

        card.addView(
            progress,
            LinearLayout.LayoutParams(-1, dp(5)).apply {
                topMargin = dp(14)
            }
        )

        resultCount = label("0 candidate files found", 10f, muted, false)

        card.addView(
            resultCount,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(10)
            }
        )

        content.addView(card)
    }

    private fun buildResultsPanel() {
        section("RECOVERY RESULTS", "Review detected candidates")

        val filters = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        content.addView(filters)
        buildFilterSelection(filters)

        dateFilterContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(dateFilterContainer)
        buildDateFilterSelection()

        resultsList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        content.addView(
            resultsList,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(12)
            }
        )

        renderResults()
    }

    private fun buildFilterSelection(filters: LinearLayout) {
        filters.removeAllViews()

        listOf("All", "Image", "Video", "Audio", "Document").forEach { filter ->
            val chip = TextView(this).apply {
                text = filter
                textSize = 9f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (filter == selectedFilter) white else muted)
                gravity = Gravity.CENTER
                setPadding(dp(5), dp(10), dp(5), dp(10))
                background = rounded(
                    if (filter == selectedFilter) blue else panel,
                    20
                )

                setOnClickListener {
                    selectedFilter = filter
                    buildFilterSelection(filters)
                    renderResults()
                }
            }

            filters.addView(
                chip,
                LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    rightMargin = dp(4)
                }
            )
        }
    }

    private fun buildDateFilterSelection() {
        if (!::dateFilterContainer.isInitialized) return
        dateFilterContainer.removeAllViews()

        dateFilterContainer.addView(
            label("AVAILABLE DATE", 9f, muted, true).apply {
                setPadding(0, dp(12), 0, dp(7))
            }
        )

        val horizontal = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val options = listOf(
            "Any Time",
            "Last 24 Hours",
            "Last 7 Days",
            "Last 30 Days",
            "Last 3 Months",
            "Last 6 Months",
            "Last 1 Year",
            "1–5 Years",
            "More Than 5 Years"
        )

        options.forEach { option ->
            val chip = TextView(this).apply {
                text = option
                textSize = 9f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (option == selectedDateFilter) white else muted)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(
                    if (option == selectedDateFilter) cyan else panel,
                    18
                )
                if (option == selectedDateFilter) setTextColor(bg)

                setOnClickListener {
                    selectedDateFilter = option
                    buildDateFilterSelection()
                    renderResults()
                }
            }
            chips.addView(
                chip,
                LinearLayout.LayoutParams(-2, dp(36)).apply {
                    rightMargin = dp(6)
                }
            )
        }

        horizontal.addView(chips)
        dateFilterContainer.addView(horizontal)
    }

    private fun matchesDateFilter(item: RecoveryItem): Boolean {
        if (selectedDateFilter == "Any Time") return true

        val modifiedSeconds = item.dateModified ?: item.dateAdded ?: return false
        val modifiedMillis = modifiedSeconds * 1000L
        val now = System.currentTimeMillis()

        fun cutoff(field: Int, amount: Int): Long {
            val calendar = Calendar.getInstance()
            calendar.add(field, -amount)
            return calendar.timeInMillis
        }

        return when (selectedDateFilter) {
            "Last 24 Hours" -> modifiedMillis >= now - 24L * 60L * 60L * 1000L
            "Last 7 Days" -> modifiedMillis >= now - 7L * 24L * 60L * 60L * 1000L
            "Last 30 Days" -> modifiedMillis >= now - 30L * 24L * 60L * 60L * 1000L
            "Last 3 Months" -> modifiedMillis >= cutoff(Calendar.MONTH, 3)
            "Last 6 Months" -> modifiedMillis >= cutoff(Calendar.MONTH, 6)
            "Last 1 Year" -> modifiedMillis >= cutoff(Calendar.YEAR, 1)
            "1–5 Years" -> {
                modifiedMillis < cutoff(Calendar.YEAR, 1) &&
                    modifiedMillis >= cutoff(Calendar.YEAR, 5)
            }
            "More Than 5 Years" -> modifiedMillis < cutoff(Calendar.YEAR, 5)
            else -> true
        }
    }

    private fun formatModifiedDate(item: RecoveryItem): String {
        val modifiedSeconds = item.dateModified
        val seconds = modifiedSeconds ?: item.dateAdded
            ?: return "Date unavailable — Android did not provide date metadata"
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val dateLabel = if (modifiedSeconds != null) "File modified" else "Added to MediaStore"
        return "$dateLabel: ${formatter.format(Date(seconds * 1000L))}"
    }

    private fun renderResults() {
        if (!::resultsList.isInitialized) return

        resultsList.removeAllViews()

        val visibleItems = recovered.filter { item ->
            selectedFilter == "All" ||
                item.kind.contains(selectedFilter, true) ||
                (selectedFilter == "Document" &&
                    listOf(".pdf", ".doc", ".docx", ".txt", ".xls", ".xlsx")
                        .any { item.name.endsWith(it, true) })
        }.filter { item ->
            matchesDateFilter(item)
        }

        if (visibleItems.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(24), dp(16), dp(24))
                background = rounded(panel, 16)
            }

            empty.addView(label("No candidates to display", 14f, white, true))
            empty.addView(
                label(
                    "Run a scan to see available recovery candidates.",
                    10f,
                    muted,
                    false
                ).apply {
                    setPadding(0, dp(7), 0, 0)
                }
            )

            resultsList.addView(empty)
            return
        }

        visibleItems.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(13), dp(14), dp(13))
                background = rounded(panel, 15)
            }

            row.addView(label(item.name, 13f, white, true))
            row.addView(
                label(formatModifiedDate(item), 9f, muted, false).apply {
                    setPadding(0, dp(4), 0, 0)
                }
            )

            row.addView(
                label(
                    "${item.kind} • ${item.confidence}",
                    10f,
                    cyan,
                    true
                ).apply {
                    setPadding(0, dp(5), 0, 0)
                }
            )

            row.addView(
                label(item.note, 10f, muted, false).apply {
                    setPadding(0, dp(6), 0, dp(10))
                }
            )

            if (item.source == RecoverySource.MEDIASTORE) {
                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                }

                actions.addView(
                    makeActionButton("PREVIEW", blue) {
                        previewTrashedItem(item)
                    },
                    LinearLayout.LayoutParams(0, dp(43), 1f)
                )

                actions.addView(
                    makeActionButton("RESTORE", green) {
                        restoreTrashedItem(item)
                    },
                    LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                        leftMargin = dp(8)
                    }
                )

                row.addView(actions)
            }

            resultsList.addView(
                row,
                LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(9)
                }
            )
        }
    }

    private fun makeActionButton(
        textValue: String,
        accent: Int,
        action: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            gravity = Gravity.CENTER
            background = rounded(panel2, 10)
            setOnClickListener { action() }
        }
    }

    private fun buildFooter() {
        val warning = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(0xFF3A2D1D.toInt(), 14)
        }

        warning.addView(label("IMPORTANT RECOVERY NOTICE", 10f, orange, true))

        warning.addView(
            label(
                "This app currently scans Android-exposed Trash items and readable disk images. It cannot guarantee recovery of permanently deleted internal files. Android encryption and flash storage cleanup may make them inaccessible.",
                10f,
                0xFFE9D7B8.toInt(),
                false
            ).apply {
                setPadding(0, dp(6), 0, 0)
            }
        )

        content.addView(
            warning,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(20)
            }
        )

        val export = Button(this).apply {
            text = "Export SD-card recovery candidate"
            isAllCaps = false
            textSize = 13f
            setTextColor(white)
            background = rounded(blue, 13)
            setOnClickListener { exportAllCarved() }
        }

        content.addView(
            export,
            LinearLayout.LayoutParams(-1, dp(52)).apply {
                topMargin = dp(15)
            }
        )

        content.addView(
            label("ReclaimX • Built for honest recovery.", 10f, muted, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(20), 0, 0)
            }
        )
    }

    private fun section(title: String, subtitle: String) {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(23), 0, dp(12))
        }

        block.addView(label(title, 11f, cyan, true))
        block.addView(
            label(subtitle, 17f, white, true).apply {
                setPadding(0, dp(4), 0, 0)
            }
        )

        content.addView(block)
    }

    private fun label(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun gradient(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.rgb(24, 53, 105),
                Color.rgb(20, 34, 68),
                Color.rgb(16, 27, 50)
            )
        ).apply {
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), 0xFF31518B.toInt())
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun refreshRootStatus() {
        executor.execute {
            val report = RootAccess.inspect()

            runOnUiThread {
                rootStatus.text =
                    if (report.rootAvailable) {
                        "ROOT ACCESS DETECTED"
                    } else {
                        "STANDARD ACCESS • NO ROOT"
                    }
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
        startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),
            pickBackup
        )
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
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == mediaPermissionRequest) {
            if (grantResults.any {
                    it == PackageManager.PERMISSION_GRANTED
                }) {
                startDeletedMediaScan()
            } else {
                status.text = "Media permission denied."
            }
        }
    }

    private fun startDeletedMediaScan() {
        status.text = "Searching Android Trash..."
        resultCount.text = "Scanning..."
        progress.visibility = View.VISIBLE
        resultsList.removeAllViews()

        executor.execute {
            try {
                val items = MediaScanner(this).scan()

                recovered.clear()
                recovered.addAll(items)
                previewedItems.clear()

                runOnUiThread {
                    progress.visibility = View.GONE
                    status.text = "Trash scan completed."
                    resultCount.text =
                        "${items.size} Android Trash items found"

                    selectedFilter = "All"
                    selectedDateFilter = "Any Time"
                    buildDateFilterSelection()
                    renderResults()

                    AlertDialog.Builder(this)
                        .setTitle("Scan Complete!")
                        .setMessage(
                            if (items.isEmpty()) {
                                "The scan finished, but Android did not expose any Trash items to ReclaimX."
                            } else {
                                "The scan finished. ${items.size} Android Trash items found."
                            }
                        )
                        .setPositiveButton("OPEN RESULTS") { _, _ ->
                            pageScroll.post {
                                pageScroll.smoothScrollTo(
                                    0,
                                    resultsList.top
                                )
                            }
                        }
                        .setNegativeButton("CLOSE", null)
                        .show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.visibility = View.GONE
                    status.text = "Scan failed: ${e.message}"
                    resultCount.text = "Scan failed"

                    AlertDialog.Builder(this)
                        .setTitle("Scan Failed")
                        .setMessage(
                            e.message ?: "An unexpected error occurred."
                        )
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
    }

   

private fun previewTrashedItem(item: RecoveryItem) {
    val uri = item.uri ?: run {
        Toast.makeText(
            this,
            "File location unavailable.",
            Toast.LENGTH_LONG
        ).show()
        return
    }

    status.text = "Loading image preview..."

    executor.execute {
        var bitmap: android.graphics.Bitmap? = null
        var diagnosticError: Exception? = null

        try {
            if (item.kind.startsWith("image/", true)) {

                // First attempt: ask Android for a thumbnail.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        bitmap = contentResolver.loadThumbnail(
                            uri,
                            android.util.Size(1400, 1400),
                            null
                        )
                    } catch (e: Exception) {
                        android.util.Log.w(
                            "ReclaimX",
                            "Thumbnail loading failed",
                            e
                        )
                        diagnosticError = e
                    }
                }

                // Second attempt: try reading the original image.
                if (bitmap == null) {
                    try {
                        val bounds = BitmapFactory.Options().apply {
                            inJustDecodeBounds = true
                        }

                        contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, bounds)
                        } ?: throw Exception("Original image stream is unavailable")

                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                            throw Exception("Invalid image dimensions")
                        }

                        val options = BitmapFactory.Options().apply {
                            inSampleSize = calculateSampleSize(
                                bounds.outWidth,
                                bounds.outHeight,
                                1400,
                                1400
                            )
                        }

                        bitmap = contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, options)
                        } ?: throw Exception("Original image stream is unavailable")

                        if (bitmap == null) {
                            throw Exception("Image decoder returned null")
                        }
                    } catch (e: Exception) {
                        diagnosticError = e
                    }
                }

                val finalBitmap = bitmap

                if (finalBitmap == null) {
                    throw Exception(
                        "Thumbnail and original image are unavailable. " +
                            "Thumbnail error: ${diagnosticError?.javaClass?.simpleName}: " +
                            "${diagnosticError?.message}"
                    )
                }

                runOnUiThread {
                    val image = ImageView(this).apply {
                        setImageBitmap(finalBitmap)
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setBackgroundColor(Color.BLACK)
                    }

                    val container = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                        addView(
                            image,
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                dp(420)
                            )
                        )
                    }

                    previewedItems.add(uri.toString())

                    AlertDialog.Builder(this)
                        .setTitle(item.name)
                        .setView(container)
                        .setPositiveButton("CLOSE", null)
                        .show()

                    status.text =
                        "Preview successful. Restore is now available."
                }

            } else {
                // Verify that Android can read the file.
                contentResolver.openInputStream(uri)?.use {
                    if (it.read() < 0) {
                        throw Exception("File is empty or unreadable")
                    }
                } ?: throw Exception("ContentResolver returned a null stream")

                runOnUiThread {
                    val extension = item.name.substringAfterLast(".", "")
                    val mime = if (item.kind.contains("/")) {
                        item.kind
                    } else {
                        MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(extension) ?: "*/*"
                    }

                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mime)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }

                    try {
                        startActivity(
                            Intent.createChooser(intent, "Preview file")
                        )
                        previewedItems.add(uri.toString())
                        status.text = "File is readable. Preview app opened."
                    } catch (e: Exception) {
                        status.text = "Preview application unavailable."
                        Toast.makeText(
                            this,
                            e.message ?: "Cannot open preview.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

        } catch (e: Exception) {
            android.util.Log.e("ReclaimX", "Preview failed", e)

            runOnUiThread {
                previewedItems.remove(uri.toString())
                status.text = "Preview unavailable."

                AlertDialog.Builder(this)
                    .setTitle("Preview Failed")
                    .setMessage(
                        "${e.javaClass.simpleName}\n\n${e.message}"
                    )
                    .setPositiveButton("CLOSE", null)
                    .show()
            }
        }
    }
}

    private fun calculateSampleSize(
        width: Int,
        height: Int,
        maxWidth: Int,
        maxHeight: Int
    ): Int {
        var sample = 1

        while (
            width / (sample * 2) >= maxWidth &&
            height / (sample * 2) >= maxHeight
        ) {
            sample *= 2
        }

        return sample
    }

    private fun restoreTrashedItem(item: RecoveryItem) {
        val uri = item.uri ?: run {
            Toast.makeText(
                this,
                "File location unavailable.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (!previewedItems.contains(uri.toString())) {
            AlertDialog.Builder(this)
                .setTitle("Preview Required")
                .setMessage(
                    "Please preview this file successfully before restoring it."
                )
                .setPositiveButton("PREVIEW") { _, _ ->
                    previewTrashedItem(item)
                }
                .setNegativeButton("CANCEL", null)
                .show()
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(
                this,
                "Restore requires Android 11 or newer.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Confirm Restore")
            .setMessage("Restore ${item.name} from Android Trash?")
            .setPositiveButton("RESTORE") { _, _ ->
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
                        "Restore request failed: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun exportAllCarved() {
        val files = recovered.mapNotNull { item ->
            if (item.source == RecoverySource.RAW_IMAGE) {
                File(
                    getExternalFilesDir(null),
                    "PhoneRescueRecovered/${item.name}"
                )
            } else {
                null
            }
        }.filter { it.exists() }

        if (files.isEmpty()) {
            Toast.makeText(
                this,
                "No carved files ready to export.",
                Toast.LENGTH_LONG
            ).show()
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

        if (requestCode == restoreRequest) {
            if (resultCode == RESULT_OK) {
                previewedItems.clear()
                Toast.makeText(
                    this,
                    "Restore approved. Refreshing...",
                    Toast.LENGTH_LONG
                ).show()

                startDeletedMediaScan()
            } else {
                Toast.makeText(
                    this,
                    "Restore cancelled.",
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
                    "Folder selected. Backup parsing is not implemented yet."
            }

            createExport -> {
                val file = pendingExport ?: return
                val destination = data.data ?: return

                try {
                    contentResolver.openOutputStream(destination).use { output ->
                        file.inputStream().use { input ->
                            if (output != null) {
                                input.copyTo(output)
                            }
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
        status.text = "Scanning selected disk image..."
        resultCount.text = "Scanning..."
        progress.visibility = View.VISIBLE
        resultsList.removeAllViews()

        executor.execute {
            try {
                val output = File(
                    getExternalFilesDir(null),
                    "PhoneRescueRecovered"
                )

                val items = SignatureCarver(this).carve(uri, output) { bytes ->
                    if (bytes % (32L * 1024 * 1024) < 256 * 1024) {
                        runOnUiThread {
                            status.text = "Scanned ${human(bytes)}..."
                        }
                    }
                }

                recovered.clear()
                recovered.addAll(items)
                previewedItems.clear()

                runOnUiThread {
                    progress.visibility = View.GONE
                    status.text = "Disk image scan finished. Review candidates."
                    resultCount.text = "${items.size} candidate files found"
                    selectedFilter = "All"
                    selectedDateFilter = "Any Time"
                    buildDateFilterSelection()
                    renderResults()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.visibility = View.GONE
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
