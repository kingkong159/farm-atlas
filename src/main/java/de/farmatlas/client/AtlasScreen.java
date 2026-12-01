package de.farmatlas.client;

import de.farmatlas.core.BlockInfo;
import de.farmatlas.core.FarmInfo;
import de.farmatlas.core.FarmRegistry;
import de.farmatlas.core.Preview3D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.*;

/** Das große, bunte Farm-Atlas-Menü – mit Animationen. */
public final class AtlasScreen extends Screen {
    public static FarmInfo lastFarm;
    private static String category = "Alle";
    private static int page = 0;
    private static int sortMode = 0; // 0 = Atlas, 1 = leicht zuerst, 2 = baubar zuerst

    private static final Snow SNOW = new Snow(140);
    private static final Map<String, Preview3D> THUMBS = new HashMap<>();

    private FarmInfo sel;
    private boolean materialTab;
    private float yaw = 35, pitch = 28, zoom = 1f;
    private boolean dragging, autoSpin = true;
    private int layer = -1;
    private int matScroll = 0;
    private Preview3D big;
    private float lastYaw = -999, lastPitch, lastZoom; private int lastLayer = -2; private FarmInfo lastRendered;
    private int pvX, pvY, pvW, pvH;
    private final List<Hot> hots = new ArrayList<>();
    private String toast; private long toastStart;

    // Animation
    private final long openMs = System.currentTimeMillis();
    private long viewMs = System.currentTimeMillis(), pageMs = System.currentTimeMillis();
    private long lastFrame = System.nanoTime();
    private float dt;
    private final Map<String, Float> hov = new HashMap<>();
    private float tabX = -1, tabW, segX = -1;
    private final List<float[]> ripples = new ArrayList<>();   // x, y, startMs, color

    private record Hot(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    public AtlasScreen(FarmInfo open, boolean materials) {
        super(Component.literal("Farm-Atlas"));
        this.sel = open;
        this.materialTab = materials && open != null;
    }

    @Override public boolean isPauseScreen() { return false; }

    private int curMx, curMy;

    /**
     * Ein unsichtbarer Knopf über dem ganzen Bildschirm. Normale Minecraft-Knöpfe bekommen ihre Klicks
     * zuverlässig (wie der „❄ Farms“-Knopf im Inventar) – dieser Knopf leitet jeden Klick an unser Menü weiter.
     */
    @Override
    protected void init() {
        super.init();
        addWidget(Button.builder(Component.empty(), b -> pendingLeft = true).bounds(0, 0, width, height).build());
    }

    private List<FarmInfo> farms() {
        List<FarmInfo> l = FarmRegistry.filter(category, null);
        if (sortMode == 1) l.sort(Comparator.comparingInt(f -> f.difficulty));
        if (sortMode == 2) l.sort((a, b) -> Boolean.compare(b.buildable, a.buildable));
        return l;
    }

    private void hot(int x, int y, int w, int h, Runnable r) { hots.add(new Hot(x, y, w, h, r)); }
    private void toast(String s) { toast = s; toastStart = System.currentTimeMillis(); }
    private static long now() { return System.currentTimeMillis(); }

    private float hover(String key, boolean over) {
        float v = hov.getOrDefault(key, 0f);
        v = Gfx.approach(v, over ? 1f : 0f, 14f, dt);
        hov.put(key, v);
        return v;
    }
    private static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    private void btn(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, String label, int[] grad, boolean enabled, int mx, int my, float t, Runnable action) {
        float hv = hover(key, enabled && in(mx, my, x, y, w, h));
        Gfx.button(g, x, y, w, h, label, grad, hv, enabled, t);
        if (enabled) hot(x, y, w, h, action);
    }

    private void switchView(FarmInfo f) {
        sel = f; viewMs = now();
        if (f == null) pageMs = now();
    }

    // =====================================================================
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        super.extractRenderState(g, mx, my, pt);
        long nano = System.nanoTime();
        dt = Math.min(0.1f, (nano - lastFrame) / 1e9f);
        lastFrame = nano;
        hots.clear();
        float t = now() / 50f;
        int W = width, H = height;
        Gfx.fade = 1f;

        // Hintergrund
        float bgIn = Gfx.easeOut((now() - openMs) / 300f);
        Gfx.fade = bgIn;
        Gfx.vgrad(g, 0, 0, W, H, Theme.BG_TOP, Theme.BG_BOTTOM);
        Snow.aurora(g, W, H, t);
        SNOW.draw(g, W, H, t);
        Snow.vignette(g, W, H);
        Gfx.fade = 1f;

        drawHeader(g, mx, my, t);

        float v = Gfx.easeOut((now() - viewMs) / 280f);
        Gfx.push(g);
        Gfx.translate(g, (1 - v) * (sel == null ? -24 : 30), 0);
        Gfx.fade = v;
        if (sel == null) drawList(g, mx, my, t); else drawDetail(g, mx, my, t);
        Gfx.fade = 1f;
        Gfx.pop(g);

        // Klick-Wellen
        for (Iterator<float[]> it = ripples.iterator(); it.hasNext(); ) {
            float[] r = it.next();
            float p = (now() - r[2]) / 420f;
            if (p >= 1) { it.remove(); continue; }
            float e = Gfx.easeOut(p);
            Gfx.ring(g, r[0], r[1], 3 + e * 16, Gfx.withAlpha((int) r[3], (int) (220 * (1 - p))));
            Gfx.ring(g, r[0], r[1], 2 + e * 9, Gfx.withAlpha(0xFFFFFF, (int) (160 * (1 - p))));
        }

        // Hinweis-Meldung
        if (toast != null) {
            float age = (now() - toastStart) / 1000f;
            if (age > 2.8f) toast = null;
            else {
                float in = Gfx.easeOutBack(age / 0.35f), out = age > 2.4f ? 1 - (age - 2.4f) / 0.4f : 1;
                Gfx.fade = Gfx.clamp01(out);
                int tw = Gfx.width(toast) + 22, tx = W / 2 - tw / 2, ty = (int) (H - 8 - 34 * in);
                Gfx.glow(g, tx, ty, tx + tw, ty + 18, 0xFF5CFFA0, 4);
                Gfx.round(g, tx, ty, tx + tw, ty + 18, 5, 0xF023A86A, 0xF0127048);
                Gfx.roundBorder(g, tx, ty, tx + tw, ty + 18, 5, 0xFFA0FFD0, 0x8040FF90);
                Gfx.textCenter(g, toast, W / 2, ty + 5, 0xFFFFFFFF);
                Gfx.fade = 1f;
            }
        }
        if (mx >= 0 && my >= 0 && mx < W && my < H) { curMx = mx; curMy = my; }
        pollMouse(mx, my);
    }

