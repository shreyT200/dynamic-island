package com.dynamicisland;

/** Island themes, in the order of R.array.themes. All stay dark enough behind the content for white text. */
final class Texture {
    static final int GLASS = 1;
    /** What a new user sees. The lite edition cannot see the screen, so it has no glass. */
    static final int FIRST = Host.LITE ? 2 : GLASS;
    static final int COUNT = 13;

    static Slab create(int texture, float radius, float dp) {
        Slab slab = switch (texture) {
            case GLASS -> new LiquidGlass(radius, dp);
            case 2 -> new Slab(AURORA, radius, dp);
            case 3 -> new Slab(OCEAN, radius, dp);
            case 4 -> new Slab(STARS + PULSAR, radius, dp);
            case 5 -> new Slab(NEON + PRISM, radius, dp);
            case 6 -> new Slab(SILVER + CHROME, radius, dp);
            case 7 -> new Slab(GOLD + CHROME, radius, dp);
            case 8 -> new Slab(BLACK + CHROME, radius, dp);
            case 9 -> new Slab(ROSE + CHROME, radius, dp);
            case 10 -> new Slab(LAVA, radius, dp);
            case 11 -> new Slab(STARS + GALAXY, radius, dp);
            case 12 -> new Slab(NEON + PIXEL, radius, dp);
            default -> new Slab(MIDNIGHT, radius, dp);
        };
        if (texture == 4 || texture == 11) slab.setFrameTime(33); // the two that take the most drawing
        return slab;
    }

    /** The colour of the light an open card throws around itself, 0 for none. */
    static int glow(int texture) {
        return switch (texture) {
            case 2 -> 0xFF2FD6A0;
            case 3 -> 0xFF22C3E6;
            case 4 -> 0xFF6FA0FF;
            case 6 -> 0xFFC4D4F5;
            case 7 -> 0xFFFFB13D;
            case 8 -> 0xFF7F93BD;
            case 9 -> 0xFFFF8F80;
            case 10 -> 0xFFFF5A36;
            case 11 -> 0xFF8A5BFF;
            case 12 -> 0xFF6A5BFF;
            default -> 0;
        };
    }

    /** Near-black, with a band of soft light that passes over it now and then. */
    private static final String MIDNIGHT = """
            half4 main(float2 p) {
                float3 c = float3(0.055, 0.057, 0.066) * smoothstep(1.0, 0.0, p.y / size.y);
                float band = (p.x + p.y * 0.6) / size.x - (fract(time * 0.17) * 2.6 - 0.6);
                float glint = exp(-band * band / 0.030);
                c += float3(0.52, 0.60, 0.80) * glint * 0.19;
                c += rimLight(depthAt(p), lightOn(outward(p))) * (0.35 + 0.9 * glint);
                c += (hash(p) - 0.5) * 0.008;
                return half4(half3(c), 1.0);
            }
            """;

