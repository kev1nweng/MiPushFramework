package com.nihility.notification.live

import android.app.AndroidAppHelper
import android.os.Parcel
import android.service.notification.StatusBarNotification
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Optional LSPosed module for SystemUI. It converts the focus notifications that applications post
 * by themselves, and promotes those that XMSF posts for applications.
 *
 * It only hooks a public framework class, so it does not depend on a vendor's SystemUI.
 */
class SystemUiHook : IXposedHookLoadPackage {
    override fun handleLoadPackage(loaded: XC_LoadPackage.LoadPackageParam) {
        if (loaded.processName != SYSTEM_UI || !LiveUpdates.isSupported()) return
        XposedHelpers.findAndHookConstructor(
            StatusBarNotification::class.java, Parcel::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        onReceived(param.thisObject as StatusBarNotification)
                    } catch (e: Throwable) {
                        // SystemUI must show the original notification whatever happens here.
                        XposedBridge.log(e)
                    }
                }
            },
        )
    }

    private fun onReceived(received: StatusBarNotification) {
        val notification = received.notification
        val update = FocusTemplate.parse(notification.extras.getString(LiveUpdates.PARAM))
        if (update != null) {
            val context = AndroidAppHelper.currentApplication() ?: return
            val converted = LiveUpdates.convert(context, notification, update, received.packageName)
            LiveUpdates.promote(converted)
            XposedHelpers.setObjectField(received, "notification", converted)
        } else if (received.opPkg == XMSF) {
            LiveUpdates.promote(notification)
        }
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val XMSF = "com.xiaomi.xmsf"
    }
}
