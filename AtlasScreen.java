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

/**
 * Das Farm-Atlas-Menü: ruhig und übersichtlich, ohne laufende Animationen.
 * Nur wenn man mit der Maus über etwas fährt oder klickt, reagiert die Oberfläche.
 */
public final class AtlasScreen extends Screen {
    public static FarmInfo lastFarm;
    private static String category = "Alle";
    private static int page = 0;

    private static final Map<String, Preview3D> THUMBS = new HashMap<>();
    private static final String[] ALL_CATS = {"Alle", "Ressourcen", "Essen", "Tiere", "Mobs & XP", "Technik", "Winter", "Importiert"};

    private FarmInfo sel;
    private boolean materialTab;
    private float yaw = 35, pitch = 28, zoom = 1f;
    private boolean dragging;
    private int layer = -1;
    private int matScroll = 0;
    private Preview3D big;
    private float lastYaw = -999, lastPitch, lastZoom; private int lastLayer = -2; private FarmInfo lastRendered;
    private int pvX, pvY, pvW, pvH;
    private final List<Hot> hots = new ArrayList<>();
    private String toast; private long toastStart;
    private final List<float[]> ripples = new ArrayList<>();   // x, y, startMs
    private int curMx, curMy;

    private record Hot(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    public AtlasScreen(FarmInfo open, boolean materials) {
        super(Component.literal("Farm-Atlas"));
        this.sel = open;
        this.materialTab = materials && open != null;
    }

    @Override public boolean isPauseScreen() { return false; }

    /** Unsichtbarer Minecraft-Knopf über allem: leitet jeden Klick an das Menü weiter (wichtig für 26.3). */
    @Override
    protected void init() {
        super.init();
        addWidget(Button.builder(Component.empty(), b -> pendingLeft = true).bounds(0, 0, width, height).build());
    }

    // ---------------------------------------------------------------- Daten
    static boolean isAuto(FarmInfo f) {
        return f.imported || (f.auto != null && (f.auto.startsWith("Vollautomatisch") || f.auto.startsWith("Automatisch")));
    }
    static boolean shown(FarmInfo f) { return f.buildable && isAuto(f); }

    private static List<FarmInfo> listFor(String cat) {
        List<FarmInfo> l = new ArrayList<>();
        for (FarmInfo f : FarmRegistry.ALL) {
            if (!shown(f)) continue;
            if (cat.equals("Alle") || cat.equals(f.category)) l.add(f);
        }
        return l;
    }

    private static List<String> cats() {
        List<String> c = new ArrayList<>();
        for (String k : ALL_CATS) if (k.equals("Alle") || !listFor(k).isEmpty()) c.add(k);
        if (!c.contains(category)) category = "Alle";
        return c;
    }

    private void hot(int x, int y, int w, int h, Runnable r) { hots.add(new Hot(x, y, w, h, r)); }
    private void toast(String s) { toast = s; toastStart = System.currentTimeMillis(); }
    private static long now() { return System.currentTimeMillis(); }
    private boolean over(int x, int y, int w, int h) { return curMx >= x && curMy >= y && curMx < x + w && curMy < y + h; }

    private void btn(int x, int y, int w, int h, String label, int[] grad, boolean enabled, GuiGraphicsExtractor g, Runnable action) {
        boolean hv = enabled && over(x, y, w, h);
        Gfx.button(g, x, y, w, h, label, grad, hv ? 1f : 0f, enabled, 0);
        if (enabled) hot(x, y, w, h, action);
    }

    // =====================================================================
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        super.extractRenderState(g, mx, my, pt);
        int W = width, H = height;
        if (mx >= 0 && my >= 0 && mx < W && my < H) { curMx = mx; curMy = my; }
        hots.clear();
        Gfx.fade = 1f;

        // ruhiger Hintergrund
        Gfx.vgrad(g, 0, 0, W, H, Theme.BG_TOP, Theme.BG_BOTTOM);
        drawHeader(g);
        if (sel == null) drawList(g); else drawDetail(g);

        // Klick-Welle (kurz, nur als Rückmeldung)
        for (Iterator<float[]> it = ripples.iterator(); it.hasNext(); ) {
            float[] r = it.next();
            float p = (now() - r[2]) / 300f;
            if (p >= 1) { it.remove(); continue; }
            Gfx.ring(g, r[0], r[1], 3 + p * 12, Gfx.withAlpha(0xFFFFFF, (int) (200 * (1 - p))));
        }
        if (toast != null) {
            if (now() - toastStart > 2500) toast = null;
            else {
                int tw = Gfx.width(toast) + 22, tx = W / 2 - tw / 2, ty = H - 44;
                Gfx.round(g, tx, ty, tx + tw, ty + 18, 5, 0xF023A86A, 0xF0127048);
                Gfx.roundBorder(g, tx, ty, tx + tw, ty + 18, 5, 0xFFA0FFD0, 0x8040FF90);
                Gfx.textCenter(g, toast, W / 2, ty + 5, 0xFFFFFFFF);
            }
        }
        handleClicks(curMx, curMy);
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        int W = width;
        Gfx.glass(g, 8, 5, W - 8, 33, 6, 0xFF6CB4FF, 0.8f);
        Gfx.gradientText(g, "❄ FARM-ATLAS", 16, 10, 2f, -1, Theme.TITLE);
        int n = (int) FarmRegistry.ALL.stream().filter(AtlasScreen::shown).count();
        String info = n + " Farmen · alle vollautomatisch";
        boolean cr = Mc.creative();
        String mode = cr ? "Kreativ: Auto-Bau" : "Überleben: Bau-Guide";
        int mw = Gfx.width(mode) + 14, mxp = W - 14 - mw;
        int[] mc = cr ? Theme.BTN_GREEN : Theme.BTN_BLUE;
        Gfx.round(g, mxp, 12, mxp + mw, 26, 7, mc[0], mc[1]);
        Gfx.textCenter(g, mode, mxp + mw / 2, 15, 0xFFFFFFFF);
        Gfx.text(g, info, mxp - 10 - Gfx.width(info), 15, Theme.TEXT_DIM);
    }

