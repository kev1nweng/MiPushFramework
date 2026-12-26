package top.trumeet.mipushframework.utils;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import androidx.annotation.WorkerThread;

import com.xiaomi.xmsf.BuildConfig;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/** Runs commands through Shizuku, for devices where XMSF has no root. */
public final class ShizukuShell {
    private static final int PERMISSION_REQUEST_CODE = 1;
    private static final long CONNECT_TIMEOUT_SECONDS = 10;

    private ShizukuShell() {
    }

    /** Whether the Shizuku service is running and new enough to be used. */
    public static boolean isRunning() {
        return Shizuku.pingBinder() && !Shizuku.isPreV11();
    }

    public static boolean isGranted() {
        try {
            return isRunning()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            // Shizuku stopped between the two calls.
            return false;
        }
    }

    public static void requestPermission() {
        Shizuku.requestPermission(PERMISSION_REQUEST_CODE);
    }

    /** Requires {@link #isGranted()}. */
    @WorkerThread
    public static String exec(String command) throws Exception {
        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(new ComponentName(
                BuildConfig.APPLICATION_ID, ShizukuShellService.class.getName()))
                .daemon(false)
                .processNameSuffix("shizuku")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE);
        CompletableFuture<IBinder> service = new CompletableFuture<>();
        ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                service.complete(binder);
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
            }
        };
        Shizuku.bindUserService(args, connection);
        try {
            return IShizukuShell.Stub.asInterface(
                    service.get(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)).exec(command);
        } finally {
            Shizuku.unbindUserService(args, connection, true);
        }
    }
}