    // ---------------------------------------------------------------- Kopf
    private void drawHeader(GuiGraphicsExtractor g, int mx, int my, float t) {
        int W = width;
        float e = Gfx.easeOut((now() - openMs) / 420f);
        Gfx.push(g);
        Gfx.translate(g, 0, -34 * (1 - e));
        Gfx.fade = e;
        Gfx.glass(g, 8, 5, W - 8, 35, 6, 0xFF6CB4FF, 0.8f);
        Gfx.hgrad(g, 14, 33, W - 14, 34, 0x0046E6FF, 0xA046E6FF);
        // drehende Schneeflocke
        Gfx.push(g);
        Gfx.rotateAround(g, 24, 20, t * 0.04f);
        Gfx.textScaled(g, "❄", 18, 13, 0xFFBFF4FF, 1.6f);
        Gfx.pop(g);
        Gfx.gradientText(g, "FARM-ATLAS", 36, 10, 2f, t, Theme.TITLE);
        Gfx.text(g, "Die besten Farmen · Winter-Edition", 36 + (int) (Gfx.width("FARM-ATLAS") * 2) + 8, 19, Theme.TEXT_DIM);

        long baubar = FarmRegistry.ALL.stream().filter(f -> f.buildable).count();
        boolean cr = Mc.creative();
        String[] pills = {FarmRegistry.ALL.size() + " Farmen", baubar + " baubar", cr ? "✦ Kreativ · Auto-Bau" : "❄ Überleben · Bau-Guide"};
        int[][] pc = {Theme.BTN_BLUE, Theme.BTN_PURPLE, cr ? Theme.BTN_GREEN : new int[]{0xFF5CD8FF, 0xFF2A8CE0}};
        int px = W - 14;
        for (int i = pills.length - 1; i >= 0; i--) {
            int pw = Gfx.width(pills[i]) + 14;
            px -= pw;
            if (px < 36 + Gfx.width("FARM-ATLAS") * 2 + 10) break;
            Gfx.round(g, px, 13, px + pw, 27, 7, Gfx.withAlpha(pc[i][0], 0xE0), Gfx.withAlpha(pc[i][1], 0xE0));
            Gfx.hgrad(g, px + 5, 14, px + pw - 5, 15, 0x20FFFFFF, 0x60FFFFFF);
            Gfx.textCenter(g, pills[i], px + pw / 2, 16, 0xFFFFFFFF);
            px -= 5;
        }
        Gfx.fade = 1f;
        Gfx.pop(g);
    }

