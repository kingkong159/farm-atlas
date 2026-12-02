package de.farmatlas.core;

import java.util.HashMap;
import java.util.Map;

/** Welche Items braucht man für welchen Block – und welche Farbe hat er in der 3D-Vorschau. */
public final class BlockInfo {
    private BlockInfo() {}

    private static final Map<String, String> ITEM = new HashMap<>();
    static {
        String[][] m = {
            {"water", "water_bucket"}, {"lava", "lava_bucket"}, {"powder_snow", "powder_snow_bucket"},
            {"redstone_wire", "redstone"}, {"wall_torch", "torch"}, {"soul_wall_torch", "soul_torch"},
            {"redstone_wall_torch", "redstone_torch"}, {"tripwire", "string"}, {"farmland", "dirt"}, {"dirt_path", "dirt"},
            {"carrots", "carrot"}, {"potatoes", "potato"}, {"wheat", "wheat_seeds"}, {"beetroots", "beetroot_seeds"},
            {"melon_stem", "melon_seeds"}, {"attached_melon_stem", "melon_seeds"}, {"pumpkin_stem", "pumpkin_seeds"},
            {"attached_pumpkin_stem", "pumpkin_seeds"}, {"sweet_berry_bush", "sweet_berries"}, {"cocoa", "cocoa_beans"},
            {"kelp_plant", "kelp"}, {"cave_vines", "glow_berries"}, {"cave_vines_plant", "glow_berries"},
            {"water_cauldron", "cauldron"}, {"lava_cauldron", "cauldron"}, {"powder_snow_cauldron", "cauldron"},
            {"bamboo_sapling", "bamboo"}, {"tall_seagrass", "seagrass"}, {"twisting_vines_plant", "twisting_vines"},
            {"weeping_vines_plant", "weeping_vines"}, {"big_dripleaf_stem", "big_dripleaf"}, {"pitcher_crop", "pitcher_pod"},
            {"torchflower_crop", "torchflower_seeds"}, {"sugar_cane", "sugar_cane"}, {"nether_wart", "nether_wart"},
        };
        for (String[] e : m) ITEM.put("minecraft:" + e[0], "minecraft:" + e[1]);
    }

    /** Item-ID für einen Block oder null, wenn man nichts braucht (Luft, obere Türhälfte, fließendes Wasser…). */
    public static String itemFor(String block, Map<String, String> p) {
        if (block.endsWith(":air") || block.endsWith("cave_air") || block.endsWith("void_air") || block.endsWith("structure_void")) return null;
        if (block.endsWith("piston_head") || block.endsWith("moving_piston") || block.endsWith("bubble_column")
                || block.endsWith(":fire") || block.endsWith("nether_portal") || block.endsWith("end_portal") || block.endsWith("frosted_ice")) return null;
        if ((block.endsWith(":water") || block.endsWith(":lava")) && p.containsKey("level") && !"0".equals(p.get("level"))) return null;
        if ("upper".equals(p.get("half")) && (block.endsWith("_door") || isTallPlant(block))) return null;
        if ("head".equals(p.get("part")) && block.endsWith("_bed")) return null;
        String i = ITEM.get(block);
        if (i != null) return i;
        if (block.endsWith("_wall_sign")) return block.replace("_wall_sign", "_sign");
        if (block.endsWith("_wall_hanging_sign")) return block.replace("_wall_hanging_sign", "_hanging_sign");
        if (block.endsWith("_wall_banner")) return block.replace("_wall_banner", "_banner");
        if (block.endsWith("_wall_head") || block.endsWith("_wall_skull")) return block.replace("_wall_", "_");
        if (block.endsWith("_wall_fan")) return block.replace("_wall_fan", "_fan");
        if (block.startsWith("minecraft:potted_")) return "minecraft:flower_pot";
        return block;
    }

    private static boolean isTallPlant(String b) {
        return b.endsWith("tall_grass") || b.endsWith("large_fern") || b.endsWith("sunflower") || b.endsWith("lilac")
                || b.endsWith("rose_bush") || b.endsWith("peony") || b.endsWith("pitcher_plant") || b.endsWith("tall_seagrass") || b.endsWith("small_dripleaf");
    }

    /** Item für ein Wesen: Fahrzeuge als echtes Item, Tiere/Mobs als „Spawn-Ei“ (nur zum Anzeigen). */
    public static String itemForEntity(String id) {
        switch (id) {
            case "minecraft:hopper_minecart": case "minecraft:minecart": case "minecraft:chest_minecart":
            case "minecraft:furnace_minecart": case "minecraft:tnt_minecart": case "minecraft:item_frame":
            case "minecraft:glow_item_frame": case "minecraft:armor_stand": case "minecraft:painting":
                return id;
            case "minecraft:boat": return "minecraft:oak_boat";
            case "minecraft:chest_boat": return "minecraft:oak_chest_boat";
            case "minecraft:item": case "minecraft:experience_orb": case "minecraft:marker": return null;
        }
        if (id.endsWith("_boat") || id.endsWith("_raft")) return id;
        return id + "_spawn_egg";
    }

    public static boolean isEntityEgg(String item) { return item.endsWith("_spawn_egg"); }

