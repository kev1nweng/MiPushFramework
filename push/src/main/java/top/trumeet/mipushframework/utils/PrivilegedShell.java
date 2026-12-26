package top.trumeet.mipushframework.utils;

import androidx.annotation.WorkerThread;

import com.topjohnwu.superuser.Shell;

/** Runs shell commands with root, or through Shizuku on devices without root. */
public final class PrivilegedShell {
    private PrivilegedShell() {
    }

    @WorkerThread
    public static boolean isAvailable() {
        return Shell.getShell().isRoot() || ShizukuShell.isGranted();
    }

    /** Shizuku only provides root if it was itself started with root. */
    @WorkerThread
    public static boolean isRoot() {
        return Shell.getShell().isRoot() || ShizukuShell.isRoot();
    }

    /** Whether running commands only needs the user to allow XMSF in Shizuku. */
    @WorkerThread
    public static boolean needsShizukuPermission() {
        return !Shell.getShell().isRoot() && ShizukuShell.isRunning() && !ShizukuShell.isGranted();
    }

    @WorkerThread
    public static String run(String command) throws Exception {
        if (Shell.getShell().isRoot()) {
            return String.join("\n", Shell.cmd(command).exec().getOut());
        }
        if (ShizukuShell.isGranted()) {
            return ShizukuShell.exec(command);
        }
        throw new IllegalStateException("neither root nor Shizuku is available");
    }
}