    // ---------------------------------------------------------------- Liste
    private void drawList(GuiGraphicsExtractor g, int mx, int my, float t) {
        int W = width, H = height;
        float base = Gfx.fade;
        // Kategorie-Reiter
        int x = 10, y = 41;
        float selX = 0, selW = 0;
        int rowY = y;
        for (String c : FarmRegistry.CATEGORIES) {
            int cw = Gfx.width(c) + 16;
            if (x + cw > W - 10) { x = 10; y += 19; }
            int[] cc = Theme.cat(c);
            boolean on = c.equals(category);
            float hv = hover("cat" + c, in(mx, my, x, y, cw, 15));
            if (on) { selX = x; selW = cw; rowY = y; }
            if (!on) {
                Gfx.round(g, x, y, x + cw, y + 15, 7, Gfx.withAlpha(Gfx.darken(cc[1], 0.55f - hv * 0.2f), 0xC8), Gfx.withAlpha(Gfx.darken(cc[1], 0.75f), 0xC8));
                Gfx.roundBorder(g, x, y, x + cw, y + 15, 7, Gfx.withAlpha(cc[0], (int) (0x60 + 0x90 * hv)), Gfx.withAlpha(cc[1], 0x40));
            }
            final String name = c;
            hot(x, y, cw, 15, () -> { if (!category.equals(name)) { category = name; page = 0; pageMs = now(); } });
            x += cw + 4;
        }
        // gleitende Markierung für den aktiven Reiter
        if (tabX < 0) { tabX = selX; tabW = selW; }
        tabX = Gfx.approach(tabX, selX, 12f, dt);
        tabW = Gfx.approach(tabW, selW, 12f, dt);
        int[] ac = Theme.cat(category);
        Gfx.glow(g, (int) tabX, rowY, (int) (tabX + tabW), rowY + 15, ac[0], 4);
        Gfx.round(g, (int) tabX, rowY, (int) (tabX + tabW), rowY + 15, 7, ac[0], ac[1]);
        Gfx.hgrad(g, (int) tabX + 6, rowY + 1, (int) (tabX + tabW) - 6, rowY + 2, 0x30FFFFFF, 0x90FFFFFF);
        // Beschriftungen obenauf
        x = 10; y = 41;
        for (String c : FarmRegistry.CATEGORIES) {
            int cw = Gfx.width(c) + 16;
            if (x + cw > W - 10) { x = 10; y += 19; }
            boolean on = c.equals(category);
            Gfx.textCenter(g, c, x + cw / 2, y + 4, on ? 0xFFFFFFFF : Gfx.lighten(Theme.cat(c)[0], 0.2f));
            x += cw + 4;
        }

        int top = y + 22, bottom = H - 28;
        int listX = 10, listW = W - 20, listH = bottom - top;
        int cardW = 132, cardH = 74, gap = 7;
        int cols = Math.max(1, (listW + gap) / (cardW + gap));
        cardW = (listW - gap * (cols - 1)) / cols;
        int rows = Math.max(1, (listH + gap) / (cardH + gap));
        cardH = Math.min(88, (listH - gap * (rows - 1)) / rows);
        List<FarmInfo> list = farms();
        int per = cols * rows;
        int pages = Math.max(1, (list.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        int made = 0;
        FarmInfo hovered = null; int hx = 0, hy = 0;
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= list.size()) break;
            FarmInfo f = list.get(idx);
            int cx = listX + (i % cols) * (cardW + gap), cy = top + (i / cols) * (cardH + gap);
            boolean over = in(mx, my, cx, cy, cardW, cardH);
            float hv = hover("card" + f.id, over);
            if (made < 3 && f.schematic != null && !THUMBS.containsKey(f.id)) { thumb(f); made++; }
            float p = (now() - pageMs - i * 40) / 380f;
            if (p <= 0) continue;
            float pop = 0.82f + 0.18f * Gfx.easeOutBack(p);
            Gfx.fade = base * Gfx.easeOut(p);
            if (over) { hovered = f; hx = cx; hy = cy; }
            Gfx.push(g);
            Gfx.scaleAround(g, cx + cardW / 2f, cy + cardH / 2f, pop * (1 + 0.035f * hv));
            Gfx.translate(g, 0, -2 * hv + (1 - Gfx.easeOut(p)) * 10);
            drawCard(g, f, cx, cy, cardW, cardH, hv, t, i);
            Gfx.pop(g);
            hot(cx, cy, cardW, cardH, () -> { open(f); });
        }
        Gfx.fade = base;
        if (list.isEmpty()) {
            Gfx.textCenter(g, category.equals("Importiert") ? "Noch keine Schematics importiert." : "Keine Farmen.", W / 2, top + 30, Theme.TEXT);
            if (category.equals("Importiert")) {
                Gfx.textCenter(g, "Lege .litematic / .nbt / .schem Dateien in diesen Ordner:", W / 2, top + 46, Theme.ICE);
                Gfx.textCenter(g, "§e" + FarmAtlasClient.SCHEMATIC_DIR.getAbsolutePath(), W / 2, top + 58, 0xFFFFFFFF);
            }
        }

        // Fußzeile
        int fy = H - 23;
        btn(g, "prev", W / 2 - 74, fy, 22, 17, "◀", Theme.BTN_BLUE, page > 0, mx, my, t, () -> { page = Math.max(0, page - 1); pageMs = now(); });
        final int pg = pages;
        btn(g, "next", W / 2 + 52, fy, 22, 17, "▶", Theme.BTN_BLUE, page < pages - 1, mx, my, t, () -> { page = Math.min(pg - 1, page + 1); pageMs = now(); });
        // Seiten-Punkte
        int dotsW = pages * 8, dx = W / 2 - dotsW / 2 + 2;
        for (int i = 0; i < pages; i++) {
            boolean on = i == page;
            int c = on ? Gfx.palette(Theme.RAINBOW, t * 0.01f) : 0x60FFFFFF;
            Gfx.round(g, dx + i * 8 - (on ? 1 : 0), fy + 6 - (on ? 1 : 0), dx + i * 8 + 4 + (on ? 1 : 0), fy + 10 + (on ? 1 : 0), 2, c, c);
        }
        String sortLabel = sortMode == 0 ? "⇅ Sortieren: Standard" : sortMode == 1 ? "⇅ Sortieren: Leicht zuerst" : "⇅ Sortieren: Baubar zuerst";
        btn(g, "sort", 10, fy, Gfx.width(sortLabel) + 16, 17, sortLabel, Theme.BTN_PURPLE, true, mx, my, t, () -> { sortMode = (sortMode + 1) % 3; page = 0; pageMs = now(); });
        String rl = "⟳ Eigene Baupläne laden";
        int rw = Gfx.width(rl) + 16;
        btn(g, "reload", W - 10 - rw, fy, rw, 17, rl, Theme.BTN_GREEN, true, mx, my, t, () -> {
            FarmRegistry.reload(FarmAtlasClient.SCHEMATIC_DIR); THUMBS.clear(); pageMs = now();
            toast("✔ " + FarmRegistry.ALL.size() + " Farmen geladen");
        });

        // Tooltip mit Kurzinfo
        if (hovered != null && hov.getOrDefault("card" + hovered.id, 0f) > 0.95f) {
            String tip = Gfx.ellipsis(hovered.yield, 220);
            int tw = Gfx.width(tip) + 14, tx = Math.min(W - tw - 6, Math.max(6, mx + 10)), ty = my + 14;
            if (ty + 16 > H) ty = my - 22;
            Gfx.round(g, tx, ty, tx + tw, ty + 15, 4, 0xF0182448, 0xF0101830);
            Gfx.roundBorder(g, tx, ty, tx + tw, ty + 15, 4, Gfx.withAlpha(Theme.cat(hovered.category)[0], 0xC0), 0x40FFFFFF);
            Gfx.text(g, tip, tx + 7, ty + 4, Theme.TEXT);
        }
    }

