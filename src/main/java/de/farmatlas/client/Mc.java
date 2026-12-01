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

    /** Linke/rechte Maustaste gedrückt? (über Reflexion, damit es in jeder Version kompiliert) */
    public static boolean leftDown() { return mouseFlag("isLeftPressed"); }
    public static boolean rightDown() { return mouseFlag("isRightPressed"); }
    private static final Map<String, java.lang.reflect.Method> MOUSE_M = new HashMap<>();
    private static boolean mouseFlag(String name) {
        try {
            Object mh = mc().mouseHandler;
            java.lang.reflect.Method m = MOUSE_M.get(name);
            if (m == null && !MOUSE_M.containsKey(name)) {
                try { m = mh.getClass().getMethod(name); } catch (NoSuchMethodException e) { m = null; }
                MOUSE_M.put(name, m);
            }
            return m != null && (Boolean) m.invoke(mh);
        } catch (Throwable t) { return false; }
    }

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("farmatlas", path); }
}
