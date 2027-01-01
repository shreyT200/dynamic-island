package com.dynamicisland;

import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.app.ActivityOptions;
import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.provider.MediaStore;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.format.DateUtils;
import android.view.AttachedSurfaceControl;
import android.view.ContextThemeWrapper;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws the island. Everything here is event driven: no polling, no wake lock, no endless animation on battery,
 * so an idle island is a picture that is already on screen and costs no CPU.
 */
public class IslandService extends Host {

    static IslandService instance;

    private static final String ON = "on";
    private static final String TEXTURE = "texture";
    private static final String CHARGE = "charge";
    private static final String ROW = "row";
    private static final String APPS = "apps";
    // What a tap shows; 0 is recent apps.
    static final int MY_APPS = 1;
    static final int TOOLS = 2;
    private static final int ALERT_MS = 4000;
    private static final int CHARGE_MS = 5000;
    private static final int OPEN_MS = 6000;
    private static final int LEVEL_MS = 60000;
    private static final int RESIZE_MS = 260;
    private static final int PICTURE_MS = 400;
    private static final int MAX_RECENTS = 12;
    private static final int APP_DP = 48;
    private static final int CHARGE_TEXT_DP = 124;
    private static final int GLOW_DP = 28; // room around the card for the light

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable settle = this::settle;
    private final Runnable snap = this::snapCarousel;
    private WindowManager windows;
    private WindowManager.LayoutParams window;
    private ValueAnimator animator;
    private ValueAnimator filling; // the battery level in the charging card
    private View root; // null while the island is off or the phone is sideways
    private View island;
    private int cameraWidth;
    private int pillHeight;
    private boolean started;
    private boolean plugged;
    private Slab live; // the moving battery in the closed pill, while it shows
    private boolean picturing; // waiting for the glass picture
    private boolean draggingRecents;
    private boolean scrolledRow;
    private boolean browsing; // the user opened the big card
    private MediaController opened; // the player in that card, if any

    static boolean isOn(Context c) {
        return prefs(c).getBoolean(ON, true);
    }

    static void setOn(Context c, boolean on) {
        prefs(c).edit().putBoolean(ON, on).apply();
        if (on) wake(c);
        if (instance == null) return;
        if (on) {
            instance.start();
        } else {
            instance.stop();
            instance.rest();
        }
    }

    static int texture(Context c) {
        int saved = prefs(c).getInt(TEXTURE, Texture.FIRST);
        return saved < Texture.COUNT ? saved : Texture.FIRST; // a texture that no longer exists
    }

    static void setTexture(Context c, int texture) {
        if (texture == texture(c)) return;
        prefs(c).edit().putInt(TEXTURE, texture).apply();
        if (instance == null || instance.root == null) return;
        instance.showTheme(); // not rebuild(): on a busy phone that leaves a gap with no island
        instance.settle();
    }

    static int charge(Context c) {
        return prefs(c).getInt(CHARGE, 0);
    }

    /** Also plays it, so the choice can be seen without a charger. */
    static void setCharge(Context c, int charge) {
        prefs(c).edit().putInt(CHARGE, charge).apply();
        if (instance != null) instance.onCharging();
    }

    static int row(Context c) {
        return prefs(c).getInt(ROW, 0);
    }

    static void setRow(Context c, int row) {
        prefs(c).edit().putInt(ROW, row).apply();
    }

    static List<String> myApps(Context c) {
        String saved = prefs(c).getString(APPS, "");
        return saved.isEmpty() ? List.of() : List.of(saved.split(","));
    }

    static void setMyApps(Context c, List<String> packages) {
        prefs(c).edit().putString(APPS, String.join(",", packages)).apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("island", MODE_PRIVATE);
    }

