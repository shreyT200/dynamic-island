package com.dynamicisland;

/** Charging animations, in the order of R.array.charges: one graphic on black that fills to the battery level. */
final class Charge {
    /** Only the pill with a bolt, no animation. */
    static final int SMALL = 5;

    /** The colour of the light around the card, for all but SMALL. */
    static final int[] GLOW = {0xFF30D158, 0xFFC8D2E6, 0xFF6A5BFF, 0xFF30D158, 0xFF8A5BFF};

    /** A ring or an orb is a square at the right end. The others are as wide as they can be. */
    static boolean isSquare(int charge) {
        return charge == 3 || charge == 4;
    }

    /** The graphic keeps these distances from the edges, in pixels. */
    static Slab create(int charge, float left, float top, float right, float bottom, float radius, float dp) {
        if (charge == SMALL) return Texture.create(0, radius, dp);
        Slab slab = new Slab(COMMON + Texture.NEON + switch (charge) {
            case 1 -> DOTS;
            case 2 -> BARS;
            case 3 -> RING;
            case 4 -> ORB;
            default -> BATTERY;
        }, radius, dp);
        slab.shader.setFloatUniform("inset", left, top, right, bottom);
        setLevel(slab, 0.7f);
        return slab;
    }

    /** Dots and bars fill the whole pill, which leaves no quiet place for a bolt. */
    static boolean hasBolt(int charge) {
        return charge != 1 && charge != 2;
    }

    /** The closed island while the phone charges: the pill itself is the battery. */
    static Slab live(int charge, float radius, float dp) {
        Slab slab = new Slab(COMMON + Texture.NEON + switch (charge) {
            case 1 -> DOTS;
            case 2 -> BARS;
            case 3 -> LIVE_RING;
            case 4 -> LIVE_ORB;
            default -> LIVE_BATTERY;
        }, radius, dp);
        float side = hasBolt(charge) ? 0 : 9 * dp, end = hasBolt(charge) ? 0 : 5 * dp;
        slab.shader.setFloatUniform("inset", side, end, side, end);
        slab.setFrameTime(33);
        return slab;
    }

    static void setLevel(Slab slab, float level) {
        slab.shader.setFloatUniform("level", level);
    }

    private static final String COMMON = """
            uniform float level;
            uniform float4 inset;

            float2 middle() { return (inset.xy + size - inset.zw) * 0.5; }
            float2 extent() { return max((size - inset.zw - inset.xy) * 0.5, float2(1.0)); }

            float box(float2 p, float2 reach, float r) {
                float2 q = abs(p) - reach + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float cover(float d) { return clamp(0.5 - d, 0.0, 1.0); }

            half4 finish(float3 c, float2 p) {
                c += float3(0.020, 0.021, 0.025);
                c += (hash(p) - 0.5) * 0.010;                            // so soft light never shows bands
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.22;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    /** The outline is the gauge, with a light running along it. */
    private static final String LIVE_RING = """
            half4 main(float2 p) {
                float depth = max(depthAt(p), 0.0);
                float2 from = (p - size * 0.5) / size;
                float turn = fract(atan(from.x, -from.y) / 6.2832 + 1.0);
                float full = level > 0.99 ? 1.0 : smoothstep(level + 0.006, level - 0.006, turn);
                float behind = fract(time * 0.45 - turn);
                float run = pow(1.0 - behind, 3.0) * smoothstep(0.0, 0.08, behind);
                float3 green = mix(float3(0.12, 0.82, 0.38), float3(0.45, 1.00, 0.62), 0.5 - 0.5 * cos(6.2832 * turn));
                float line = smoothstep(3.0 * dp, 2.0 * dp, depth);
                float3 c = float3(0.13) * line * (1.0 - full);
                c += green * full * (line * (0.42 + 0.75 * run) + exp(-depth / (4.5 * dp)) * (0.10 + 0.55 * run));
                return finish(c, p);
            }
            """;

    /** The colours of the orb, flowing through the pill up to the battery level. */
    private static final String LIVE_ORB = """
            half4 main(float2 p) {
                float2 w = (p - size * 0.5) / (24.0 * dp);
                for (int i = 1; i < 4; i++) {
                    float k = float(i);
                    w += 0.42 / k * sin(w.yx * (1.5 * k) + float2(time * 1.0, -time * 0.8) + float2(k * 1.9, k * 0.7));
                }
                float3 c = mix(float3(0.12, 0.36, 1.00), float3(0.62, 0.22, 1.00), 0.5 + 0.5 * sin(w.x * 2.0));
                c = mix(c, float3(1.00, 0.36, 0.62), smoothstep(0.1, 1.0, sin(w.y * 2.2 + 0.6)));
                c = mix(c, float3(0.30, 0.86, 1.00), smoothstep(0.35, 1.0, sin((w.x - w.y) * 1.7 + 2.0)) * 0.8);
                float d = p.x - size.x * level - 3.0 * dp * sin(p.y / dp * 0.2 + time * 2.0) * step(level, 0.99);
                float inside = level > 0.99 ? 1.0 : smoothstep(4.0 * dp, -4.0 * dp, d);
                c *= 0.66 * inside;
                c += float3(0.55, 0.50, 1.00) * smoothstep(1.6 * dp, 0.4 * dp, depthAt(p)) * 0.4;
                return finish(c, p);
            }
            """;

    /** Fills from the left, with light sliding along the charge. */
    private static final String LIVE_BATTERY = """
            const float3 tint = float3(0.19, 0.82, 0.35);

