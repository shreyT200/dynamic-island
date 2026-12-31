package com.dynamicisland;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.app.NotificationManager;

import org.junit.Test;

public class WorthShowingTest {
    private static final int DEFAULT = NotificationManager.IMPORTANCE_DEFAULT;

    @Test
    public void showsMessages() {
        assertTrue(MediaAndAlerts.worthShowing(DEFAULT, 0, null, false));
        assertTrue(MediaAndAlerts.worthShowing(NotificationManager.IMPORTANCE_HIGH, Notification.FLAG_AUTO_CANCEL, "msg", false));
    }

    @Test
    public void skipsNoiseCallsAndAlarms() {
        assertFalse(MediaAndAlerts.worthShowing(NotificationManager.IMPORTANCE_LOW, 0, null, false));
        assertFalse(MediaAndAlerts.worthShowing(DEFAULT, Notification.FLAG_ONGOING_EVENT, null, false));
        assertFalse(MediaAndAlerts.worthShowing(DEFAULT, Notification.FLAG_GROUP_SUMMARY, null, false));
        assertFalse(MediaAndAlerts.worthShowing(DEFAULT, 0, "call", false));
        assertFalse(MediaAndAlerts.worthShowing(DEFAULT, 0, "alarm", false));
        assertFalse(MediaAndAlerts.worthShowing(DEFAULT, 0, null, true));
    }
}