    private void thumb(FarmInfo f) {
        Preview3D p = new Preview3D(56, 48);
        p.render(f.schematic, 35, 30, 1.08f, 9999, -1);
        THUMBS.put(f.id, p);
    }

    private void drawCard(GuiGraphicsExtractor g, FarmInfo f, int x, int y, int w, int h, float hv, float t, int i) {
        int[] cc = Theme.cat(f.category);
        if (hv > 0.01f) Gfx.glow(g, x, y, x + w, y + h, cc[0], (int) (2 + 5 * hv));
        Gfx.glass(g, x, y, x + w, y + h, 6, cc[0], 0.5f + 0.5f * hv);
        // farbiges Kopfband
        Gfx.hgrad(g, x + 2, y + 2, x + w - 2, y + 18, Gfx.withAlpha(cc[0], 0xB8), Gfx.withAlpha(cc[1], 0x60));
        Gfx.vgrad(g, x + 2, y + 18, x + w - 2, y + 28, Gfx.withAlpha(cc[1], 0x38), Gfx.withAlpha(cc[1], 0x00));
        if (hv > 0.01f) Gfx.rainbowBorder(g, x, y, x + w, y + h, t, hv * 0.9f);
        Gfx.item(g, f.icon, x + 4, y + 2);
        Gfx.text(g, Gfx.ellipsis(f.name, w - 26), x + 22, y + 6, 0xFFFFFFFF);
        // Bühne mit 3D-Bild
        int sy = y + 22, sh = h - 26, sw = 58;
        Gfx.round(g, x + 4, sy, x + 4 + sw, sy + sh, 4, 0x90101830, 0xA0060A18);
        Gfx.ellipse(g, x + 4 + sw / 2, sy + sh - 6, sw / 2 - 4, 4, Gfx.withAlpha(cc[0], 0x50));
        Preview3D th = THUMBS.get(f.id);
        float bob = (float) Math.sin(t * 0.12 + i) * 1.5f * hv;
        if (th != null) {
            Gfx.clip(g, x + 4, sy, x + 4 + sw, sy + sh);
            Gfx.preview(g, th, x + 5, (int) (sy + (sh - th.h) / 2 + bob));
            Gfx.unclip(g);
        } else {
            Gfx.itemScaled(g, f.icon, x + 4 + sw / 2f - 16, sy + sh / 2f - 16 + bob, 2f);
        }
        // Werte rechts
        int tx = x + 4 + sw + 6, ty = sy + 1;
        int dc = Theme.diffColor(f.difficulty);
        for (int k = 0; k < 5; k++) {
            int c = k < f.difficulty ? dc : 0x40FFFFFF;
            Gfx.round(g, tx + k * 9, ty, tx + k * 9 + 7, ty + 4, 2, c, k < f.difficulty ? Gfx.darken(dc, 0.25f) : c);
        }
        Gfx.text(g, Theme.diffName(f.difficulty), tx, ty + 7, dc);
        if (f.blockCount >= 0) Gfx.text(g, f.blockCount + " §7Blöcke", tx, ty + 18, 0xFFFFFFFF);
        else Gfx.text(g, Gfx.ellipsis("§7von §f" + f.creator, w - sw - 18), tx, ty + 18, 0xFFFFFFFF);
        // Etikett
        String tag = f.buildable ? (f.imported ? "IMPORT" : "BAUBAR") : "PROFI ▶";
        int[] tc = f.buildable ? (f.imported ? new int[]{0xFF9CFF7C, 0xFF3CB43C} : Theme.BTN_GREEN) : Theme.BTN_PURPLE;
        int tw = Gfx.width(tag) + 10, tyy = y + h - 16;
        float pulse = (float) (Math.sin(t * 0.12 + i * 0.7) * 0.5 + 0.5);
        if (f.buildable) Gfx.glow(g, tx, tyy, tx + tw, tyy + 12, tc[0], 1 + (int) (pulse * 2 + hv * 2));
        Gfx.round(g, tx, tyy, tx + tw, tyy + 12, 6, tc[0], tc[1]);
        Gfx.text(g, tag, tx + 5, tyy + 2, 0xFFFFFFFF);
    }

    private void open(FarmInfo f) {
        lastFarm = f; materialTab = false; matScroll = 0; layer = -1; yaw = 35; pitch = 28; zoom = 1f; autoSpin = true; segX = -1;
        switchView(f);
    }

