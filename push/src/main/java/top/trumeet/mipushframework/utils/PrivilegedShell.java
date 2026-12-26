package top.trumeet.mipushframework.utils;

import androidx.annotation.WorkerThread;

import com.topjohnwu.superuser.Shell;

/** Runs shell commands with root, or through Shizuku on devices without root. */
final class PrivilegedShell {
    private PrivilegedShell() {
    }

    @WorkerThread
    static boolean isAvailable() {
        return Shell.getShell().isRoot() || ShizukuShell.isGranted();
    }

    /** Whether running commands only needs the user to allow XMSF in Shizuku. */
    @WorkerThread
    static boolean needsShizukuPermission() {
        return !Shell.getShell().isRoot() && ShizukuShell.isRunning() && !ShizukuShell.isGranted();
    }

    @WorkerThread
    static String run(String command) throws Exception {
        if (Shell.getShell().isRoot()) {
            return String.join("\n", Shell.cmd(command).exec().getOut());
        }
        if (ShizukuShell.isGranted()) {
            return ShizukuShell.exec(command);
        }
        throw new IllegalStateException("neither root nor Shizuku is available");
    }
}
