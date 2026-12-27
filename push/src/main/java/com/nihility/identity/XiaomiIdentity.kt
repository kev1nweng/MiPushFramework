package com.nihility.identity

/**
 * What an application sees when it asks which phone it runs on: a Xiaomi 17 with HyperOS 3.
 *
 * Only the vendor changes. The Android version and build id stay those of the real system,
 * because applications rely on them for more than recognizing the vendor.
 *
 * @param release the real Android version, such as 16
 * @param buildId the real build id, such as BP2A.250605.031
 */
internal class XiaomiIdentity(release: String, buildId: String) {
    private val fingerprint =
        "$VENDOR/$DEVICE/$DEVICE:$release/$buildId/$FIRMWARE:user/release-keys"

    /** Static fields of android.os.Build. */
    val build: Map<String, String> = mapOf(
        "MANUFACTURER" to VENDOR,
        "BRAND" to VENDOR,
        "MODEL" to MODEL,
        "DEVICE" to DEVICE,
        "PRODUCT" to DEVICE,
        "FINGERPRINT" to fingerprint,
    )

    /** Static fields of android.os.Build.VERSION. */
    val buildVersion: Map<String, String> = mapOf("INCREMENTAL" to FIRMWARE)

    private val properties: Map<String, String> = mapOf(
        "ro.product.manufacturer" to VENDOR,
        "ro.product.brand" to VENDOR,
        "ro.product.model" to MODEL,
        "ro.product.marketname" to "Xiaomi 17",
        "ro.product.device" to DEVICE,
        "ro.product.name" to DEVICE,
        "ro.product.mod_device" to DEVICE,
        "ro.build.product" to DEVICE,
        "ro.build.fingerprint" to fingerprint,
        "ro.build.version.incremental" to FIRMWARE,
        // HyperOS still reports a MIUI version, and most applications look only for that.
        "ro.miui.ui.version.name" to "V816",
        "ro.miui.ui.version.code" to "816",
        "ro.miui.version.code_time" to "1764172800",
        "ro.miui.region" to "CN",
        "ro.miui.internal.storage" to "/sdcard/",
        "ro.miui.notch" to "1",
        "ro.mi.os.version.name" to "OS3.0",
        "ro.mi.os.version.code" to "3",
        "ro.mi.os.version.incremental" to FIRMWARE,
        "persist.sys.feature.island" to "true",
    )

    /** The value of a system property, or null if it is not part of the identity. */
    fun property(name: String?): String? = properties[name]

    /** What a command prints, or null if it does not ask for one of these properties. */
    fun output(command: List<String>): String? {
        val words =
            if (command.size == 3 && command[0].program() == "sh" && command[1] == "-c") {
                command[2].trim().split(WHITESPACE)
            } else {
                command
            }
        // A second argument is the default for a property that is not set.
        if (words.size !in 2..3 || words[0].program() != "getprop") return null
        return property(words[1])?.plus("\n")
    }

    private fun String.program() = substringAfterLast('/')

    private companion object {
        const val VENDOR = "Xiaomi"
        const val MODEL = "25113PN0EC"
        const val DEVICE = "pudding"
        const val FIRMWARE = "OS3.0.1.0.WPCCNXM"
        val WHITESPACE = Regex("\\s+")
    }
}
