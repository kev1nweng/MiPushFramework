package com.nihility.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationDelegateTest {
    @Test
    fun toolCommandRunsTheToolFromTheApkWithQuotedArguments() {
        assertEquals(
            "CLASSPATH='/data/app/x==/base.apk' app_process /system/bin " +
                "com.nihility.notification.NotificationOwnerTool 10359 " +
                "'com.netease.buff' 'delete-channel' 'it'\\''s; reboot' 2>&1",
            NotificationDelegate.toolCommand(
                "/data/app/x==/base.apk", 10359, "com.netease.buff", "delete-channel", "it's; reboot",
            ),
        )
    }
}
