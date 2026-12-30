
package com.phonerescue.app

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque

/**
 * ReclaimX Recovery Engine v2
 *
 * Read-only signature carver for user-selected raw storage images.
 *
 * Supported formats:
 * JPEG, PNG, PDF and GIF.
 *
 * Important:
 * - Only contiguous files with recognised end markers are retained.
 * - Fragmented files are not reconstructed.
 * - Encrypted storage cannot be bypassed.
 * - Signature matches are candidates, not proof of file integrity.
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
            label = "JPEG image",
            extension = "jpg",
            start = hex("FFD8FF"),
            end = hex("FFD9"),
            maxBytes = 80L * 1024 * 1024
        ),

        Signature(
            label = "PNG image",
            extension = "png",
            start = hex("89504E470D0A1A0A"),
            end = hex("49454E44AE426082"),
            maxBytes = 120L * 1024 * 1024
        ),

        Signature(
            label = "PDF document",
            extension = "pdf",
            start = ascii("%PDF-"),
            end = ascii("%%EOF"),
            maxBytes = 300L * 1024 * 1024
        ),

        Signature(
            label = "GIF image",
            extension = "gif",
            start = ascii("GIF87a"),
            end = byteArrayOf(0x3B),
            maxBytes = 80L * 1024 * 1024
        ),

        Signature(
            label = "GIF image",
            extension = "gif",
            start = ascii("GIF89a"),
            end = byteArrayOf(0x3B),
            maxBytes = 80L * 1024 * 1024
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

        require(outputDir.canWrite()) {
            "Recovery output folder is not writable."
        }

        val found = mutableListOf<RecoveryItem>()

        val input = context.contentResolver.openInputStream(imageUri)
            ?: throw IllegalStateException(
                "Cannot open selected storage image."
            )

        var current: ActiveFile? = null

        val window = ArrayDeque<Byte>()
        val buffer = ByteArray(256 * 1024)

        var absolute = 0L
        var lastProgress = 0L

        try {

            BufferedInputStream(input, buffer.size).use { stream ->

                while (true) {

                    val count = stream.read(buffer)

                    if (count < 0) break

                    for (index in 0 until count) {

                        val byte = buffer[index]

                        window.addLast(byte)

                        if (window.size > 16) {
                            window.removeFirst()
                        }

                        val active = current

                        if (active != null) {

                            active.output.write(
                                byte.toInt() and 0xFF
                            )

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

                                active.output.flush()
                                active.output.close()

                                if (
                                    endFound &&
                                    active.written >
                                    active.signature.start.size +
                                    active.signature.end.size
                                ) {

                                    found.add(
                                        RecoveryItem(
                                            name = active.file.name,
                                            kind = active.signature.label,
                                            source = RecoverySource.RAW_IMAGE,
                                            offset = active.offset,
                                            length = active.written,
                                            confidence = "File signature and end marker matched",
                                            note =
                                                "Contiguous candidate carved from a readable storage image. " +
                                                "File integrity and contents still need verification."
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
                                    "reclaimx_${startOffset}.${match.extension}"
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

                    if (absolute - lastProgress >= 1024 * 1024) {
                        onProgress(absolute)
                        lastProgress = absolute
                    }
                }
            }

        } catch (e: Exception) {

            current?.let { active ->
                closeAndDelete(active)
            }

            throw e
        }

        // Do not keep files that have no recognised end marker.
        current?.let { active ->
            closeAndDelete(active)
        }

        onProgress(absolute)

        return found.distinctBy { it.offset }
    }

    private fun closeAndDelete(active: ActiveFile) {

        try {
            active.output.close()
        } catch (_: Exception) {
        }

        try {
            active.file.delete()
        } catch (_: Exception) {
        }
    }

    private fun hex(value: String): ByteArray {

        require(value.length % 2 == 0) {
            "Invalid hexadecimal signature."
        }

        return value.chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()
    }

    private fun ascii(value: String): ByteArray {
        return value.toByteArray(Charsets.US_ASCII)
    }

    private fun endsWith(
        window: Collection<Byte>,
        pattern: ByteArray
    ): Boolean {

        if (window.size < pattern.size) {
            return false
        }

        val iterator = window.iterator()

        val skip = window.size - pattern.size

        repeat(skip) {
            iterator.next()
        }

        for (expected in pattern) {

            if (!iterator.hasNext()) {
                return false
            }

            if (iterator.next() != expected) {
                return false
            }
        }

        return true
    }
}
