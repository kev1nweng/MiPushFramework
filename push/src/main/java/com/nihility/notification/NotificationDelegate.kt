package com.nihility.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import com.elvishew.xlog.XLog
import top.trumeet.mipushframework.utils.PrivilegedShell
import java.util.concurrent.ConcurrentHashMap

/**
 * Lets XMSF post notifications that belong to the target application, so that its name, icons,
 * grouping and notification settings apply everywhere without changing SystemUI.
 *
 * Android has a public mechanism for this: an application may appoint another one as its
 * notification delegate. Applications do not appoint XMSF by themselves, so
 * [NotificationOwnerTool] does it for them once with root. The system remembers the appointment.
 */
internal object NotificationDelegate {
    private const val TAG = "NotificationDelegate"

    private lateinit var context: Context

    /** Applications for which the appointment failed. Not retried until XMSF restarts. */
    private val refused = ConcurrentHashMap.newKeySet<String>()

    /** Groups wait here until a channel needs them, because every change starts a process. */
    private val groups = ConcurrentHashMap<String, List<NotificationChannelGroup>>()

    fun init(context: Context) {
        this.context = context
    }

    /** Whether XMSF can post for the application, after appointing it if that is possible. */
    fun isAppointed(packageName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !::context.isInitialized ||
            packageName == context.packageName || !mayNotify(packageName)
        ) {
            return false
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.canNotifyAsPackage(packageName)) return true
        if (packageName in refused || !PrivilegedShell.isRoot()) return false
        runTool(packageName, NotificationOwnerTool.SET_DELEGATE, context.packageName)
        if (manager.canNotifyAsPackage(packageName)) return true
        // The system ignores the appointment without an error if the application cannot see XMSF.
        XLog.w("$TAG: $packageName did not accept XMSF as its delegate")
        refused += packageName
        return false
    }

    /** The system drops what is posted for an application that may not show notifications. */
    private fun mayNotify(packageName: String): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.packageManager.checkPermission(
                Manifest.permission.POST_NOTIFICATIONS, packageName,
            ) == PackageManager.PERMISSION_GRANTED

    /** A manager that reads and posts for the application, with XMSF as the caller. */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun managerFor(packageName: String): NotificationManager =
        context.createPackageContext(packageName, 0)
            .getSystemService(NotificationManager::class.java)

    fun rememberGroups(packageName: String, added: List<NotificationChannelGroup>) {
        groups[packageName] = added
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    fun createChannels(packageName: String, channels: List<NotificationChannel>): Boolean {
        val existing = managerFor(packageName).notificationChannels.mapTo(HashSet()) { it.id }
        val missing = channels.filter { it.id !in existing }
        return missing.isEmpty() || runTool(
            packageName,
            NotificationOwnerTool.CREATE_CHANNELS,
            NotificationOwnerTool.marshal(groups[packageName].orEmpty(), missing),
        )
    }

    fun deleteChannel(packageName: String, channelId: String): Boolean =
        runTool(packageName, NotificationOwnerTool.DELETE_CHANNEL, channelId)

    private fun runTool(packageName: String, operation: String, operand: String): Boolean = try {
        val uid = context.packageManager.getPackageUid(packageName, 0)
        val output = PrivilegedShell.run(
            toolCommand(context.applicationInfo.sourceDir, uid, packageName, operation, operand)
        )
        val succeeded = output.trim().endsWith(NotificationOwnerTool.SUCCESS)
        if (!succeeded) XLog.w("$TAG: $operation for $packageName failed: $output")
        succeeded
    } catch (e: Exception) {
        XLog.w("$TAG: $operation for $packageName failed", e)
        false
    }

    internal fun toolCommand(apk: String, uid: Int, vararg arguments: String): String {
        val quoted = arguments.joinToString(" ") { "'" + it.replace("'", "'\\''") + "'" }
        return "CLASSPATH='$apk' app_process /system/bin " +
            "${NotificationOwnerTool::class.java.name} $uid $quoted 2>&1"
    }
}