    // ---------------------------------------------------------------- Liste
    private void drawList(GuiGraphicsExtractor g) {
        int W = width, H = height;
        int x = 10, y = 40;
        for (String c : cats()) {
            int cw = Gfx.width(c) + 16;
            if (x + cw > W - 10) { x = 10; y += 19; }
            int[] cc = Theme.cat(c);
            boolean on = c.equals(category), hv = over(x, y, cw, 15);
            if (on) {
                Gfx.round(g, x, y, x + cw, y + 15, 7, cc[0], cc[1]);
            } else {
                Gfx.round(g, x, y, x + cw, y + 15, 7, Gfx.withAlpha(Gfx.darken(cc[1], hv ? 0.35f : 0.6f), 0xD0), Gfx.withAlpha(Gfx.darken(cc[1], 0.75f), 0xD0));
                Gfx.roundBorder(g, x, y, x + cw, y + 15, 7, Gfx.withAlpha(cc[0], hv ? 0xFF : 0x70), Gfx.withAlpha(cc[1], 0x40));
            }
            Gfx.textCenter(g, c, x + cw / 2, y + 4, on ? 0xFFFFFFFF : Gfx.lighten(cc[0], 0.25f));
            final String name = c;
            hot(x, y, cw, 15, () -> { category = name; page = 0; });
            x += cw + 4;
        }

        int top = y + 22, bottom = H - 28;
        int listW = W - 20, listH = bottom - top;
        int cardW = 150, cardH = 80, gap = 8;
        int cols = Math.max(1, (listW + gap) / (cardW + gap));
        cardW = (listW - gap * (cols - 1)) / cols;
        int rows = Math.max(1, (listH + gap) / (cardH + gap));
        List<FarmInfo> list = listFor(category);
        int per = cols * rows;
        int pages = Math.max(1, (list.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        int made = 0;
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= list.size()) break;
            FarmInfo f = list.get(idx);
            int cx = 10 + (i % cols) * (cardW + gap), cy = top + (i / cols) * (cardH + gap);
            if (made < 2 && f.schematic != null && !THUMBS.containsKey(f.id)) { thumb(f); made++; }
            drawCard(g, f, cx, cy, cardW, cardH, over(cx, cy, cardW, cardH));
            hot(cx, cy, cardW, cardH, () -> open(f));
        }
        if (list.isEmpty()) Gfx.textCenter(g, "Keine Farmen in dieser Kategorie.", W / 2, top + 30, Theme.TEXT);

        // Fußzeile
        int fy = H - 23;
        btn(W / 2 - 64, fy, 22, 17, "◀", Theme.BTN_BLUE, page > 0, g, () -> page = Math.max(0, page - 1));
        final int pg = pages;
        btn(W / 2 + 42, fy, 22, 17, "▶", Theme.BTN_BLUE, page < pages - 1, g, () -> page = Math.min(pg - 1, page + 1));
        Gfx.textCenter(g, "Seite " + (page + 1) + " / " + pages, W / 2, fy + 5, Theme.TEXT);
        String rl = "⟳ Eigene Baupläne laden";
        int rw = Gfx.width(rl) + 16;
        btn(W - 10 - rw, fy, rw, 17, rl, Theme.BTN_GREEN, true, g, () -> {
            FarmRegistry.reload(FarmAtlasClient.SCHEMATIC_DIR); THUMBS.clear();
            toast("✔ " + FarmRegistry.ALL.stream().filter(AtlasScreen::shown).count() + " Farmen geladen");
        });
    }

