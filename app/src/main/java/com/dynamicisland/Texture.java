package com.dynamicisland;

/** Island themes, in the order of R.array.themes. All stay dark enough behind the content for white text. */
final class Texture {
    static final int GLASS = 1;
    static final int COUNT = 10;

    static Slab create(int texture, float radius, float dp) {
        return switch (texture) {
            case GLASS -> new LiquidGlass(radius, dp);
            case 2 -> new Slab(MESH + AURORA, radius, dp);
            case 3 -> new Slab(MESH + SUNSET, radius, dp);
            case 4 -> new Slab(NEON + GLOW, radius, dp);
            case 5 -> new Slab(NEON + PRISM, radius, dp);
            case 6 -> new Slab(SILVER + CHROME, radius, dp);
            case 7 -> new Slab(GOLD + CHROME, radius, dp);
            case 8 -> new Slab(BLACK + CHROME, radius, dp);
            case 9 -> new Slab(ROSE + CHROME, radius, dp);
            default -> new Slab(MIDNIGHT, radius, dp);
        };
    }

    /** The colour of the light a metal card throws around itself, 0 for the other themes. */
    static int glow(int texture) {
        return switch (texture) {
            case 6 -> 0xFFC4D4F5;
            case 7 -> 0xFFFFB13D;
            case 8 -> 0xFF7F93BD;
            case 9 -> 0xFFFF8F80;
            default -> 0;
        };
    }

    static boolean moves(int texture) {
        return texture > GLASS;
    }

    private static final String MIDNIGHT = """
            half4 main(float2 p) {
                float3 c = float3(0.055, 0.057, 0.066) * smoothstep(1.0, 0.0, p.y / size.y);
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.35;
                return half4(half3(c), 1.0);
            }
            """;

