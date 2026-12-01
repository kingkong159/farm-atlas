package de.farmatlas.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Random;

/** Hintergrund: Sterne, Polarlicht und Schneeflocken in drei Ebenen (Tiefe). */
public final class Snow {
    private final float[] x, y, speed, drift, layer, phase;
    private final float[] sx, sy, sp;
    private long last = System.nanoTime();
    private final Random rnd = new Random(7);

    public Snow(int n) {
        x = new float[n]; y = new float[n]; speed = new float[n]; drift = new float[n]; layer = new float[n]; phase = new float[n];
        for (int i = 0; i < n; i++) reset(i, true);
        int s = 70;
        sx = new float[s]; sy = new float[s]; sp = new float[s];
        for (int i = 0; i < s; i++) { sx[i] = rnd.nextFloat(); sy[i] = rnd.nextFloat() * 0.55f; sp[i] = rnd.nextFloat() * 6.28f; }
    }

    private void reset(int i, boolean anywhere) {
        x[i] = rnd.nextFloat() * 2000f;
        y[i] = anywhere ? rnd.nextFloat() * 1200f : -8f;
        float l = rnd.nextFloat();
        layer[i] = l < 0.6f ? 0 : l < 0.9f ? 1 : 2;
        speed[i] = (5f + rnd.nextFloat() * 6f) * (1 + layer[i] * 0.9f);
        drift[i] = 2f + rnd.nextFloat() * 5f * (1 + layer[i]);
        phase[i] = rnd.nextFloat() * 6.28f;
    }

    public void draw(GuiGraphicsExtractor g, int w, int h, float time) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        // funkelnde Sterne
        for (int i = 0; i < sx.length; i++) {
            float tw = (float) (Math.sin(time * 0.08f + sp[i]) * 0.5 + 0.5);
            int a = (int) (40 + 140 * tw * tw);
            int px = (int) (sx[i] * w), py = (int) (sy[i] * h);
            Gfx.rect(g, px, py, px + 1, py + 1, Gfx.withAlpha(0xFFFFFF, a));
            if (tw > 0.93f) {
                Gfx.rect(g, px - 1, py, px + 2, py + 1, Gfx.withAlpha(0xCFEFFF, a / 3));
                Gfx.rect(g, px, py - 1, px + 1, py + 2, Gfx.withAlpha(0xCFEFFF, a / 3));
            }
        }
        // Flocken: Position mit Nachkommastellen über die Matrix -> butterweiche Bewegung statt Pixel-Springen
        for (int i = 0; i < x.length; i++) {
            y[i] += speed[i] * dt;
            if (y[i] > h + 8) reset(i, false);
            float px = (x[i] % (w + 16)) - 8 + (float) Math.sin(time * 0.04f + phase[i]) * drift[i];
            float sz = layer[i] == 0 ? 0.6f : layer[i] == 1 ? 1.0f : 1.6f;
            int a = layer[i] == 0 ? 0x80 : layer[i] == 1 ? 0xC0 : 0xE8;
            g.pose().pushMatrix();
            g.pose().translate(px, y[i]);
            g.pose().scale(sz, sz);
            if (layer[i] == 2) {
                g.pose().rotate(time * 0.02f + phase[i]);
                Gfx.rect(g, -3, 0, 3, 1, Gfx.withAlpha(0xFFFFFF, a));
                Gfx.rect(g, 0, -3, 1, 3, Gfx.withAlpha(0xFFFFFF, a));
                Gfx.rect(g, -2, -2, 3, 3, Gfx.withAlpha(0xDDF4FF, 0x28));
            } else {
                Gfx.rect(g, -1, -1, 2, 2, Gfx.withAlpha(0xE8F6FF, a / 4));
                Gfx.rect(g, 0, 0, 1, 1, Gfx.withAlpha(0xFFFFFF, a));
            }
            g.pose().popMatrix();
        }
    }

    /** Weiche Polarlicht-Vorhänge. */
    public static void aurora(GuiGraphicsExtractor g, int w, int h, float time) {
        int[] cols = {0x3CFFA0, 0x46C8FF, 0xB46CFF, 0xFF6CC8};
        for (int b = 0; b < cols.length; b++) {
            int col = cols[b];
            for (int x = 0; x < w; x += 3) {
                double v = Math.sin(x * 0.009 + time * 0.018 + b * 1.7) * 0.6 + Math.sin(x * 0.027 - time * 0.013 + b * 2.3) * 0.4;
                int cy = (int) (h * 0.16 + b * 9 + v * 22);
                float bright = (float) (Math.sin(x * 0.015 + time * 0.03 + b) * 0.5 + 0.5);
                int a = (int) (0x10 + 0x30 * bright);
                int hh = 26 + (int) (bright * 22);
                Gfx.vgrad(g, x, cy - hh, x + 3, cy, Gfx.withAlpha(col, 0), Gfx.withAlpha(col, a));
                Gfx.vgrad(g, x, cy, x + 3, cy + 8, Gfx.withAlpha(col, a), Gfx.withAlpha(col, 0));
            }
        }
    }

    /** Dunkler Rand (Vignette), damit die Mitte leuchtet. */
    public static void vignette(GuiGraphicsExtractor g, int w, int h) {
        Gfx.vgrad(g, 0, 0, w, 40, 0x60000000, 0x00000000);
        Gfx.vgrad(g, 0, h - 50, w, h, 0x00000000, 0x70000000);
        Gfx.hgrad(g, 0, 0, 40, h, 0x50000000, 0x00000000);
        Gfx.hgrad(g, w - 40, 0, w, h, 0x00000000, 0x50000000);
    }
}
