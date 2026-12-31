package com.dynamicisland;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** Music lines. They move only while playing and on screen, which is only while the card is open. */
public class LinesView extends View {
    private static final int LINES = 36;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean playing;

    public LinesView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void setColor(int color) {
        paint.setColor(color);
    }

    void setPlaying(boolean playing) {
        this.playing = playing;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float step = getWidth() / (float) LINES, middle = getHeight() / 2f;
        double time = playing ? SystemClock.uptimeMillis() / 180.0 : 0;
        paint.setStrokeWidth(step * 0.45f);
        for (int i = 0; i < LINES; i++) {
            double wave = Math.abs(Math.sin(time + i * 0.9) * Math.sin(time * 0.6 + i * 0.35));
            float half = middle * (playing ? 0.12f + 0.68f * (float) wave : 0.12f);
            float x = step * (i + 0.5f);
            canvas.drawLine(x, middle - half, x, middle + half, paint);
        }
        if (playing && isShown() && ValueAnimator.areAnimatorsEnabled()) postInvalidateOnAnimation();
    }
}
