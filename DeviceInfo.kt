
package com.phonerescue.app

import android.os.Build

data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkVersion: Int,
    val supported: Boolean,
    val processor: String,
    val rootAvailable: Boolean,
    val rootExplanation: String
)

object DeviceInfo {

    fun detect(): DeviceProfile {

        val root = RootAccess.inspect()

        val sdk = Build.VERSION.SDK_INT
        val supported = sdk >= 35

        return DeviceProfile(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkVersion = sdk,
            supported = supported,
            processor = Build.SUPPORTED_ABIS.joinToString(", "),
            rootAvailable = root.rootAvailable,
            rootExplanation = root.explanation
        )
    }
}
