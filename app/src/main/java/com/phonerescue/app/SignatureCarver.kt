
package com.phonerescue.app

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque

/**
 * Read-only signature carver for user-selected raw storage images.
 *
 * Supports contiguous JPEG, PNG and PDF files.
 * Does not claim to recover encrypted or fragmented files.
 */
class SignatureCarver(private val context: Context) {

    private data class Signature(
        val label: String,
        val extension: String,
        val start: ByteArray,
        val end: ByteArray,
        val maxBytes: Long
    )

    private data class ActiveFile(
        val signature: Signature,
        val offset: Long,
        val file: File,
        val output: FileOutputStream,
        var written: Long,
        val tail: ArrayDeque<Byte>
    )

    private val signatures = listOf(
        Signature(
            "JPEG image",
            "jpg",
            hex("FFD8FF"),
            hex("FFD9"),
            80L * 1024 * 1024
        ),
        Signature(
            "PNG image",
            "png",
            hex("89504E470D0A1A0A"),
            hex("49454E44AE426082"),
            120L * 1024 * 1024
        ),
        Signature(
            "PDF document",
            "pdf",
            "%PDF-".toByteArray(Charsets.US_ASCII),
            "%%EOF".toByteArray(Charsets.US_ASCII),
            300L * 1024 * 1024
        )
    )

    fun carve(
        imageUri: Uri,
        outputDir: File,
        onProgress: (Long) -> Unit
    ): List<RecoveryItem> {

        require(outputDir.mkdirs() || outputDir.isDirectory) {
            "Cannot create recovery output folder."
        }

        val found = mutableListOf<RecoveryItem>()
        val input = context.contentResolver.openInputStream(imageUri)
            ?: throw IllegalStateException("Cannot open selected image.")

        var current: ActiveFile? = null
        val window = ArrayDeque<Byte>()
        var absolute = 0L
        val buffer = ByteArray(256 * 1024)

        try {
            BufferedInputStream(input, buffer.size).use { stream ->

                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break

                    for (index in 0 until count) {
                        val byte = buffer[index]

                        // Maintain rolling signature window.
                        window.addLast(byte)
                        if (window.size > 16) {
                            window.removeFirst()
                        }

                        val active = current

                        if (active != null) {
                            active.output.write(byte.toInt() and 0xFF)
                            active.written++

                            active.tail.addLast(byte)
                            if (active.tail.size > 16) {
                                active.tail.removeFirst()
                            }

                            val endFound = endsWith(
                                active.tail,
                                active.signature.end
                            )

                            val sizeLimitReached =
                                active.written >= active.signature.maxBytes

                            if (endFound || sizeLimitReached) {
                                active.output.close()

                                if (endFound &&
                                    active.written >
                                    active.signature.start.size + 4
                                ) {
                                    found.add(
                                        RecoveryItem(
                                            name = active.file.name,
                                            kind = active.signature.label,
                                            source = RecoverySource.RAW_IMAGE,
                                            offset = active.offset,
                                            length = active.written,
                                            confidence = "Signature matched",
                                            note = "Contiguous file carved from raw image. " +
                                                "File integrity should be checked before use."
                                        )
                                    )
                                } else {
                                    active.file.delete()
                                }

                                current = null
                            }
                        } else {
                            val match = signatures.firstOrNull {
                                endsWith(window, it.start)
                            }

                            if (match != null) {
                                val startOffset =
                                    absolute - match.start.size + 1

                                val outputFile = File(
                                    outputDir,
                                    "carved_${startOffset}.${match.extension}"
                                )

                                val output = FileOutputStream(outputFile)

                                output.write(match.start)

                                current = ActiveFile(
                                    signature = match,
                                    offset = startOffset,
                                    file = outputFile,
                                    output = output,
                                    written = match.start.size.toLong(),
                                    tail = ArrayDeque()
                                )
                            }
                        }

                        absolute++
                    }

                    onProgress(absolute)
                }
            }
        } catch (e: Exception) {
            current?.let {
                try {
                    it.output.close()
                } catch (_: Exception) {
                }
                it.file.delete()
            }
            throw e
        }

        // Files without an end marker are incomplete, not verified recoveries.
        current?.let {
            try {
                it.output.close()
            } catch (_: Exception) {
            }
            it.file.delete()
        }

        return found
    }

    private fun hex(value: String): ByteArray {
        return value.chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()
    }

    private fun endsWith(
        window: Collection<Byte>,
        pattern: ByteArray
    ): Boolean {
        if (window.size < pattern.size) return false

        val values = window.toList()
        val start = values.size - pattern.size

        for (i in pattern.indices) {
            if (values[start + i] != pattern[i]) {
                return false
            }
        }

        return true
    }
}
