package de.farmatlas.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Kleiner Software-3D-Renderer: zeichnet ein Schematic als drehbares Würfelmodell in ein Pixelbild.
 * Das Bild wird danach als Farb-Streifen (Runs) mit g.fill() in die GUI gemalt – ganz ohne Texturen.
 */
public final class Preview3D {
    public final int w, h;
    public final int[] px;
    /** Streifen: je 4 ints = x, y, länge, farbe */
    public int[] runs = new int[0];
    public int runCount;

    public Preview3D(int w, int h) { this.w = w; this.h = h; this.px = new int[w * h]; }

    private static final class Face { float[] sx = new float[4], sy = new float[4]; float depth; int color; }

    private static final int[][] DIRS = {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
    // Ecken pro Seite (Einheitswürfel 0..1)
    private static final float[][][] CORNERS = {
        {{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}},
        {{0, 0, 0}, {0, 0, 1}, {1, 0, 1}, {1, 0, 0}},
        {{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {1, 1, 0}},
        {{0, 0, 0}, {0, 1, 0}, {0, 1, 1}, {0, 0, 1}},
        {{0, 0, 1}, {0, 1, 1}, {1, 1, 1}, {1, 0, 1}},
        {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}},
    };

    /** yaw/pitch in Grad, zoom 1 = passt genau rein, maxLayer = nur Schichten bis zu dieser Höhe (für den Bau-Guide). */
    public void render(Schematic s, float yawDeg, float pitchDeg, float zoom, int maxLayer, int highlightLayer) {
        Arrays.fill(px, 0);
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw), cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float hx = s.sx / 2f, hy = s.sy / 2f, hz = s.sz / 2f;
        float radius = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        float scale = Math.min(w, h) / (2.05f * Math.max(1f, radius)) * zoom;
        float ox = w / 2f, oy = h / 2f;

        List<Face> faces = new ArrayList<>();
        int top = Math.min(s.sy - 1, maxLayer);
        for (int y = 0; y <= top; y++) for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            Schematic.State st = s.at(x, y, z);
            if (st == null || st.isAir()) continue;
            int col = BlockInfo.color(st.name);
            if (highlightLayer >= 0 && y != highlightLayer) col = dim(col);
            boolean plant = BlockInfo.isPlant(st.name), flat = BlockInfo.isFlat(st.name);
            boolean transp = (col >>> 24) < 0xF0;
            int noise = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 15;
            if (plant || flat) {
                float[][][] quads = flat
                        ? new float[][][]{{{0, .06f, 0}, {1, .06f, 0}, {1, .06f, 1}, {0, .06f, 1}}}
                        : new float[][][]{{{.15f, 0, .15f}, {.85f, 0, .85f}, {.85f, .8f, .85f}, {.15f, .8f, .15f}},
                                          {{.85f, 0, .15f}, {.15f, 0, .85f}, {.15f, .8f, .85f}, {.85f, .8f, .15f}}};
                for (float[][] q : quads) faces.add(project(q, x - hx, y - hy, z - hz, cy, sy, cp, sp, scale, ox, oy, shade(col, 0.95f, noise)));
                continue;
            }
            for (int d = 0; d < 6; d++) {
                int nx = x + DIRS[d][0], ny = y + DIRS[d][1], nz = z + DIRS[d][2];
                Schematic.State n = ny > top ? null : s.at(nx, ny, nz);
                if (n != null && !n.isAir() && !BlockInfo.isPlant(n.name) && !BlockInfo.isFlat(n.name)) {
                    boolean nTransp = (BlockInfo.color(n.name) >>> 24) < 0xF0;
                    if (!nTransp || (transp && n.name.equals(st.name))) continue;
                }
                // Rückseiten weglassen
                float rnx = DIRS[d][0] * cy - DIRS[d][2] * sy;
                float rnz0 = DIRS[d][0] * sy + DIRS[d][2] * cy;
                float rnz = -DIRS[d][1] * sp + rnz0 * cp;
                if (rnz > 0.001f) continue;
                float light = d == 0 ? 1f : d == 1 ? 0.45f : (0.62f + 0.22f * Math.abs(rnx));
                faces.add(project(CORNERS[d], x - hx, y - hy, z - hz, cy, sy, cp, sp, scale, ox, oy, shade(col, light, noise)));
            }
        }
        faces.sort((a, b) -> Float.compare(b.depth, a.depth));
        for (Face f : faces) fillQuad(f);
        buildRuns();
    }

    private static int dim(int c) {
        int a = (c >>> 24), r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r = (r + 120) / 3; g = (g + 140) / 3; b = (b + 200) / 3;
        return (Math.max(40, a / 2) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int shade(int c, float l, int noise) {
        int a = c >>> 24;
        float n = 1f + (noise - 7) / 160f;
        int r = clamp((int) (((c >> 16) & 255) * l * n)), g = clamp((int) (((c >> 8) & 255) * l * n)), b = clamp((int) ((c & 255) * l * n + 6));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
    private static int clamp(int v) { return v < 0 ? 0 : Math.min(255, v); }

    private static Face project(float[][] q, float bx, float by, float bz, float cy, float sy, float cp, float sp, float scale, float ox, float oy, int col) {
        Face f = new Face();
        float dsum = 0;
        for (int i = 0; i < 4; i++) {
            float x = bx + q[i][0], y = by + q[i][1], z = bz + q[i][2];
            float rx = x * cy - z * sy;
            float rz0 = x * sy + z * cy;
            float ry = y * cp + rz0 * sp;
            float rz = -y * sp + rz0 * cp;
            f.sx[i] = ox + rx * scale;
            f.sy[i] = oy - ry * scale;
            dsum += rz;
        }
        f.depth = dsum / 4f;
        f.color = col;
        return f;
    }

    private void fillQuad(Face f) {
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) { minY = Math.min(minY, f.sy[i]); maxY = Math.max(maxY, f.sy[i]); }
        int y0 = Math.max(0, (int) Math.ceil(minY - 0.5f)), y1 = Math.min(h - 1, (int) Math.floor(maxY - 0.5f));
        int a = f.color >>> 24;
        for (int y = y0; y <= y1; y++) {
            float yc = y + 0.5f, xl = Float.MAX_VALUE, xr = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                float ya = f.sy[i], yb = f.sy[j];
                if ((yc < ya) == (yc < yb)) continue;
                float t = (yc - ya) / (yb - ya);
                float xx = f.sx[i] + t * (f.sx[j] - f.sx[i]);
                xl = Math.min(xl, xx); xr = Math.max(xr, xx);
            }
            if (xl > xr) continue;
            int x0 = Math.max(0, (int) Math.ceil(xl - 0.5f)), x1 = Math.min(w - 1, (int) Math.floor(xr - 0.5f));
            int row = y * w;
            for (int x = x0; x <= x1; x++) {
                int i = row + x;
                px[i] = a >= 250 ? f.color : blend(px[i], f.color, a);
            }
        }
    }

    private static int blend(int dst, int src, int a) {
        int da = dst >>> 24;
        if (da == 0) return src;
        int r = (((src >> 16) & 255) * a + ((dst >> 16) & 255) * (255 - a)) / 255;
        int g = (((src >> 8) & 255) * a + ((dst >> 8) & 255) * (255 - a)) / 255;
        int b = ((src & 255) * a + (dst & 255) * (255 - a)) / 255;
        int na = Math.min(255, da + a * (255 - da) / 255);
        return (na << 24) | (r << 16) | (g << 8) | b;
    }

    private void buildRuns() {
        int[] r = new int[1024];
        int n = 0;
        for (int y = 0; y < h; y++) {
            int x = 0, row = y * w;
            while (x < w) {
                int c = px[row + x];
                int e = x + 1;
                while (e < w && px[row + e] == c) e++;
                if ((c >>> 24) != 0) {
                    if (n + 4 > r.length) r = Arrays.copyOf(r, r.length * 2);
                    r[n++] = x; r[n++] = y; r[n++] = e - x; r[n++] = c;
                }
                x = e;
            }
        }
        runs = r; runCount = n / 4;
    }
}
