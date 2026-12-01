package de.farmatlas.client;

import de.farmatlas.core.FarmInfo;
import de.farmatlas.core.Placement;
import de.farmatlas.core.Schematic;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Bau-Steuerung:
 *  PREVIEW – Umriss folgt deinem Blick (Partikel), B = bauen / festlegen, N = drehen, G = abbrechen
 *  GUIDE   – Überlebens-Bau-Guide: zeigt Schicht für Schicht, wo Blöcke fehlen (Schneeflocken) oder falsch sind (Flammen)
 */
public final class BuildController {
    public enum Mode { NONE, PREVIEW, GUIDE }

    public static Mode mode = Mode.NONE;
    public static FarmInfo farm;
    public static boolean forGuide;
    public static int extraRot;
    public static Placement placement;
    public static int guideLayer, guideMissing, guideWrong, guideOk;
    public static Map<String, Integer> layerNeeds = new LinkedHashMap<>();
    private static int tick;

    private static final Deque<String[]> UNDO = new ArrayDeque<>();   // {templateId, minX,minY,minZ,maxX,maxY,maxZ}

    public static void startPreview(FarmInfo f, boolean guide) {
        if (f == null || f.schematic == null) return;
        farm = f; forGuide = guide; extraRot = 0; mode = Mode.PREVIEW;
        Mc.say("§b❄ Farm-Atlas: §f" + f.name + " §7– schau dorthin, wo die Farm hin soll. §e"
                + FarmAtlasClient.keyName(FarmAtlasClient.CONFIRM) + "§7 = " + (guide ? "Platz festlegen" : "bauen") + ", §e"
                + FarmAtlasClient.keyName(FarmAtlasClient.ROTATE) + "§7 = drehen, §e" + FarmAtlasClient.keyName(FarmAtlasClient.CANCEL) + "§7 = abbrechen");
    }

    public static void cancel() {
        if (mode != Mode.NONE) Mc.actionbar("§7Farm-Atlas: abgebrochen");
        mode = Mode.NONE; placement = null;
    }

    public static void rotate() { if (mode == Mode.PREVIEW) extraRot = (extraRot + 1) & 3; }

    public static void confirm() {
        if (mode != Mode.PREVIEW || placement == null) return;
        if (forGuide) {
            mode = Mode.GUIDE; guideLayer = 0; skipEmptyLayers();
            Mc.say("§b❄ Bau-Guide gestartet! §fSchneeflocken §7= hier fehlt ein Block, §6Flammen §7= falscher Block. "
                    + "§e" + FarmAtlasClient.keyName(FarmAtlasClient.ROTATE) + "§7 = Schicht überspringen, §e" + FarmAtlasClient.keyName(FarmAtlasClient.CANCEL) + "§7 = beenden.");
        } else {
            build();
        }
    }

    // ------------------------------------------------------------------
    public static void tick() {
        if (mode == Mode.NONE || !Mc.inWorld()) return;
        tick++;
        Schematic s = farm.schematic;
        if (mode == Mode.PREVIEW) {
            placement = computePlacement(s);
            if (tick % 3 == 0) outline(placement);
        } else if (mode == Mode.GUIDE) {
            if (tick % 8 == 0) guideScan(true);
        }
    }

    private static Placement computePlacement(Schematic s) {
        int facing = (Placement.facingFromYaw(Mc.yaw()) + extraRot) & 3;
        int[] base;
        int[] hit = Mc.lookedBlock();
        if (hit != null) {
            base = new int[]{hit[0], hit[1] + 1, hit[2]};
            if (hit[3] != 1) { // nicht von oben angeschaut: auf den Boden davor
                base = new int[]{hit[0], hit[1], hit[2]};
            }
            int[] f = Placement.forward(facing);
            base[0] += f[0]; base[2] += f[1];
        } else {
            int[] p = Mc.playerBlock();
            int[] f = Placement.forward(facing);
            base = new int[]{p[0] + f[0] * 3, p[1], p[2] + f[1] * 3};
        }
        return Placement.frontCenter(base[0], base[1], base[2], facing, s.sx, s.sy, s.sz);
    }

