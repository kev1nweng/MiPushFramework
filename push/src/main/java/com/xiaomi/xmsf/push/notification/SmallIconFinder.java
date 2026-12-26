package com.xiaomi.xmsf.push.notification;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

/** Finds the notification small icon that an application ships in its own resources. */
final class SmallIconFinder {
    /** The name the MiPush documentation asks for. */
    private static final String OFFICIAL_NAME = "mipush_small_notification";
    /** A common name, used by NetEase BUFF for one, that promises nothing about the image. */
    private static final String COMMON_NAME = "ic_notification";
    private static final int SAMPLE_SIZE = 48;

    private SmallIconFinder() {
    }

    /**
     * @param application context of the application, because XMSF's own resources cannot resolve
     *                    names in another package
     * @return the resource id, or 0 if there is no usable icon
     */
    static int find(Context application) {
        int official = identifier(application, OFFICIAL_NAME);
        if (official != 0) {
            return official;
        }
        int common = identifier(application, COMMON_NAME);
        return common != 0 && isMonochrome(pixels(application, common)) ? common : 0;
    }

    private static int identifier(Context application, String name) {
        Resources resources = application.getResources();
        int drawable = resources.getIdentifier(name, "drawable", application.getPackageName());
        return drawable != 0 ? drawable
                : resources.getIdentifier(name, "mipmap", application.getPackageName());
    }

    private static int[] pixels(Context application, int id) {
        int[] pixels = new int[SAMPLE_SIZE * SAMPLE_SIZE];
        try {
            Drawable drawable = application.getDrawable(id);
            Bitmap bitmap = Bitmap.createBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888);
            drawable.setBounds(0, 0, SAMPLE_SIZE, SAMPLE_SIZE);
            drawable.draw(new Canvas(bitmap));
            bitmap.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE);
            bitmap.recycle();
        } catch (RuntimeException ignored) {
            // An unreadable image leaves nothing visible and is therefore not usable.
        }
        return pixels;
    }

    /**
     * The status bar only uses the shape of an icon, so a colored or filled image would turn into
     * a blank square.
     */
    static boolean isMonochrome(int[] pixels) {
        int transparent = 0;
        int visible = 0;
        for (int pixel : pixels) {
            if (pixel >>> 24 < 50) {
                transparent++;
                continue;
            }
            visible++;
            int red = pixel >> 16 & 0xff;
            int green = pixel >> 8 & 0xff;
            int blue = pixel & 0xff;
            int spread = Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue));
            if (spread > 20) {
                return false;
            }
        }
        return visible > 0 && transparent >= pixels.length / 10;
    }
}
