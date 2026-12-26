package com.xiaomi.xmsf.push.service;

import android.service.notification.NotificationListenerService;

import com.xiaomi.xmsf.push.control.PushControllerUtils;
import com.xiaomi.xmsf.push.control.PushServiceDispatcher;

/**
 * Keeps the push process from being frozen, without a persistent notification.
 *
 * <p>While the user grants notification access, the system binds this service and therefore ranks
 * the process above cached applications, which are the ones it freezes. It also binds it again
 * after a reboot, an update or a crash. The notifications themselves are not wanted: the manifest
 * opts out of every type, and no callback reads them.</p>
 */
public class KeepAliveListenerService extends NotificationListenerService {
    @Override
    public void onListenerConnected() {
        if (!PushControllerUtils.isPushServiceRunning()) {
            PushServiceDispatcher.dispatchStart(this, false);
        }
    }
}
