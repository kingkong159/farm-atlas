package de.farmatlas.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Kleiner, eigener NBT-Leser/-Schreiber (ohne Minecraft-Klassen),
 * damit Schematics unabhängig von Minecraft-Versionen gelesen werden können.
 * Compound = LinkedHashMap<String,Object>, Liste = NbtList, Zahlen = Byte/Short/Integer/Long/Float/Double,
 * Arrays = byte[]/int[]/long[], Text = String.
 */
public final class Nbt {
    private Nbt() {}

    public static final class NbtList extends ArrayList<Object> {
        public byte type;
        public NbtList(byte type) { this.type = type; }
    }

    // ---------------- Lesen ----------------
    public static Map<String, Object> readFile(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return read(in); }
    }

    public static Map<String, Object> read(InputStream raw) throws IOException {
        BufferedInputStream bin = new BufferedInputStream(raw);
        bin.mark(2);
        int b1 = bin.read(), b2 = bin.read();
        bin.reset();
        InputStream in = (b1 == 0x1f && b2 == 0x8b) ? new GZIPInputStream(bin) : bin;
        DataInputStream d = new DataInputStream(new BufferedInputStream(in));
        byte t = d.readByte();
        if (t != 10) throw new IOException("Kein NBT-Compound (Typ " + t + ")");
        d.readUTF();
        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) readPayload(d, (byte) 10, 0);
        return m;
    }

    private static Object readPayload(DataInputStream d, byte t, int depth) throws IOException {
        if (depth > 512) throw new IOException("NBT zu tief verschachtelt");
        switch (t) {
            case 1: return d.readByte();
            case 2: return d.readShort();
            case 3: return d.readInt();
            case 4: return d.readLong();
            case 5: return d.readFloat();
            case 6: return d.readDouble();
            case 7: { int n = d.readInt(); byte[] a = new byte[n]; d.readFully(a); return a; }
            case 8: return d.readUTF();
            case 9: {
                byte et = d.readByte(); int n = d.readInt();
                NbtList l = new NbtList(et);
                for (int i = 0; i < n; i++) l.add(readPayload(d, et, depth + 1));
                return l;
            }
            case 10: {
                Map<String, Object> m = new LinkedHashMap<>();
                while (true) {
                    byte tt = d.readByte();
                    if (tt == 0) return m;
                    String k = d.readUTF();
                    m.put(k, readPayload(d, tt, depth + 1));
                }
            }
            case 11: { int n = d.readInt(); int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = d.readInt(); return a; }
            case 12: { int n = d.readInt(); long[] a = new long[n]; for (int i = 0; i < n; i++) a[i] = d.readLong(); return a; }
            default: throw new IOException("Unbekannter NBT-Typ " + t);
        }
    }

    // ---------------- Schreiben ----------------
    public static byte[] writeGzip(Map<String, Object> root) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream d = new DataOutputStream(new GZIPOutputStream(bos))) {
            d.writeByte(10); d.writeUTF("");
            writePayload(d, root);
        }
        return bos.toByteArray();
    }

    static byte typeOf(Object o) {
        if (o instanceof Byte) return 1; if (o instanceof Short) return 2; if (o instanceof Integer) return 3;
        if (o instanceof Long) return 4; if (o instanceof Float) return 5; if (o instanceof Double) return 6;
        if (o instanceof byte[]) return 7; if (o instanceof String) return 8; if (o instanceof NbtList) return 9;
        if (o instanceof List) return 9; if (o instanceof Map) return 10; if (o instanceof int[]) return 11;
        if (o instanceof long[]) return 12;
        throw new IllegalArgumentException("Typ nicht unterstützt: " + o);
    }

    @SuppressWarnings("unchecked")
    private static void writePayload(DataOutputStream d, Object o) throws IOException {
        switch (typeOf(o)) {
            case 1: d.writeByte((Byte) o); break;
            case 2: d.writeShort((Short) o); break;
            case 3: d.writeInt((Integer) o); break;
            case 4: d.writeLong((Long) o); break;
            case 5: d.writeFloat((Float) o); break;
            case 6: d.writeDouble((Double) o); break;
            case 7: { byte[] a = (byte[]) o; d.writeInt(a.length); d.write(a); break; }
            case 8: d.writeUTF((String) o); break;
            case 9: {
                List<Object> l = (List<Object>) o;
                byte et = l.isEmpty() ? (o instanceof NbtList ? ((NbtList) o).type : 0) : typeOf(l.get(0));
                if (l.isEmpty()) et = 0;
                d.writeByte(et); d.writeInt(l.size());
                for (Object e : l) writePayload(d, e);
                break;
            }
            case 10: {
                for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) {
                    d.writeByte(typeOf(e.getValue())); d.writeUTF(e.getKey()); writePayload(d, e.getValue());
                }
                d.writeByte(0); break;
            }
            case 11: { int[] a = (int[]) o; d.writeInt(a.length); for (int v : a) d.writeInt(v); break; }
            case 12: { long[] a = (long[]) o; d.writeInt(a.length); for (long v : a) d.writeLong(v); break; }
        }
    }

    // ---------------- Hilfen ----------------
    @SuppressWarnings("unchecked")
    public static Map<String, Object> comp(Map<String, Object> m, String k) {
        Object o = m == null ? null : m.get(k);
        return o instanceof Map ? (Map<String, Object>) o : null;
    }
    public static List<Object> list(Map<String, Object> m, String k) {
        Object o = m == null ? null : m.get(k);
        return o instanceof List ? (List<Object>) (List<?>) o : Collections.emptyList();
    }
    public static int num(Map<String, Object> m, String k, int def) {
        Object o = m == null ? null : m.get(k);
        return o instanceof Number ? ((Number) o).intValue() : def;
    }
    public static String str(Map<String, Object> m, String k, String def) {
        Object o = m == null ? null : m.get(k);
        return o instanceof String ? (String) o : def;
    }
    public static String utf8(byte[] b) { return new String(b, StandardCharsets.UTF_8); }
}
