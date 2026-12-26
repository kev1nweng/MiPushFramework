package com.xiaomi.xmsf.push.notification;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class SmallIconFinderTest {
    private static final int WHITE = 0xffffffff;
    private static final int GRAY = 0xff808080;
    private static final int RED = 0xffff0000;
    private static final int CLEAR = 0;

    @Test
    public void acceptsAnyShadeOnTransparentBackground() {
        assertTrue(SmallIconFinder.isMonochrome(image(50, WHITE, 50, CLEAR)));
        assertTrue(SmallIconFinder.isMonochrome(image(50, GRAY, 50, CLEAR)));
    }

    @Test
    public void rejectsImagesThatWouldBecomeABlankSquare() {
        assertFalse(SmallIconFinder.isMonochrome(image(50, RED, 50, CLEAR)));
        assertFalse(SmallIconFinder.isMonochrome(image(99, WHITE, 1, CLEAR)));
        assertFalse(SmallIconFinder.isMonochrome(image(0, WHITE, 100, CLEAR)));
    }

    private static int[] image(int count, int color, int otherCount, int otherColor) {
        int[] pixels = new int[count + otherCount];
        Arrays.fill(pixels, 0, count, color);
        Arrays.fill(pixels, count, pixels.length, otherColor);
        return pixels;
    }
}
