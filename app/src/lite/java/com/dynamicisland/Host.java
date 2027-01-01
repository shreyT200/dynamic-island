package com.dynamicisland;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.IBinder;
import android.provider.Settings;
import android.view.WindowManager;

import java.util.function.Consumer;

/** Lite edition: a foreground service that only needs "Display over other apps". */
abstract class Host extends Service {
    static final boolean LITE = true;
    static final int WINDOW = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;

    abstract void connected();

    abstract void disconnected();

    static boolean isAllowed(Context c) {
        return Settings.canDrawOverlays(c);
    }

    static Intent allow(Context c) {
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName()));
    }

    static void wake(Context c) {
        if (isAllowed(c) && IslandService.isOn(c)) c.startForegroundService(new Intent(c, IslandService.class));
    }

    void rest() {
        stopSelf();
    }

    // Only an accessibility service can do these two, so the lite edition never offers them.
    void photograph(Consumer<Bitmap> ready) {}

    boolean performGlobalAction(int action) {
        return false;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // Android demands a notification for a service that stays. It is hidden, as the app never asks to show any.
        NotificationChannel channel = new NotificationChannel("on", getString(R.string.running), NotificationManager.IMPORTANCE_MIN);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        startForeground(1, new Notification.Builder(this, "on")
                .setSmallIcon(R.drawable.ic_bolt).setContentTitle(getString(R.string.running)).build());
        connected();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        disconnected();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
