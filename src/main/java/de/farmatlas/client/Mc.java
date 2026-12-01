package de.farmatlas.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * ALLE Stellen, an denen die Mod Minecraft-Methoden benutzt (außer Zeichnen), stehen hier gesammelt.
 * Wenn sich in einer neuen Minecraft-Version ein Name ändert, muss man nur diese Datei anpassen.
 */
public final class Mc {
    private Mc() {}

    public static Minecraft mc() { return Minecraft.getInstance(); }

    public static void setScreen(Screen s) { mc().gui.setScreen(s); }
    public static Screen screen() { return mc().gui.screen(); }

    public static boolean inWorld() { return mc().player != null && mc().level != null; }
    public static boolean creative() { return mc().player != null && mc().player.isCreative(); }
    public static boolean singleplayer() { return mc().hasSingleplayerServer() && mc().getSingleplayerServer() != null; }

    public static void say(String msg) {
        if (mc().player != null) mc().player.sendSystemMessage(Component.literal(msg));
    }
    public static void actionbar(String msg) {
        if (mc().player != null) mc().player.sendOverlayMessage(Component.literal(msg));
    }
    public static void command(String cmd) {
        if (mc().player != null) mc().player.connection.sendCommand(cmd);
    }

    public static float yaw() { return mc().player.getYRot(); }
    public static int[] playerBlock() { BlockPos p = mc().player.blockPosition(); return new int[]{p.getX(), p.getY(), p.getZ()}; }
    public static double[] playerPos() { return new double[]{mc().player.getX(), mc().player.getY(), mc().player.getZ()}; }

    /** Angeschauter Block (x,y,z,seite 0-5) oder null. Seite: 0 unten,1 oben,2 Norden,3 Süden,4 Westen,5 Osten */
    public static int[] lookedBlock() {
        if (mc().hitResult instanceof net.minecraft.world.phys.BlockHitResult bh
                && mc().hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            BlockPos p = bh.getBlockPos();
            return new int[]{p.getX(), p.getY(), p.getZ(), bh.getDirection().ordinal()};
        }
        return null;
    }

    public static String blockId(int x, int y, int z) {
        BlockState st = mc().level.getBlockState(new BlockPos(x, y, z));
        return BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
    }
    /** z.B. "Block{minecraft:hopper}[enabled=true,facing=down]" */
    public static String blockStateString(int x, int y, int z) {
        return mc().level.getBlockState(new BlockPos(x, y, z)).toString();
    }

    public static void particle(String kind, double x, double y, double z) {
        net.minecraft.core.particles.ParticleOptions p;
        switch (kind) {
            case "snow": p = net.minecraft.core.particles.ParticleTypes.SNOWFLAKE; break;
            case "wrong": p = net.minecraft.core.particles.ParticleTypes.FLAME; break;
            case "ok": p = net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER; break;
            default: p = net.minecraft.core.particles.ParticleTypes.END_ROD;
        }
        mc().level.addParticle(p, x, y, z, 0, 0, 0);
    }

    public static ItemStack stack(String id) {
        try {
            return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
        } catch (Exception e) {
            return ItemStack.EMPTY;
        }
    }
    private static final Map<String, String> NAME_CACHE = new HashMap<>();
    public static String itemName(String id) {
        return NAME_CACHE.computeIfAbsent(id, k -> {
            ItemStack s = stack(k);
            String n = s.isEmpty() ? k.substring(k.indexOf(':') + 1) : s.getHoverName().getString();
            return n;
        });
    }

