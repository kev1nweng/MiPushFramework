package com.nihility.notification.live

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.annotation.WorkerThread
import top.trumeet.mipushframework.utils.PrivilegedShell

/**
 * Tells applications that this device shows Xiaomi's focus notifications. Without it they, or
 * their servers, do not send any.
 */
object FocusSupport {
    private const val AUTHORITY = "miui.statusbar.notification.public"
    private const val SETTING = "notification_focus_protocol"

    /** The version of HyperOS 3, the first with the island, which has the text for the chip. */
    private const val PROTOCOL = 3

    /** False on MIUI, whose own SystemUI owns both the setting and the provider. */
    fun isAvailable(context: Context): Boolean = LiveUpdates.isSupported() &&
        context.packageManager.resolveContentProvider(AUTHORITY, 0)?.packageName == context.packageName

    fun isOn(context: Context): Boolean =
        Settings.System.getInt(context.contentResolver, SETTING, 0) > 0

    /** Only the shell and root may add a system setting that Android does not know. */
    @WorkerThread
    fun set(context: Context, on: Boolean): Boolean {
        PrivilegedShell.run(
            if (on) "settings put system $SETTING $PROTOCOL" else "settings delete system $SETTING"
        )
        return isOn(context) == on
    }
}

/** Answers in place of MIUI's SystemUI whether an application may post focus notifications. */
class FocusSupportProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? =
        if (method != "canShowFocus") null
        else Bundle().apply { putBoolean(method, FocusSupport.isOn(context!!)) }

    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?,
        selectionArgs: Array<String>?, sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?,
    ) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
}