    // ---------------------------------------------------------------- Detail
    private void drawDetail(GuiGraphicsExtractor g, int mx, int my, float t) {
        int W = width, H = height;
        FarmInfo f = sel;
        int[] cc = Theme.cat(f.category);
        int top = 41, bottom = H - 8;
        int leftW = Math.max(150, (int) ((W - 26) * 0.45f));
        int lx = 10, rx = lx + leftW + 7, rw = W - 10 - rx;

        // ===== linke Seite: Bühne mit 3D-Vorschau
        Gfx.glass(g, lx, top, lx + leftW, bottom, 7, cc[0], 0.7f);
        pvX = lx + 4; pvY = top + 4; pvW = leftW - 8; pvH = bottom - top - 32;
        Gfx.round(g, pvX, pvY, pvX + pvW, pvY + pvH, 5, Gfx.withAlpha(Gfx.darken(cc[1], 0.75f), 0x90), 0xB0050814);
        float pulse = (float) (Math.sin(t * 0.08) * 0.5 + 0.5);
        int floorY = pvY + (int) (pvH * 0.80f);
        Gfx.ellipse(g, pvX + pvW / 2, floorY, pvW / 3, 10, Gfx.withAlpha(cc[0], 0x40 + (int) (0x30 * pulse)));
        Gfx.ellipse(g, pvX + pvW / 2, floorY, pvW / 5, 6, Gfx.withAlpha(0xFFFFFF, 0x30));
        if (f.schematic != null) {
            if (autoSpin && !dragging) yaw += 20f * dt;
            int w = Math.max(16, pvW), h = Math.max(16, pvH);
            if (big == null || big.w != w || big.h != h) { big = new Preview3D(w, h); lastYaw = -999; }
            if (Math.abs(yaw - lastYaw) > 0.3f || pitch != lastPitch || zoom != lastZoom || layer != lastLayer || lastRendered != f) {
                big.render(f.schematic, yaw, pitch, zoom * 0.95f, layer < 0 ? 9999 : layer, layer);
                lastYaw = yaw; lastPitch = pitch; lastZoom = zoom; lastLayer = layer; lastRendered = f;
            }
            float bob = (float) Math.sin(t * 0.06) * 1.5f;
            Gfx.clip(g, pvX, pvY, pvX + pvW, pvY + pvH);
            Gfx.preview(g, big, pvX, (int) (pvY - 10 + bob));
            Gfx.unclip(g);
            pill(g, pvX + 4, pvY + 4, "✋ Ziehen = drehen · Rad = Zoom", 0xFF2A62E0);
            if (layer >= 0) pill(g, pvX + 4, pvY + 19, "Schicht " + (layer + 1) + " / " + f.schematic.sy, 0xFF6A3CD8);
            // Steuerknöpfe
            int by = bottom - 24, bx = lx + 5;
            String[] labels = {"⟲", "⟳", autoSpin ? "❚❚" : "▶", "▼", "▲", "Alle"};
            Runnable[] acts = {
                () -> { yaw -= 90; autoSpin = false; }, () -> { yaw += 90; autoSpin = false; }, () -> autoSpin = !autoSpin,
                () -> layer = layer < 0 ? 0 : Math.max(0, layer - 1),
                () -> layer = layer < 0 ? 0 : Math.min(f.schematic.sy - 1, layer + 1),
                () -> layer = -1
            };
            int bw = Math.max(18, (leftW - 10 - 5 * 4) / 6);
            for (int i = 0; i < labels.length; i++) {
                btn(g, "ctl" + i, bx, by, bw, 18, labels[i], i < 3 ? Theme.BTN_BLUE : Theme.BTN_PURPLE, true, mx, my, t, acts[i]);
                bx += bw + 4;
            }
        } else {
            int cx = lx + leftW / 2, cy = top + (bottom - top) / 2 - 44;
            float bob = (float) Math.sin(t * 0.1) * 3;
            Gfx.glow(g, cx - 30, cy - 30, cx + 30, cy + 30, cc[0], 7);
            Gfx.round(g, cx - 30, cy - 30, cx + 30, cy + 30, 10, cc[0], cc[1]);
            Gfx.rainbowBorder(g, cx - 30, cy - 30, cx + 30, cy + 30, t, 0.8f);
            Gfx.itemScaled(g, f.icon, cx - 24, cy - 24 + bob, 3f);
            int ty = cy + 42;
            for (String line : Gfx.wrap("Diese Profi-Farm ist riesig – dafür brauchst du den Original-Bauplan des YouTubers.", leftW - 24)) {
                Gfx.textCenter(g, line, cx, ty, Theme.TEXT); ty += 10;
            }
            ty += 6;
            String[] steps = {"Video ansehen", "Schematic aus der Beschreibung laden", "In den Schematics-Ordner legen", "„⟳ Schematics laden“ drücken"};
            for (int i = 0; i < steps.length; i++) {
                int sx = lx + 18;
                Gfx.round(g, sx, ty - 1, sx + 11, ty + 10, 5, Theme.RAINBOW[i], Gfx.darken(Theme.RAINBOW[i], 0.3f));
                Gfx.textCenter(g, String.valueOf(i + 1), sx + 6, ty + 1, 0xFFFFFFFF);
                Gfx.text(g, Gfx.ellipsis(steps[i], leftW - 50), sx + 16, ty + 1, Theme.TEXT);
                ty += 14;
            }
            int bw = Math.min(leftW - 20, 160);
            btn(g, "copydir", cx - bw / 2, bottom - 26, bw, 18, "Ordner-Pfad kopieren", Theme.BTN_GREEN, true, mx, my, t, () -> {
                Mc.copy(FarmAtlasClient.SCHEMATIC_DIR.getAbsolutePath()); toast("✔ Ordner-Pfad kopiert");
            });
        }

        // ===== rechte Seite
        Gfx.glass(g, rx, top, rx + rw, bottom, 7, cc[0], 0.7f);
        Gfx.hgrad(g, rx + 2, top + 2, rx + rw - 2, top + 34, Gfx.withAlpha(cc[0], 0xA0), Gfx.withAlpha(cc[1], 0x20));
        Gfx.vgrad(g, rx + 2, top + 34, rx + rw - 2, top + 44, Gfx.withAlpha(cc[1], 0x30), Gfx.withAlpha(cc[1], 0x00));
        Gfx.ellipse(g, rx + 18, top + 18, 14, 12, Gfx.withAlpha(0xFFFFFF, 0x40 + (int) (0x30 * pulse)));
        Gfx.itemScaled(g, f.icon, rx + 6, top + 6, 1.5f);
        Gfx.textScaled(g, Gfx.ellipsis(f.name, (int) ((rw - 40) / 1.6f)), rx + 34, top + 7, 0xFFFFFFFF, 1.6f);
        Gfx.text(g, f.category + " · von §f" + f.creator, rx + 34, top + 23, Gfx.lighten(cc[0], 0.3f));

        // Werte-Kacheln
        int ky = top + 40, kw = (rw - 12 - 3 * 4) / 4, kx = rx + 6;
        String[][] tiles = {
            {"Blöcke", f.blockCount >= 0 ? String.valueOf(f.blockCount) : "?"},
            {"Größe", f.sizeText()},
            {"Schwierigkeit", Theme.diffName(f.difficulty)},
            {"Automatik", f.auto}
        };
        int[][] tcol = {Theme.BTN_BLUE, Theme.BTN_GREEN, {Theme.diffColor(f.difficulty), Gfx.darken(Theme.diffColor(f.difficulty), 0.45f)}, Theme.BTN_PURPLE};
        for (int i = 0; i < 4; i++) {
            int x0 = kx + i * (kw + 4);
            Gfx.round(g, x0, ky, x0 + kw, ky + 26, 5, Gfx.withAlpha(tcol[i][0], 0x50), Gfx.withAlpha(tcol[i][1], 0x30));
            Gfx.roundBorder(g, x0, ky, x0 + kw, ky + 26, 5, Gfx.withAlpha(tcol[i][0], 0xA0), Gfx.withAlpha(tcol[i][1], 0x40));
            Gfx.text(g, Gfx.ellipsis(tiles[i][0], kw - 8), x0 + 5, ky + 4, Gfx.lighten(tcol[i][0], 0.35f));
            Gfx.text(g, Gfx.ellipsis(tiles[i][1], kw - 8), x0 + 5, ky + 15, 0xFFFFFFFF);
        }

        // Segment-Reiter mit gleitender Markierung
        int sy = ky + 32, sw = rw - 12, half = sw / 2;
        Gfx.round(g, rx + 6, sy, rx + 6 + sw, sy + 16, 8, 0xA0060A18, 0xA0101830);
        float target = materialTab ? rx + 6 + half : rx + 6;
        if (segX < 0) segX = target;
        segX = Gfx.approach(segX, target, 14f, dt);
        int[] sc = materialTab ? Theme.BTN_ORANGE : Theme.BTN_BLUE;
        Gfx.glow(g, (int) segX, sy, (int) segX + half, sy + 16, sc[0], 3);
        Gfx.round(g, (int) segX, sy, (int) segX + half, sy + 16, 8, sc[0], sc[1]);
        Gfx.textCenter(g, "Info", rx + 6 + half / 2, sy + 4, !materialTab ? 0xFFFFFFFF : Theme.TEXT_DIM);
        Gfx.textCenter(g, "Materialliste", rx + 6 + half + half / 2, sy + 4, materialTab ? 0xFFFFFFFF : Theme.TEXT_DIM);
        hot(rx + 6, sy, half, 16, () -> materialTab = false);
        hot(rx + 6 + half, sy, half, 16, () -> materialTab = true);

        int contentTop = sy + 21, contentBottom = bottom - 50;
        if (materialTab) drawMaterials(g, f, rx + 6, contentTop, rw - 12, contentBottom - contentTop, t);
        else drawInfo(g, f, rx + 6, contentTop, rw - 12, contentBottom - contentTop, cc);

        // Aktionen
        int ay = bottom - 46, bh = (rw - 16) / 2;
        boolean creative = Mc.creative();
        if (f.buildable) {
            if (creative) {
                btn(g, "build", rx + 6, ay, bh, 19, "✦ Automatisch bauen", Mc.singleplayer() ? Theme.BTN_GREEN : Theme.BTN_GRAY, true, mx, my, t, () -> {
                    if (!Mc.singleplayer()) { toast("Auto-Bau geht nur in Einzelspieler-Welten"); return; }
                    BuildController.startPreview(f, false); Mc.setScreen(null);
                });
            } else {
                btn(g, "guide", rx + 6, ay, bh, 19, "❄ Bau-Guide starten", Theme.BTN_BLUE, true, mx, my, t, () -> {
                    BuildController.startPreview(f, true); Mc.setScreen(null);
                });
            }
        } else {
            btn(g, "yt", rx + 6, ay, bh, 19, "▶ YouTube öffnen", Theme.BTN_RED, true, mx, my, t, () -> openYoutube(f));
        }
        boolean pinnedNow = Hud.pinned == f;
        btn(g, "pin", rx + 10 + bh, ay, bh, 19, pinnedNow ? "✦ Angeheftet" : "✦ Liste anheften", pinnedNow ? Theme.BTN_ORANGE : Theme.BTN_PURPLE, f.materials != null, mx, my, t, () -> {
            Hud.pinned = pinnedNow ? null : f;
            toast(pinnedNow ? "Liste entfernt" : "✔ Materialliste wird im Spiel angezeigt");
        });
        int by2 = bottom - 23;
        btn(g, "back", rx + 6, by2, bh, 19, "◀ Zurück", Theme.BTN_GRAY, true, mx, my, t, () -> switchView(null));
        btn(g, "vid", rx + 10 + bh, by2, bh, 19, f.buildable ? "▶ Video-Tutorials" : "⧉ Link kopieren", Theme.BTN_RED, true, mx, my, t, () -> {
            if (f.buildable) openYoutube(f);
            else { Mc.copy(youtubeUrl(f)); toast("✔ YouTube-Link kopiert"); }
        });
    }

