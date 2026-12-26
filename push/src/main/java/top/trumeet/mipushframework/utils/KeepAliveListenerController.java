package top.trumeet.mipushframework.utils;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.WorkerThread;
import androidx.core.app.NotificationManagerCompat;

import com.xiaomi.xmsf.push.service.KeepAliveListenerService;

/** Grants and revokes the notification access that {@link KeepAliveListenerService} runs on. */
public final class KeepAliveListenerController {
    private static final String TAG = "KeepAliveListener";
    private static final int PER_USER_RANGE = 100000;

    private KeepAliveListenerController() {
    }

    public static boolean isEnabled(Context context) {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.getPackageName());
    }

    /** @return false if the user has to change notification access in the system settings */
    @WorkerThread
    public static boolean setEnabled(Context context, boolean enabled) {
        if (!PrivilegedShell.isAvailable()) {
            return false;
        }
        try {
            String output = PrivilegedShell.run("cmd notification "
                    + (enabled ? "allow_listener " : "disallow_listener ")
                    + component(context).flattenToString()
                    + " " + Process.myUid() / PER_USER_RANGE);
            if (!output.isEmpty()) {
                Log.w(TAG, "changing notification access returned " + output);
            }
        } catch (Exception e) {
            Log.w(TAG, "unable to change notification access", e);
        }
        return isEnabled(context) == enabled;
    }

    public static void openSettings(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.startActivity(
                        new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                        component(context).flattenToString())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (RuntimeException e) {
                Log.w(TAG, "no notification access page for one app", e);
            }
        }
        context.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static ComponentName component(Context context) {
        return new ComponentName(context, KeepAliveListenerService.class);
    }
}
