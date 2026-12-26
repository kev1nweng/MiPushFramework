package top.trumeet.mipushframework.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure decision model for whether other applications can discover XMSF.
 *
 * <p>Since Android 11 an application only sees packages it declares in {@code <queries>}. The
 * MiPush client SDK looks XMSF up with {@code getPackageInfo("com.xiaomi.xmsf")}; when the lookup
 * fails it silently falls back to the application's own XMPushService and never contacts XMSF.
 * The manifest's {@code android:forceQueryable} solves this for system applications only. A user
 * installation needs PackageManager's force-queryable override, which is stored with the package
 * and survives updates and reboots.</p>
 */
public final class PackageVisibilityPolicy {
    /** Android 11: package visibility filtering and {@code pm install --force-queryable}. */
    public static final int PACKAGE_VISIBILITY_SDK = 30;

    private static final Pattern FORCE_QUERYABLE =
            Pattern.compile("forceQueryable=(?:true|false)(\\s*\\(override=true\\))?");

    private PackageVisibilityPolicy() {
    }

    public enum Status {
        /** The system does not filter packages, or already exposes XMSF as a system app. */
        NOT_REQUIRED,
        VISIBLE,
        /** Applications that do not declare XMSF cannot find it. */
        RESTRICTED,
        /** Shizuku is running, but the user has not allowed XMSF to use it yet. */
        NEEDS_SHIZUKU_PERMISSION,
        /** There is neither root nor Shizuku, or the dump format was not recognized. */
        UNKNOWN
    }

    /** Whether the state can be decided without asking PackageManager. */
    public static boolean needsOverride(int sdkInt, boolean systemApp) {
        return sdkInt >= PACKAGE_VISIBILITY_SDK && !systemApp;
    }

    /**
     * @param packageDump output of {@link #dumpCommand}, or null if it is unavailable
     */
    public static Status evaluate(int sdkInt, boolean systemApp, String packageDump) {
        if (!needsOverride(sdkInt, systemApp)) {
            return Status.NOT_REQUIRED;
        }
        if (packageDump == null) {
            return Status.UNKNOWN;
        }
        Matcher matcher = FORCE_QUERYABLE.matcher(packageDump);
        if (!matcher.find()) {
            return Status.UNKNOWN;
        }
        return matcher.group(1) != null ? Status.VISIBLE : Status.RESTRICTED;
    }

    public static String dumpCommand(String packageName) {
        return "dumpsys package " + packageName + " | grep forceQueryable=";
    }

    /**
     * Reinstalls the installed APK over itself, which is the only way to set the override. Data
     * and permissions are kept. The user is explicit because {@code pm install} otherwise
     * installs the package for every user on the device.
     */
    public static String reinstallCommand(String apkPath, int userId) {
        return "pm install -r --force-queryable --user " + userId + " " + quote(apkPath);
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }
}