    private static void outline(Placement p) {
        int[] b = p.box();
        double x1 = b[0], y1 = b[1], z1 = b[2], x2 = b[3] + 1, y2 = b[4] + 1, z2 = b[5] + 1;
        double len = 2 * ((x2 - x1) + (z2 - z1)) * 2 + 4 * (y2 - y1);
        double step = Math.max(0.5, len / 180.0);
        for (double x = x1; x <= x2; x += step) for (double y : new double[]{y1, y2}) for (double z : new double[]{z1, z2}) Mc.particle("rod", x, y, z);
        for (double z = z1; z <= z2; z += step) for (double y : new double[]{y1, y2}) for (double x : new double[]{x1, x2}) Mc.particle("rod", x, y, z);
        for (double y = y1; y <= y2; y += step) for (double x : new double[]{x1, x2}) for (double z : new double[]{z1, z2}) Mc.particle("rod", x, y, z);
        // Vorderseite (wo der Spieler steht) mit Schneeflocken markieren
        int[] a = p.world(0, 0, 0), c = p.world(p.sx - 1, 0, 0);
        for (double t = 0; t <= 1.0; t += 0.25) Mc.particle("snow", a[0] + 0.5 + (c[0] - a[0]) * t, y1 + 0.2, a[2] + 0.5 + (c[2] - a[2]) * t);
    }

    // ------------------------------------------------------------------
    private static void build() {
        if (!Mc.singleplayer()) {
            Mc.say("§c❄ Automatisch bauen geht nur in Einzelspieler-Welten (mit Cheats). §7Auf Servern nutze den Bau-Guide.");
            mode = Mode.NONE; return;
        }
        if (!Mc.creative()) { Mc.say("§c❄ Automatisch bauen geht nur im Kreativmodus."); mode = Mode.NONE; return; }
        Placement p = placement;
        try {
            Path gen = Mc.generatedDir();
            // 1) Rückgängig-Kopie der Gegend speichern
            int[] box = p.box();
            Schematic undo = snapshot(box);
            String undoId = "undo_" + Long.toString(System.currentTimeMillis(), 36);
            writeTemplate(gen, undoId, undo.toStructureNbt());
            UNDO.push(new String[]{undoId, "" + box[0], "" + box[1], "" + box[2], "" + box[3], "" + box[4], "" + box[5]});
            while (UNDO.size() > 10) UNDO.removeLast();
            // 2) Farm speichern und bauen
            String tid = templateId(farm);
            writeTemplate(gen, tid, farm.schematic.toStructureNbt());
            Mc.command("place template farmatlas:" + tid + " " + p.ox + " " + p.oy + " " + p.oz + " " + p.rotationName());
            Mc.say("§a❄ " + farm.name + " gebaut! §7(" + farm.blockCount + " Blöcke)  §e"
                    + FarmAtlasClient.keyName(FarmAtlasClient.UNDO) + "§7 = rückgängig");
        } catch (Exception e) {
            Mc.say("§c❄ Bauen fehlgeschlagen: " + e.getMessage());
        }
        mode = Mode.NONE;
    }

    public static void undo() {
        String[] u = UNDO.poll();
        if (u == null) { Mc.actionbar("§7Nichts zum Rückgängig machen"); return; }
        int x1 = Integer.parseInt(u[1]), y1 = Integer.parseInt(u[2]), z1 = Integer.parseInt(u[3]);
        int x2 = Integer.parseInt(u[4]), y2 = Integer.parseInt(u[5]), z2 = Integer.parseInt(u[6]);
        Mc.command("kill @e[type=!player,x=" + x1 + ",y=" + y1 + ",z=" + z1 + ",dx=" + (x2 - x1) + ",dy=" + (y2 - y1) + ",dz=" + (z2 - z1) + "]");
        Mc.command("place template farmatlas:" + u[0] + " " + x1 + " " + y1 + " " + z1);
        Mc.say("§e❄ Rückgängig gemacht. §7(Kisten-Inhalte von vorher kommen nicht zurück)");
    }

    private static String templateId(FarmInfo f) {
        Schematic s = f.schematic;
        int h = Arrays.hashCode(s.blocks) * 31 + s.palette.size();
        return f.id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_") + "_" + Integer.toHexString(h);
    }