    private void thumb(FarmInfo f) {
        Preview3D p = new Preview3D(58, 50);
        p.render(f.schematic, 35, 30, 1.08f, 9999, -1);
        THUMBS.put(f.id, p);
    }

    private void drawCard(GuiGraphicsExtractor g, FarmInfo f, int x, int y, int w, int h, boolean hv) {
        int[] cc = Theme.cat(f.category);
        if (hv) Gfx.glow(g, x, y, x + w, y + h, cc[0], 3);
        Gfx.glass(g, x, y, x + w, y + h, 6, cc[0], hv ? 1f : 0.5f);
        Gfx.hgrad(g, x + 2, y + 2, x + w - 2, y + 18, Gfx.withAlpha(cc[0], 0xB0), Gfx.withAlpha(cc[1], 0x50));
        Gfx.item(g, f.icon, x + 4, y + 2);
        Gfx.text(g, Gfx.ellipsis(f.name, w - 26), x + 22, y + 6, 0xFFFFFFFF);
        // Bild
        int sy = y + 22, sh = h - 26, sw = 60;
        Gfx.round(g, x + 4, sy, x + 4 + sw, sy + sh, 4, 0x90101830, 0xA0060A18);
        Preview3D th = THUMBS.get(f.id);
        if (th != null) {
            Gfx.clip(g, x + 4, sy, x + 4 + sw, sy + sh);
            Gfx.preview(g, th, x + 5, sy + (sh - th.h) / 2);
            Gfx.unclip(g);
        } else {
            Gfx.itemScaled(g, f.icon, x + 4 + sw / 2f - 16, sy + sh / 2f - 16, 2f);
        }
        // Werte
        int tx = x + sw + 10, tw = w - sw - 14, ty = sy + 1;
        Gfx.text(g, "Liefert:", tx, ty, Theme.TEXT_DIM);
        String out = f.output != null ? f.output : f.shortName;
        List<String> lines = Gfx.wrap(out, tw);
        for (int i = 0; i < Math.min(2, lines.size()); i++) Gfx.text(g, Gfx.ellipsis(lines.get(i), tw), tx, ty + 10 + i * 10, 0xFFFFFFFF);
        int by = y + h - 18;
        int dc = Theme.diffColor(f.difficulty);
        for (int k = 0; k < 5; k++) {
            int c = k < f.difficulty ? dc : 0x40FFFFFF;
            Gfx.round(g, tx + k * 8, by, tx + k * 8 + 6, by + 4, 2, c, c);
        }
        if (f.blockCount >= 0) Gfx.text(g, f.blockCount + " Blöcke", tx, by + 6, Theme.TEXT_DIM);
    }