            half4 main(float2 p) {
                float x = p.x / size.x;
                float edge = level + 0.014 * sin(p.y / dp * 0.30 + time * 2.6) * step(level, 0.99);
                float d = (x - edge) * size.x;
                float slide = x - (fract(time * 0.30) * 1.8 - 0.4);
                float3 fill = tint * (0.26 + 0.24 * clamp(x / max(level, 0.05), 0.0, 1.0) + 0.42 * exp(-slide * slide / 0.022));
                fill += tint * 0.45 * exp(-abs(d) / (2.5 * dp)) * step(level, 0.99);
                float3 c = mix(float3(0.03), fill, cover(d));
                c += tint * exp(-max(d, 0.0) / (6.0 * dp)) * 0.20 * (1.0 - cover(d));
                c += tint * smoothstep(1.6 * dp, 0.4 * dp, depthAt(p)) * (0.35 + 0.15 * sin(time * 2.0));
                return finish(c, p);
            }
            """;

    /** A battery that fills, with light sliding along the charge. */
    private static final String BATTERY = """
            half4 main(float2 p) {
                float2 reach = extent();
                reach.y = min(reach.y, 22.0 * dp);
                float2 q = p - middle();
                float2 nub = q - float2(reach.x - 1.5 * dp, 0.0);
                reach.x -= 2.5 * dp;
                q.x += 2.5 * dp;
                float3 c = float3(0.17) * max(cover(box(q, reach, 14.0 * dp)), cover(box(nub, float2(1.5, 6.0) * dp, 1.5 * dp)));
                float2 room = reach - 4.0 * dp;
                float wide = max(room.x * level, 10.0 * dp);
                float2 f = q + float2(room.x - wide, 0.0);
                float d = box(f, float2(wide, room.y), 10.0 * dp);
                float x = (q.x + room.x) / (2.0 * room.x);
                float3 green = mix(float3(0.10, 0.68, 0.30), float3(0.36, 0.95, 0.52), clamp(x / max(level, 0.05), 0.0, 1.0));
                float slide = x - (fract(time * 0.42) * 1.7 - 0.35);
                green += float3(0.55, 0.70, 0.55) * exp(-slide * slide / 0.010) * 0.55;
                green += 0.10 * smoothstep(0.0, -room.y, q.y);
                c = mix(c, green, cover(d));
                c += float3(0.12, 0.80, 0.34) * exp(-max(d, 0.0) / (8.0 * dp)) * 0.22 * (1.0 - cover(d));
                return finish(c, p);
            }
            """;

    /** A dot display that lights column by column, with a green leading edge. */
    private static final String DOTS = """
            half4 main(float2 p) {
                float pitch = min(7.5 * dp, extent().y * 0.4);           // five rows in the closed pill
                float scale = pitch / 7.5;
                float2 count = max(floor(2.0 * extent() / pitch), 1.0);
                float2 g = (p - middle()) / pitch + count * 0.5;
                float2 cell = floor(g);
                float3 c = float3(0.0);
                if (cell.x >= 0.0 && cell.y >= 0.0 && cell.x < count.x && cell.y < count.y) {
                    float at = level * count.x - cell.x - hash(cell.yy + 3.0) * 1.6 * step(level, 0.99);
                    float on = clamp(at, 0.0, 1.0);
                    float lead = on * smoothstep(2.6, 1.4, at) * step(level, 0.99);
                    float wave = 0.72 + 0.28 * sin(cell.x * 0.55 + cell.y * 0.25 - time * 5.0);
                    float d = length(fract(g) - 0.5) * pitch;
                    float3 lit = mix(float3(0.93, 0.95, 1.0) * wave, float3(0.20, 0.95, 0.42), lead);
                    c = mix(float3(0.13), lit, on) * cover(d - mix(1.5, 2.6, on) * scale);
                    c += lit * on * exp(-d / (2.6 * scale)) * 0.16;
                }
                return finish(c, p);
            }
            """;

    /** Upright bars that stand up one after another. */
    private static final String BARS = """
            half4 main(float2 p) {
                const float n = 14.0;
                float2 reach = extent();
                float pitch = 2.0 * reach.x / n;
                float x = (p.x - middle().x + reach.x) / pitch;
                float3 c = float3(0.0);
                for (int k = -1; k <= 1; k++) {                          // neighbours too, for their glow
                    float i = floor(x) + float(k);
                    if (i < 0.0 || i >= n) continue;
                    float on = clamp(level * n - i, 0.0, 1.0);
                    float tall = mix(0.34, 0.90 + 0.10 * sin(time * 4.2 - i * 0.55), on);
                    float half_width = pitch * 0.29;
                    float d = box(float2((x - i - 0.5) * pitch, p.y - middle().y), float2(half_width, reach.y * tall), half_width);
                    float t = i / (n - 1.0);
                    float3 hue = mix(float3(0.16, 0.74, 1.00), float3(0.56, 0.32, 1.00), smoothstep(0.0, 0.6, t));
                    hue = mix(hue, float3(1.00, 0.36, 0.66), smoothstep(0.55, 1.0, t));
                    c += mix(float3(0.14), hue, on) * cover(d);
                    c += hue * on * exp(-max(d, 0.0) / (5.0 * dp)) * 0.20 * (1.0 - cover(d));
                }
                return finish(c, p);
            }
            """;

    /** A thick ring that closes as the battery fills, around a bolt. */
    private static final String RING = """
            float side(float2 p, float2 a, float2 b) {
                float2 e = normalize(b - a);
                return dot(p - a, float2(-e.y, e.x));
            }

