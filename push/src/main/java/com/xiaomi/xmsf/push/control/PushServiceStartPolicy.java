package com.xiaomi.xmsf.push.control;

import android.app.ActivityManager.RunningAppProcessInfo;
import android.os.Build;

/**
 * Pure policy class to evaluate push service starting decisions without Android UI dependencies.
 */
public class PushServiceStartPolicy {

    public enum Action {
        SKIP,
        START_SERVICE,
        START_FOREGROUND
    }

    public static Action evaluate(
            boolean isMasterEnabled,
            boolean isServiceRunning,
            boolean isUserInitiated,
            boolean isPersistentForegroundEnabled,
            boolean isPlatformAllowed) {
        if (!isMasterEnabled) {
            return Action.SKIP;
        }
        if (isServiceRunning) {
            return Action.START_SERVICE;
        }
        if (isUserInitiated) {
            return Action.START_SERVICE;
        }
        if (!isPlatformAllowed) {
            return Action.SKIP;
        }
        return isPersistentForegroundEnabled
                ? Action.START_FOREGROUND
                : Action.START_SERVICE;
    }

    /**
     * Whether Android lets this process start a service now. Background starts are restricted
     * since Android 12, except for applications the user exempted from battery optimization.
     */
    public static boolean isPlatformStartAllowed(
            int sdkInt, int processImportance, boolean ignoresBatteryOptimizations) {
        return sdkInt < Build.VERSION_CODES.S
                || ignoresBatteryOptimizations
                || processImportance <= RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE;
    }
}