    private final BroadcastReceiver charger = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(intent.getAction())) {
                if (root != null) moveTheme();
                return;
            }
            plugged = Intent.ACTION_POWER_CONNECTED.equals(intent.getAction());
            if (!plugged) {
                if (live != null) settle();
                return;
            }
            // Plugging in often lights a dark screen, and this can arrive just before it is lit.
            handler.postDelayed(IslandService.this::onCharging, getSystemService(PowerManager.class).isInteractive() ? 0 : 800);
        }
    };

    @Override
    void connected() {
        instance = this;
        windows = getSystemService(WindowManager.class);
        if (isOn(this)) start();
    }

    @Override
    void disconnected() {
        stop();
        instance = null;
    }

    private void start() {
        if (started) return;
        started = true;
        IntentFilter power = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        power.addAction(Intent.ACTION_POWER_DISCONNECTED);
        power.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        registerReceiver(charger, power);
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); // the last known state, at once
        plugged = battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        if (!LITE) NotificationListenerService.requestRebind(new ComponentName(this, MediaAndAlerts.class));
        addWindow();
        if (MediaAndAlerts.instance != null) MediaAndAlerts.instance.begin();
    }

    private void stop() {
        if (!started) return; // the system can unbind before it ever connected
        started = false;
        unregisterReceiver(charger);
        removeWindow();
        MediaAndAlerts listener = MediaAndAlerts.instance;
        if (listener != null) {
            listener.end();
            listener.requestUnbind();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        rebuild(); // rotation, text size and display size all change the layout
    }

    private void rebuild() {
        if (instance == null || !isOn(this)) return;
        removeWindow();
        addWindow();
    }

    private void addWindow() {
        // Sideways means a video or a game: stay out of the way.
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) return;

        // shortcut: assumes the camera is centred, use cutout.centerX() if a phone with a corner camera needs it
        DisplayCutout insets = windows.getMaximumWindowMetrics().getWindowInsets().getDisplayCutout();
        Rect camera = insets == null ? new Rect() : insets.getBoundingRectTop();
        cameraWidth = camera.width();
        pillHeight = Math.max(dp(28), Math.min(camera.width() + dp(2), dp(36)));
        // Android's box runs from the screen edge down to the lens, so the lens is at the bottom of a tall one.
        int lensY = camera.bottom - Math.min(camera.width(), camera.height()) / 2;
        int top = camera.isEmpty() ? dp(6) : Math.max(0, lensY - pillHeight / 2);

        if (LITE) { // the status bar keeps every touch on its own strip, so the island sits right under it
            cameraWidth = 0;
            pillHeight = dp(28);
            top = windows.getMaximumWindowMetrics().getWindowInsets().getInsets(WindowInsets.Type.statusBars()).top + dp(4);
        }

        root = LayoutInflater.from(new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault))
                .inflate(R.layout.island, null);
        island = root.findViewById(R.id.island);
        showTheme();
        island.setClipToOutline(true);
        root.findViewById(R.id.pill).getLayoutParams().height = pillHeight;
        ((ViewGroup.MarginLayoutParams) root.findViewById(R.id.card).getLayoutParams()).topMargin = pillHeight + dp(6);
        ImageView art = root.findViewById(R.id.card_icon);
        GradientDrawable rounded = new GradientDrawable();
        rounded.setCornerRadius(dp(10));
        art.setBackground(rounded);
        art.setClipToOutline(true);

        island.setOnLongClickListener(v -> {
            openSettings();
            settle();
            return true;
        });
        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_OUTSIDE && isCardOpen()) settle();
            return false;
        });
        root.findViewById(R.id.recents).setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (browsing) settleIn(OPEN_MS);
            shapeCarousel();
            handler.removeCallbacks(snap);
            handler.postDelayed(snap, 90);
        });
        ViewGroup row = root.findViewById(R.id.recent_apps);
        row.addOnLayoutChangeListener((v, left, topEdge, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            // Until the user scrolls, rest on the third icon, so there is something on both sides.
            if (!scrolledRow) root.findViewById(R.id.recents).setScrollX(Math.max(0, Math.min(2, row.getChildCount() - 1)) * dp(APP_DP));
            shapeCarousel();
        });
        root.findViewById(R.id.recents).setOnTouchListener((v, event) -> {
            scrolledRow = true;
            draggingRecents = event.getAction() != MotionEvent.ACTION_UP && event.getAction() != MotionEvent.ACTION_CANCEL;
            if (!draggingRecents) handler.postDelayed(snap, 90);
            return false;
        });
        root.findViewById(R.id.previous).setOnClickListener(v -> control(c -> c.skipToPrevious()));
        root.findViewById(R.id.next).setOnClickListener(v -> control(c -> c.skipToNext()));
        root.findViewById(R.id.play_pause).setOnClickListener(v -> control(c -> {
            if (MediaAndAlerts.isPlaying(opened)) c.pause();
            else c.play();
        }));

        window = new WindowManager.LayoutParams(
                Math.min(cardWidth() + 2 * dp(GLOW_DP), getResources().getDisplayMetrics().widthPixels), pillHeight,
                WINDOW,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        window.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        window.y = top;
        window.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        window.setFitInsetsTypes(0);
        window.setTitle(getString(R.string.app_name));
        try {
            windows.addView(root, window);
        } catch (WindowManager.BadTokenException e) {
            root = null; // switched off in this very moment; the system unbinds next
            return;
        }
        settle();
    }

    private void showTheme() {
        Slab theme = Texture.create(texture(this), dp(28), dp(1));
        theme.setPill(!browsing);
        island.setBackground(theme);
        moveTheme();
    }

    /** Still under the charging pill, which covers it, and while closed in battery saver. */
    private void moveTheme() {
        boolean saving = getSystemService(PowerManager.class).isPowerSaveMode();
        ((Slab) island.getBackground()).setMoving(live == null && (browsing || !saving));
    }

    private void removeWindow() {
        if (root == null) return;
        handler.removeCallbacks(settle);
        if (animator != null) animator.cancel();
        windows.removeViewImmediate(root);
        live = null;
        root = null;
        browsing = false;
        opened = null;
    }

    // ---- what to show ----

    /** Back to the resting look: the small music pill while something plays, otherwise the bare pill. */
    private void settle() {
        if (root == null) return;
        handler.removeCallbacks(settle);
        browsing = false;
        opened = null;
        MediaController playing = MediaAndAlerts.instance == null ? null : MediaAndAlerts.instance.playing();
        root.findViewById(R.id.card).setVisibility(View.GONE);
        setInk(Color.WHITE);
        View charge = root.findViewById(R.id.charge);
        boolean charging = plugged && charge(this) != Charge.SMALL;
        if (charging) showLive(charge);
        else if (charge.getVisibility() == View.VISIBLE) {
            charge.animate().alpha(0).setDuration(RESIZE_MS).withEndAction(() -> hideCharge(charge));
        }
        if (playing == null) {
            showPill(null, null, false);
            if (charging && Charge.hasBolt(charge(this))) ((ImageView) root.findViewById(R.id.pill_left)).setImageResource(R.drawable.ic_bolt);
            resize(cameraWidth == 0 ? dp(96) : cameraWidth + dp(charging ? 54 : 13), pillHeight); // just clear of the status icons
        } else {
            showPill(art(playing), null, !charging); // the charge moves behind the cover instead
            resize(cameraWidth + dp(54), pillHeight);
        }
        island.setContentDescription(getString(R.string.open_island));
        island.setOnClickListener(v -> {
            if (island.getBackground() instanceof LiquidGlass glass) pictureThenOpen(glass, playing);
            else openIsland(playing);
        });
    }

    void onMediaChanged() {
        if (root == null) return;
        if (browsing) {
            if (opened != null) fillControls();
        } else if (live != null || !handler.hasCallbacks(settle)) { // the charging pill always has one waiting
            settle(); // otherwise an alert is up, and it settles by itself
        }
    }

    /** The big card: music when something plays, and recent apps unless the phone is locked. */
    private void openIsland(MediaController player) {
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
        boolean hasRow = !locked && switch (row(this)) {
            case MY_APPS -> !myApps(this).isEmpty();
            case TOOLS -> true;
            default -> canSeeRecents(this);
        };
        if (player == null && !hasRow) {
            if (!locked) openSettings();
            return;
        }
        browsing = true;
        opened = player;
        showPill(null, null, false);
        showSections(player != null, player != null, hasRow);
        if (player != null) fillControls();
        if (hasRow) loadRow();
        int glow = Texture.glow(texture(this));
        if (glow != 0) glow(glow);
        ((Slab) island.getBackground()).setPill(false);
        PendingIntent app = player == null ? null : player.getSessionActivity();
        island.setOnClickListener(v -> {
            open(app);
            settle();
        });
        openCard(OPEN_MS);
    }

    private void showSections(boolean info, boolean music, boolean recents) {
        root.setBackground(null); // the glow of the card before this one
        hideCharge(root.findViewById(R.id.charge));
        root.findViewById(R.id.charge_info).setVisibility(View.GONE);
        root.findViewById(R.id.info).setVisibility(info ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.lines).setVisibility(music ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.controls).setVisibility(music ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.recents).setVisibility(recents ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.recent_name).setVisibility(recents ? View.VISIBLE : View.GONE);
    }

    /** Liquid glass needs the screen as it looks before the card covers it. If that fails, the card opens without it. */
    private void pictureThenOpen(LiquidGlass glass, MediaController player) {
        if (picturing) return;
        picturing = true;
        int[] at = new int[2];
        island.getLocationOnScreen(at);
        Rect pill = new Rect(at[0], at[1], at[0] + island.getWidth(), at[1] + island.getHeight());
        View openedFrom = root;
        Runnable open = () -> {
            picturing = false;
            if (root != null && root == openedFrom) openIsland(player);
        };
        handler.postDelayed(open, PICTURE_MS); // a busy phone must not make the tap feel dead
        photograph(small -> {
            boolean bright = LiquidGlass.isBright(small);
            handler.post(() -> {
                if (!handler.hasCallbacks(open)) return; // too late, the card is already open
                handler.removeCallbacks(open);
                if (root == openedFrom) {
                    glass.setPicture(small, pill);
                    setInk(bright ? 0xFF16181D : Color.WHITE);
                }
                open.run();
            });
        });
    }

    private void loadRow() {
        ViewGroup row = root.findViewById(R.id.recent_apps);
        row.removeAllViews();
        ((TextView) root.findViewById(R.id.recent_name)).setText(null);
        // Room at both ends, so the first and last app can reach the middle.
        int side = (cardWidth() - 2 * dp(18) - dp(APP_DP)) / 2;
        row.setPadding(side, 0, side, 0);
        draggingRecents = false;
        scrolledRow = false;
        Object request = new Object();
        row.setTag(request); // a newer opening replaces it, and the older thread then adds nothing
        if (row(this) == TOOLS) {
            addTools(row);
            return;
        }
        new Thread(() -> {
            boolean mine = row(this) == MY_APPS;
            PackageManager packages = getPackageManager();
            int found = 0;
            for (String name : mine ? myApps(this) : recentPackages()) {
                if (!mine && found == MAX_RECENTS) break;
                Intent launch = packages.getLaunchIntentForPackage(name);
                if (launch == null || name.equals(getPackageName())) continue;
                try {
                    ApplicationInfo info = packages.getApplicationInfo(name, 0);
                    CharSequence label = info.loadLabel(packages);
                    Drawable icon = info.loadIcon(packages);
                    found++;
                    handler.post(() -> {
                        if (row.getTag() == request) addTile(row, label, icon, () -> startActivity(launch));
                    });
                } catch (PackageManager.NameNotFoundException ignored) {
                    // Uninstalled since it was used.
                }
            }
            if (found == 0) handler.post(() -> {
                if (root == null || row.getTag() != request) return;
                TextView name = root.findViewById(R.id.recent_name);
                name.setAlpha(1);
                name.setText(R.string.no_apps);
            });
        }).start();
    }

    /** Newest first. */
    private List<String> recentPackages() {
        long now = System.currentTimeMillis();
        List<UsageStats> used = new ArrayList<>(getSystemService(UsageStatsManager.class)
                .queryAndAggregateUsageStats(now - DateUtils.DAY_IN_MILLIS, now).values());
        used.sort(Comparator.comparingLong(UsageStats::getLastTimeVisible).reversed());
        List<String> names = new ArrayList<>();
        for (UsageStats stats : used) if (stats.getLastTimeVisible() > 0) names.add(stats.getPackageName());
        return names;
    }

    private void addTools(ViewGroup row) {
        if (!LITE) {
            addTool(row, R.string.quick_settings, R.drawable.ic_quick_settings, () -> performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS));
            addTool(row, R.string.screenshot, R.drawable.ic_screenshot,
                    () -> handler.postDelayed(() -> performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT), 600)); // once the card has closed
        }
        addTool(row, R.string.torch, R.drawable.ic_torch, this::toggleTorch);
        if (!LITE) addTool(row, R.string.lock, R.drawable.ic_lock, () -> performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
        addTool(row, R.string.volume, R.drawable.ic_volume, () -> getSystemService(AudioManager.class)
                .adjustSuggestedStreamVolume(AudioManager.ADJUST_SAME, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI));
        addTool(row, R.string.camera, R.drawable.ic_camera, () -> startActivity(
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        if (!LITE) addTool(row, R.string.power, R.drawable.ic_power, () -> performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG));
    }

    private void addTool(ViewGroup row, int label, int icon, Runnable action) {
        GradientDrawable disc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF4A4F5A, 0xFF23262D});
        disc.setShape(GradientDrawable.OVAL);
        LayerDrawable tile = new LayerDrawable(new Drawable[]{disc, getDrawable(icon)});
        tile.setLayerSize(0, dp(56), dp(56));
        tile.setLayerSize(1, dp(26), dp(26));
        tile.setLayerGravity(1, Gravity.CENTER);
        addTile(row, getString(label), tile, action);
    }

    private void toggleTorch() {
        CameraManager cameras = getSystemService(CameraManager.class);
        String torch = backFlash(cameras);
        if (torch == null) return;
        cameras.registerTorchCallback(new CameraManager.TorchCallback() {
            @Override
            public void onTorchModeChanged(String id, boolean on) { // called at once with how it is now
                if (!id.equals(torch)) return;
                cameras.unregisterTorchCallback(this);
                try {
                    cameras.setTorchMode(id, !on);
                } catch (CameraAccessException | IllegalArgumentException ignored) {
                    // Another app took the camera in between.
                }
            }
        }, handler);
    }

    /** Always the same one: phones can have a front flash, or several back cameras sharing one. */
    private static String backFlash(CameraManager cameras) {
        try {
            for (String id : cameras.getCameraIdList()) {
                CameraCharacteristics camera = cameras.getCameraCharacteristics(id);
                if (Boolean.TRUE.equals(camera.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                        && Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(camera.get(CameraCharacteristics.LENS_FACING))) return id;
            }
        } catch (CameraAccessException ignored) {
            // The camera service is unavailable, so there is no torch either.
        }
        return null;
    }

    private void addTile(ViewGroup row, CharSequence label, Drawable icon, Runnable action) {
        ImageButton button = new ImageButton(row.getContext());
        button.setImageDrawable(icon);
        button.setContentDescription(label);
        button.setBackground(null);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(4), dp(4), dp(4), dp(4));
        button.setOnClickListener(v -> {
            action.run();
            settle();
        });
        int index = row.getChildCount();
        row.addView(button, dp(APP_DP), dp(APP_DP));
        button.setTranslationY(dp(28));
        button.animate().translationY(0).setStartDelay(35L * index).setDuration(380).setInterpolator(new OvershootInterpolator(1.6f));
    }

    /** The carousel: the app nearest the middle comes forward, the others shrink, turn away and fade. */
    private void shapeCarousel() {
        if (root == null) return;
        View scroller = root.findViewById(R.id.recents);
        ViewGroup row = root.findViewById(R.id.recent_apps);
        TextView name = root.findViewById(R.id.recent_name);
        float middle = scroller.getScrollX() + scroller.getWidth() / 2f;
        for (int i = 0; i < row.getChildCount(); i++) {
            View icon = row.getChildAt(i);
            float away = (icon.getLeft() + icon.getWidth() / 2f - middle) / dp(APP_DP); // in icons from the middle
            float near = (float) Math.exp(-away * away * 0.6f);
            float scale = 0.72f + 0.63f * near;
            icon.setScaleX(scale);
            icon.setScaleY(scale);
            icon.setTranslationZ(near); // drawn over its neighbours
            icon.setTranslationX(Math.signum(away) * dp(7) * (1 - near));
            icon.setRotationY(Math.max(-38, Math.min(38, -away * 17)));
            icon.setAlpha(0.45f + 0.55f * near);
            if (Math.abs(away) <= 0.5f) {
                name.setText(icon.getContentDescription());
                name.setAlpha(1 - 2 * Math.abs(away)); // fades out and in as the next app takes over
            }
        }
    }

    /** Glides to the nearest app once the scroll has stopped and the finger is up. */
    private void snapCarousel() {
        if (root == null || draggingRecents || !scrolledRow) return; // while icons still load it would pull them back
        HorizontalScrollView scroller = root.findViewById(R.id.recents);
        scroller.smoothScrollTo(Math.round(scroller.getScrollX() / (float) dp(APP_DP)) * dp(APP_DP), 0);
    }

    static boolean canSeeRecents(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private void openSettings() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void fillControls() {
        MediaMetadata data = opened.getMetadata();
        fillCard(data == null ? null : data.getText(MediaMetadata.METADATA_KEY_TITLE),
                data == null ? null : data.getText(MediaMetadata.METADATA_KEY_ARTIST));
        ((ImageView) root.findViewById(R.id.card_icon)).setImageBitmap(art(opened));
        ((ImageButton) root.findViewById(R.id.play_pause)).setImageResource(
                MediaAndAlerts.isPlaying(opened) ? R.drawable.ic_pause : R.drawable.ic_play);
        ((LinesView) root.findViewById(R.id.lines)).setPlaying(MediaAndAlerts.isPlaying(opened));
    }

    private interface Command {
        void run(MediaController.TransportControls controls);
    }

    private void control(Command command) {
        if (opened == null) return;
        command.run(opened.getTransportControls());
        settleIn(OPEN_MS);
    }

    void onAlert(StatusBarNotification sbn) {
        // Never over the lock screen, where anyone could read it, and never with the screen off.
        if (root == null || browsing
                || !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
        Notification n = sbn.getNotification();
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        if (title == null && text == null) return;

        showPill(null, null, false);
        showSections(true, false, false);
        fillCard(title, text);
        ImageView icon = root.findViewById(R.id.card_icon);
        if (n.getLargeIcon() != null) icon.setImageIcon(n.getLargeIcon());
        else icon.setImageDrawable(appIcon(sbn.getPackageName()));
        island.setOnClickListener(v -> {
            open(n.contentIntent);
            if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0 && MediaAndAlerts.instance != null) {
                MediaAndAlerts.instance.cancelNotification(sbn.getKey());
            }
            settle();
        });
        openCard(ALERT_MS);
    }

    private void onCharging() {
        if (root == null || !getSystemService(PowerManager.class).isInteractive()) return;
        View charge = root.findViewById(R.id.charge);
        if (isCardOpen() && charge.getVisibility() != View.VISIBLE) return; // music or an alert is being read
        int level = batteryLevel();
        int chosen = charge(this);
        if (chosen != Charge.SMALL) {
            showPill(null, null, false);
            showSections(false, false, false);
            root.findViewById(R.id.charge_info).setVisibility(View.VISIBLE);
            Slab slab = Charge.create(chosen, dp(CHARGE_TEXT_DP), pillHeight + dp(6), dp(20), dp(10), dp(28), dp(1));
            fillUp(slab, level);
            charge.setBackground(slab);
            slab.setMoving(true);
            glow(Charge.GLOW[chosen]);
            charge.setAlpha(0);
            charge.setVisibility(View.VISIBLE);
            charge.animate().alpha(1).setDuration(RESIZE_MS);
            openCard(Math.min(cardWidth(), dp(Charge.isSquare(chosen) ? 236 : 320)), CHARGE_MS);
            return;
        }
        if (charge.getVisibility() == View.VISIBLE) settle(); // the animation chosen before this one
        ImageView bolt = root.findViewById(R.id.pill_left);
        showPill(null, getString(R.string.percent, level), false);
        bolt.setImageResource(R.drawable.ic_bolt);
        island.setContentDescription(getString(R.string.charging));
        resize(cameraWidth + dp(96), pillHeight);
        settleIn(ALERT_MS);
    }

    private int batteryLevel() {
        return getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    /** Runs only on the charger, and only while the screen is on, because a dark screen draws nothing. */
    private void showLive(View charge) {
        if (live == null) {
            hideCharge(charge);
            live = Charge.live(charge(this), dp(28), dp(1));
            charge.setBackground(live);
            charge.setAlpha(1);
            charge.setVisibility(View.VISIBLE);
            live.setMoving(true);
        }
        moveTheme();
        Charge.setLevel(live, batteryLevel() / 100f);
        settleIn(LEVEL_MS); // comes back here with the new level
    }

    /** The number counts up while the graphic fills. */
    private void fillUp(Slab slab, int level) {
        TextView number = root.findViewById(R.id.charge_level);
        if (filling != null) filling.cancel();
        filling = ValueAnimator.ofFloat(0, level).setDuration(1300);
        filling.setInterpolator(new DecelerateInterpolator(2.2f));
        filling.addUpdateListener(a -> {
            float now = (float) a.getAnimatedValue();
            Charge.setLevel(slab, now / 100);
            number.setText(getString(R.string.percent, Math.round(now)));
        });
        Charge.setLevel(slab, 0);
        filling.start();
    }

    private void glow(int color) {
        root.setBackground(new Halo(island, color, getResources().getDisplayMetrics().density));
    }

    /** Dropping the picture also ends its movement, and the theme under it carries on. */
    private void hideCharge(View charge) {
        live = null;
        charge.animate().cancel();
        charge.setVisibility(View.GONE);
        charge.setBackground(null);
        moveTheme();
    }

    // ---- drawing helpers ----

    private void showPill(Bitmap left, String text, boolean bars) {
        ((ImageView) root.findViewById(R.id.pill_left)).setImageBitmap(left);
        ((TextView) root.findViewById(R.id.pill_text)).setText(text);
        root.findViewById(R.id.pill_bars).setVisibility(bars ? View.VISIBLE : View.GONE);
        island.setContentDescription(null);
        if (island.getBackground() instanceof LiquidGlass glass) glass.setFilled(bars || text != null);
    }

    private void setInk(int color) {
        ((TextView) root.findViewById(R.id.card_title)).setTextColor(color);
        ((TextView) root.findViewById(R.id.card_text)).setTextColor(color & 0xC0FFFFFF);
        ((TextView) root.findViewById(R.id.recent_name)).setTextColor(color);
        for (int id : new int[]{R.id.previous, R.id.play_pause, R.id.next}) {
            ((ImageButton) root.findViewById(id)).setColorFilter(color);
        }
        ((LinesView) root.findViewById(R.id.lines)).setColor(color);
    }

    private void fillCard(CharSequence title, CharSequence text) {
        ((TextView) root.findViewById(R.id.card_title)).setText(title);
        ((TextView) root.findViewById(R.id.card_text)).setText(text);
    }

    private boolean isCardOpen() {
        return root.findViewById(R.id.card).getVisibility() == View.VISIBLE;
    }

    private int cardWidth() {
        return Math.min(dp(320), getResources().getDisplayMetrics().widthPixels - dp(24));
    }

    private void openCard(int millis) {
        openCard(cardWidth(), millis);
    }

    private void openCard(int width, int millis) {
        View card = root.findViewById(R.id.card);
        card.setVisibility(View.VISIBLE);
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        resize(width, pillHeight + dp(6) + card.getMeasuredHeight());
        settleIn(millis);
    }

    private void settleIn(int millis) {
        handler.removeCallbacks(settle);
        handler.postDelayed(settle, millis);
    }

    /** Grows the window once, animates the view inside it, then shrinks the window again. */
    private void resize(int width, int height) {
        if (animator != null) animator.cancel();
        ViewGroup.LayoutParams size = island.getLayoutParams();
        int fromWidth = size.width, fromHeight = size.height;
        if (fromWidth == width && fromHeight == height) return;
        setWindow(Math.max(fromWidth, width), Math.max(fromHeight, height));
        animator = ValueAnimator.ofFloat(0, 1).setDuration(RESIZE_MS);
        animator.setInterpolator(new DecelerateInterpolator(2f));
        animator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            size.width = Math.round(fromWidth + (width - fromWidth) * t);
            size.height = Math.round(fromHeight + (height - fromHeight) * t);
            island.setLayoutParams(size);
            if (t < 1f) return;
            setWindow(width, height);
            if (height != pillHeight) return;
            root.setBackground(null);
            ((Slab) island.getBackground()).setPill(true);
            moveTheme();
            if (island.getBackground() instanceof LiquidGlass glass) glass.setPicture(null, new Rect());
        });
        animator.start();
    }

    /** The window keeps one width, because moving its left edge makes the pill jump for a frame. Only the island takes touches. */
    private void setWindow(int width, int height) {
        int left = (window.width - width) / 2;
        Region touchable = new Region(left, 0, left + width, height);
        View view = root;
        // Posted because the surface control does not exist until the view is attached.
        view.post(() -> {
            AttachedSurfaceControl surface = view.getRootSurfaceControl();
            if (surface != null) surface.setTouchableRegion(touchable);
        });
        int room = height != pillHeight && root.getBackground() != null ? dp(GLOW_DP) : 0;
        if (window.height == height + room) return;
        window.height = height + room;
        windows.updateViewLayout(root, window);
    }

    private void open(PendingIntent intent) {
        if (intent == null) return;
        try {
            if (Build.VERSION.SDK_INT < 34) intent.send(); // older phones need no permission for this
            else intent.send(ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle());
        } catch (PendingIntent.CanceledException ignored) {
            // The app withdrew it, so there is nothing left to open.
        }
    }

    private static Bitmap art(MediaController player) {
        MediaMetadata data = player.getMetadata();
        if (data == null) return null;
        Bitmap art = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        return art != null ? art : data.getBitmap(MediaMetadata.METADATA_KEY_ART);
    }

    private Drawable appIcon(String packageName) {
        try {
            return getPackageManager().getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
