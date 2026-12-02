package de.farmatlas.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Ein Bauplan: Größe, Palette (Blockzustände) und für jede Position ein Palettenindex.
 * Liest Minecraft-Strukturen (.nbt), Litematica (.litematic) und Sponge/WorldEdit (.schem).
 */
public final class Schematic {
    public static final class State {
        public final String name;                 // z.B. minecraft:hopper
        public final Map<String, String> props;   // z.B. facing=west
        public State(String name, Map<String, String> props) { this.name = name; this.props = props == null ? new LinkedHashMap<>() : props; }
        public boolean isAir() { return name.equals("minecraft:air") || name.equals("minecraft:cave_air") || name.equals("minecraft:void_air") || name.equals("minecraft:structure_void"); }
        public String key() { return name + props; }
    }

    public final int sx, sy, sz;
    public final List<State> palette = new ArrayList<>();
    public final int[] blocks;      // Index in palette, -1 = nichts (nicht platzieren)
    public final Map<String, Integer> entityCounts = new LinkedHashMap<>();
    public int dataVersion = 4325;
    public List<Object> rawEntities = new ArrayList<>();          // Struktur-Format: {pos, blockPos, nbt}
    public final Map<Integer, Map<String, Object>> blockNbt = new HashMap<>();   // Kisten, Werfer, Crafter …

    /** Dinge, die nur zufällig im Bauplan gelandet sind (herumliegende Items, Pfeile, XP …). */
    static boolean ignoredEntity(String id) {
        if (id == null) return true;
        switch (id) {
            case "minecraft:item": case "minecraft:experience_orb": case "minecraft:arrow": case "minecraft:spectral_arrow":
            case "minecraft:trident": case "minecraft:snowball": case "minecraft:egg": case "minecraft:falling_block":
            case "minecraft:tnt": case "minecraft:lightning_bolt": case "minecraft:area_effect_cloud": case "minecraft:fishing_bobber":
            case "minecraft:ender_pearl": case "minecraft:eye_of_ender": case "minecraft:firework_rocket": case "minecraft:wind_charge":
            case "minecraft:small_fireball": case "minecraft:fireball": case "minecraft:player": case "minecraft:magma_cube":
                return true;
            default: return false;
        }
    }

    static Map<String, Object> cleanEntityNbt(Map<String, Object> e) {
        Map<String, Object> n = new LinkedHashMap<>(e);
        n.remove("UUID"); n.remove("UUIDMost"); n.remove("UUIDLeast");
        return n;
    }

    static Map<String, Object> cleanBlockNbt(Map<String, Object> t) {
        Map<String, Object> n = new LinkedHashMap<>(t);
        n.remove("x"); n.remove("y"); n.remove("z");
        return n;
    }

    public Schematic(int sx, int sy, int sz) {
        this.sx = sx; this.sy = sy; this.sz = sz;
        this.blocks = new int[sx * sy * sz];
        Arrays.fill(blocks, -1);
    }

