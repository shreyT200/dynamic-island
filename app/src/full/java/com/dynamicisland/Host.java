package com.dynamicisland;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.util.function.Consumer;

/** Full edition: Android keeps an accessibility service running, and lets it draw and take touches beside the camera. */
abstract class Host extends AccessibilityService {
    static final boolean LITE = false;
    static final int WINDOW = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;

    abstract void connected();

    abstract void disconnected();

    /** Asks the system, as the service may still be starting. */
    static boolean isAllowed(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && on.contains(c.getPackageName() + "/");
    }

    static Intent allow(Context c) {
        return new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
    }

    /** Android starts and keeps this one by itself. */
    static void wake(Context c) {}

    void rest() {}

    /** A small copy of the screen, on a background thread. Nothing comes if Android refuses. */
    void photograph(Consumer<Bitmap> ready) {
        takeScreenshot(Display.DEFAULT_DISPLAY, work -> new Thread(work).start(), new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult shot) {
                Bitmap small;
                try (HardwareBuffer buffer = shot.getHardwareBuffer()) {
                    small = LiquidGlass.shrink(Bitmap.wrapHardwareBuffer(buffer, shot.getColorSpace()));
                }
                ready.accept(small);
            }

            @Override
            public void onFailure(int error) {}
        });
    }

    @Override
    protected void onServiceConnected() {
        connected();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        disconnected();
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}
}
