package de.farmatlas.client;

import de.farmatlas.core.BlockInfo;
import de.farmatlas.core.FarmInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Map;

/** Anzeige im Spiel: angeheftete Materialliste, Bau-Vorschau-Hinweise und Bau-Guide. */
public final class Hud {
    private Hud() {}

    public static FarmInfo pinned;
    private static Map<String, Integer> invCache;
    private static long invTime;

    private static Map<String, Integer> inv() {
        long now = System.currentTimeMillis();
        if (invCache == null || now - invTime > 500) { invCache = Mc.inventoryCounts(); invTime = now; }
        return invCache;
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!Mc.inWorld() || Mc.mc().options.hideGui) return;
        int sw = g.guiWidth();
        float t = System.currentTimeMillis() / 50f;
        if (BuildController.mode == BuildController.Mode.PREVIEW && BuildController.farm != null) {
            String l1 = "❄ " + BuildController.farm.name + (BuildController.forGuide ? "  –  Bau-Guide" : "  –  Auto-Bau");
            String l2 = "[" + FarmAtlasClient.keyName(FarmAtlasClient.CONFIRM) + "] " + (BuildController.forGuide ? "festlegen" : "bauen")
                    + "   [" + FarmAtlasClient.keyName(FarmAtlasClient.ROTATE) + "] drehen   [" + FarmAtlasClient.keyName(FarmAtlasClient.CANCEL) + "] abbrechen";
            int w = Math.max(Gfx.width(l1), Gfx.width(l2)) + 28, x = sw / 2 - w / 2, y = 6;
            Gfx.panel(g, x, y, x + w, y + 28, 0xD0183060, 0xD0301860);
            Gfx.glassFrame(g, x, y, x + w, y + 28, Gfx.hsv((t * 0.01f) % 1f, 0.6f, 1f));
            Gfx.rainbow(g, l1, x + 10, y + 4, 1f, t, 0.45f);
            Gfx.textCenter(g, l2, sw / 2, y + 16, 0xFFE8F4FF);
        }
        if (BuildController.mode == BuildController.Mode.GUIDE && BuildController.farm != null) {
            FarmInfo f = BuildController.farm;
            int w = 150, x = 6, y = 6;
            int rows = Math.min(6, BuildController.layerNeeds.size());
            int h = 52 + rows * 18;
            Gfx.panel(g, x, y, x + w, y + h, 0xD0102850, 0xD0281450);
            Gfx.glassFrame(g, x, y, x + w, y + h, 0xFF8CE0FF);
            Gfx.text(g, Gfx.ellipsis("❄ " + f.name, w - 10), x + 6, y + 5, 0xFFFFFFFF);
            Gfx.text(g, "Schicht " + (BuildController.guideLayer + 1) + " / " + f.schematic.sy, x + 6, y + 17, 0xFF8CE0FF);
            int total = BuildController.guideOk + BuildController.guideMissing + BuildController.guideWrong;
            float pr = total == 0 ? 0 : BuildController.guideOk / (float) total;
            Gfx.rect(g, x + 6, y + 29, x + w - 6, y + 34, 0x80000000);
            Gfx.hgrad(g, x + 6, y + 29, x + 6 + (int) ((w - 12) * pr), y + 34, 0xFF40E0FF, 0xFF7CFF8C);
            Gfx.text(g, "§bfehlt " + BuildController.guideMissing + "  §6falsch " + BuildController.guideWrong, x + 6, y + 38, 0xFFFFFFFF);
            int ry = y + 50;
            int i = 0;
            for (Map.Entry<String, Integer> e : BuildController.layerNeeds.entrySet()) {
                if (i++ >= rows) break;
                Gfx.item(g, e.getKey(), x + 6, ry);
                Gfx.text(g, Gfx.ellipsis(e.getValue() + "× " + Mc.itemName(e.getKey()), w - 32), x + 26, ry + 4, 0xFFE8F4FF);
                ry += 18;
            }
        }
        if (pinned != null && pinned.materials != null && BuildController.mode != BuildController.Mode.GUIDE) {
            drawPinned(g, sw);
        }
    }

    private static void drawPinned(GuiGraphicsExtractor g, int sw) {
        Map<String, Integer> have = inv();
        int maxRows = 9;
        int rows = Math.min(maxRows, pinned.materials.size());
        int w = 160, x = 6, y = 6, h = 22 + rows * 15 + (pinned.materials.size() > maxRows ? 10 : 0);
        int col = FarmInfo.categoryColor(pinned.category);
        Gfx.panel(g, x, y, x + w, y + h, 0xC0102040, 0xC0201440);
        Gfx.glassFrame(g, x, y, x + w, y + h, col);
        Gfx.text(g, Gfx.ellipsis("✦ " + pinned.name, w - 10), x + 6, y + 5, col);
        int ry = y + 18, i = 0, done = 0;
        for (Map.Entry<String, Integer> e : pinned.materials.entrySet()) {
            int need = e.getValue(), got = have.getOrDefault(e.getKey(), 0);
            if (got >= need) done++;
            if (i++ >= maxRows) continue;
            boolean egg = BlockInfo.isEntityEgg(e.getKey());
            Gfx.item(g, e.getKey(), x + 4, ry - 2);
            String name = Gfx.ellipsis(Mc.itemName(e.getKey()), 82);
            Gfx.text(g, name, x + 22, ry + 2, 0xFFE8F4FF);
            String cnt = egg ? need + "× Tier" : Math.min(got, need) + "/" + need;
            int c = egg ? 0xFFFFC8F0 : got >= need ? 0xFF7CFF8C : got > 0 ? 0xFFFFD25C : 0xFFFF7A7A;
            Gfx.text(g, cnt, x + w - 6 - Gfx.width(cnt), ry + 2, c);
            ry += 15;
        }
        if (pinned.materials.size() > maxRows)
            Gfx.text(g, "§7+" + (pinned.materials.size() - maxRows) + " mehr  (" + done + "/" + pinned.materials.size() + " ✔)", x + 6, ry, 0xFFFFFFFF);
    }
}
