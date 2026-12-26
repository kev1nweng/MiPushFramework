package top.trumeet.mipushframework.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import top.trumeet.mipushframework.utils.PackageVisibilityPolicy.Status;

public class PackageVisibilityPolicyTest {
    // Captured from `dumpsys package com.xiaomi.xmsf` on Android 16.
    private static final String DUMP_USER_INSTALL =
            "    versionName=0.4.3\n    forceQueryable=true\n    queriesPackages=[]\n";
    private static final String DUMP_WITH_OVERRIDE =
            "    versionName=0.4.3\n    forceQueryable=true (override=true)\n    queriesPackages=[]\n";

    @Test
    public void manifestFlagAloneDoesNotExposeUserInstall() {
        assertEquals(Status.RESTRICTED,
                PackageVisibilityPolicy.evaluate(36, false, DUMP_USER_INSTALL));
    }

    @Test
    public void overrideExposesUserInstall() {
        assertEquals(Status.VISIBLE,
                PackageVisibilityPolicy.evaluate(36, false, DUMP_WITH_OVERRIDE));
    }

    @Test
    public void overrideCountsWithoutManifestFlag() {
        assertEquals(Status.VISIBLE, PackageVisibilityPolicy.evaluate(
                36, false, "forceQueryable=false (override=true)"));
    }

    @Test
    public void systemAppAndPreAndroid11NeedNothing() {
        assertEquals(Status.NOT_REQUIRED, PackageVisibilityPolicy.evaluate(36, true, null));
        assertEquals(Status.NOT_REQUIRED, PackageVisibilityPolicy.evaluate(29, false, null));
        assertFalse(PackageVisibilityPolicy.needsOverride(29, false));
        assertTrue(PackageVisibilityPolicy.needsOverride(30, false));
    }

    @Test
    public void missingOrUnrecognizedDumpIsNotReportedAsRestricted() {
        assertEquals(Status.UNKNOWN, PackageVisibilityPolicy.evaluate(36, false, null));
        assertEquals(Status.UNKNOWN,
                PackageVisibilityPolicy.evaluate(36, false, "Unable to find package"));
    }

    @Test
    public void reinstallTargetsOneUserAndQuotesPath() {
        assertEquals("pm install -r --force-queryable --user 0 '/data/app/~~a==/x-b==/base.apk'",
                PackageVisibilityPolicy.reinstallCommand("/data/app/~~a==/x-b==/base.apk", 0));
        assertEquals("pm install -r --force-queryable --user 10 '/data/it'\\''s.apk'",
                PackageVisibilityPolicy.reinstallCommand("/data/it's.apk", 10));
    }
}