    public int idx(int x, int y, int z) { return (y * sz + z) * sx + x; }
    public State at(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) return null;
        int i = blocks[idx(x, y, z)];
        return i < 0 ? null : palette.get(i);
    }
    public boolean solidAt(int x, int y, int z) { State s = at(x, y, z); return s != null && !s.isAir(); }

    private final Map<String, Integer> pIndex = new HashMap<>();
    public int addState(State s) {
        return pIndex.computeIfAbsent(s.key(), k -> { palette.add(s); return palette.size() - 1; });
    }

    public int countBlocks() {
        int n = 0;
        for (int b : blocks) if (b >= 0 && !palette.get(b).isAir()) n++;
        return n;
    }

    /** Materialliste: Item-ID -> Anzahl (inkl. Wesen). */
    public LinkedHashMap<String, Integer> materials() {
        Map<String, Integer> m = new HashMap<>();
        for (int b : blocks) {
            if (b < 0) continue;
            State s = palette.get(b);
            if (s.isAir()) continue;
            String item = BlockInfo.itemFor(s.name, s.props);
            if (item == null) continue;
            int n = "double".equals(s.props.get("type")) && s.name.endsWith("_slab") ? 2 : 1;
            m.merge(item, n, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : entityCounts.entrySet()) {
            String item = BlockInfo.itemForEntity(e.getKey());
            if (item != null) m.merge(item, e.getValue(), Integer::sum);
        }
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> b.getValue() - a.getValue());
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : l) out.put(e.getKey(), e.getValue());
        return out;
    }

    // ---------------- Laden ----------------
    public static Schematic load(File f) throws IOException {
        String n = f.getName().toLowerCase(Locale.ROOT);
        Map<String, Object> root = Nbt.readFile(f);
        if (n.endsWith(".litematic")) return fromLitematic(root);
        if (n.endsWith(".schem") || n.endsWith(".schematic")) return fromSponge(root);
        return fromStructure(root);
    }
    public static Schematic loadStructure(InputStream in) throws IOException { return fromStructure(Nbt.read(in)); }

    @SuppressWarnings("unchecked")
    static State stateOf(Map<String, Object> p) {
        String name = Nbt.str(p, "Name", "minecraft:air");
        Map<String, String> props = new LinkedHashMap<>();
        Map<String, Object> pr = Nbt.comp(p, "Properties");
        if (pr != null) for (Map.Entry<String, Object> e : pr.entrySet()) props.put(e.getKey(), String.valueOf(e.getValue()));
        return new State(name, props);
    }

    @SuppressWarnings("unchecked")
    public static Schematic fromStructure(Map<String, Object> root) throws IOException {
        List<Object> size = Nbt.list(root, "size");
        if (size.size() != 3) throw new IOException("Struktur ohne Größe");
        Schematic s = new Schematic(((Number) size.get(0)).intValue(), ((Number) size.get(1)).intValue(), ((Number) size.get(2)).intValue());
        s.dataVersion = Nbt.num(root, "DataVersion", 4325);
        List<Object> pal = Nbt.list(root, "palette");
        if (pal.isEmpty()) { List<Object> pals = Nbt.list(root, "palettes"); if (!pals.isEmpty()) pal = (List<Object>) pals.get(0); }
        int[] map = new int[pal.size()];
        for (int i = 0; i < pal.size(); i++) map[i] = s.addState(stateOf((Map<String, Object>) pal.get(i)));
        for (Object o : Nbt.list(root, "blocks")) {
            Map<String, Object> b = (Map<String, Object>) o;
            List<Object> pos = Nbt.list(b, "pos");
            int x = ((Number) pos.get(0)).intValue(), y = ((Number) pos.get(1)).intValue(), z = ((Number) pos.get(2)).intValue();
            int st = Nbt.num(b, "state", 0);
            if (x >= 0 && y >= 0 && z >= 0 && x < s.sx && y < s.sy && z < s.sz && st < map.length) {
                s.blocks[s.idx(x, y, z)] = map[st];
                Map<String, Object> bn = Nbt.comp(b, "nbt");
                if (bn != null) s.blockNbt.put(s.idx(x, y, z), bn);
            }
        }
        for (Object o : Nbt.list(root, "entities")) {
            Map<String, Object> e = (Map<String, Object>) o;
            String id = Nbt.str(Nbt.comp(e, "nbt"), "id", null);
            if (ignoredEntity(id)) continue;
            s.entityCounts.merge(id, 1, Integer::sum);
            s.rawEntities.add(e);
        }
        return s;
    }

    /** Litematica: mehrere Regionen, Blockzustände als dicht gepackte Bits in long-Arrays. */
    @SuppressWarnings("unchecked")
    public static Schematic fromLitematic(Map<String, Object> root) throws IOException {
        Map<String, Object> regions = Nbt.comp(root, "Regions");
        if (regions == null || regions.isEmpty()) throw new IOException("Litematic ohne Regionen");
        // Gesamtgröße bestimmen
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Object ro : regions.values()) {
            Map<String, Object> r = (Map<String, Object>) ro;
            int[] pos = vec(Nbt.comp(r, "Position")), size = vec(Nbt.comp(r, "Size"));
            for (int a = 0; a < 3; a++) {
                int lo = Math.min(pos[a], pos[a] + size[a] + (size[a] < 0 ? 1 : -1));
                int hi = Math.max(pos[a], pos[a] + size[a] + (size[a] < 0 ? 1 : -1));
                if (a == 0) { minX = Math.min(minX, lo); maxX = Math.max(maxX, hi); }
                if (a == 1) { minY = Math.min(minY, lo); maxY = Math.max(maxY, hi); }
                if (a == 2) { minZ = Math.min(minZ, lo); maxZ = Math.max(maxZ, hi); }
            }
        }
        Schematic s = new Schematic(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
        s.dataVersion = Nbt.num(root, "MinecraftDataVersion", 4325);
        for (Object ro : regions.values()) {
            Map<String, Object> r = (Map<String, Object>) ro;
            int[] pos = vec(Nbt.comp(r, "Position")), size = vec(Nbt.comp(r, "Size"));
            int ax = Math.abs(size[0]), ay = Math.abs(size[1]), az = Math.abs(size[2]);
            int ox = Math.min(pos[0], pos[0] + size[0] + (size[0] < 0 ? 1 : -1)) - minX;
            int oy = Math.min(pos[1], pos[1] + size[1] + (size[1] < 0 ? 1 : -1)) - minY;
            int oz = Math.min(pos[2], pos[2] + size[2] + (size[2] < 0 ? 1 : -1)) - minZ;
            List<Object> pal = Nbt.list(r, "BlockStatePalette");
            int[] map = new int[pal.size()];
            for (int i = 0; i < pal.size(); i++) map[i] = s.addState(stateOf((Map<String, Object>) pal.get(i)));
            Object ls = r.get("BlockStates");
            if (!(ls instanceof long[])) continue;
            long[] data = (long[]) ls;
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pal.size() - 1)));
            long mask = (1L << bits) - 1;
            long total = (long) ax * ay * az;
            for (long i = 0; i < total; i++) {
                long bitIndex = i * bits;
                int start = (int) (bitIndex >> 6), off = (int) (bitIndex & 63);
                if (start >= data.length) break;
                long v = data[start] >>> off;
                if (off + bits > 64 && start + 1 < data.length) v |= data[start + 1] << (64 - off);
                int id = (int) (v & mask);
                int x = (int) (i % ax), z = (int) ((i / ax) % az), y = (int) (i / ((long) ax * az));
                if (id < map.length) s.blocks[s.idx(ox + x, oy + y, oz + z)] = map[id];
            }
            for (Object to : Nbt.list(r, "TileEntities")) {
                Map<String, Object> t = (Map<String, Object>) to;
                int tx = Nbt.num(t, "x", -1), ty = Nbt.num(t, "y", -1), tz = Nbt.num(t, "z", -1);
                if (tx < 0 || ty < 0 || tz < 0 || tx >= ax || ty >= ay || tz >= az) continue;
                s.blockNbt.put(s.idx(ox + tx, oy + ty, oz + tz), cleanBlockNbt(t));
            }
            for (Object eo : Nbt.list(r, "Entities")) {
                Map<String, Object> e = (Map<String, Object>) eo;
                String id = Nbt.str(e, "id", null);
                if (ignoredEntity(id)) continue;
                List<Object> p = Nbt.list(e, "Pos");
                if (p.size() != 3) continue;
                // Litematica: Wesen-Position relativ zum Ursprung der Region (nicht zur kleinsten Ecke)
                double ex = ((Number) p.get(0)).doubleValue() + pos[0] - minX, ey = ((Number) p.get(1)).doubleValue() + pos[1] - minY, ez = ((Number) p.get(2)).doubleValue() + pos[2] - minZ;
                if (ex < 0 || ey < 0 || ez < 0 || ex > s.sx || ey > s.sy || ez > s.sz) continue;
                Map<String, Object> se = new LinkedHashMap<>();
                Nbt.NbtList epos = new Nbt.NbtList((byte) 6); epos.add(ex); epos.add(ey); epos.add(ez);
                Nbt.NbtList bp = new Nbt.NbtList((byte) 3); bp.add((int) Math.floor(ex)); bp.add((int) Math.floor(ey)); bp.add((int) Math.floor(ez));
                se.put("pos", epos); se.put("blockPos", bp); se.put("nbt", cleanEntityNbt(e));
                s.rawEntities.add(se);
                s.entityCounts.merge(id, 1, Integer::sum);
            }
        }
        return s;
    }

    /** Sponge/WorldEdit .schem (Version 2 und 3). */
    @SuppressWarnings("unchecked")
    public static Schematic fromSponge(Map<String, Object> root) throws IOException {
        Map<String, Object> r = Nbt.comp(root, "Schematic");
        if (r == null) r = root;
        int w = Nbt.num(r, "Width", 0) & 0xFFFF, h = Nbt.num(r, "Height", 0) & 0xFFFF, l = Nbt.num(r, "Length", 0) & 0xFFFF;
        if (w == 0 || h == 0 || l == 0) throw new IOException("Leeres Schematic");
        Map<String, Object> palC; Object dataO;
        Map<String, Object> blocksC = Nbt.comp(r, "Blocks");
        if (blocksC != null) { palC = Nbt.comp(blocksC, "Palette"); dataO = blocksC.get("Data"); }
        else { palC = Nbt.comp(r, "Palette"); dataO = r.get("BlockData"); }
        if (palC == null || !(dataO instanceof byte[])) throw new IOException("Schematic-Format nicht erkannt");
        Schematic s = new Schematic(w, h, l);
        s.dataVersion = Nbt.num(r, "DataVersion", 4325);
        Map<Integer, Integer> map = new HashMap<>();
        for (Map.Entry<String, Object> e : palC.entrySet()) map.put(((Number) e.getValue()).intValue(), s.addState(parseStateString(e.getKey())));
        byte[] data = (byte[]) dataO;
        int i = 0, p = 0, total = w * h * l;
        while (i < data.length && p < total) {
            int value = 0, shift = 0, b;
            do { b = data[i++]; value |= (b & 0x7F) << shift; shift += 7; } while ((b & 0x80) != 0 && i < data.length);
            int x = p % w, z = (p / w) % l, y = p / (w * l);
            Integer st = map.get(value);
            if (st != null) s.blocks[s.idx(x, y, z)] = st;
            p++;
        }
        return s;
    }

    static State parseStateString(String s) {
        int b = s.indexOf('[');
        Map<String, String> props = new LinkedHashMap<>();
        String name = b < 0 ? s : s.substring(0, b);
        if (b >= 0 && s.endsWith("]")) {
            for (String kv : s.substring(b + 1, s.length() - 1).split(",")) {
                int e = kv.indexOf('=');
                if (e > 0) props.put(kv.substring(0, e).trim(), kv.substring(e + 1).trim());
            }
        }
        if (!name.contains(":")) name = "minecraft:" + name;
        return new State(name, props);
    }

    private static int[] vec(Map<String, Object> m) { return new int[]{Nbt.num(m, "x", 0), Nbt.num(m, "y", 0), Nbt.num(m, "z", 0)}; }

    /** Als Minecraft-Struktur (.nbt) speichern, damit /place template sie bauen kann. */
    public byte[] toStructureNbt() throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("DataVersion", Math.min(dataVersion, 4671));   // nie „aus der Zukunft“ – Minecraft rechnet ältere Daten selbst hoch
        Nbt.NbtList size = new Nbt.NbtList((byte) 3); size.add(sx); size.add(sy); size.add(sz);
        root.put("size", size);
        Nbt.NbtList pal = new Nbt.NbtList((byte) 10);
        for (State st : palette) {
            Map<String, Object> pe = new LinkedHashMap<>();
            pe.put("Name", st.name);
            if (!st.props.isEmpty()) { Map<String, Object> pr = new LinkedHashMap<>(); pr.putAll(st.props); pe.put("Properties", pr); }
            pal.add(pe);
        }
        root.put("palette", pal);
        Nbt.NbtList bl = new Nbt.NbtList((byte) 10);
        for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) {
            int i = blocks[idx(x, y, z)];
            if (i < 0) continue;
            Map<String, Object> b = new LinkedHashMap<>();
            Nbt.NbtList pos = new Nbt.NbtList((byte) 3); pos.add(x); pos.add(y); pos.add(z);
            b.put("pos", pos); b.put("state", i);
            Map<String, Object> bn = blockNbt.get(idx(x, y, z));
            if (bn != null) b.put("nbt", bn);
            bl.add(b);
        }
        root.put("blocks", bl);
        Nbt.NbtList ents = new Nbt.NbtList((byte) 10); ents.addAll(rawEntities);
        root.put("entities", ents);
        return Nbt.writeGzip(root);
    }
}
