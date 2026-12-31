package com.dynamicisland;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** A rounded slab painted by a shader. At rest it is a still picture and costs nothing. */
class Slab extends Drawable {
    /** Shared by every material: where a point is relative to the rounded edge, and the light on that edge. */
    private static final String SHAPE = """
            uniform float2 size;
            uniform float radius;
            uniform float dp;
            uniform float time;      // seconds of movement, 0 at rest

            float2 corner(float2 p) { return abs(p - size * 0.5) - size * 0.5 + radius; }

            float depthAt(float2 p) {
                float2 q = corner(p);
                return radius - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
            }

            float2 outward(float2 p) {
                float2 q = corner(p);
                float2 side = float2(p.x < size.x * 0.5 ? -1.0 : 1.0, p.y < size.y * 0.5 ? -1.0 : 1.0);
                return (q.x > 0.0 && q.y > 0.0) ? normalize(q) * side
                        : (q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y));
            }

            float lightOn(float2 n) { return dot(n, float2(-0.55, -0.83)); }

            float rimLight(float depth, float light) {
                return smoothstep(1.5 * dp, 0.3 * dp, depth) * (0.12 + 0.75 * pow(abs(light), 3.0));
            }

            float hash(float2 p) {
                float3 q = fract(float3(p.xyx) * 0.1031);
                q += dot(q, q.yzx + 33.33);
                return fract((q.x + q.y) * q.z);
            }

            float noise(float2 p) {
                float2 i = floor(p), f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
                           mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), f.x), f.y);
            }

            float fbm(float2 p) {
                return noise(p) * 0.55 + noise(p * 2.03 + 7.1) * 0.28 + noise(p * 4.1 + 3.7) * 0.17;
            }
            """;

    final RuntimeShader shader;
    private final Paint paint = new Paint();
    final float radius;
    private boolean moving;
    private long lastFrame;
    private final Runnable nextFrame = this::invalidateSelf;
    private int frameMs; // 0 is every frame the screen shows
    private float time;

    Slab(String material, float radius, float dp) {
        shader = new RuntimeShader(SHAPE + material);
        shader.setFloatUniform("dp", dp);
        this.radius = radius;
    }

    /** Lets the material flow, or returns it to its still picture. Only an open card may move: every frame costs battery. */
    void setMoving(boolean moving) {
        this.moving = moving && ValueAnimator.areAnimatorsEnabled();
        time = 0;
        lastFrame = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    /** A small, slow picture that stays up for hours does not need every frame. */
    void setFrameTime(int millis) {
        frameMs = millis;
    }

    @Override
    public void draw(Canvas canvas) {
        if (moving) {
            long now = SystemClock.uptimeMillis();
            time += Math.min(100, now - lastFrame) / 1000f;
            lastFrame = now;
            if (frameMs == 0) {
                if (getCallback() instanceof View view) view.postInvalidateOnAnimation();
            } else {
                unscheduleSelf(nextFrame); // a redraw for another reason must not start a second timer
                scheduleSelf(nextFrame, now + frameMs);
            }
        }
        shader.setFloatUniform("time", time);
        Rect b = getBounds();
        shader.setFloatUniform("size", b.width(), b.height());
        shader.setFloatUniform("radius", Math.min(radius, b.height() / 2f));
        paint.setShader(shader); // uniforms are read when the shader is set
        canvas.drawRect(b, paint);
    }

    @Override
    public void getOutline(Outline outline) {
        Rect b = getBounds();
        outline.setRoundRect(b, Math.min(radius, b.height() / 2f));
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
