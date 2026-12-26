package top.trumeet.mipushframework.utils;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import androidx.annotation.WorkerThread;

/** Reads and repairs XMSF's visibility to other applications. See {@link PackageVisibilityPolicy}. */
public final class PackageVisibilityController {
    private static final String TAG = "PackageVisibility";
    private static final int PER_USER_RANGE = 100000;

    private PackageVisibilityController() {
    }

    @WorkerThread
    public static PackageVisibilityPolicy.Status status(Context context) {
        boolean systemApp = isSystemApp(context);
        String dump = null;
        if (PackageVisibilityPolicy.needsOverride(Build.VERSION.SDK_INT, systemApp)) {
            if (PrivilegedShell.needsShizukuPermission()) {
                return PackageVisibilityPolicy.Status.NEEDS_SHIZUKU_PERMISSION;
            }
            try {
                dump = PrivilegedShell.run(PackageVisibilityPolicy.dumpCommand(context.getPackageName()));
            } catch (Exception e) {
                Log.w(TAG, "unable to read package visibility", e);
            }
        }
        return PackageVisibilityPolicy.evaluate(Build.VERSION.SDK_INT, systemApp, dump);
    }

    /**
     * Makes XMSF visible to every application. On success PackageManager replaces the package and
     * kills this process, so a normal return means that the override was not applied.
     *
     * @return the reason for the failure, for display
     */
    @WorkerThread
    public static String makeVisible(Context context) {
        String output;
        try {
            output = PrivilegedShell.run(PackageVisibilityPolicy.reinstallCommand(
                    context.getApplicationInfo().sourceDir, Process.myUid() / PER_USER_RANGE));
        } catch (Exception e) {
            output = e.toString();
        }
        Log.w(TAG, "force-queryable reinstall returned " + output);
        return output;
    }

    private static boolean isSystemApp(Context context) {
        return (context.getApplicationInfo().flags & ApplicationInfo.FLAG_SYSTEM) != 0;
    }
}
