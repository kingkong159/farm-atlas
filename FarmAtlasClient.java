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

import java.io.File;

public final class FarmAtlasClient implements ClientModInitializer {
    public static KeyMapping OPEN, MATERIALS, CONFIRM, ROTATE, CANCEL, UNDO;
    public static File SCHEMATIC_DIR;

    @Override
    public void onInitializeClient() {
        SCHEMATIC_DIR = FabricLoader.getInstance().getConfigDir().resolve("farmatlas").resolve("schematics").toFile();
        FarmRegistry.reload(SCHEMATIC_DIR);

        KeyMapping.Category cat = KeyMapping.Category.register(Mc.id("main"));
        OPEN = key("open", Keys.J, cat);
        MATERIALS = key("materials", Keys.K, cat);
        CONFIRM = key("confirm", Keys.B, cat);
        ROTATE = key("rotate", Keys.N, cat);
        CANCEL = key("cancel", Keys.G, cat);
        UNDO = key("undo", Keys.Z, cat);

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

        // „Farms“-Knopf im Inventar: rechts neben dem Inventar, unten bündig, im Farm-Atlas-Design
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            int x, y;
            if (screen instanceof CreativeModeInventoryScreen) { x = (w - 195) / 2 + 195 + 4; y = (h - 136) / 2 + 136 - BTN_H; }
            else if (screen instanceof InventoryScreen) { x = (w - 176) / 2 + 176 + 4; y = (h - 166) / 2 + 166 - BTN_H; }
            else return;
            if (x + BTN_W > w) x = w - BTN_W - 2;
            final int bx = x, by = y;
            Screens.getWidgets(screen).add(Button.builder(Component.literal("Farms"), b -> Mc.setScreen(new AtlasScreen(null, false)))
                    .bounds(bx, by, BTN_W, BTN_H).build());
            // eigenes Aussehen über den normalen Knopf malen
            ScreenEvents.afterExtract(screen).register((scr, g, mouseX, mouseY, delta) -> {
                boolean hover = mouseX >= bx && mouseY >= by && mouseX < bx + BTN_W && mouseY < by + BTN_H;
                Gfx.fade = 1f;
                Gfx.button(g, bx, by, BTN_W, BTN_H, "❄ Farms", Theme.BTN_BLUE, hover ? 1f : 0f, true, 0);
            });
        });
    }

    private static final int BTN_W = 58, BTN_H = 18;

    private static KeyMapping key(String name, int code, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.farmatlas." + name, InputConstants.Type.KEYBOARD, code, cat));
    }

    public static String keyName(KeyMapping k) {
        return k == null ? "?" : k.getTranslatedKeyMessage().getString();
    }
}
