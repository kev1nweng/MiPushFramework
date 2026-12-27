package com.nihility.identity

import android.os.Build
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Optional LSPosed module for the applications selected in LSPosed. They register with XMSF and
 * post focus notifications only on a phone that looks like a Xiaomi.
 *
 * Native code that reads the properties itself still sees the real phone.
 */
class XiaomiIdentityHook : IXposedHookLoadPackage {
    override fun handleLoadPackage(loaded: XC_LoadPackage.LoadPackageParam) {
        if (!loaded.isFirstApplication || loaded.packageName in REAL) return
        val identity = XiaomiIdentity(Build.VERSION.RELEASE, Build.ID)
        if (canSetFinalFields(loaded.appInfo.targetSdkVersion)) {
            attempt { setFields(Build::class.java, identity.build) }
            attempt { setFields(Build.VERSION::class.java, identity.buildVersion) }
        }
        attempt { hookProperties(identity) }
        attempt { hookCommands(identity) }
    }

    /** One part that fails must neither stop the others nor the application. */
    private fun attempt(part: () -> Unit) = try {
        part()
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    /**
     * Android 17 kills an application that targets it when one of its static final fields is
     * changed, and that cannot be caught.
     */
    private fun canSetFinalFields(targetSdk: Int) =
        Build.VERSION.SDK_INT < ANDROID_17 || targetSdk < ANDROID_17

    private fun setFields(owner: Class<*>, values: Map<String, String>) =
        values.forEach { (name, value) -> XposedHelpers.setStaticObjectField(owner, name, value) }

    private fun hookProperties(identity: XiaomiIdentity) {
        val properties = XposedHelpers.findClass("android.os.SystemProperties", null)
        fun answer(method: String, parse: (String) -> Any?) = XposedBridge.hookAllMethods(
            properties, method,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    identity.property(param.args[0] as? String)?.let(parse)
                        ?.let { param.result = it }
                }
            },
        )
        answer("get") { it }
        answer("getInt", String::toIntOrNull)
        answer("getLong", String::toLongOrNull)
        answer("getBoolean", String::toBooleanStrictOrNull)
    }

    /** Runtime.exec ends here too. */
    private fun hookCommands(identity: XiaomiIdentity) {
        XposedBridge.hookAllMethods(
            ProcessBuilder::class.java, "start",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val command = (param.thisObject as ProcessBuilder).command()
                    identity.output(command)?.let { param.result = FinishedProcess(it) }
                }
            },
        )
    }

    private companion object {
        const val ANDROID_17 = 37

        /** The system itself, and XMSF, which has to know where it really runs. */
        val REAL = setOf("android", "com.android.systemui", "com.xiaomi.xmsf")
    }
}

/** A process that has already printed its output and ended. */
internal class FinishedProcess(output: String) : Process() {
    private val input = ByteArrayInputStream(output.toByteArray())
    private val error = ByteArrayInputStream(ByteArray(0))
    private val discarded = ByteArrayOutputStream()

    override fun getInputStream(): InputStream = input
    override fun getErrorStream(): InputStream = error
    override fun getOutputStream(): OutputStream = discarded
    override fun waitFor() = 0
    override fun exitValue() = 0
    override fun destroy() = Unit
}
