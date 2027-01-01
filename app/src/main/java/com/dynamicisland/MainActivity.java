package com.dynamicisland;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

public class MainActivity extends Activity {

    // In the order IslandService.row() counts.
    private static final int[] ROWS = {R.id.row_recent, R.id.row_mine, R.id.row_tools};

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        Switch on = findViewById(R.id.on);
        on.setChecked(IslandService.isOn(this));
        on.setOnCheckedChangeListener((view, checked) -> IslandService.setOn(this, checked));
        showThemes();
        showCharges();
        RadioGroup row = findViewById(R.id.row);
        row.check(ROWS[IslandService.row(this)]);
        showChooseApps();
        row.setOnCheckedChangeListener((group, id) -> {
            for (int i = 0; i < ROWS.length; i++) if (ROWS[i] == id) IslandService.setRow(this, i);
            showChooseApps();
            if (id == R.id.row_mine && IslandService.myApps(this).isEmpty()) chooseApps();
        });
        findViewById(R.id.choose_apps).setOnClickListener(v -> chooseApps());
        findViewById(R.id.share).setOnClickListener(v -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType(ShareApk.TYPE).putExtra(Intent.EXTRA_STREAM, ShareApk.file(this))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), getString(R.string.share))));
        findViewById(R.id.allow_recents).setOnClickListener(
                v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        findViewById(R.id.allow_overlay).setOnClickListener(
                v -> startActivity(Host.allow(this)));
        if (Host.LITE) findViewById(R.id.allow_notifications).setVisibility(View.GONE);
        findViewById(R.id.allow_notifications).setOnClickListener(
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener().flattenToString())));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Host.wake(this);
        label(R.id.allow_overlay, R.string.allow_overlay, Host.isAllowed(this));
        label(R.id.allow_notifications, R.string.allow_notifications,
                getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(listener()));
        label(R.id.allow_recents, R.string.allow_recents, IslandService.canSeeRecents(this));
    }

    private void showChooseApps() {
        boolean mine = IslandService.row(this) == IslandService.MY_APPS;
        findViewById(R.id.choose_apps).setVisibility(mine ? View.VISIBLE : View.GONE);
    }

    private void showThemes() {
        LinearLayout row = findViewById(R.id.themes);
        showSwatches(row, R.array.themes, theme -> {
            Slab slab = Texture.create(theme, dp(22), dp(1));
            if (slab instanceof LiquidGlass glass) glass.setPicture(sample(), new Rect());
            return slab;
        }, theme -> {
            IslandService.setTexture(this, theme);
            select(row, theme);
        });
        if (Host.LITE) row.getChildAt(Texture.GLASS).setVisibility(View.GONE);
        int theme = IslandService.texture(this);
        select(row, theme);
    }

    private void showCharges() {
        LinearLayout row = findViewById(R.id.charges);
        showSwatches(row, R.array.charges, charge -> {
            int side = dp(Charge.isSquare(charge) ? 38 : 16), end = dp(Charge.isSquare(charge) ? 14 : 20);
            return Charge.create(charge, side, end, side, end, dp(22), dp(1));
        }, charge -> {
            IslandService.setCharge(this, charge);
            select(row, charge);
        });
        View small = row.getChildAt(Charge.SMALL).findViewById(R.id.swatch);
        small.setForeground(getDrawable(R.drawable.ic_bolt));
        small.setForegroundGravity(Gravity.CENTER);
        int charge = IslandService.charge(this);
        select(row, charge);
    }

    private void showSwatches(LinearLayout row, int namesId, IntFunction<Slab> picture, IntConsumer choose) {
        String[] names = getResources().getStringArray(namesId);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            View item = getLayoutInflater().inflate(R.layout.theme, row, false);
            Slab slab = picture.apply(i);
            slab.setFrameTime(33); // many move at once
            slab.setMoving(true);
            item.findViewById(R.id.swatch).setBackground(slab);
            ((TextView) item.findViewById(R.id.name)).setText(names[i]);
            item.setOnClickListener(v -> choose.accept(index));
            row.addView(item);
        }
    }

    /** The chosen one is ringed. */
    private static void select(LinearLayout row, int chosen) {
        for (int i = 0; i < row.getChildCount(); i++) {
            row.getChildAt(i).setSelected(i == chosen);
        }
    }

    /** Something colourful for the glass sample to bend. */
    private static Bitmap sample() {
        Bitmap picture = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        Paint paint = new Paint();
        paint.setShader(new LinearGradient(0, 0, 12, 12,
                new int[]{0xFF3D7BFF, 0xFF8A5BFF, 0xFFFF6FA3, 0xFFFFB45E}, null, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        return picture;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private record App(String packageName, String label) {}

    private void chooseApps() {
        new Thread(() -> { // reading every app's name takes a moment
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            Map<String, App> found = new HashMap<>(); // one entry for apps with several icons
            for (ResolveInfo info : getPackageManager().queryIntentActivities(launcher, 0)) {
                String name = info.activityInfo.packageName;
                if (!name.equals(getPackageName())) {
                    found.put(name, new App(name, info.activityInfo.applicationInfo.loadLabel(getPackageManager()).toString()));
                }
            }
            List<App> apps = new ArrayList<>(found.values());
            apps.sort(Comparator.comparing(App::label, String.CASE_INSENSITIVE_ORDER));
            runOnUiThread(() -> showChooser(apps));
        }).start();
    }

    private void showChooser(List<App> apps) {
        if (isFinishing() || isDestroyed()) return;
        List<String> mine = IslandService.myApps(this);
        String[] labels = new String[apps.size()];
        boolean[] ticked = new boolean[apps.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = apps.get(i).label;
            ticked[i] = mine.contains(apps.get(i).packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_apps)
                .setMultiChoiceItems(labels, ticked, (dialog, index, on) -> ticked[index] = on)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> {
                    List<String> chosen = new ArrayList<>();
                    for (int i = 0; i < ticked.length; i++) if (ticked[i]) chosen.add(apps.get(i).packageName);
                    IslandService.setMyApps(this, chosen);
                })
                .show();
    }

    private ComponentName listener() {
        return new ComponentName(this, MediaAndAlerts.class);
    }

    private void label(int row, int text, boolean allowed) {
        TextView view = findViewById(row);
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, allowed ? R.drawable.ic_allowed : R.drawable.ic_needed, 0);
        view.setContentDescription(getString(allowed ? R.string.allowed : R.string.not_allowed, getString(text)));
    }
}