    private void pill(GuiGraphicsExtractor g, int x, int y, String s, int col) {
        int w = Gfx.width(s) + 10;
        Gfx.round(g, x, y, x + w, y + 12, 6, Gfx.withAlpha(col, 0xC0), Gfx.withAlpha(Gfx.darken(col, 0.4f), 0xC0));
        Gfx.text(g, s, x + 5, y + 2, 0xFFFFFFFF);
    }

    private static String youtubeUrl(FarmInfo f) {
        String q = f.search != null ? f.search : "minecraft " + f.name + " farm";
        return "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(q, java.nio.charset.StandardCharsets.UTF_8);
    }
    private void openYoutube(FarmInfo f) {
        String url = youtubeUrl(f);
        Mc.copy(url);
        Mc.openUrl(url);
        toast("✔ YouTube geöffnet (Link auch kopiert)");
    }

    private void drawInfo(GuiGraphicsExtractor g, FarmInfo f, int x, int y, int w, int h, int[] cc) {
        Gfx.clip(g, x, y, x + w, y + h);
        int ty = y + 2;
        ty = section(g, "Ertrag", f.yield, x, ty, w, 0xFF46E6FF, Theme.TEXT);
        ty = section(g, "So funktioniert's", f.desc, x, ty + 5, w, 0xFFC88CFF, Theme.TEXT);
        ty = section(g, "Tipp", f.tip, x, ty + 5, w, 0xFFFFD84A, 0xFFFFF2D0);
        if (f.loadError != null) Gfx.text(g, "§cFehler: " + f.loadError, x, ty + 5, 0xFFFFFFFF);
        Gfx.unclip(g);
    }