    /** Four soft pools of colour that drift through each other. */
    private static final String MESH = """
            float pool(float2 u, float2 at, float reach) {
                float2 d = u - at;
                return exp(-dot(d, d) / (reach * reach));
            }

            half4 mesh(float2 p, float3 a, float3 b, float3 c, float3 d) {
                float2 u = p / size;
                u += 0.07 * float2(sin(u.y * 5.0 + time * 0.7), cos(u.x * 4.0 - time * 0.6));  // melts the round shapes
                float wa = pool(u, float2(0.10 + 0.14 * sin(time * 0.50), 0.05 + 0.12 * cos(time * 0.43)), 0.50);
                float wb = pool(u, float2(0.92 + 0.10 * cos(time * 0.38), 0.12 + 0.16 * sin(time * 0.55)), 0.46);
                float wc = pool(u, float2(0.72 + 0.18 * sin(time * 0.33 + 1.0), 0.98 + 0.08 * cos(time * 0.6)), 0.48);
                float wd = pool(u, float2(0.18 + 0.16 * cos(time * 0.41 + 2.0), 0.95 + 0.10 * sin(time * 0.47)), 0.46);
                float3 col = (a * wa + b * wb + c * wc + d * wd) / (wa + wb + wc + wd + 0.02);
                col += (hash(p) - 0.5) * 0.028;                          // fine grain, so it never shows bands
                col += rimLight(depthAt(p), lightOn(outward(p))) * 0.45;
                return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String AURORA = """
            half4 main(float2 p) {
                return mesh(p, float3(0.05, 0.42, 0.46), float3(0.36, 0.14, 0.72), float3(0.09, 0.14, 0.52), float3(0.04, 0.05, 0.20));
            }
            """;

    private static final String SUNSET = """
            half4 main(float2 p) {
                return mesh(p, float3(0.80, 0.27, 0.16), float3(0.66, 0.08, 0.38), float3(0.28, 0.07, 0.42), float3(0.13, 0.03, 0.17));
            }
            """;

    /** A colour wheel of only cyan, violet and pink. A full rainbow passes through muddy greens. */
    static final String NEON = """
            float3 neon(float x) {
                float3 w = 0.5 + 0.5 * cos(6.2832 * (x - float3(0.0, 0.333, 0.667)));
                w *= w;
                return (float3(0.10, 0.70, 1.00) * w.x + float3(0.48, 0.26, 1.00) * w.y + float3(1.00, 0.28, 0.62) * w.z) / (w.x + w.y + w.z);
            }
            """;

    /** Black, lit from its own edge by a spectrum that travels around it. */
    private static final String GLOW = """
            half4 main(float2 p) {
                float depth = max(depthAt(p), 0.0);
                float2 from = (p - size * 0.5) / size;
                float turn = atan(from.y, from.x) / 6.2832 - time * 0.10;
                float3 hue = neon(turn);
                float breath = 0.72 + 0.28 * sin(6.2832 * turn * 2.0 + time * 1.3);
                float reach = min(15.0 * dp, size.y * 0.16);
                float3 c = float3(0.012, 0.012, 0.020);
                c += hue * exp(-depth / reach) * 0.55 * breath;
                c += hue * exp(-depth / (1.4 * dp)) * 0.75;
                c += (hash(p) - 0.5) * 0.016;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    // The metals: in shadow, in plain light, under the strip light, and its reflection from below.
    private static final String SILVER = metal("0.07, 0.075, 0.09", "0.41, 0.43, 0.47", "0.90, 0.94, 1.00", "0.50, 0.60, 0.80");
    private static final String GOLD = metal("0.11, 0.058, 0.015", "0.66, 0.44, 0.11", "1.00, 0.85, 0.48", "0.85, 0.42, 0.12");
    private static final String BLACK = metal("0.010, 0.010, 0.014", "0.095, 0.10, 0.115", "0.74, 0.82, 0.96", "0.26, 0.34, 0.55");
    private static final String ROSE = metal("0.11, 0.045, 0.045", "0.60, 0.33, 0.30", "1.00, 0.80, 0.74", "0.80, 0.35, 0.40");

    private static String metal(String dark, String plain, String light, String bounce) {
        return "const float3 DARK = float3(" + dark + ");\nconst float3 PLAIN = float3(" + plain
                + ");\nconst float3 LIGHT = float3(" + light + ");\nconst float3 BOUNCE = float3(" + bounce + ");\n";
    }

    /** Liquid metal: a slowly folding surface that mirrors a dark studio with one strip light. */
    private static final String CHROME = """
            float surface(float2 u) {
                for (int i = 1; i < 4; i++) {
                    float k = float(i);
                    u += 0.62 / k * sin(u.yx * (1.15 * k) + float2(time * 0.42, -time * 0.34) + float2(k * 1.7, k * 2.3));
                }
                return sin(u.x * 1.1 + u.y * 1.5);
            }

            half4 main(float2 p) {
                float2 u = p / (56.0 * dp) + float2(1.9, 0.4);
                float h = surface(u);
                float2 slope = float2(surface(u + float2(0.02, 0.0)) - h, surface(u + float2(0.0, 0.02)) - h) / 0.02;
                float3 n = normalize(float3(-slope * 0.62, 1.0));
                float up = -n.y * 0.80 - n.x * 0.42;                      // which part of the studio this point mirrors
                float depth = depthAt(p);
                float calm = mix(1.0, 0.35, smoothstep(8.0 * dp, 38.0 * dp, depth));           // dimmer behind the content
                float strip = (up - 0.50) / 0.13, below = (up + 0.62) / 0.10, bloom = (up - 0.50) / 0.36;
                float3 c = mix(DARK, PLAIN, smoothstep(-0.75, 0.55, up));
                c *= 1.0 - 0.55 * smoothstep(0.62, 0.78, up);
                c += LIGHT * (exp(-strip * strip) * 0.52 + exp(-bloom * bloom) * 0.12) * calm;
                c += BOUNCE * exp(-below * below) * 0.30;
                c += LIGHT * (rimLight(depth, lightOn(outward(p))) * 0.95 + exp(-max(depth, 0.0) / (5.0 * dp)) * 0.10);
                c += (hash(p) - 0.5) * 0.012;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    /** Dark silk with a colour that changes with the fold, like the back of a holographic card. */
    private static final String PRISM = """
            half4 main(float2 p) {
                float2 u = p / (150.0 * dp);
                float v = u.x * 1.0 + u.y * 0.75 + 0.30 * sin(u.y * 2.6 + time * 0.55) + 0.22 * sin(u.x * 2.1 - time * 0.40);
                float fold = 0.5 + 0.5 * sin(v * 5.2);
                float3 film = neon(v * 0.42 + time * 0.04);
                float3 c = float3(0.030, 0.030, 0.050) + film * (0.09 + 0.42 * fold * fold);
                c += float3(0.20, 0.21, 0.26) * pow(fold, 16.0);
                c += (hash(p) - 0.5) * 0.022;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.55;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;
}
