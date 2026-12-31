package com.dynamicisland;

import android.animation.ValueAnimator;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** Light that an open card throws on the screen around it. It grows and fades with the island's height. */
final class Halo extends Drawable {
    private final View island;
    private final float dp;
    private final Paint wide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint close = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final long start = SystemClock.uptimeMillis();

    Halo(View island, int color, float dp) {
        this.island = island;
        this.dp = dp;
        wide.setColor(color);
        wide.setMaskFilter(new BlurMaskFilter(20 * dp, BlurMaskFilter.Blur.NORMAL));
        close.setColor(color);
        close.setMaskFilter(new BlurMaskFilter(7 * dp, BlurMaskFilter.Blur.NORMAL));
    }

    @Override
    public void draw(Canvas canvas) {
        double seconds = (SystemClock.uptimeMillis() - start) / 1000.0;
        float breath = ValueAnimator.areAnimatorsEnabled() ? 0.8f + 0.2f * (float) Math.sin(seconds * 3.8) : 1;
        float open = Math.max(0, Math.min(1, (island.getHeight() / dp - 40) / 50));
        float light = 255 * breath * open;
        wide.setAlpha(Math.round(light * 0.50f));
        close.setAlpha(Math.round(light * 0.35f));
        for (Paint paint : new Paint[]{wide, close}) {
            canvas.drawRoundRect(island.getLeft(), island.getTop(), island.getRight(), island.getBottom(), 28 * dp, 28 * dp, paint);
        }
        invalidateSelf(); // it is taken off the window when the card has closed
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter filter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