    private int section(GuiGraphicsExtractor g, String title, String body, int x, int y, int w, int col, int textCol) {
        List<String> lines = Gfx.wrap(body, w - 20);
        int h = 13 + lines.size() * 10;
        Gfx.round(g, x, y, x + w, y + h + 2, 4, Gfx.withAlpha(col, 0x22), Gfx.withAlpha(col, 0x0C));
        Gfx.round(g, x, y, x + 3, y + h + 2, 1, col, Gfx.darken(col, 0.4f));
        Gfx.text(g, "❄ " + title, x + 7, y + 3, col);
        int ty = y + 14;
        for (String l : lines) { Gfx.text(g, l, x + 7, ty, textCol); ty += 10; }
        return y + h + 2;
    }

    private void drawMaterials(GuiGraphicsExtractor g, FarmInfo f, int x, int y, int w, int h, float t) {
        if (f.materials == null) {
            int ty = y + 4;
            for (String l : Gfx.wrap("Für Profi-Farmen gibt es die Liste, sobald du das Schematic importiert hast. Dann rechnet der Atlas alles automatisch aus!", w - 6)) {
                Gfx.text(g, l, x + 2, ty, Theme.TEXT); ty += 10;
            }
            return;
        }
        Map<String, Integer> have = Mc.inventoryCounts();
        int total = 0, got = 0;
        for (Map.Entry<String, Integer> e : f.materials.entrySet()) {
            if (BlockInfo.isEntityEgg(e.getKey())) continue;
            total += e.getValue(); got += Math.min(e.getValue(), have.getOrDefault(e.getKey(), 0));
        }
        float pr = total == 0 ? 1 : got / (float) total;
        String pct = (int) (pr * 100) + "%";
        Gfx.textScaled(g, pct, x, y, pr >= 1 ? 0xFF7CFF8C : 0xFFFFD84A, 1.5f);
        int pw = (int) (Gfx.width(pct) * 1.5f) + 6;
        Gfx.text(g, pr >= 1 ? "Alles dabei – los geht's!" : "der Materialien hast du dabei", x + pw, y + 3, Theme.TEXT_DIM);
        Gfx.round(g, x, y + 14, x + w, y + 19, 2, 0x80000000, 0x80000000);
        int fw = (int) (w * pr);
        if (fw > 2) {
            Gfx.hgrad(g, x, y + 14, x + fw, y + 19, 0xFFFF5C8C, Gfx.lerp(0xFFFF5C8C, 0xFF7CFF8C, pr));
            Gfx.shine(g, x, y + 14, x + fw, y + 19, (t * 0.02f) % 1.4f, 90);
        }
        int listTop = y + 24, rowH = 21;
        int visible = Math.max(1, (h - 24) / rowH);
        List<Map.Entry<String, Integer>> rows = new ArrayList<>(f.materials.entrySet());
        matScroll = Math.max(0, Math.min(matScroll, Math.max(0, rows.size() - visible)));
        Gfx.clip(g, x, listTop, x + w, y + h);
        for (int i = 0; i < visible + 1 && i + matScroll < rows.size(); i++) {
            Map.Entry<String, Integer> e = rows.get(i + matScroll);
            int ry = listTop + i * rowH;
            String id = e.getKey(); int need = e.getValue(), has = have.getOrDefault(id, 0);
            boolean egg = BlockInfo.isEntityEgg(id);
            boolean ok = has >= need;
            int rc = egg ? 0xFFFF9AD6 : ok ? 0xFF7CFF8C : has > 0 ? 0xFFFFD84A : 0xFFFF7A8A;
            Gfx.round(g, x, ry, x + w - 4, ry + rowH - 3, 4, Gfx.withAlpha(rc, 0x26), Gfx.withAlpha(rc, 0x0E));
            Gfx.round(g, x, ry, x + 3, ry + rowH - 3, 1, rc, Gfx.darken(rc, 0.4f));
            Gfx.round(g, x + 5, ry + 1, x + 23, ry + 17, 3, 0x50FFFFFF, 0x20FFFFFF);
            Gfx.item(g, id, x + 6, ry + 1);
            String cnt = egg ? need + "×" : (ok ? "✔ " : "") + has + " / " + need;
            int cntW = Gfx.width(cnt);
            String name = Mc.itemName(id) + (egg ? " §7(mitbringen)" : "");
            Gfx.text(g, Gfx.ellipsis(name, w - 40 - cntW - 46), x + 27, ry + 1, 0xFFFFFFFF);
            if (!egg) Gfx.text(g, stacks(need), x + 27, ry + 10, Theme.TEXT_DIM);
            Gfx.text(g, cnt, x + w - 10 - cntW, ry + 5, rc);
            if (!egg) {
                int bw = 40, bx = x + w - 16 - cntW - bw;
                Gfx.round(g, bx, ry + 7, bx + bw, ry + 11, 2, 0x70000000, 0x70000000);
                int fill = (int) (bw * Math.min(1f, has / (float) need));
                if (fill > 1) Gfx.round(g, bx, ry + 7, bx + fill, ry + 11, 2, Gfx.lighten(rc, 0.2f), Gfx.darken(rc, 0.2f));
            }
        }
        Gfx.unclip(g);
        if (rows.size() > visible) {
            int sbH = h - 24, thumbH = Math.max(10, sbH * visible / rows.size());
            int ty = listTop + (sbH - thumbH) * matScroll / Math.max(1, rows.size() - visible);
            Gfx.round(g, x + w - 2, listTop, x + w, listTop + sbH, 1, 0x30FFFFFF, 0x30FFFFFF);
            Gfx.round(g, x + w - 2, ty, x + w, ty + thumbH, 1, Theme.ICE, 0xFF5C8CFF);
        }
    }

