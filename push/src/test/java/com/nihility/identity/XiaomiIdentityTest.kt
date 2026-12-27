package com.nihility.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class XiaomiIdentityTest {
    private val identity = XiaomiIdentity("17", "CP2A.260605.016")

    @Test
    fun answersWhatApplicationsCheck() {
        assertEquals("V816", identity.property("ro.miui.ui.version.name"))
        // Amap parses this one as a number and wants at least 2.
        assertEquals(3, identity.property("ro.mi.os.version.code")?.toInt())
        assertEquals("Xiaomi", identity.build["MANUFACTURER"])
    }

    @Test
    fun leavesOtherPropertiesAlone() {
        assertNull(identity.property("ro.build.version.sdk"))
        assertNull(identity.property(null))
    }

    @Test
    fun describesTheSamePhoneEverywhere() {
        mapOf(
            "MANUFACTURER" to "ro.product.manufacturer", "BRAND" to "ro.product.brand",
            "MODEL" to "ro.product.model", "DEVICE" to "ro.product.device",
            "PRODUCT" to "ro.product.name", "FINGERPRINT" to "ro.build.fingerprint",
        ).forEach { (field, property) ->
            assertEquals(field, identity.build[field], identity.property(property))
        }
        val firmware = identity.buildVersion["INCREMENTAL"]
        assertEquals(firmware, identity.property("ro.build.version.incremental"))
        assertEquals(firmware, identity.property("ro.mi.os.version.incremental"))
    }

    @Test
    fun fingerprintKeepsTheRealAndroidVersion() {
        assertEquals(
            "Xiaomi/pudding/pudding:17/CP2A.260605.016/OS3.0.1.0.WPCCNXM:user/release-keys",
            identity.build["FINGERPRINT"],
        )
    }

    @Test
    fun answersGetpropInTheFormsApplicationsUse() {
        listOf(
            listOf("getprop", "ro.miui.ui.version.name"),
            listOf("/system/bin/getprop", "ro.miui.ui.version.name"),
            listOf("getprop", "ro.miui.ui.version.name", "unknown"),
            listOf("sh", "-c", "getprop ro.miui.ui.version.name"),
            listOf("/system/bin/sh", "-c", " getprop  ro.miui.ui.version.name "),
        ).forEach { assertEquals(it.toString(), "V816\n", identity.output(it)) }
    }

    @Test
    fun letsOtherCommandsRun() {
        listOf(
            emptyList(), listOf("getprop"), listOf("getprop", "ro.build.version.sdk"),
            listOf("cat", "ro.miui.ui.version.name"), listOf("sh", "-c", "ls"), listOf("sh"),
            listOf("sh", "-c", "getprop ro.miui.ui.version.name | grep V8"),
        ).forEach { assertNull(it.toString(), identity.output(it)) }
    }

    @Test
    fun finishedProcessBehavesLikeOneThatEnded() {
        val process = FinishedProcess("V816\n")
        assertEquals("V816", process.inputStream.bufferedReader().readLine())
        assertEquals(true, process.waitFor(1, TimeUnit.SECONDS))
        assertEquals(0, process.exitValue())
        process.destroy()
    }
}