            float wedge(float2 p, float2 a, float2 b, float2 c) { return max(side(p, a, b), max(side(p, b, c), side(p, c, a))); }

            half4 main(float2 p) {
                float r = extent().y;
                float2 q = p - float2(size.x - inset.z - r, middle().y);
                float thick = 4.0 * dp;
                r -= thick;
                float d = abs(length(q) - r) - thick;
                float turn = fract(atan(q.x, -q.y) / 6.2832 + 1.0);
                float end = 6.2832 * level;
                float caps = min(length(q - r * float2(0.0, -1.0)), length(q - r * float2(sin(end), -cos(end)))) - thick;
                float lit = turn <= level ? d : caps;
                float3 green = mix(float3(0.10, 0.72, 0.34), float3(0.42, 0.98, 0.56), clamp(turn / max(level, 0.05), 0.0, 1.0));
                float behind = fract(time * 0.5 - turn);
                green += float3(0.45, 0.55, 0.45) * pow(1.0 - behind, 6.0) * smoothstep(0.0, 0.08, behind);
                float3 c = float3(0.13) * cover(d);
                c = mix(c, green, cover(lit));
                c += float3(0.12, 0.80, 0.34) * exp(-max(lit, 0.0) / (6.0 * dp)) * 0.26 * (1.0 - cover(lit));
                float2 b = q / dp;
                float bolt = min(wedge(b, float2(-5.0, 2.0), float2(1.0, 2.0), float2(1.0, -9.0)),
                                 wedge(b, float2(-1.0, 9.0), float2(5.0, -2.0), float2(-1.0, -2.0)));
                c = mix(c, float3(1.0), cover(bolt * dp));
                return finish(c, p);
            }
            """;

    /** A glass ball with colour turning inside it. */
    private static final String ORB = """
            half4 main(float2 p) {
                float r = extent().y;
                float2 q = p - float2(size.x - inset.z - r, middle().y);
                r *= 0.90 + 0.04 * sin(time * 2.6);
                float d = length(q) - r;
                float2 u = q / r;
                float2 w = u * (1.0 - 0.35 * sqrt(max(1.0 - dot(u, u), 0.0)));    // bulges like a ball
                for (int i = 1; i < 4; i++) {
                    float k = float(i);
                    w += 0.42 / k * sin(w.yx * (1.5 * k) + float2(time * 1.1, -time * 0.9) + float2(k * 1.9, k * 0.7));
                }
                float3 c = mix(float3(0.12, 0.36, 1.00), float3(0.62, 0.22, 1.00), 0.5 + 0.5 * sin(w.x * 2.4));
                c = mix(c, float3(1.00, 0.36, 0.62), smoothstep(0.1, 1.0, sin(w.y * 2.2 + 0.6)));
                c = mix(c, float3(0.30, 0.86, 1.00), smoothstep(0.35, 1.0, sin((w.x - w.y) * 1.9 + 2.0)) * 0.8);
                float edge = clamp(length(u), 0.0, 1.0);
                c *= 1.0 - 0.45 * edge * edge * edge;
                c += float3(0.75, 0.80, 1.00) * pow(edge, 14.0) * 0.45;
                float2 shine = u - float2(-0.34, -0.46);
                c += exp(-dot(shine, shine) / 0.050) * 0.42;
                c *= cover(d);
                c += float3(0.42, 0.30, 1.00) * exp(-max(d, 0.0) / (8.0 * dp)) * 0.42 * (1.0 - cover(d));
                return finish(c, p);
            }
            """;
}
