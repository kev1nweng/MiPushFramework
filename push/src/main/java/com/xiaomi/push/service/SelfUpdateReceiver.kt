package com.xiaomi.push.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xiaomi.push.revival.NotificationsRevivalForSelfUpdated
import com.xiaomi.xmsf.push.control.PushServiceDispatcher

class SelfUpdateReceiver: BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // Replacing the package stopped the push service, and nothing else restarts it until the
        // app is opened or the network changes.
        PushServiceDispatcher.dispatchStartFromExemptBroadcast(context)
        NotificationsRevivalForSelfUpdated.restoreNotificationsAsync(context)
    }
}