package com.phonerescue.app

import java.io.BufferedReader
import java.io.InputStreamReader

data class RootReport(
    val rootAvailable: Boolean,
    val suAvailable: Boolean,
    val blockDevices: List<String>,
    val explanation: String
)

object RootAccess {
    fun inspect(): RootReport {
        val su = findSu()
        if (su == null) {
            return RootReport(
                false, false, emptyList(),
                "No su binary was found. This phone appears non-rooted, or root access is unavailable to this app."
            )
        }
        return try {
            val process = Runtime.getRuntime().exec(arrayOf(su, "-c", "id"))
            val output = BufferedReader(InputStreamReader(process.inputStream)).readText()
            val error = BufferedReader(InputStreamReader(process.errorStream)).readText()
            val code = process.waitFor()
            if (code != 0 || !output.contains("uid=0")) {
                RootReport(false, true, emptyList(),
                    "su exists but root permission was not granted. ${error.take(180)}")
            } else {
                val p = Runtime.getRuntime().exec(arrayOf(su, "-c", "ls -l /dev/block/by-name /dev/block/bootdevice/by-name 2>/dev/null"))
                val devices = BufferedReader(InputStreamReader(p.inputStream)).readLines().filter { it.isNotBlank() }
                p.waitFor()
                RootReport(true, true, devices,
                    "Root permission is available. This does not decrypt Android file-based encryption or guarantee deleted-file recovery.")
            }
        } catch (e: Exception) {
            RootReport(false, true, emptyList(), "Could not safely query root status: ${e.message}")
        }
    }

    private fun findSu(): String? {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/debug_ramdisk/su")
        return paths.firstOrNull { java.io.File(it).exists() }
    }
}
