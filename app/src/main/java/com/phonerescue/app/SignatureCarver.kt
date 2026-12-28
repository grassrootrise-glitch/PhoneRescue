package com.phonerescue.app

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale

/**
 * Signature-based carver for a user-supplied raw image of an UNENCRYPTED volume.
 * It reads sequentially and never writes to the source image.
 * Fragmented files and encrypted volumes cannot be reconstructed by this simple carver.
 */
class SignatureCarver(private val context: Context) {
    data class Signature(
        val label: String,
        val extension: String,
        val start: ByteArray,
        val end: ByteArray?,
        val maxBytes: Long
    )

    private val signatures = listOf(
        Signature("JPEG image", "jpg", hex("FFD8FF"), hex("FFD9"), 80L * 1024 * 1024),
        Signature("PNG image", "png", hex("89504E470D0A1A0A"), hex("49454E44AE426082"), 120L * 1024 * 1024),
        Signature("PDF document", "pdf", "%PDF-".toByteArray(), "%%EOF".toByteArray(), 300L * 1024 * 1024),
        Signature("ZIP / Office archive", "zip", hex("504B0304"), null, 300L * 1024 * 1024),
        Signature("MP4 video container", "mp4", "ftyp".toByteArray(), null, 1024L * 1024 * 1024)
    )

    fun carve(imageUri: Uri, outputDir: File, onProgress: (Long) -> Unit): List<RecoveryItem> {
        outputDir.mkdirs()
        val input = context.contentResolver.openInputStream(imageUri)
            ?: throw IllegalStateException("Cannot open selected image.")
        val fileSize = context.contentResolver.openFileDescriptor(imageUri, "r")?.use { it.statSize } ?: -1L
        val found = mutableListOf<RecoveryItem>()
        input.use { raw ->
            val stream = BufferedInputStream(raw, 1024 * 1024)
            val window = ArrayList<Byte>(16)
            var absolute = 0L
            var current: ActiveFile? = null
            val buffer = ByteArray(256 * 1024)

            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                for (i in 0 until n) {
                    val b = buffer[i]
                    if (current != null) {
                        current!!.out.write(b.toInt())
                        current!!.written++
                        if (current!!.written >= current!!.signature.maxBytes ||
                            (current!!.signature.end != null && endsWith(current!!.tail, current!!.signature.end))) {
                            val done = current!!
                            done.out.close()
                            if (done.written > done.signature.start.size + 4) {
                                found.add(RecoveryItem(
                                    done.file.name, done.signature.label, RecoverySource.RAW_IMAGE,
                                    confidence = "Low–medium",
                                    note = "Signature-carved from raw image at byte ${done.offset}; verify file integrity."
                                ))
                            } else done.file.delete()
                            current = null
                        } else {
                            current!!.tail.add(b)
                            if (current!!.tail.size > 16) current!!.tail.removeAt(0)
                        }
                    }

                    window.add(b)
                    if (window.size > 16) window.removeAt(0)
                    if (current == null) {
                        val match = signatures.firstOrNull { sig ->
                            val marker = if (sig.label.startsWith("MP4")) "ftyp".toByteArray() else sig.start
                            endsWith(window, marker)
                        }
                        if (match != null) {
                            val start = absolute - match.start.size + 1
                            val outFile = File(outputDir, "carved_${start}.${match.extension}")
                            current = ActiveFile(match, start, outFile, FileOutputStream(outFile), 0L, mutableListOf())
                            // Write signature bytes to the new output file.
                            current!!.out.write(match.start)
                            current!!.written = match.start.size.toLong()
                        }
                    }
                    absolute++
                }
                onProgress(absolute)
            }
            current?.let {
                it.out.close()
                if (it.written > it.signature.start.size + 4) {
                    found.add(RecoveryItem(it.file.name, it.signature.label, RecoverySource.RAW_IMAGE,
                        confidence = "Low", note = "Incomplete end-of-image carve at byte ${it.offset}; file may be corrupt."))
                } else it.file.delete()
            }
        }
        return found
    }

    private data class ActiveFile(
        val signature: Signature,
        val offset: Long,
        val file: File,
        val out: FileOutputStream,
        var written: Long,
        val tail: MutableList<Byte>
    )

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun endsWith(window: List<Byte>, pattern: ByteArray): Boolean {
        if (window.size < pattern.size) return false
        val start = window.size - pattern.size
        for (i in pattern.indices) if (window[start + i] != pattern[i]) return false
        return true
    }
}
