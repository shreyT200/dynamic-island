package com.dynamicisland;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Brings the island back after a reboot or an update. */
public class Restart extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Host.wake(context); // the filter only lets those two system messages in
    }
}
