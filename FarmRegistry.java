package de.farmatlas.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Lädt die eingebauten Farmen (farms.json + .nbt im Mod) und importierte Schematics aus dem Ordner. */
public final class FarmRegistry {
    public static final List<FarmInfo> ALL = new ArrayList<>();
    public static final String[] CATEGORIES = {"Alle", "Ressourcen", "Essen", "Tiere", "Mobs & XP", "Technik", "Winter", "Importiert"};

    public static synchronized void reload(File schematicDir) {
        ALL.clear();
        loadBuiltIn();
        if (schematicDir != null) loadImports(schematicDir);
    }

    @SuppressWarnings("unchecked")
    private static void loadBuiltIn() {
        try (InputStream in = FarmRegistry.class.getResourceAsStream("/assets/farmatlas/farms.json")) {
            if (in == null) return;
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (Object o : (List<Object>) MiniJson.parse(json)) {
                Map<String, Object> m = (Map<String, Object>) o;
                FarmInfo f = new FarmInfo();
                f.id = (String) m.get("id");
                f.name = (String) m.get("name");
                f.shortName = (String) m.get("short");
                f.icon = (String) m.get("icon");
                f.category = (String) m.get("cat");
                f.auto = (String) m.get("auto");
                f.yield = (String) m.get("yld");
                f.desc = (String) m.get("desc");
                f.tip = (String) m.get("tip");
                f.creator = (String) m.get("creator");
                f.search = (String) m.get("search");
                f.output = (String) m.get("out");
                f.difficulty = ((Number) m.get("diff")).intValue();
                f.buildable = Boolean.TRUE.equals(m.get("built"));
                if (f.buildable) {
                    try (InputStream s = FarmRegistry.class.getResourceAsStream("/data/farmatlas/structure/" + f.id + ".nbt")) {
                        if (s != null) f.attach(Schematic.loadStructure(s));
                        else { f.buildable = false; f.loadError = "Bauplan fehlt"; }
                    } catch (Exception e) { f.buildable = false; f.loadError = e.getMessage(); }
                }
                ALL.add(f);
            }
        } catch (Exception e) {
            System.err.println("[FarmAtlas] farms.json Fehler: " + e);
        }
    }

    private static void loadImports(File dir) {
        if (!dir.exists()) dir.mkdirs();
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, Comparator.comparing(File::getName));
        for (File file : files) {
            String n = file.getName().toLowerCase(Locale.ROOT);
            if (!(n.endsWith(".nbt") || n.endsWith(".litematic") || n.endsWith(".schem") || n.endsWith(".schematic"))) continue;
            FarmInfo f = new FarmInfo();
            String base = file.getName().replaceAll("\\.[^.]+$", "");
            f.id = "imp_" + base.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_") + "_" + Integer.toHexString(file.getName().hashCode() & 0xFFFF);
            f.name = base.replace('_', ' ').replace('-', ' ');
            f.shortName = f.name;
            f.icon = "minecraft:paper";
            f.category = "Importiert";
            f.auto = "Aus deinem Schematic-Ordner";
            f.yield = "–";
            f.desc = "Importiert aus " + file.getName();
            f.tip = "Eigene Schematics (.litematic, .nbt, .schem) einfach in den Ordner config/farmatlas/schematics legen.";
            f.creator = "Du";
            f.output = "Eigener Bauplan";
            f.imported = true;
            f.file = file;
            try {
                f.attach(Schematic.load(file));
                f.buildable = true;
                int blocks = f.blockCount;
                f.difficulty = blocks < 200 ? 1 : blocks < 600 ? 2 : blocks < 1500 ? 3 : blocks < 4000 ? 4 : 5;
            } catch (Exception e) {
                f.buildable = false; f.loadError = String.valueOf(e.getMessage()); f.difficulty = 3;
            }
            ALL.add(f);
        }
    }

    public static List<FarmInfo> filter(String cat, String query) {
        List<FarmInfo> out = new ArrayList<>();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        for (FarmInfo f : ALL) {
            if (cat != null && !cat.equals("Alle") && !cat.equals(f.category)) continue;
            if (!q.isEmpty() && !(f.name.toLowerCase(Locale.ROOT).contains(q) || (f.creator != null && f.creator.toLowerCase(Locale.ROOT).contains(q)))) continue;
            out.add(f);
        }
        return out;
    }

    public static FarmInfo byId(String id) {
        for (FarmInfo f : ALL) if (f.id.equals(id)) return f;
        return null;
    }
}