    /** Northern lights: curtains of light that sway over a night sky. */
    private static final String AURORA = """
            float3 curtain(float2 p, float n) {
                float x = p.x / (120.0 * dp) + n * 3.7;
                float t = time * (0.55 + 0.12 * n);
                float foot = size.y * (0.84 - 0.17 * n)
                        + min(size.y * 0.16, 16.0 * dp) * (sin(x * 2.3 + t) + 0.5 * sin(x * 5.1 - t * 1.4));
                float up = (foot - p.y) / size.y;                         // height above the lower edge of the curtain
                float sway = x + 0.10 * sin(up * 4.0 + t);
                float folds = 0.35 + 0.65 * noise(float2(sway * 9.0 + t * 0.9, n)) + 0.35 * noise(float2(sway * 34.0 - t * 1.5, n + 5.0));
                float body = smoothstep(-0.07, 0.03, up) * exp(-max(up, 0.0) * 2.6);
                float patch = smoothstep(0.22, 0.70, noise(float2(x * 1.1 - t * 0.5, n + 9.0)));
                float3 tint = mix(float3(0.10, 0.95, 0.62), float3(0.48, 0.22, 0.98), smoothstep(0.05, 0.55, up + 0.10 * n));
                return tint * body * folds * (0.25 + 0.75 * patch);
            }

            half4 main(float2 p) {
                float3 c = mix(float3(0.012, 0.020, 0.065), float3(0.015, 0.060, 0.090), p.y / size.y);
                float2 g = p / (15.0 * dp);
                float2 id = floor(g);
                float h = hash(id);
                float d = length(fract(g) - 0.2 - 0.6 * float2(h, hash(id + 7.0))) * 15.0;
                c += exp(-d * d / 0.35) * step(0.5, h) * (0.40 + 0.30 * sin(time * 2.0 + h * 40.0));
                c += curtain(p, 0.0) * 0.62 + curtain(p, 1.0) * 0.46 + curtain(p, 2.0) * 0.30;
                c += (hash(p) - 0.5) * 0.016;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.45;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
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

    /** Warm blobs that rise, sink and melt into each other. */
    private static final String LAVA = """
            half4 main(float2 p) {
                float tall = min(size.y, 130.0 * dp);
                float heat = 0.0;
                for (int i = 0; i < 9; i++) {
                    float n = float(i);
                    float h = hash(float2(n, 2.0));
                    float2 at = float2(size.x * ((n + 0.5) / 9.0 + 0.05 * sin(time * 0.5 + n * 2.0)),
                                       size.y * (0.5 + 0.56 * sin(time * (0.35 + 0.35 * h) + h * 6.2832 + n)));
                    float r = tall * (0.15 + 0.13 * hash(float2(n, 5.0)));
                    float2 d = p - at;
                    heat += r * r / (dot(d, d) + 1.0);
                }
                float blob = smoothstep(0.86, 1.06, heat);
                float core = smoothstep(1.0, 3.2, heat);
                float3 c = mix(float3(0.075, 0.018, 0.050), float3(0.16, 0.030, 0.060), smoothstep(0.2, 0.9, heat));
                float3 wax = mix(float3(0.72, 0.09, 0.30), float3(0.92, 0.30, 0.08), p.y / size.y);
                c = mix(c, wax * (0.72 + 0.22 * core), blob);
                c += float3(1.0, 0.62, 0.30) * smoothstep(0.86, 1.0, heat) * smoothstep(1.28, 1.0, heat) * 0.20;
                c += (hash(p) - 0.5) * 0.016;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.45;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    /** Twinkling stars, one per cell. As in a real sky most are faint, and they run from amber to blue. */
    private static final String STARS = """
            float3 stars(float2 p, float cell, float seed) {
                float2 g = p / cell;
                float2 id = floor(g);
                float h = hash(id + seed), warm = hash(id + seed + 31.0);
                float2 at = 0.15 + 0.7 * float2(hash(id + seed + 11.0), hash(id + seed + 23.0));
                float2 side = min(fract(g), 1.0 - fract(g));
                float d = length(fract(g) - at) * cell / dp;
                float bright = 0.10 + 0.90 * h * h * h * h * h;
                bright *= 0.75 + 0.25 * sin(time * (2.0 + 5.0 * warm) + h * 40.0);
                float3 tint = mix(float3(1.00, 0.74, 0.52), float3(0.66, 0.80, 1.00), smoothstep(0.15, 0.75, warm));
                return tint * bright * smoothstep(0.0, 0.12, min(side.x, side.y)) * (exp(-d * d / 0.22) + 0.22 * h * h * exp(-d / 1.3));
            }

            float3 film(float3 c) { return 1.0 - exp(-c); }                // bright light rolls off to white, as on film
            """;

    /**
     * A black hole in front of the Milky Way. Each ray of light is followed as gravity bends it, which is what lifts the
     * far side of the disk over the top of the hole.
     */
    private static final String GALAXY = """
            float gas(float2 at, float r, float age) {                     // the inside of the disk turns faster
                float a = time * 0.6 + age * 1.7 / (r * sqrt(r));
                float2 q = float2(at.x * cos(a) - at.y * sin(a), at.x * sin(a) + at.y * cos(a));
                return fbm(q * 1.15 + 20.0);
            }

            float4 disk(float2 at, float3 ray) {
                float r = length(at);
                float body = smoothstep(2.5, 3.3, r) * smoothstep(8.6, 4.6, r);
                if (body <= 0.0) return float4(0.0);
                // Two copies that fade into each other, so the gas never winds up into thin threads.
                float f = fract(time / 7.0), g = fract(time / 7.0 + 0.5);
                float clouds = mix(gas(at, r, f * 7.0 + 2.0), gas(at + 9.0, r, g * 7.0 + 2.0), abs(2.0 * f - 1.0));
                float lanes = noise(float2(r * 2.6, 4.0)) * 0.6 + noise(float2(r * 5.0, 8.0)) * 0.4;
                float dense = body * smoothstep(0.18, 0.78, clouds * 0.72 + lanes * 0.36);
                float speed = 0.62 * sqrt(3.0 / r);
                float towards = 1.0 / (1.0 + speed * dot(float2(-at.y, at.x) / r, ray.xz));
                float heat = 3.0 / r * towards;
                float3 tint = mix(float3(0.95, 0.24, 0.05), float3(1.00, 0.62, 0.30), smoothstep(0.30, 0.80, heat));
                tint = mix(tint, float3(1.00, 0.93, 0.84), smoothstep(0.75, 1.50, heat));
                return float4(tint * dense * heat * towards * towards * 1.9, clamp(dense * 1.15, 0.0, 0.94));
            }

            half4 main(float2 p) {
                float unit = min(size.y * 0.060, 7.6 * dp);                // the radius of the event horizon
                float2 b = (p - size * float2(0.70, 0.47)) / unit;
                b = float2(b.x * 0.951 + b.y * 0.309, b.x * 0.309 - b.y * 0.951);
                float miss = length(b);

                float2 bend = -b * 2.0 / max(miss * miss, 1.0);
                float3 fire = float3(0.0);
                float clear = 1.0;                                         // how much of the sky behind still shows
                if (miss < 11.0) {
                    float3 ahead = float3(0.0, -0.139, 0.990), up = float3(0.0, 0.990, 0.139);
                    float3 at = float3(b.x, 0.0, 0.0) + up * b.y - ahead * 13.0;
                    float3 ray = ahead;
                    bool lost = true;
                    int passes = 0;                                        // the third image of the disk is thinner than a pixel
                    for (int i = 0; i < 48; i++) {
                        float r = length(at);
                        if (r < 1.02) break;
                        if (r > 13.5 && dot(at, ray) > 0.0) { lost = false; break; }
                        float far = clamp(r * 0.15, 0.06, 1.8);
                        ray -= 1.5 * miss * miss * at / (r * r * r * r * r) * far;
                        float3 to = at + ray * far;
                        if (at.y * to.y < 0.0 && passes < 2) {
                            passes++;
                            float4 lit = disk(mix(at, to, at.y / (at.y - to.y)).xz, ray);
                            if (passes == 2) lit *= smoothstep(2.62, 2.90, miss);      // too thin to draw here
                            fire += lit.rgb * clear;
                            clear *= 1.0 - lit.a;
                        }
                        at = to;
                    }
                    if (lost) clear = 0.0;
                    bend = mix(bend, float2(ray.x, dot(ray, up)), smoothstep(11.0, 8.0, miss));
                }

                float2 sky = (b + bend * 7.0) * unit;
                float2 u = sky / (80.0 * dp) + float2(time * 0.025, 3.0);
                float2 warp = float2(fbm(u * 1.5 + time * 0.02), fbm(u * 1.5 + 6.0));
                float band = (sky.y / dp + 34.0 + 30.0 * (warp.x - 0.5)) / 46.0;
                band = exp(-band * band);
                float mist = fbm(u * 2.2 + warp * 1.6);
                float dust = smoothstep(0.42, 0.72, fbm(u * 3.0 + warp * 2.2 + 11.0));
                float3 c = float3(0.006, 0.008, 0.018);
                c += mix(float3(0.10, 0.13, 0.30), float3(0.62, 0.44, 0.40), band * mist) * (0.10 + band) * mist * (1.0 - 0.80 * dust * band) * 0.62;
                c += float3(0.55, 0.13, 0.30) * smoothstep(0.58, 0.80, mist) * band * 0.45;
                float2 drift = float2(time * 1.6, 0.0) * dp;
                c += stars(sky + drift, 5.0 * dp, 1.0) * (0.35 + 1.1 * band);
                c += stars(sky + drift * 1.5, 10.0 * dp, 3.0) * 0.95;
                c += stars(sky + drift * 2.2, 27.0 * dp, 7.0) * 1.9;

                c = c * clear + fire;
                c += float3(1.00, 0.50, 0.22) * exp(-abs(miss - 3.6) / 1.5) * 0.06 * smoothstep(2.3, 3.0, miss);      // glare
                c = film(c * 1.25);
                c += (hash(p) - 0.5) * 0.012;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.40;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    /**
     * What a dying star leaves: a tiny core that spins, two beams from its magnetic poles, a wind that ripples outwards
     * and the torn gas of the explosion. After pictures of the Crab Nebula.
     */
    private static final String PULSAR = """
            float ridge(float2 u) { float n = 1.0 - abs(2.0 * fbm(u) - 1.0); return n * n; }

            half4 main(float2 p) {
                float reach = min(size.y / dp, 125.0);
                float2 d = (p - size * float2(0.70, 0.48)) / dp;
                float r = length(d);
                float2 e = float2(d.x * 0.87 + d.y * 0.50, d.y * 0.87 - d.x * 0.50);      // the nebula lies along its equator

                float3 c = float3(0.005, 0.007, 0.016);
                float2 drift = float2(time * 1.2, 0.0) * dp;
                float3 field = stars(p + drift, 6.0 * dp, 5.0) * 0.55 + stars(p + drift * 1.4, 11.0 * dp, 9.0) + stars(p + drift * 2.0, 29.0 * dp, 2.0) * 1.8;

                float2 u = e / reach * 2.6;
                float2 warp = float2(fbm(u * 1.3 + time * 0.05), fbm(u * 1.3 + 7.0 - time * 0.04)) - 0.5;
                float far = length(e * float2(0.74, 1.0)) / reach + warp.x * 0.42;
                float cloud = fbm(u * 1.8 + warp * 2.0 + 3.0);
                float inside = smoothstep(0.78, 0.10, far);
                float edge = smoothstep(0.12, 0.42, far) * smoothstep(0.92, 0.50, far);
                float threads = pow(ridge(u * 1.7 + warp * 1.3), 3.0) * (0.3 + cloud) + 0.45 * pow(ridge(u * 4.2 + warp * 1.8 + 5.0), 4.0) * cloud;
                float3 gasTint = mix(float3(1.00, 0.36, 0.13), float3(0.85, 0.16, 0.20), smoothstep(0.35, 0.80, far + warp.y * 0.5));
                gasTint = mix(gasTint, float3(0.25, 0.75, 0.62), smoothstep(0.05, 0.28, warp.y) * 0.75);
                c += field * (1.0 - 0.6 * inside);
                c += float3(0.16, 0.30, 0.58) * inside * (0.22 + 0.85 * cloud * cloud);
                c += gasTint * edge * (threads * 0.62 + cloud * cloud * 0.55);

                // The wind: rings in the plane of the equator, seen from the side.
                float2 plane = float2(e.x, e.y / 0.36);
                float rp = length(plane);
                float wave = 0.5 + 0.5 * sin(rp * 0.75 - time * 4.0 + 2.0 * noise(plane * 0.10));
                float wind = smoothstep(3.0, 9.0, rp) * exp(-rp / (reach * 0.17));
                c += float3(0.38, 0.58, 1.00) * wind * (0.25 + 0.75 * wave * wave) * (0.9 - 0.35 * e.x / max(rp, 1.0));

                // The magnetic pole circles the axis of spin, so the beams swing towards us and away again.
                float turn = time * 1.9;
                float3 pole = float3(0.62 * cos(turn), -0.78, 0.62 * sin(turn));
                float seen = length(pole.xy);
                float2 aim = pole.xy / seen;
                float along = dot(e, aim), across = e.x * aim.y - e.y * aim.x;
                float facing = along > 0.0 ? pole.z : -pole.z;
                float a = abs(along);
                float wide = 0.55 + a * 0.065;
                float jet = exp(-across * across / (wide * wide)) + 0.30 * exp(-abs(across) / (wide * 2.2));
                jet *= (0.72 + 0.56 * noise(float2(a * 0.16 - time * 7.0, across / wide * 0.8 + 3.0))) * exp(-a / (reach * 0.42 * seen)) / (1.0 + a * 0.012);
                c += float3(0.50, 0.70, 1.00) * jet * (1.0 + 0.55 * facing) * 1.25;

                // Faint lines of the magnetic field, which turn with the poles.
                float line = r * r * r / max(across * across, 0.4);
                float loops = abs(fract(log(line) * 1.5) - 0.5);
                c += float3(0.35, 0.55, 1.00) * smoothstep(0.10, 0.0, loops) * exp(-r / (reach * 0.10)) * smoothstep(2.0, 5.0, r) * 0.30;

                float flash = 0.80 + 0.45 * pow(abs(pole.z) / 0.62, 6.0);   // brightest when a beam sweeps past us
                float core = reach * 0.017;
                c += float3(0.94, 0.97, 1.00) * exp(-r * r / (core * core)) * 4.0;
                c += float3(0.50, 0.68, 1.00) * (exp(-r / (core * 1.9)) * 1.5 + exp(-r / (reach * 0.11)) * 0.32) * flash;
                c = film(c * 1.2);
                c += (hash(p) - 0.5) * 0.012;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.40;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    /** Sunlight on the sea floor: bright lines that stretch and cross. */
    private static final String OCEAN = """
            float ripple(float2 u, float t) {
                for (int i = 1; i < 4; i++) {
                    float k = float(i);
                    u += 0.55 / k * sin(u.yx * (1.7 * k) + float2(t, -t * 0.8) + float2(k * 2.1, k * 1.3));
                }
                return 1.0 - abs(sin(u.x * 1.5 + u.y * 1.1));
            }

            half4 main(float2 p) {
                float2 u = p / (40.0 * dp);
                float down = p.y / size.y;
                float3 c = mix(float3(0.02, 0.34, 0.50), float3(0.010, 0.060, 0.20), down);
                float light = pow(ripple(u, time * 0.75), 7.0) + 0.6 * pow(ripple(u * 1.35 + 5.0, -time * 0.6), 9.0);
                c += float3(0.30, 0.85, 0.88) * light * mix(0.42, 0.14, down);
                c += float3(0.10, 0.35, 0.42) * smoothstep(0.35, 0.0, down) * 0.45;
                c += (hash(p) - 0.5) * 0.014;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.50;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    /** Waves drawn with nothing but small squares, like an old game screen. */
    private static final String PIXEL = """
            float order2(float2 a) { a = floor(a); return fract(a.x / 2.0 + a.y * a.y * 0.75); }
            float order4(float2 a) { return order2(0.5 * a) * 0.25 + order2(a); }

            half4 main(float2 p) {
                float2 cell = floor(p / (3.2 * dp));
                float2 u = cell * 3.2 / 60.0;
                float wave = 0.5 + 0.28 * sin(u.x * 1.9 + time * 0.9 + 1.2 * sin(u.y * 1.7 + time * 0.5)) + 0.24 * sin(u.y * 3.1 - u.x * 1.1 - time * 0.7);
                float on = step(order4(cell) + 0.06, wave * 0.92);
                float2 in_cell = abs(fract(p / (3.2 * dp)) - 0.5);
                on *= step(max(in_cell.x, in_cell.y), 0.44);
                float3 c = float3(0.020, 0.018, 0.045) + neon(u.x * 0.16 + u.y * 0.10 + time * 0.03) * on * (0.14 + 0.44 * wave);
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.45;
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
                    u += 0.62 / k * sin(u.yx * (1.15 * k) + float2(time * 0.62, -time * 0.50) + float2(k * 1.7, k * 2.3));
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
                float v = u.x * 1.0 + u.y * 0.75 + 0.30 * sin(u.y * 2.6 + time * 0.95) + 0.22 * sin(u.x * 2.1 - time * 0.75);
                float fold = 0.5 + 0.5 * sin(v * 5.2);
                float3 film = neon(v * 0.42 + time * 0.07);
                float3 c = float3(0.030, 0.030, 0.050) + film * (0.09 + 0.42 * fold * fold);
                c += float3(0.20, 0.21, 0.26) * pow(fold, 16.0);
                c += (hash(p) - 0.5) * 0.022;
                c += rimLight(depthAt(p), lightOn(outward(p))) * 0.55;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;
}