    /** Farbe (ARGB) für die Vorschau – frostig-bunte Palette, grob nach Blockname. */
    public static int color(String block) {
        String b = block.substring(block.indexOf(':') + 1);
        if (b.equals("water") || b.contains("kelp") || b.contains("seagrass")) return 0xA03C8CF0;
        if (b.equals("lava")) return 0xFFFF7A1E;
        if (b.contains("glass")) return 0x50D2F0FF;
        if (b.contains("blue_ice")) return 0xFF74B4FF;
        if (b.contains("packed_ice")) return 0xFF9CC8FF;
        if (b.contains("ice")) return 0xC8B4DCFF;
        if (b.contains("snow") || b.contains("powder")) return 0xFFF4FAFF;
        if (b.contains("hopper")) return 0xFF4A4E5A;
        if (b.contains("redstone")) return 0xFFE0242C;
        if (b.contains("observer")) return 0xFF6E6E78;
        if (b.contains("piston")) return 0xFFB49664;
        if (b.contains("chest") || b.contains("barrel")) return 0xFFC08A3C;
        if (b.contains("rail")) return 0xFF9C8C78;
        if (b.contains("cauldron")) return 0xFF3C3C46;
        if (b.contains("furnace") || b.contains("smoker")) return 0xFF7C7C80;
        if (b.contains("composter")) return 0xFF8A5A2C;
        if (b.contains("lantern") || b.contains("torch") || b.contains("glowstone") || b.contains("froglight")) return 0xFFFFE07A;
        if (b.contains("grass_block") || b.contains("moss")) return 0xFF6CC24A;
        if (b.contains("mycelium")) return 0xFF8C7494;
        if (b.contains("farmland") || b.contains("dirt") || b.contains("podzol")) return 0xFF8A5E3C;
        if (b.contains("sand") && !b.contains("soul")) return 0xFFE8D8A0;
        if (b.contains("soul")) return 0xFF5C4434;
        if (b.contains("cane") || b.contains("bamboo") || b.contains("cactus") || b.contains("leaves")) return 0xFF7CDC5A;
        if (b.contains("wheat") || b.contains("hay")) return 0xFFE8C850;
        if (b.contains("carrot")) return 0xFFFF9A2C;
        if (b.contains("potato")) return 0xFFD8B060;
        if (b.contains("melon")) return 0xFF58B83C;
        if (b.contains("pumpkin")) return 0xFFF08C1E;
        if (b.contains("berry")) return 0xFFC8284C;
        if (b.contains("mushroom")) return b.contains("red") ? 0xFFE03C3C : 0xFFB48C64;
        if (b.contains("wart") || b.contains("nether_brick")) return 0xFF8C1E2C;
        if (b.contains("cocoa")) return 0xFFB06A2C;
        if (b.contains("beehive") || b.contains("bee_nest") || b.contains("honey")) return 0xFFF0B43C;
        if (b.contains("campfire")) return 0xFFFF8C3C;
        if (b.contains("dripstone")) return 0xFFA08068;
        if (b.contains("birch")) return 0xFFE8E4D4;
        if (b.contains("spruce")) return 0xFF6E4E2E;
        if (b.contains("jungle")) return 0xFF9C6E3C;
        if (b.contains("oak") || b.contains("planks") || b.contains("log") || b.contains("fence") || b.contains("trapdoor") || b.contains("door")) return 0xFFA07848;
        if (b.contains("basalt") || b.contains("blackstone")) return 0xFF505058;
        if (b.contains("obsidian")) return 0xFF2C1C44;
        if (b.contains("cobble")) return 0xFF8A8A8E;
        if (b.contains("stone") || b.contains("brick") || b.contains("deepslate")) return 0xFF9C9CA4;
        if (b.contains("magma")) return 0xFFC8501E;
        if (b.contains("slime")) return 0xFF78DC64;
        if (b.contains("wool") || b.contains("concrete") || b.contains("terracotta")) {
            if (b.startsWith("white")) return 0xFFF0F0F0; if (b.startsWith("light_blue")) return 0xFF6CC8F0; if (b.startsWith("blue")) return 0xFF3C50C8;
            if (b.startsWith("red")) return 0xFFC83232; if (b.startsWith("yellow")) return 0xFFF0D23C; if (b.startsWith("lime")) return 0xFF7CDC3C;
            if (b.startsWith("pink")) return 0xFFF08CB4; if (b.startsWith("purple")) return 0xFF8C3CC8; if (b.startsWith("orange")) return 0xFFF08C28;
            if (b.startsWith("cyan")) return 0xFF28A0A0; if (b.startsWith("black")) return 0xFF202024; if (b.startsWith("green")) return 0xFF4C7828;
            return 0xFFB4B4B4;
        }
        if (b.contains("iron")) return 0xFFD8D8D8;
        if (b.contains("gold")) return 0xFFF8D040;
        if (b.contains("diamond")) return 0xFF5CE8E0;
        if (b.contains("emerald")) return 0xFF3CDC6C;
        if (b.contains("copper")) return 0xFFD07850;
        if (b.contains("tnt")) return 0xFFDC3C2C;
        if (b.contains("bed")) return 0xFFC83C3C;
        return 0xFFB4AABE;
    }

    /** Kleine Pflanzen, Schienen usw. werden in der Vorschau flach gezeichnet. */
    public static boolean isFlat(String block) {
        String b = block.substring(block.indexOf(':') + 1);
        return b.contains("rail") || b.equals("redstone_wire") || b.contains("carpet") || b.contains("pressure_plate") || b.endsWith("_slab") && false;
    }
    public static boolean isPlant(String block) {
        String b = block.substring(block.indexOf(':') + 1);
        return b.equals("wheat") || b.equals("carrots") || b.equals("potatoes") || b.contains("stem") || b.contains("sapling") || b.contains("mushroom") && !b.contains("block")
                || b.contains("bush") || b.contains("flower") || b.equals("poppy") || b.equals("dandelion") || b.equals("allium") || b.equals("oxeye_daisy")
                || b.equals("blue_orchid") || b.equals("nether_wart") || b.equals("sugar_cane") || b.contains("torch") || b.equals("bamboo") || b.equals("kelp") || b.contains("cocoa");
    }
}
