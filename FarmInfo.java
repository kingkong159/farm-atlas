package de.farmatlas.core;

import java.io.File;
import java.util.LinkedHashMap;

/** Eine Farm im Atlas: Infos + (wenn vorhanden) der Bauplan. */
public final class FarmInfo {
    public String id, name, shortName, icon, category, auto, yield, desc, tip, creator, search, output;
    public int difficulty;
    /** true = Bauplan ist eingebaut oder importiert, kann gebaut werden */
    public boolean buildable;
    public boolean imported;
    public File file;               // bei importierten Schematics
    public Schematic schematic;     // wird beim ersten Öffnen geladen
    public String loadError;

    public int blockCount = -1;
    public LinkedHashMap<String, Integer> materials;

    public void attach(Schematic s) {
        this.schematic = s;
        this.blockCount = s.countBlocks();
        this.materials = s.materials();
    }

    public String sizeText() {
        return schematic == null ? "?" : schematic.sx + "×" + schematic.sy + "×" + schematic.sz;
    }

    public static int categoryColor(String cat) {
        if (cat == null) return 0xFF8CE0FF;
        switch (cat) {
            case "Ressourcen": return 0xFF5CE1FF;
            case "Essen": return 0xFFFFC23C;
            case "Tiere": return 0xFFFF8CC8;
            case "Mobs & XP": return 0xFFB06CFF;
            case "Technik": return 0xFFFF6C5C;
            case "Winter": return 0xFFE8F6FF;
            case "Importiert": return 0xFF7CFF8C;
            default: return 0xFF8CE0FF;
        }
    }
}
