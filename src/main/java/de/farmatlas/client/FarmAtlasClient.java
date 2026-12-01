package de.farmatlas.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.farmatlas.core.FarmRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.File;

public final class FarmAtlasClient implements ClientModInitializer {
    public static KeyMapping OPEN, MATERIALS, CONFIRM, ROTATE, CANCEL, UNDO;
    public static File SCHEMATIC_DIR;

    @Override
    public void onInitializeClient() {
        SCHEMATIC_DIR = FabricLoader.getInstance().getConfigDir().resolve("farmatlas").resolve("schematics").toFile();
        FarmRegistry.reload(SCHEMATIC_DIR);

        KeyMapping.Category cat = KeyMapping.Category.register(Mc.id("main"));
        OPEN = key("open", GLFW.GLFW_KEY_J, cat);
        MATERIALS = key("materials", GLFW.GLFW_KEY_K, cat);
        CONFIRM = key("confirm", GLFW.GLFW_KEY_B, cat);
        ROTATE = key("rotate", GLFW.GLFW_KEY_N, cat);
        CANCEL = key("cancel", GLFW.GLFW_KEY_G, cat);
        UNDO = key("undo", GLFW.GLFW_KEY_Z, cat);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN.consumeClick()) Mc.setScreen(new AtlasScreen(null, false));
            while (MATERIALS.consumeClick()) Mc.setScreen(new AtlasScreen(Hud.pinned != null ? Hud.pinned : AtlasScreen.lastFarm, true));
            while (CONFIRM.consumeClick()) BuildController.confirm();
            while (ROTATE.consumeClick()) {
                if (BuildController.mode == BuildController.Mode.GUIDE) BuildController.nextLayer(); else BuildController.rotate();
            }
            while (CANCEL.consumeClick()) BuildController.cancel();
            while (UNDO.consumeClick()) BuildController.undo();
            BuildController.tick();
        });

        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Mc.id("hud"), (g, delta) -> Hud.render(g));

        // „Farms“-Knopf im Inventar
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            int x, y;
            if (screen instanceof CreativeModeInventoryScreen) { x = (w - 195) / 2 + 195 + 4; y = (h - 136) / 2 + 4; }
            else if (screen instanceof InventoryScreen) { x = (w - 176) / 2 + 176 + 4; y = (h - 166) / 2 + 4; }
            else return;
            if (x + 56 > w) x = w - 58;
            Screens.getButtons(screen).add(Button.builder(Component.literal("❄ Farms"), b -> Mc.setScreen(new AtlasScreen(null, false)))
                    .bounds(x, y, 56, 18).build());
        });
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.farmatlas." + name, InputConstants.Type.KEYBOARD, code, cat));
    }

    public static String keyName(KeyMapping k) {
        return k == null ? "?" : k.getTranslatedKeyMessage().getString();
    }
}