    private static void writeTemplate(Path gen, String id, byte[] data) throws Exception {
        for (String folder : new String[]{"structures", "structure"}) {
            Path d = gen.resolve("farmatlas").resolve(folder);
            Files.createDirectories(d);
            Files.write(d.resolve(id + ".nbt"), data);
        }
    }

    /** Liest die Blöcke in der Box aus der Welt (für Rückgängig). */
    private static Schematic snapshot(int[] b) {
        Schematic s = new Schematic(b[3] - b[0] + 1, b[4] - b[1] + 1, b[5] - b[2] + 1);
        for (int y = 0; y < s.sy; y++) for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            String str = Mc.blockStateString(b[0] + x, b[1] + y, b[2] + z);
            s.blocks[s.idx(x, y, z)] = s.addState(parseState(str));
        }
        return s;
    }

    static Schematic.State parseState(String str) {
        // "Block{minecraft:hopper}[enabled=true,facing=down]"
        int a = str.indexOf('{'), b = str.indexOf('}');
        String name = a >= 0 && b > a ? str.substring(a + 1, b) : "minecraft:air";
        Map<String, String> props = new LinkedHashMap<>();
        int o = str.indexOf('[', Math.max(0, b));
        if (o >= 0 && str.endsWith("]")) {
            for (String kv : str.substring(o + 1, str.length() - 1).split(",")) {
                int e = kv.indexOf('=');
                if (e > 0) props.put(kv.substring(0, e).trim(), kv.substring(e + 1).trim());
            }
        }
        return new Schematic.State(name, props);
    }

    // ------------------------------------------------------------------
    private static boolean layerHasBlocks(int y) {
        Schematic s = farm.schematic;
        for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) if (s.solidAt(x, y, z)) return true;
        return false;
    }
    private static void skipEmptyLayers() {
        while (guideLayer < farm.schematic.sy && !layerHasBlocks(guideLayer)) guideLayer++;
    }

    public static void nextLayer() {
        if (mode != Mode.GUIDE) return;
        guideLayer++; skipEmptyLayers();
        if (guideLayer >= farm.schematic.sy) finishGuide(); else Mc.actionbar("§bSchicht " + (guideLayer + 1));
    }

    private static void finishGuide() {
        StringBuilder ents = new StringBuilder();
        for (Map.Entry<String, Integer> e : farm.schematic.entityCounts.entrySet())
            ents.append(" ").append(e.getValue()).append("× ").append(Mc.itemName(de.farmatlas.core.BlockInfo.itemForEntity(e.getKey())));
        Mc.say("§a❄❄❄ " + farm.name + " ist fertig! " + (ents.length() > 0 ? "§7Vergiss nicht:" + ents : ""));
        mode = Mode.NONE;
    }

    private static void guideScan(boolean particles) {
        Schematic s = farm.schematic;
        Placement p = placement;
        int y = guideLayer;
        int missing = 0, wrong = 0, ok = 0, shown = 0;
        Map<String, Integer> needs = new LinkedHashMap<>();
        for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            Schematic.State st = s.at(x, y, z);
            if (st == null || st.isAir()) continue;
            int[] w = p.world(x, y, z);
            String actual = Mc.blockId(w[0], w[1], w[2]);
            if (actual.equals(st.name) || (st.name.endsWith("water") && actual.endsWith("water"))) { ok++; continue; }
            boolean empty = actual.endsWith(":air") || actual.endsWith("cave_air") || actual.endsWith("short_grass") || actual.endsWith(":snow");
            if (empty) missing++; else wrong++;
            String item = de.farmatlas.core.BlockInfo.itemFor(st.name, st.props);
            if (item != null) needs.merge(item, 1, Integer::sum);
            if (particles && shown < 160) {
                Mc.particle(empty ? "snow" : "wrong", w[0] + 0.5, w[1] + 0.5, w[2] + 0.5);
                shown++;
            }
        }
        guideMissing = missing; guideWrong = wrong; guideOk = ok; layerNeeds = needs;
        if (missing == 0 && wrong == 0) {
            Mc.actionbar("§a✔ Schicht " + (y + 1) + " fertig!");
            guideLayer++; skipEmptyLayers();
            if (guideLayer >= s.sy) finishGuide();
        }
    }
}