    private static String stacks(int n) {
        if (n < 64) return n + " Stück";
        int s = n / 64, r = n % 64;
        return s + " Stapel" + (r > 0 ? " + " + r : "");
    }

    // =====================================================================
    // ---- Maus: funktioniert doppelt abgesichert (Minecraft-Ereignis UND direkte Abfrage der Maustasten)
    private boolean wasLeft, wasRight;
    private long lastClickMs;
    private int dragLastX, dragLastY;

    /** Wird am Ende jedes Bildes aufgerufen, nachdem alle Klickflächen eingetragen sind. */
    private volatile boolean pendingLeft, pendingRight;

    private void pollMouse(int mx, int my) {
        boolean left = Mc.leftDown(), right = Mc.rightDown();
        if (left && !wasLeft) pendingLeft = true;
        if (right && !wasRight) pendingRight = true;
        if (pendingLeft) { pendingLeft = false; click(mx, my, 0); }
        if (pendingRight) { pendingRight = false; click(mx, my, 1); }
        if (Mc.pollWorks && !left && dragging) dragging = false;
        if (dragging && Mc.pollWorks) {
            yaw += (mx - dragLastX) * 1.6f;
            pitch = Math.max(5f, Math.min(88f, pitch + (my - dragLastY) * 1.0f));
        }
        dragLastX = mx; dragLastY = my;
        wasLeft = left; wasRight = right;
    }

    private boolean click(double mx, double my, int button) {
        long t = now();
        if (t - lastClickMs < 120) return true;   // gleicher Klick kam schon über den anderen Weg
        lastClickMs = t;
        ripples.add(new float[]{(float) mx, (float) my, now(), 0xFFFFFFFF});
        if (button == 0) {
            for (int i = hots.size() - 1; i >= 0; i--) {
                Hot h = hots.get(i);
                if (h.in(mx, my)) {
                    ripples.add(new float[]{(float) mx, (float) my, now(), Gfx.palette(Theme.RAINBOW, (now() % 3000) / 3000f)});
                    try { h.action().run(); } catch (Throwable ex) { ex.printStackTrace(); toast("Fehler: " + ex.getClass().getSimpleName()); }
                    return true;
                }
            }
            if (sel != null && sel.schematic != null && mx >= pvX && my >= pvY && mx < pvX + pvW && my < pvY + pvH) {
                dragging = true; autoSpin = false; dragLastX = (int) mx; dragLastY = (int) my;
                return true;
            }
            return false;
        }
        if (button == 1 && sel != null) { switchView(null); return true; }
        return false;
    }

    @Override
    public boolean isMouseOver(double mx, double my) { return true; }

    @Override
    public void mouseMoved(double mx, double my) {
        if (mx >= 0 && my >= 0) { curMx = (int) mx; curMy = (int) my; }
        super.mouseMoved(mx, my);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        // Die Koordinaten im Ereignis sind in 26.3 nicht in GUI-Einheiten -> wir nehmen die Mausposition aus dem Zeichnen
        if (curMx > 0) dragScale = (float) Math.max(0.25, Math.min(8.0, e.x() / curMx));
        if (e.button() == 1) pendingRight = true; else pendingLeft = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragging = false;
        return super.mouseReleased(e);
    }

    private float dragScale = 1f;

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging) {
            yaw += (float) (dx / dragScale) * 1.6f;
            pitch = Math.max(5f, Math.min(88f, pitch + (float) (dy / dragScale) * 1.0f));
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double rawX, double rawY, double sx, double sy) {
        int mx = curMx, my = curMy;
        if (sel != null) {
            if (mx >= pvX && my >= pvY && mx < pvX + pvW && my < pvY + pvH) {
                zoom = Math.max(0.4f, Math.min(4f, zoom * (sy > 0 ? 1.12f : 0.89f)));
            } else if (materialTab) {
                matScroll -= (int) Math.signum(sy) * 2;
            }
        } else {
            int old = page;
            page -= (int) Math.signum(sy);
            if (page < 0) page = 0;
            if (page != old) pageMs = now();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == Keys.ESCAPE && sel != null) { switchView(null); return true; }
        if (sel == null) {
            if (k == Keys.RIGHT) { page++; pageMs = now(); return true; }
            if (k == Keys.LEFT) { page = Math.max(0, page - 1); pageMs = now(); return true; }
        } else {
            if (k == Keys.TAB) { materialTab = !materialTab; return true; }
            if (k == Keys.LEFT) { yaw -= 15; autoSpin = false; return true; }
            if (k == Keys.RIGHT) { yaw += 15; autoSpin = false; return true; }
        }
        if (FarmAtlasClient.OPEN != null && FarmAtlasClient.OPEN.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }
}