    /** Wie viele Items mit dieser ID hat der Spieler im Inventar? */
    public static Map<String, Integer> inventoryCounts() {
        Map<String, Integer> m = new HashMap<>();
        if (mc().player == null) return m;
        Inventory inv = mc().player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            m.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
        }
        return m;
    }

    public static Path generatedDir() {
        return mc().getSingleplayerServer().getWorldPath(LevelResource.GENERATED_DIR);
    }

    public static void copy(String text) { mc().keyboardHandler.setClipboard(text); }

    public static void openUrl(String url) {
        // Über Reflexion, weil sich der Methodenname je nach Version ändert
        try {
            Object os = net.minecraft.util.Util.getPlatform();
            for (java.lang.reflect.Method m : os.getClass().getMethods()) {
                if (!m.getName().toLowerCase().startsWith("open") || m.getParameterCount() != 1) continue;
                Class<?> pt = m.getParameterTypes()[0];
                if (pt == String.class) { m.invoke(os, url); return; }
                if (pt == java.net.URI.class) { m.invoke(os, java.net.URI.create(url)); return; }
            }
        } catch (Throwable ignored) { }
        copy(url);
    }

    // ---------- Maustasten direkt abfragen (unabhängig von Minecraft-Ereignissen) ----------
    public static String mouseInfo = "";
    /** true, sobald die direkte Abfrage einmal „gedrückt“ gemeldet hat (dann ist sie verlässlich) */
    public static boolean pollWorks;
    public static boolean leftDown() { return button(0, "isLeftPressed"); }
    public static boolean rightDown() { return button(1, "isRightPressed"); }

    private static java.lang.reflect.Method glfwGet;
    private static long windowHandle;
    private static boolean glfwTried;
    private static final Map<String, java.lang.reflect.Method> MOUSE_M = new HashMap<>();

    private static boolean button(int glfwButton, String mhName) {
        boolean viaGlfw = glfw(glfwButton);
        boolean viaMh = false;
        try {
            Object mh = mc().mouseHandler;
            java.lang.reflect.Method m = MOUSE_M.get(mhName);
            if (m == null && !MOUSE_M.containsKey(mhName)) {
                try { m = mh.getClass().getMethod(mhName); } catch (NoSuchMethodException e) { m = null; }
                MOUSE_M.put(mhName, m);
            }
            viaMh = m != null && (Boolean) m.invoke(mh);
        } catch (Throwable ignored) { }
        if (glfwButton == 0) mouseInfo = "GLFW:" + (glfwGet != null ? (viaGlfw ? "AN" : "aus") : "fehlt")
                + "  MH:" + (MOUSE_M.get(mhName) != null ? (viaMh ? "AN" : "aus") : "fehlt");
        if (viaGlfw || viaMh) pollWorks = true;
        return viaGlfw || viaMh;
    }

    /** GLFW über Reflexion: glfwGetMouseButton(fenster, taste) == 1 */
    private static boolean glfw(int btn) {
        try {
            if (!glfwTried) {
                glfwTried = true;
                Class<?> c = Class.forName("org.lwjgl.glfw.GLFW");
                glfwGet = c.getMethod("glfwGetMouseButton", long.class, int.class);
                windowHandle = findWindowHandle();
                if (windowHandle == 0) glfwGet = null;
            }
            if (glfwGet == null) return false;
            return ((Integer) glfwGet.invoke(null, windowHandle, btn)) == 1;
        } catch (Throwable t) { glfwGet = null; return false; }
    }

    private static long findWindowHandle() {
        try {
            Object win = null;
            for (String n : new String[]{"getWindow", "window"}) {
                try { win = mc().getClass().getMethod(n).invoke(mc()); if (win != null) break; } catch (Throwable ignored) { }
            }
            if (win == null) return 0;
            for (String n : new String[]{"handle", "getWindow", "getHandle", "window"}) {
                try {
                    java.lang.reflect.Method m = win.getClass().getMethod(n);
                    if (m.getReturnType() == long.class) return (Long) m.invoke(win);
                } catch (Throwable ignored) { }
            }
            for (java.lang.reflect.Method m : win.getClass().getMethods()) {
                if (m.getParameterCount() == 0 && m.getReturnType() == long.class) {
                    String n = m.getName().toLowerCase();
                    if (n.contains("handle") || n.equals("window")) return (Long) m.invoke(win);
                }
            }
            for (java.lang.reflect.Field f : win.getClass().getDeclaredFields()) {
                if (f.getType() == long.class && f.getName().toLowerCase().contains("handle")) { f.setAccessible(true); return f.getLong(win); }
            }
        } catch (Throwable ignored) { }
        return 0;
    }

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("farmatlas", path); }
}
