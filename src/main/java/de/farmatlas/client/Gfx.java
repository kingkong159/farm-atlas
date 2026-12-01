package de.farmatlas.client;

import de.farmatlas.core.Preview3D;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Alle Zeichen-Befehle an einer Stelle (bei Minecraft-Updates nur hier anpassen). */
public final class Gfx {
    private Gfx() {}

    /** Globale Deckkraft (für Einblend-Animationen), 0..1 */
    public static float fade = 1f;

    public static Font font() { return Mc.mc().font; }
    public static int width(String s) { return font().width(s); }

    private static int fa(int c) {
        if (fade >= 0.999f) return c;
        return ((int) ((c >>> 24) * fade) << 24) | (c & 0xFFFFFF);
    }

    public static void rect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
        int cc = fa(c);
        if ((cc >>> 24) == 0) return;
        g.fill(x1, y1, x2, y2, cc);
    }
    public static void vgrad(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        int a = fa(top), b = fa(bottom);
        if ((a >>> 24) == 0 && (b >>> 24) == 0) return;
        g.fillGradient(x1, y1, x2, y2, a, b);
    }

    /** Waagerechter Farbverlauf (aus schmalen Streifen). */
    public static void hgrad(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int left, int right) {
        int w = Math.max(1, x2 - x1);
        int step = w > 200 ? 3 : 2;
        for (int x = x1; x < x2; x += step) rect(g, x, y1, Math.min(x2, x + step), y2, lerp(left, right, (x - x1) / (float) w));
    }

    /** Verlauf in 4 Ecken: oben links/rechts, unten links/rechts (aus senkrechten Streifen). */
    public static void grad4(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int tl, int tr, int bl, int br) {
        int w = Math.max(1, x2 - x1);
        int step = w > 200 ? 4 : 2;
        for (int x = x1; x < x2; x += step) {
            float t = (x - x1) / (float) w;
            vgrad(g, x, y1, Math.min(x2, x + step), y2, lerp(tl, tr, t), lerp(bl, br, t));
        }
    }

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int c) {
        if (fade < 0.08f) return;
        g.text(font(), s, x, y, fa(c), true);
    }
    public static void textNoShadow(GuiGraphicsExtractor g, String s, int x, int y, int c) {
        if (fade < 0.08f) return;
        g.text(font(), s, x, y, fa(c), false);
    }
    public static void textCenter(GuiGraphicsExtractor g, String s, int cx, int y, int c) { text(g, s, cx - width(s) / 2, y, c); }

    public static void textScaled(GuiGraphicsExtractor g, String s, int x, int y, int c, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        text(g, s, 0, 0, c);
        g.pose().popMatrix();
    }

    /** Text mit weichem Farbverlauf über die Buchstaben (Eis → Lila → Rosa), langsam fließend. */
    public static void gradientText(GuiGraphicsExtractor g, String s, int x, int y, float scale, float time, int[] palette) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        int cx = 0, n = s.length();
        for (int i = 0; i < n; i++) {
            String ch = s.substring(i, i + 1);
            float p = (i / (float) Math.max(1, n - 1) + time * 0.004f) % 1f;
            int col = palette(palette, p);
            // Glanz, der über die Schrift wandert
            float shine = (float) Math.max(0, 1 - Math.abs(((time * 0.02f) % 2.2f) - 0.1f - i / (float) n * 1.6f) * 5);
            col = lerp(col, 0xFFFFFFFF, shine * 0.8f);
            text(g, ch, cx, 0, col);
            cx += width(ch);
        }
        g.pose().popMatrix();
    }

    /** Alter Regenbogen-Text (für den HUD-Titel). */
    public static void rainbow(GuiGraphicsExtractor g, String s, int x, int y, float scale, float time, float sat) {
        gradientText(g, s, x, y, scale, time, Theme.TITLE);
    }

    public static int palette(int[] p, float t) {
        t = t - (float) Math.floor(t);
        float f = t * p.length;
        int i = (int) f;
        return lerp(p[i % p.length], p[(i + 1) % p.length], f - i);
    }

    public static void item(GuiGraphicsExtractor g, String id, int x, int y) {
        if (fade < 0.6f) return;
        g.item(Mc.stack(id), x, y);
    }
    public static void itemScaled(GuiGraphicsExtractor g, String id, float x, float y, float scale) {
        if (fade < 0.6f) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.item(Mc.stack(id), 0, 0);
        g.pose().popMatrix();
    }

    public static void clip(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) { g.enableScissor(x1, y1, x2, y2); }
    public static void unclip(GuiGraphicsExtractor g) { g.disableScissor(); }

    public static void push(GuiGraphicsExtractor g) { g.pose().pushMatrix(); }
    public static void pop(GuiGraphicsExtractor g) { g.pose().popMatrix(); }
    public static void translate(GuiGraphicsExtractor g, float x, float y) { g.pose().translate(x, y); }
    public static void scale(GuiGraphicsExtractor g, float s) { g.pose().scale(s, s); }
    /** Um einen Mittelpunkt skalieren (für Hover-/Pop-Animationen). */
    public static void scaleAround(GuiGraphicsExtractor g, float cx, float cy, float s) {
        g.pose().translate(cx, cy);
        g.pose().scale(s, s);
        g.pose().translate(-cx, -cy);
    }
    public static void rotateAround(GuiGraphicsExtractor g, float cx, float cy, float radians) {
        g.pose().translate(cx, cy);
        g.pose().rotate(radians);
        g.pose().translate(-cx, -cy);
    }

    /** Ein Software-3D-Bild malen (jeder Streifen = ein fill). */
    public static void preview(GuiGraphicsExtractor g, Preview3D p, int x, int y) {
        int[] r = p.runs;
        for (int i = 0, n = p.runCount * 4; i < n; i += 4) {
            int rx = x + r[i], ry = y + r[i + 1];
            rect(g, rx, ry, rx + r[i + 2], ry + 1, r[i + 3]);
        }
    }

    // ---------- Formen ----------

    private static int inset(int r, int i) {
        double d = r - i - 0.5;
        return (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
    }

    /** Abgerundetes Rechteck mit senkrechtem Verlauf. */
    public static void round(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int r, int top, int bottom) {
        int h = Math.max(1, y2 - y1);
        r = Math.min(r, Math.min((x2 - x1) / 2, h / 2));
        for (int i = 0; i < r; i++) {
            int in = inset(r, i);
            rect(g, x1 + in, y1 + i, x2 - in, y1 + i + 1, lerp(top, bottom, i / (float) h));
            rect(g, x1 + in, y2 - i - 1, x2 - in, y2 - i, lerp(top, bottom, (h - i - 1) / (float) h));
        }
        vgrad(g, x1, y1 + r, x2, y2 - r, lerp(top, bottom, r / (float) h), lerp(top, bottom, (h - r) / (float) h));
    }

    /** Abgerundeter Rahmen (1px). */
    public static void roundBorder(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int r, int top, int bottom) {
        int h = Math.max(1, y2 - y1);
        r = Math.min(r, Math.min((x2 - x1) / 2, h / 2));
        rect(g, x1 + r, y1, x2 - r, y1 + 1, top);
        rect(g, x1 + r, y2 - 1, x2 - r, y2, bottom);
        vgrad(g, x1, y1 + r, x1 + 1, y2 - r, top, bottom);
        vgrad(g, x2 - 1, y1 + r, x2, y2 - r, top, bottom);
        for (int i = 0; i < r; i++) {
            int in = inset(r, i), in2 = i + 1 < r ? inset(r, i + 1) : 0;
            int a = Math.max(in2, 0);
            rect(g, x1 + a, y1 + i, x1 + Math.max(in, a + 1), y1 + i + 1, top);
            rect(g, x2 - Math.max(in, a + 1), y1 + i, x2 - a, y1 + i + 1, top);
            rect(g, x1 + a, y2 - i - 1, x1 + Math.max(in, a + 1), y2 - i, bottom);
            rect(g, x2 - Math.max(in, a + 1), y2 - i - 1, x2 - a, y2 - i, bottom);
        }
    }

    /** Alte Namen (HUD benutzt sie). */
    public static void panel(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) { round(g, x1, y1, x2, y2, 3, top, bottom); }
    public static void glassFrame(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int glow) {
        roundBorder(g, x1, y1, x2, y2, 3, withAlpha(glow, 0xD0), withAlpha(glow, 0x40));
        rect(g, x1 + 4, y1 + 1, x2 - 4, y1 + 2, 0x38FFFFFF);
    }

    /** Milchglas-Karte: dunkles, leicht durchsichtiges Glas mit heller Kante oben. */
    public static void glass(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int r, int tint, float strength) {
        int top = lerp(0xC8141E3C, withAlpha(tint, 0xC8), 0.18f * strength);
        int bot = lerp(0xD80A0F24, withAlpha(darken(tint, 0.6f), 0xD8), 0.12f * strength);
        round(g, x1, y1, x2, y2, r, top, bot);
        roundBorder(g, x1, y1, x2, y2, r, withAlpha(lighten(tint, 0.3f), (int) (0x90 * strength) + 0x30), withAlpha(tint, 0x28));
        hgrad(g, x1 + r + 1, y1 + 1, x2 - r - 1, y1 + 2, 0x10FFFFFF, 0x50FFFFFF);
    }

    /** Weicher Leuchtschein um einen Bereich. */
    public static void glow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int col, int size) {
        for (int i = size; i >= 1; i--) {
            int a = (int) (64f * (1f - (i - 1f) / size) * (1f - (i - 1f) / size)) + 4;
            roundBorder(g, x1 - i, y1 - i, x2 + i, y2 + i, 3 + i, withAlpha(col, a), withAlpha(col, a));
        }
    }

    /** Bunter, umlaufender Rand (Regenbogen läuft um die Karte). */
    public static void rainbowBorder(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, float time, float alpha) {
        int w = x2 - x1, h = y2 - y1, per = 2 * (w + h), step = 3;
        for (int d = 0; d < per; d += step) {
            int col = withAlpha(palette(Theme.RAINBOW, d / (float) per - time * 0.01f), (int) (255 * alpha));
            int px, py;
            if (d < w) { px = x1 + d; py = y1; rect(g, px, py, Math.min(x2, px + step), py + 1, col); }
            else if (d < w + h) { px = x2 - 1; py = y1 + d - w; rect(g, px, py, px + 1, Math.min(y2, py + step), col); }
            else if (d < 2 * w + h) { px = x2 - (d - w - h); py = y2 - 1; rect(g, Math.max(x1, px - step), py, px, py + 1, col); }
            else { px = x1; py = y2 - (d - 2 * w - h); rect(g, px, Math.max(y1, py - step), px + 1, py, col); }
        }
    }

    /** Lichtstreifen, der schräg über eine Fläche wischt. pos 0..1 */
    public static void shine(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, float pos, int alpha) {
        if (pos <= 0 || pos >= 1) return;
        int w = x2 - x1, h = y2 - y1;
        int bx = x1 - h + (int) ((w + 2 * h) * pos);
        for (int y = y1; y < y2; y += 2) {
            int sx = bx + (y - y1) / 2;
            int a = Math.max(x1, sx), b = Math.min(x2, sx + 10);
            if (b > a) rect(g, a, y, b, Math.min(y2, y + 2), withAlpha(0xFFFFFF, alpha));
            int a2 = Math.max(x1, sx + 13), b2 = Math.min(x2, sx + 16);
            if (b2 > a2) rect(g, a2, y, b2, Math.min(y2, y + 2), withAlpha(0xFFFFFF, alpha / 2));
        }
    }

    /** Weiche Ellipse (für Lichtkegel unter der 3D-Vorschau). */
    public static void ellipse(GuiGraphicsExtractor g, int cx, int cy, int rx, int ry, int col) {
        for (int y = -ry; y <= ry; y++) {
            float t = y / (float) ry;
            int hw = (int) (rx * Math.sqrt(Math.max(0, 1 - t * t)));
            int a = (int) ((col >>> 24) * (1 - Math.abs(t)));
            rect(g, cx - hw, cy + y, cx + hw, cy + y + 1, withAlpha(col, a));
        }
    }

    /** Kreis aus Punkten (für Klick-Wellen). */
    public static void ring(GuiGraphicsExtractor g, float cx, float cy, float r, int col) {
        int n = Math.max(12, (int) (r * 1.2f));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int x = (int) (cx + Math.cos(a) * r), y = (int) (cy + Math.sin(a) * r);
            rect(g, x, y, x + 1, y + 1, col);
        }
    }

    /** Schöner Knopf mit Verlauf, Glanz und Hover-Animation (hover 0..1). */
    public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int[] grad, float hover, boolean enabled, float time) {
        int c1 = enabled ? grad[0] : 0xFF4A5068, c2 = enabled ? grad[1] : 0xFF353A4C;
        if (hover > 0.01f) glow(g, x, y, x + w, y + h, lerp(c1, c2, 0.5f), (int) (1 + 4 * hover));
        int lift = Math.round(hover);
        round(g, x, y + 2 - lift, x + w, y + h + 2 - lift, 4, withAlpha(darken(c2, 0.6f), 0xC0), withAlpha(darken(c2, 0.7f), 0xC0));   // Schatten
        int top = lerp(c1, lighten(c1, 0.25f), hover), bot = lerp(c2, lighten(c2, 0.15f), hover);
        round(g, x, y - lift, x + w, y + h - lift, 4, top, bot);
        hgrad(g, x + 4, y + 1 - lift, x + w - 4, y + 2 - lift, 0x20FFFFFF, 0x70FFFFFF);
        if (hover > 0.01f && enabled) shine(g, x + 1, y + 1 - lift, x + w - 1, y + h - 1 - lift, (time * 0.035f) % 1.6f, (int) (60 * hover));
        int tc = enabled ? 0xFFFFFFFF : 0xFF9AA2B8;
        textCenter(g, label, x + w / 2, y + (h - 8) / 2 - lift, tc);
    }

    /** Alte Signatur (HUD). */
    public static boolean button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int color, int mx, int my, boolean enabled) {
        boolean hover = enabled && mx >= x && my >= y && mx < x + w && my < y + h;
        button(g, x, y, w, h, label, new int[]{lighten(color, 0.1f), darken(color, 0.25f)}, hover ? 1 : 0, enabled, System.currentTimeMillis() / 50f);
        return hover;
    }

    public static List<String> wrap(String text, int maxW) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String para : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String test = line.length() == 0 ? word : line + " " + word;
                if (width(test) > maxW && line.length() > 0) { out.add(line.toString()); line = new StringBuilder(word); }
                else line = new StringBuilder(test);
            }
            out.add(line.toString());
        }
        return out;
    }

    public static String ellipsis(String s, int maxW) {
        if (width(s) <= maxW) return s;
        while (s.length() > 1 && width(s + "…") > maxW) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    // ---------- Animation ----------
    public static float easeOut(float t) { t = clamp01(t); return 1 - (1 - t) * (1 - t) * (1 - t); }
    public static float easeOutBack(float t) { t = clamp01(t); float c1 = 1.70158f, c3 = c1 + 1; return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2); }
    public static float clamp01(float t) { return t < 0 ? 0 : t > 1 ? 1 : t; }
    public static float approach(float cur, float target, float speed, float dt) { return cur + (target - cur) * Math.min(1f, speed * dt); }

    // ---------- Farben ----------
    public static int hsv(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        float hh = h * 6f; int i = (int) hh; float f = hh - i;
        float p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, gg, b;
        switch (i % 6) { case 0: r = v; gg = t; b = p; break; case 1: r = q; gg = v; b = p; break; case 2: r = p; gg = v; b = t; break;
            case 3: r = p; gg = q; b = v; break; case 4: r = t; gg = p; b = v; break; default: r = v; gg = p; b = q; }
        return 0xFF000000 | ((int) (r * 255) << 16) | ((int) (gg * 255) << 8) | (int) (b * 255);
    }
    public static int withAlpha(int c, int a) { return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF); }
    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
    public static int lighten(int c, float t) { return lerp(c, (c & 0xFF000000) | 0xFFFFFF, t); }
    public static int darken(int c, float t) { return lerp(c, (c & 0xFF000000), t); }
}
