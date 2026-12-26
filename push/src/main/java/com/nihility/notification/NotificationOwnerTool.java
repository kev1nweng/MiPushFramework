package com.nihility.notification;

import android.app.NotificationManager;
import android.os.Parcel;
import android.util.Base64;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Changes an application's notification setup in that application's name.
 *
 * <p>Runs through {@code app_process} in its own short-lived root process, never inside XMSF. It
 * first takes on the application's uid, so the system sees the application's own request and no
 * privileged interface is involved.</p>
 */
public final class NotificationOwnerTool {
    static final String SUCCESS = "OK";
    /** Lets the named package post notifications for the application. */
    static final String SET_DELEGATE = "delegate";
    /** Creates the channel groups and channels in the payload from {@link #marshal}. */
    static final String CREATE_CHANNELS = "channels";
    static final String DELETE_CHANNEL = "delete-channel";

    private NotificationOwnerTool() {
    }

    /** Arguments: uid, package, operation, operand. */
    public static void main(String[] args) {
        try {
            becomeApplication(Integer.parseInt(args[0]));
            run(args[1], args[2], args[3]);
            System.out.println(SUCCESS);
        } catch (Throwable e) {
            e.printStackTrace(System.out);
        }
        System.exit(0);
    }

    private static void becomeApplication(int uid) throws ReflectiveOperationException {
        Class<?> os = Class.forName("android.system.Os");
        os.getMethod("setgid", int.class).invoke(null, uid);
        os.getMethod("setuid", int.class).invoke(null, uid);
    }

    private static void run(String packageName, String operation, String operand)
            throws ReflectiveOperationException {
        switch (operation) {
            case SET_DELEGATE:
                call("setNotificationDelegate", packageName, operand);
                break;
            case CREATE_CHANNELS:
                byte[] bytes = Base64.decode(operand, Base64.NO_WRAP);
                Parcel parcel = Parcel.obtain();
                parcel.unmarshall(bytes, 0, bytes.length);
                parcel.setDataPosition(0);
                ClassLoader loader = NotificationManager.class.getClassLoader();
                List<?> groups = parcel.readArrayList(loader);
                List<?> channels = parcel.readArrayList(loader);
                parcel.recycle();
                // A channel is rejected unless its group exists.
                call("createNotificationChannelGroups", packageName, slice(groups));
                call("createNotificationChannels", packageName, slice(channels));
                break;
            case DELETE_CHANNEL:
                call("deleteNotificationChannel", packageName, operand);
                break;
            default:
                throw new IllegalArgumentException(operation);
        }
    }

    static String marshal(List<?> groups, List<?> channels) {
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeList(groups);
            parcel.writeList(channels);
            return Base64.encodeToString(parcel.marshall(), Base64.NO_WRAP);
        } finally {
            parcel.recycle();
        }
    }

    private static Object slice(List<?> values) throws ReflectiveOperationException {
        return Class.forName("android.content.pm.ParceledListSlice")
                .getConstructor(List.class).newInstance(values);
    }

    private static void call(String name, Object... args) throws ReflectiveOperationException {
        Object service = NotificationManager.class.getMethod("getService").invoke(null);
        for (Method method : service.getClass().getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                method.invoke(service, args);
                return;
            }
        }
        throw new NoSuchMethodException(name);
    }
}