    private void open(FarmInfo f) {
        lastFarm = f; sel = f; materialTab = false; matScroll = 0; layer = -1; yaw = 35; pitch = 28; zoom = 1f;
    }

    // ---------------------------------------------------------------- Detail
    private void drawDetail(GuiGraphicsExtractor g) {
        int W = width, H = height;
        FarmInfo f = sel;
        int[] cc = Theme.cat(f.category);
        int top = 40, bottom = H - 8;
        int leftW = Math.max(150, (int) ((W - 26) * 0.45f));
        int lx = 10, rx = lx + leftW + 7, rw = W - 10 - rx;

        // links: 3D-Vorschau
        Gfx.glass(g, lx, top, lx + leftW, bottom, 7, cc[0], 0.7f);
        pvX = lx + 4; pvY = top + 4; pvW = leftW - 8; pvH = bottom - top - 32;
        Gfx.round(g, pvX, pvY, pvX + pvW, pvY + pvH, 5, Gfx.withAlpha(Gfx.darken(cc[1], 0.75f), 0x90), 0xB0050814);
        if (f.schematic != null) {
            int w = Math.max(16, pvW), h = Math.max(16, pvH);
            if (big == null || big.w != w || big.h != h) { big = new Preview3D(w, h); lastYaw = -999; }
            if (yaw != lastYaw || pitch != lastPitch || zoom != lastZoom || layer != lastLayer || lastRendered != f) {
                big.render(f.schematic, yaw, pitch, zoom * 0.95f, layer < 0 ? 9999 : layer, layer);
                lastYaw = yaw; lastPitch = pitch; lastZoom = zoom; lastLayer = layer; lastRendered = f;
            }
            Gfx.clip(g, pvX, pvY, pvX + pvW, pvY + pvH);
            Gfx.preview(g, big, pvX, pvY);
            Gfx.unclip(g);
            Gfx.text(g, "Maus ziehen = drehen · Mausrad = Zoom", pvX + 5, pvY + 5, Theme.TEXT_DIM);
            if (layer >= 0) Gfx.text(g, "Schicht " + (layer + 1) + " / " + f.schematic.sy, pvX + 5, pvY + 16, Theme.ICE);
            int by = bottom - 24, bx = lx + 5;
            String[] labels = {"⟲", "⟳", "Schicht ▼", "Schicht ▲", "Alle"};
            Runnable[] acts = {
                () -> yaw -= 45, () -> yaw += 45,
                () -> layer = layer < 0 ? 0 : Math.max(0, layer - 1),
                () -> layer = layer < 0 ? 0 : Math.min(f.schematic.sy - 1, layer + 1),
                () -> layer = -1
            };
            int[] bws = {20, 20, 0, 0, 0};
            int rest = leftW - 10 - 40 - 4 * 4;
            bws[2] = rest * 2 / 5; bws[3] = rest * 2 / 5; bws[4] = rest - bws[2] - bws[3];
            for (int i = 0; i < labels.length; i++) {
                btn(bx, by, bws[i], 18, labels[i], i < 2 ? Theme.BTN_BLUE : Theme.BTN_PURPLE, true, g, acts[i]);
                bx += bws[i] + 4;
            }
        }

        // rechts: Infos
        Gfx.glass(g, rx, top, rx + rw, bottom, 7, cc[0], 0.7f);
        Gfx.hgrad(g, rx + 2, top + 2, rx + rw - 2, top + 34, Gfx.withAlpha(cc[0], 0x90), Gfx.withAlpha(cc[1], 0x20));
        Gfx.itemScaled(g, f.icon, rx + 6, top + 6, 1.5f);
        Gfx.textScaled(g, Gfx.ellipsis(f.name, (int) ((rw - 40) / 1.5f)), rx + 34, top + 7, 0xFFFFFFFF, 1.5f);
        Gfx.text(g, f.category + " · von " + f.creator, rx + 34, top + 22, Gfx.lighten(cc[0], 0.35f));

        // Werte-Kacheln
        int ky = top + 40, kw = (rw - 12 - 3 * 4) / 4, kx = rx + 6;
        String[][] tiles = {
            {"Liefert", f.output != null ? f.output : "–"},
            {"Blöcke", f.blockCount >= 0 ? String.valueOf(f.blockCount) : "?"},
            {"Größe", f.sizeText()},
            {"Schwierigkeit", Theme.diffName(f.difficulty)}
        };
        int[][] tcol = {Theme.BTN_ORANGE, Theme.BTN_BLUE, Theme.BTN_GREEN, {Theme.diffColor(f.difficulty), Gfx.darken(Theme.diffColor(f.difficulty), 0.45f)}};
        for (int i = 0; i < 4; i++) {
            int x0 = kx + i * (kw + 4);
            Gfx.round(g, x0, ky, x0 + kw, ky + 26, 5, Gfx.withAlpha(tcol[i][0], 0x50), Gfx.withAlpha(tcol[i][1], 0x30));
            Gfx.roundBorder(g, x0, ky, x0 + kw, ky + 26, 5, Gfx.withAlpha(tcol[i][0], 0xA0), Gfx.withAlpha(tcol[i][1], 0x40));
            Gfx.text(g, Gfx.ellipsis(tiles[i][0], kw - 8), x0 + 5, ky + 4, Gfx.lighten(tcol[i][0], 0.35f));
            Gfx.text(g, Gfx.ellipsis(tiles[i][1], kw - 8), x0 + 5, ky + 15, 0xFFFFFFFF);
        }

        // Reiter Info / Materialliste
        int sy = ky + 32, sw = rw - 12, half = sw / 2;
        Gfx.round(g, rx + 6, sy, rx + 6 + sw, sy + 16, 8, 0xA0060A18, 0xA0101830);
        int segX = materialTab ? rx + 6 + half : rx + 6;
        int[] sc = materialTab ? Theme.BTN_ORANGE : Theme.BTN_BLUE;
        Gfx.round(g, segX, sy, segX + half, sy + 16, 8, sc[0], sc[1]);
        Gfx.textCenter(g, "Info", rx + 6 + half / 2, sy + 4, !materialTab ? 0xFFFFFFFF : (over(rx + 6, sy, half, 16) ? 0xFFFFFFFF : Theme.TEXT_DIM));
        Gfx.textCenter(g, "Materialliste", rx + 6 + half + half / 2, sy + 4, materialTab ? 0xFFFFFFFF : (over(rx + 6 + half, sy, half, 16) ? 0xFFFFFFFF : Theme.TEXT_DIM));
        hot(rx + 6, sy, half, 16, () -> materialTab = false);
        hot(rx + 6 + half, sy, half, 16, () -> materialTab = true);

        int contentTop = sy + 21, contentBottom = bottom - 50;
        if (materialTab) drawMaterials(g, f, rx + 6, contentTop, rw - 12, contentBottom - contentTop);
        else drawInfo(g, f, rx + 6, contentTop, rw - 12, contentBottom - contentTop);

        // Aktionen
        int ay = bottom - 46, bh = (rw - 16) / 2;
        if (Mc.creative()) {
            btn(rx + 6, ay, bh, 19, "Automatisch bauen", Mc.singleplayer() ? Theme.BTN_GREEN : Theme.BTN_GRAY, true, g, () -> {
                if (!Mc.singleplayer()) { toast("Auto-Bau geht nur in Einzelspieler-Welten"); return; }
                BuildController.startPreview(f, false); Mc.setScreen(null);
            });
        } else {
            btn(rx + 6, ay, bh, 19, "Bau-Guide starten", Theme.BTN_BLUE, true, g, () -> {
                BuildController.startPreview(f, true); Mc.setScreen(null);
            });
        }
        boolean pinnedNow = Hud.pinned == f;
        btn(rx + 10 + bh, ay, bh, 19, pinnedNow ? "Liste angeheftet ✔" : "Liste anheften", pinnedNow ? Theme.BTN_ORANGE : Theme.BTN_PURPLE, f.materials != null, g, () -> {
            Hud.pinned = pinnedNow ? null : f;
            toast(pinnedNow ? "Liste entfernt" : "✔ Materialliste wird im Spiel angezeigt");
        });
        int by2 = bottom - 23;
        btn(rx + 6, by2, bh, 19, "◀ Zurück", Theme.BTN_GRAY, true, g, () -> sel = null);
        btn(rx + 10 + bh, by2, bh, 19, "Video-Anleitung", Theme.BTN_RED, true, g, () -> openYoutube(f));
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

    private void drawInfo(GuiGraphicsExtractor g, FarmInfo f, int x, int y, int w, int h) {
        Gfx.clip(g, x, y, x + w, y + h);
        int ty = y + 2;
        ty = section(g, "Ertrag", f.yield, x, ty, w, 0xFF46E6FF, Theme.TEXT);
        ty = section(g, "So funktioniert's", f.desc, x, ty + 5, w, 0xFFC88CFF, Theme.TEXT);
        ty = section(g, "Wichtig", f.tip, x, ty + 5, w, 0xFFFFD84A, 0xFFFFF2D0);
        if (f.loadError != null) Gfx.text(g, "§cFehler: " + f.loadError, x, ty + 5, 0xFFFFFFFF);
        Gfx.unclip(g);
    }

    private int section(GuiGraphicsExtractor g, String title, String body, int x, int y, int w, int col, int textCol) {
        List<String> lines = Gfx.wrap(body, w - 20);
        int h = 13 + lines.size() * 10;
        Gfx.round(g, x, y, x + w, y + h + 2, 4, Gfx.withAlpha(col, 0x22), Gfx.withAlpha(col, 0x0C));
        Gfx.round(g, x, y, x + 3, y + h + 2, 1, col, Gfx.darken(col, 0.4f));
        Gfx.text(g, title, x + 7, y + 3, col);
        int ty = y + 14;
        for (String l : lines) { Gfx.text(g, l, x + 7, ty, textCol); ty += 10; }
        return y + h + 2;
    }

    private void drawMaterials(GuiGraphicsExtractor g, FarmInfo f, int x, int y, int w, int h) {
        if (f.materials == null) { Gfx.text(g, "Keine Materialliste vorhanden.", x + 2, y + 4, Theme.TEXT); return; }
        Map<String, Integer> have = Mc.inventoryCounts();
        int total = 0, got = 0;
        for (Map.Entry<String, Integer> e : f.materials.entrySet()) {
            if (BlockInfo.isEntityEgg(e.getKey())) continue;
            total += e.getValue(); got += Math.min(e.getValue(), have.getOrDefault(e.getKey(), 0));
        }
        float pr = total == 0 ? 1 : got / (float) total;
        Gfx.text(g, "Du hast " + (int) (pr * 100) + "% dabei", x, y + 1, pr >= 1 ? 0xFF7CFF8C : 0xFFFFD84A);
        Gfx.round(g, x, y + 12, x + w, y + 16, 2, 0x80000000, 0x80000000);
        int fw = (int) (w * pr);
        if (fw > 2) Gfx.hgrad(g, x, y + 12, x + fw, y + 16, 0xFFFF5C8C, Gfx.lerp(0xFFFF5C8C, 0xFF7CFF8C, pr));
        int listTop = y + 21, rowH = 21;
        int visible = Math.max(1, (h - 21) / rowH);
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
            Gfx.round(g, x, ry, x + w - 4, ry + rowH - 3, 4, Gfx.withAlpha(rc, 0x22), Gfx.withAlpha(rc, 0x0C));
            Gfx.round(g, x, ry, x + 3, ry + rowH - 3, 1, rc, Gfx.darken(rc, 0.4f));
            Gfx.item(g, id, x + 6, ry + 1);
            String cnt = egg ? need + "× (wird mitgebaut)" : (ok ? "✔ " : "") + has + " / " + need;
            int cntW = Gfx.width(cnt);
            Gfx.text(g, Gfx.ellipsis(Mc.itemName(id), w - 40 - cntW), x + 27, ry + 1, 0xFFFFFFFF);
            if (!egg) Gfx.text(g, stacks(need), x + 27, ry + 10, Theme.TEXT_DIM);
            Gfx.text(g, cnt, x + w - 10 - cntW, ry + 5, rc);
        }
        Gfx.unclip(g);
        if (rows.size() > visible) {
            int sbH = h - 21, thumbH = Math.max(10, sbH * visible / rows.size());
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

    // ===================================================================== Eingabe
    private volatile boolean pendingLeft, pendingRight;
    private long lastClickMs;
    private float dragScale = 1f;

    /** Klicks werden im Zeichnen abgearbeitet, wenn alle Klickflächen dieses Bildes feststehen. */
    private void handleClicks(int mx, int my) {
        if (pendingLeft) { pendingLeft = false; click(mx, my, 0); }
        if (pendingRight) { pendingRight = false; click(mx, my, 1); }
    }

    private void click(int mx, int my, int button) {
        long t = now();
        if (t - lastClickMs < 120) return;
        lastClickMs = t;
        ripples.add(new float[]{mx, my, t});
        if (button == 1) { if (sel != null) sel = null; return; }
        for (int i = hots.size() - 1; i >= 0; i--) {
            Hot h = hots.get(i);
            if (h.in(mx, my)) {
                try { h.action().run(); } catch (Throwable ex) { ex.printStackTrace(); toast("Fehler: " + ex.getClass().getSimpleName()); }
                return;
            }
        }
        if (sel != null && sel.schematic != null && mx >= pvX && my >= pvY && mx < pvX + pvW && my < pvY + pvH) dragging = true;
    }

    @Override public boolean isMouseOver(double mx, double my) { return true; }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (curMx > 0) dragScale = (float) Math.max(0.25, Math.min(8.0, e.x() / curMx));
        if (e.button() == 1) pendingRight = true; else pendingLeft = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragging = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging) {
            yaw += (float) (dx / dragScale) * 1.6f;
            pitch = Math.max(5f, Math.min(88f, pitch + (float) (dy / dragScale)));
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double rawX, double rawY, double sx, double sy) {
        if (sel != null) {
            if (over(pvX, pvY, pvW, pvH)) zoom = Math.max(0.4f, Math.min(4f, zoom * (sy > 0 ? 1.12f : 0.89f)));
            else if (materialTab) matScroll -= (int) Math.signum(sy) * 2;
        } else {
            page = Math.max(0, page - (int) Math.signum(sy));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == Keys.ESCAPE && sel != null) { sel = null; return true; }
        if (sel == null) {
            if (k == Keys.RIGHT) { page++; return true; }
            if (k == Keys.LEFT) { page = Math.max(0, page - 1); return true; }
        } else {
            if (k == Keys.TAB) { materialTab = !materialTab; return true; }
            if (k == Keys.LEFT) { yaw -= 15; return true; }
            if (k == Keys.RIGHT) { yaw += 15; return true; }
        }
        if (FarmAtlasClient.OPEN != null && FarmAtlasClient.OPEN.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }
}
