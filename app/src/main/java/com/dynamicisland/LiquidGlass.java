package com.dynamicisland;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

/** A thick glass slab: its rounded edge bends, splits and mirrors the picture of the screen behind it. */
class LiquidGlass extends Slab {
    private static final int SHRINK = 16;
    private static final String LENS = """
            uniform shader screen;
            uniform float2 origin;   // of this view on the screen
            uniform float4 pill;     // where the island itself is in the picture
            uniform float open;      // 0 for the pill, 1 for the big card
            uniform float live;      // 1 when there is a picture
            uniform float solid;     // how dark the pill is
            uniform float bright;    // 1 for light glass under dark text

            float3 look(float2 p) {
                float2 s = p + origin;
                // Paint the island out of its own picture by mirroring what is just below it.
                if (s.x > pill.x && s.x < pill.z && s.y < pill.w) s.y = 2.0 * pill.w - s.y;
                return screen.eval(s).rgb;
            }

            // The picture is already tiny; a 3x3 gaussian over it hides its pixels. Steps over 1 would show a grid.
            float3 frosted(float2 p, float step) {
                float2 x = float2(step, 0.0), y = float2(0.0, step);
                return (look(p) * 4.0
                        + (look(p + x) + look(p - x) + look(p + y) + look(p - y)) * 2.0
                        + look(p + x + y) + look(p + x - y) + look(p - x + y) + look(p - x - y)) / 16.0;
            }

            half4 main(float2 p) {
                float2 n = outward(p);
                float depth = depthAt(p);
                float bezel = min(22.0 * dp, radius);
                float t = clamp(1.0 - depth / bezel, 0.0, 1.0);
                float curve = 1.0 - sqrt(max(0.0, 1.0 - t * t));

                float sway = 0.9 * sin(time * 0.8);                     // the light wanders around the rim
                float light = lightOn(float2(n.x * cos(sway) - n.y * sin(sway), n.x * sin(sway) + n.y * cos(sway)));
                float shine = rimLight(depth, light) + t * t * 0.10 * max(light, 0.0);

                // Without a picture: clear when small, darker as a card so text stays readable.
                float shade = mix(solid, 0.90, open);
                float3 plain = float3(0.0);
                float alpha = shade;

                float bent = live * open;
                if (bent > 0.0) {
                    float2 zoomed = size * 0.5 + (p - size * 0.5) / 1.08;
                    zoomed += 4.0 * dp * min(time, 1.0) * float2(sin(p.y / (24.0 * dp) + time * 1.7), cos(p.x / (30.0 * dp) + time * 1.4)); // it is liquid
                    float frost = SHRINK * mix(1.0, 0.5, t); // the middle is milky, the edge clear
                    float push = curve * 46.0 * dp;
                    float3 c = float3(frosted(zoomed - n * push * 0.84, frost).r,
                                      frosted(zoomed - n * push, frost).g,
                                      frosted(zoomed - n * push * 1.16, frost).b);
                    float grey = dot(c, float3(0.21, 0.72, 0.07));
                    c = mix(float3(grey), c, 1.4);               // glass deepens colour
                    float3 dark = c * (1.0 - mix(0.15, 0.55, clamp(grey, 0.0, 1.0)));
                    float3 pale = mix(c, float3(1.0), 0.45) - curve * 0.10;
                    c = mix(dark, pale, bright);
                    plain = c * bent;
                    alpha = mix(shade, 1.0, bent);
                }
                float3 rgb = clamp(plain + shine, 0.0, 1.0);
                float a = clamp(max(alpha, shine), 0.0, 1.0);
                return half4(half3(min(rgb, float3(a))), half(a));
            }
            """.replace("SHRINK", SHRINK + ".0");

    private final int[] origin = new int[2];

    LiquidGlass(float radius, float dp) {
        super(LENS, radius, dp);
        setFilled(false);
        setPicture(null, new Rect());
    }

    /** An empty pill is clear glass. One with content is nearly solid, so status icons do not show through it. */
    void setFilled(boolean filled) {
        shader.setFloatUniform("solid", filled ? 0.92f : 0.08f);
        invalidateSelf();
    }

    /** A small, soft copy is all that frosted glass can show. */
    static Bitmap shrink(Bitmap screen) {
        Bitmap small = screen.copy(Bitmap.Config.ARGB_8888, false);
        for (int by = 1; by < SHRINK; by *= 2) { // halving averages every pixel, one big step would skip most
            small = Bitmap.createScaledBitmap(small, Math.max(1, small.getWidth() / 2), Math.max(1, small.getHeight() / 2), true);
        }
        return small;
    }

    /** Whether the part under the card, the top third, is light. */
    static boolean isBright(Bitmap small) {
        float sum = 0;
        int rows = Math.max(1, small.getHeight() / 3);
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < small.getWidth(); x++) sum += Color.luminance(small.getPixel(x, y));
        }
        return sum / (rows * small.getWidth()) > 0.35f;
    }

    /** The shrunken screen as it was before the island grew, or null to let it go. */
    void setPicture(Bitmap screen, Rect pill) {
        shader.setFloatUniform("live", screen == null ? 0 : 1);
        shader.setFloatUniform("bright", screen != null && isBright(screen) ? 1 : 0);
        shader.setFloatUniform("pill", pill.left, pill.top, pill.right, pill.bottom);
        if (screen == null) {
            shader.setInputShader("screen", new LinearGradient(0, 0, 1, 1, Color.BLACK, Color.BLACK, Shader.TileMode.CLAMP));
        } else {
            BitmapShader picture = new BitmapShader(screen, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
            picture.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            Matrix toScreen = new Matrix();
            toScreen.setScale(SHRINK, SHRINK);
            picture.setLocalMatrix(toScreen);
            shader.setInputShader("screen", picture);
        }
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        if (getCallback() instanceof View view) view.getLocationOnScreen(origin);
        shader.setFloatUniform("origin", origin[0], origin[1]);
        // 0 at pill height, 1 from three corner radii up.
        shader.setFloatUniform("open", Math.max(0, Math.min(1, (getBounds().height() - 2 * radius) / radius)));
        super.draw(canvas);
    }
}
