package com.phonerescue.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import java.io.File
import java.text.DecimalFormat
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private lateinit var rootStatus: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private val recovered = mutableListOf<RecoveryItem>()
    private val pickImage = 101
    private val pickBackup = 102
    private val createExport = 103
    private var pendingExport: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
        refreshRootStatus()
    }

    private fun render() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 20)
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        outer.addView(TextView(this).apply {
            text = "PhoneRescue Pro"
            textSize = 27f
            setTextColor(0xFF17233C.toInt())
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        outer.addView(TextView(this).apply {
            text = "Recovery assistant • Android 15+"
            textSize = 13f
            setTextColor(0xFF596579.toInt())
            setPadding(0, 4, 0, 14)
        })
        val warning = TextView(this).apply {
            text = "Reality check: internal Android storage is normally encrypted. Root access does not automatically decrypt deleted files. Raw-image carving works only when the image contains readable, unencrypted file data; fragmented files may not be recoverable."
            setTextColor(0xFF654A00.toInt())
            setBackgroundColor(0xFFFFEFC2.toInt())
            setPadding(14, 12, 14, 12)
            textSize = 12f
        }
        outer.addView(warning)
        rootStatus = TextView(this).apply {
            text = "Checking root access..."
            textSize = 12f
            setTextColor(0xFF33415A.toInt())
            setPadding(0, 12, 0, 8)
        }
        outer.addView(rootStatus)

        outer.addView(makeButton("Scan accessible media (not deleted-file scan)") { scanAccessibleMedia() })
        outer.addView(makeButton("Carve files from a raw SD-card image") { chooseRawImage() })
        outer.addView(makeButton("Inspect a backup / exported folder") { chooseBackup() })
        outer.addView(makeButton("Export selected recovered files") { exportAllCarved() })

        status = TextView(this).apply {
            text = "Ready. Choose a scan method."
            textSize = 13f
            setTextColor(0xFF26354D.toInt())
            setPadding(0, 12, 0, 8)
        }
        outer.addView(status)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun refreshRootStatus() {
        executor.execute {
            val report = RootAccess.inspect()
            runOnUiThread {
                rootStatus.text = if (report.rootAvailable)
                    "Root: granted. ${report.explanation}"
                else "Root: not granted. ${report.explanation}"
            }
        }
    }

    private fun chooseRawImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(i, pickImage)
    }

    private fun chooseBackup() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        startActivityForResult(i, pickBackup)
    }

    private fun scanAccessibleMedia() {
        status.text = "Use the earlier media scanner in the next release. This recovery build focuses on raw-image carving and safe export."
        Toast.makeText(this, "Accessible media scan module is being integrated.", Toast.LENGTH_SHORT).show()
    }

    private fun exportAllCarved() {
        val files = recovered.mapNotNull { item ->
            if (item.source == RecoverySource.RAW_IMAGE) File(getExternalFilesDir(null), "PhoneRescueRecovered/${item.name}") else null
        }.filter { it.exists() }
        if (files.isEmpty()) {
            Toast.makeText(this, "No carved files ready to export.", Toast.LENGTH_LONG).show()
            return
        }
        val first = files.first()
        pendingExport = first
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_TITLE, first.name)
        }
        startActivityForResult(intent, createExport)
    }

    @Deprecated("Activity result API kept simple for starter")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            pickImage -> {
                val uri = data.data ?: return
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCarver(uri)
            }
            pickBackup -> {
                status.text = "Folder selected. Backup parsing is not included yet; encrypted app backups cannot be decrypted by this tool."
            }
            createExport -> {
                val file = pendingExport ?: return
                val dest = data.data ?: return
                try {
                    contentResolver.openOutputStream(dest).use { out ->
                        file.inputStream().use { input -> if (out != null) input.copyTo(out) }
                    }
                    status.text = "Exported ${file.name}"
                } catch (e: Exception) {
                    status.text = "Export failed: ${e.message}"
                }
            }
        }
    }

    private fun runCarver(uri: Uri) {
        status.text = "Scanning raw image sequentially. Large images can take a long time..."
        list.removeAllViews()
        executor.execute {
            try {
                val out = File(getExternalFilesDir(null), "PhoneRescueRecovered")
                val items = SignatureCarver(this).carve(uri, out) { bytes ->
                    if (bytes % (32L * 1024 * 1024) < 256 * 1024) {
                        runOnUiThread { status.text = "Scanned ${human(bytes)}..." }
                    }
                }
                recovered.clear()
                recovered.addAll(items)
                runOnUiThread {
                    status.text = "Scan finished. Found ${items.size} signature candidates. Check each file; some may be incomplete or corrupt."
                    items.forEach { item ->
                        val row = TextView(this).apply {
                            text = "${item.name} • ${item.kind}\n${item.confidence}: ${item.note}"
                            textSize = 12f
                            setTextColor(0xFF26354D.toInt())
                            setPadding(10, 12, 10, 12)
                            setBackgroundColor(0xFFFFFFFF.toInt())
                        }
                        list.addView(row)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Scan failed: ${e.message}" }
            }
        }
    }

    private fun human(n: Long): String {
        val mb = n / (1024.0 * 1024.0)
        return "${DecimalFormat("#,##0.0").format(mb)} MB"
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
