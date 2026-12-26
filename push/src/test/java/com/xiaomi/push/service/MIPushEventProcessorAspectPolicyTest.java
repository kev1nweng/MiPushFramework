package com.xiaomi.push.service;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.elvishew.xlog.XLog;
import com.xiaomi.xmpush.thrift.ActionType;
import com.xiaomi.xmpush.thrift.NotificationType;
import com.xiaomi.xmpush.thrift.XmPushActionContainer;
import com.xiaomi.xmpush.thrift.XmPushActionNotification;
import com.xiaomi.xmpush.thrift.XmPushThriftSerializeUtils;

import org.junit.Before;
import org.junit.Test;

public class MIPushEventProcessorAspectPolicyTest {
    @Before
    public void initializeLogging() {
        XLog.init();
    }

    @Test
    public void onlyRegistrationTrafficBypassesAppAlivePolicy() {
        assertTrue(bypasses(ActionType.Registration));
        assertFalse(bypasses(ActionType.SendMessage));
        assertFalse(bypasses(null));
    }

    @Test
    public void expiredRegistrationNoticeBypassesAppAlivePolicy() {
        assertTrue(MIPushEventProcessorAspect.bypassesAppAliveCheck(
                notification(NotificationType.RegIdExpired)));
        assertFalse(MIPushEventProcessorAspect.bypassesAppAliveCheck(
                notification(NotificationType.AwakeApp)));
    }

    @Test
    public void unreadableNotificationKeepsAppAlivePolicy() {
        XmPushActionContainer container = notification(NotificationType.RegIdExpired);
        container.setPushAction(new byte[]{1, 2, 3});

        assertFalse(MIPushEventProcessorAspect.bypassesAppAliveCheck(container));
    }

    private static boolean bypasses(ActionType action) {
        XmPushActionContainer container = new XmPushActionContainer();
        container.action = action;
        return MIPushEventProcessorAspect.bypassesAppAliveCheck(container);
    }

    private static XmPushActionContainer notification(NotificationType type) {
        XmPushActionNotification notification = new XmPushActionNotification();
        notification.setId("id");
        notification.setType(type.value);
        XmPushActionContainer container = new XmPushActionContainer();
        container.action = ActionType.Notification;
        container.setIsRequest(true);
        container.setEncryptAction(false);
        container.setPushAction(XmPushThriftSerializeUtils.convertThriftObjectToBytes(notification));
        return container;
    }
}
