package de.farmatlas.client;

/** Farbwelt „Polarnacht“: dunkles Nachtblau, Eis-Türkis und kräftige Kategorie-Verläufe. */
public final class Theme {
    private Theme() {}

    public static final int BG_TOP = 0xF00B1026, BG_BOTTOM = 0xF0241046;
    public static final int TEXT = 0xFFF2F8FF, TEXT_DIM = 0xFF9DB0D0, ICE = 0xFF8CE8FF;

    public static final int[] TITLE = {0xFFB8F4FF, 0xFF8CC8FF, 0xFFC8A0FF, 0xFFFFA8E0, 0xFFB8F4FF};
    public static final int[] RAINBOW = {0xFF5CF0FF, 0xFF5C8CFF, 0xFFB46CFF, 0xFFFF6CC8, 0xFFFFB45C, 0xFF7CFF8C, 0xFF5CF0FF};

    public static final int[] BTN_GREEN = {0xFF3CE896, 0xFF13A86A};
    public static final int[] BTN_BLUE = {0xFF4CB8FF, 0xFF2A62E0};
    public static final int[] BTN_PURPLE = {0xFFB07CFF, 0xFF6A3CD8};
    public static final int[] BTN_RED = {0xFFFF6A7A, 0xFFD0263E};
    public static final int[] BTN_ORANGE = {0xFFFFC85C, 0xFFF07A1E};
    public static final int[] BTN_GRAY = {0xFF5C6A8C, 0xFF384260};

    /** Zwei Farben pro Kategorie (Verlauf). */
    public static int[] cat(String c) {
        if (c == null) return new int[]{0xFF5CF0FF, 0xFF5C8CFF};
        switch (c) {
            case "Ressourcen": return new int[]{0xFF46E6FF, 0xFF2E7CFF};
            case "Essen": return new int[]{0xFFFFD84A, 0xFFFF8A1E};
            case "Tiere": return new int[]{0xFFFF9AD6, 0xFFE0408C};
            case "Mobs & XP": return new int[]{0xFFC88CFF, 0xFF7438F0};
            case "Technik": return new int[]{0xFFFF8C6C, 0xFFE8304C};
            case "Winter": return new int[]{0xFFF4FBFF, 0xFF8CC8FF};
            case "Importiert": return new int[]{0xFF8CFFA0, 0xFF1EB46C};
            default: return new int[]{0xFF8CF0FF, 0xFFC88CFF};   // „Alle“
        }
    }

    public static int diffColor(int d) {
        switch (Math.max(1, Math.min(5, d))) {
            case 1: return 0xFF5CFF9A;
            case 2: return 0xFFB4FF5C;
            case 3: return 0xFFFFD24A;
            case 4: return 0xFFFF8A3C;
            default: return 0xFFFF4A6A;
        }
    }
    public static String diffName(int d) {
        switch (Math.max(1, Math.min(5, d))) {
            case 1: return "Sehr leicht"; case 2: return "Leicht"; case 3: return "Mittel"; case 4: return "Schwer"; default: return "Profi";
        }
    }
}
