package org.saltslostitems;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/** Unit values before condition, enchantments and the actual quantity offered. */
record ItemValues(double market, double recovery, int min, int max, boolean equipment, boolean building) {
    private static final ItemValues STONE = block(1.0 / 16, 1.0 / 512, 16, 32);
    private static final ItemValues WOOD = block(0.125, 1.0 / 384, 8, 12);
    private static final ItemValues FOOD = goods(0.25, 1.0 / 256, 4, 8);
    private static final ItemValues CHEAP_DROP = goods(0.125, 1.0 / 256, 6, 8);
    private static final ItemValues DROP = goods(0.5, 1.0 / 256, 2, 4);
    private static final ItemValues COAL = goods(0.125, 1.0 / 64, 8, 12);
    private static final ItemValues COPPER = goods(0.125, 1.0 / 64, 3, 6);
    private static final ItemValues IRON = goods(0.25, 1.0 / 32, 3, 6);
    private static final ItemValues GOLD = goods(0.5, 1.0 / 16, 3, 6);
    private static final ItemValues DIAMOND = goods(4, 0.25, 1, 2);
    private static final ItemValues NETHERITE = goods(16, 3, 1, 1);

    private static ItemValues goods(double market, double recovery, int min, int max) {
        return new ItemValues(market, recovery, min, max, false, false);
    }

    private static ItemValues block(double market, double recovery, int min, int max) {
        return new ItemValues(market, recovery, min, max, false, true);
    }

    private static ItemValues gear(double market, double recovery) {
        return new ItemValues(market, recovery, 1, 1, true, false);
    }

    private ItemValues compressed() {
        return goods(market * 9, recovery * 9, 1, Math.max(1, max / 3));
    }

    static ItemValues classify(ItemStack stack, String id, Set<String> tags, ItemTraits traits) {
        String path = id.substring(id.indexOf(':') + 1);
        if (id.startsWith("minecraft:")) {
            ItemValues special = vanilla(path);
            if (special != null) return special;
        }
        if (path.endsWith("shulker_box") || path.endsWith("backpack") || tags.contains("minecraft:shulker_boxes")) {
            return goods(8, 1, 1, 1);
        }
        if (path.equals("bundle") || path.endsWith("_bundle") || tags.contains("minecraft:bundles")) {
            return goods(2, 0.5, 1, 1);
        }
        // Prefer the material for standard equipment. Unknown tiers use the item's real attributes.
        if (traits.attackDamage() > 0 || traits.armor() > 0 || traits.miningSpeed() > 0
                || stack.isDamageableItem() || tags.contains("minecraft:enchantable/equippable")) {
            return equipment(path, traits, stack.getMaxDamage());
        }
        ItemValues tagged = material(tags);
        if (tagged != null) return tagged;
        if (tags.contains("minecraft:logs") || tags.contains("minecraft:planks") || common(tags, "logs")) return WOOD;
        if (ConfigItems.hasFood(stack) || common(tags, "foods")) return FOOD;
        if (common(tags, "ingots") || common(tags, "raw_materials") || common(tags, "ores")) return IRON;
        if (common(tags, "storage_blocks")) return IRON.compressed();
        if (common(tags, "gems")) return DIAMOND;
        if (common(tags, "dusts") || common(tags, "nuggets")) return COAL;
        if (common(tags, "tools") || common(tags, "armors")) return gear(6, 0.75);
        if (stack.getItem() instanceof BlockItem && traits.rarity() == 0 && stack.getMaxStackSize() >= 16
                && (id.startsWith("minecraft:") || common(tags, "stones") || common(tags, "cobblestones")
                || common(tags, "sands") || tags.contains("minecraft:dirt"))) return STONE;
        // Conservative estimates for unfamiliar materials and modded blocks without recognized tags.
        if (stack.getMaxStackSize() == 1) {
            return switch (traits.rarity()) {
                case 0 -> goods(2, 0.25, 1, 1);
                case 1 -> goods(5, 0.5, 1, 1);
                case 2 -> goods(10, 1, 1, 1);
                default -> goods(18, 2, 1, 1);
            };
        }
        return switch (traits.rarity()) {
            case 0 -> goods(0.25, 1.0 / 128, 4, 8);
            case 1 -> goods(0.75, 1.0 / 32, 2, 4);
            case 2 -> goods(2, 0.125, 1, 2);
            default -> goods(6, 0.5, 1, 1);
        };
    }

    private static ItemValues vanilla(String path) {
        return switch (path) {
            case "bone", "string", "gunpowder", "phantom_membrane", "slime_ball" -> DROP;
            case "rotten_flesh", "spider_eye", "feather" -> CHEAP_DROP;
            case "leather", "coal", "charcoal", "redstone" -> COAL;
            case "coal_block", "redstone_block" -> COAL.compressed();
            case "bone_block" -> goods(1.5, 3.0 / 256, 1, 1);
            case "bone_meal" -> goods(1.0 / 6, 1.0 / 768, 6, 12);
            case "copper_ingot", "raw_copper", "copper_ore", "deepslate_copper_ore" -> COPPER;
            case "copper_block", "raw_copper_block" -> COPPER.compressed();
            case "iron_ingot", "raw_iron", "iron_ore", "deepslate_iron_ore" -> IRON;
            case "iron_block", "raw_iron_block" -> IRON.compressed();
            case "gold_ingot", "raw_gold", "gold_ore", "deepslate_gold_ore" -> GOLD;
            case "gold_block", "raw_gold_block" -> GOLD.compressed();
            case "iron_nugget", "copper_nugget", "gold_nugget" -> goods(0.0625, 1.0 / 256, 8, 16);
            case "diamond", "diamond_ore", "deepslate_diamond_ore", "emerald", "emerald_ore", "deepslate_emerald_ore" -> DIAMOND;
            case "diamond_block", "emerald_block" -> DIAMOND.compressed();
            case "ancient_debris", "netherite_scrap" -> goods(5, 1, 1, 1);
            case "netherite_ingot" -> NETHERITE;
            case "netherite_block" -> NETHERITE.compressed();
            case "nether_star", "beacon" -> goods(24, 4, 1, 1);
            case "enchanting_table", "ender_chest" -> goods(8, 1, 1, 1);
            case "anvil", "chipped_anvil", "damaged_anvil" -> goods(6, 1, 1, 1);
            case "hopper", "piston", "sticky_piston", "observer", "dispenser", "dropper" -> goods(1, 0.125, 1, 2);
            case "chest", "barrel", "furnace", "crafting_table", "smithing_table" -> goods(0.5, 0.05, 2, 4);
            case "lapis_lazuli", "quartz", "amethyst_shard" -> goods(0.25, 1.0 / 64, 4, 8);
            case "lapis_block" -> goods(2.25, 9.0 / 64, 1, 2);
            case "totem_of_undying" -> goods(16, 2, 1, 1);
            case "elytra", "mace" -> gear(32, 5);
            case "trident" -> gear(20, 3);
            case "enchanted_golden_apple" -> goods(32, 3, 1, 1);
            case "golden_apple" -> goods(5, 0.5, 1, 1);
            case "ender_pearl", "blaze_rod", "ghast_tear", "breeze_rod" -> goods(2, 0.125, 1, 2);
            case "enchanted_book" -> goods(4, 0.5, 1, 1);
            case "potion", "splash_potion", "lingering_potion" -> goods(3, 0.25, 1, 1);
            case "bow", "crossbow", "shield", "fishing_rod" -> gear(4, 0.5);
            default -> null;
        };
    }

    private static boolean common(Set<String> tags, String path) {
        return tags.contains("c:" + path) || tags.contains("forge:" + path);
    }

    private static ItemValues material(Set<String> tags) {
        if (common(tags, "ingots/netherite")) return NETHERITE;
        if (common(tags, "storage_blocks/netherite")) return NETHERITE.compressed();
        if (common(tags, "gems/diamond")) return DIAMOND;
        if (common(tags, "storage_blocks/diamond")) return DIAMOND.compressed();
        if (common(tags, "ingots/gold") || common(tags, "raw_materials/gold")) return GOLD;
        if (common(tags, "storage_blocks/gold")) return GOLD.compressed();
        if (common(tags, "ingots/iron") || common(tags, "raw_materials/iron")) return IRON;
        if (common(tags, "storage_blocks/iron")) return IRON.compressed();
        if (common(tags, "ingots/copper") || common(tags, "raw_materials/copper")) return COPPER;
        if (common(tags, "storage_blocks/copper")) return COPPER.compressed();
        if (common(tags, "ingots/steel") || common(tags, "ingots/silver")) return goods(0.375, 0.05, 3, 6);
        return null;
    }

    private static ItemValues equipment(String path, ItemTraits stats, int durability) {
        int split = path.indexOf('_');
        String material = split < 0 ? path : path.substring(0, split);
        return switch (material) {
            case "wooden", "wood" -> gear(1, 0.1);
            case "stone" -> gear(2, 0.2);
            case "leather" -> gear(2, 0.25);
            case "copper" -> gear(3, 0.35);
            case "chainmail" -> gear(4, 0.5);
            case "golden", "gold" -> gear(5, 0.6);
            case "iron" -> gear(6, 0.75);
            case "steel" -> gear(8, 1.25);
            case "diamond" -> gear(12, 2);
            case "netherite" -> gear(24, 3.5);
            default -> {
                double weapon = stats.attackDamage() * Math.max(0.5, stats.attackSpeed());
                double armor = stats.armor() * 1.5 + stats.toughness() * 2;
                double tool = stats.miningSpeed() * 1.25;
                double power = Math.max(weapon, Math.max(armor, tool));
                double tier = 2 + stats.rarity() * 3 + Math.min(6, durability / 500.0);
                double score = Math.min(48, Math.max(tier, power));
                if (!Double.isFinite(score)) score = tier;
                yield gear(score, Math.min(5, score / 6));
            }
        };
    }
}
