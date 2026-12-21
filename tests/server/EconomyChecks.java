package org.saltslostitems;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.saltslostitems.ServerChecks.check;

/** Balance fixtures and price rules running against the current loader's actual item registry. */
final class EconomyChecks {
    private EconomyChecks() {}

    static void run(MinecraftServer server) throws IOException {
        recovery();
        lots();
        overrides();
    }

    private static void recovery() {
        var defaults = LostItemsConfig.rules();
        var blocks = new ArrayList<LostItemEntry>();
        for (int i = 0; i < 36; i++) blocks.add(entry(Items.COBBLESTONE, 64));
        check(ItemEconomy.recoveryCost(blocks, defaults) == 8, "builder price");
        var iron = equipment(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
                Items.IRON_PICKAXE, Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_SHOVEL);
        iron.addAll(blocks.subList(0, 24));
        check(ItemEconomy.recoveryCost(iron, defaults) == 14, "iron inventory");
        var diamond = equipment(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS,
                Items.DIAMOND_BOOTS, Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL);
        check(ItemEconomy.recoveryCost(diamond, defaults) == 21, "diamond inventory");
        var netherite = equipment(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS,
                Items.NETHERITE_BOOTS, Items.NETHERITE_PICKAXE, Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL);
        check(ItemEconomy.recoveryCost(netherite, defaults) == 33, "netherite inventory");
        netherite.add(entry(Items.DIAMOND, 64));
        netherite.add(entry(Items.SHULKER_BOX, 1));
        check(ItemEconomy.recoveryCost(netherite, defaults) == 50, "valuables and box");
        netherite.add(entry(Items.DIAMOND_BLOCK, 8));
        check(ItemEconomy.recoveryCost(netherite, defaults) == 64, "compressed valuables and ceiling");
        var settings = LostItemsConfig.copy();
        settings.recoveryCostMultiplier = 2;
        settings.maximumRecoveryCost = 40;
        check(ItemEconomy.recoveryCost(iron, new RecoveryRules(settings)) == 28, "cost multiplier");
        check(ItemEconomy.recoveryCost(netherite, new RecoveryRules(settings)) == 40, "configured ceiling");
        for (var e : diamond) e.stack().setDamageValue(e.stack().getMaxDamage() - 1);
        check(ItemEconomy.recoveryCost(diamond, defaults) == 17, "worn gear recovery");
        settings.accountForDurability = false;
        settings.recoveryCostMultiplier = 1;
        check(ItemEconomy.recoveryCost(diamond, new RecoveryRules(settings)) == 21, "condition disabled");
        settings.dynamicRecoveryCost = false;
        check(ItemEconomy.recoveryCost(netherite, new RecoveryRules(settings)) == 10, "fixed mode");
    }

    private static void lots() {
        check(!ItemEconomy.marketable(new ItemStack(Items.EMERALD))
                && !ItemEconomy.marketable(new ItemStack(Items.COMMAND_BLOCK)), "currency and creative stock");
        check(ItemEconomy.quote(new ItemStack(Items.DIAMOND_PICKAXE)).emeralds() == 12, "full pickaxe");
        var worn = new ItemStack(Items.DIAMOND_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 1);
        check(ItemEconomy.quote(worn).emeralds() == 5, "worn pickaxe");
        check(ItemEconomy.quote(new ItemStack(Items.COBBLESTONE, 32)).emeralds() == 2, "actual lot price");
        check(ItemEconomy.tradeQuantity(new ItemStack(Items.BONE), 0) == 1, "short lot");
        Set<Integer> sizes = new java.util.HashSet<>();
        for (int seed = 0; seed < 50; seed++) {
            var stock = new ItemStack(Items.BONE, 64);
            int bones = ItemEconomy.tradeQuantity(stock, seed);
            sizes.add(bones);
            check(ItemEconomy.tradeQuantity(new ItemStack(Items.BONE, 3), seed) == Math.min(3, bones),
                    "merging more stock reduced the rolled lot");
            int stone = ItemEconomy.tradeQuantity(new ItemStack(Items.COBBLESTONE, 64), seed);
            check(bones >= 2 && bones <= 4 && stone >= 16 && stone <= 32 && stock.getCount() == 64,
                    "natural lot bounds");
        }
        check(sizes.size() == 3, "random lot range");
    }

    private static void overrides() throws IOException {
        var directory = SaltsLostItems.configDirectory().resolve(SaltsLostItems.MOD_ID);
        var original = directory.resolve("item_prices.json");
        check(Files.isRegularFile(original), "missing generated overrides");
        var path = directory.resolve("test_prices.json");
        String id = SaltsLostItems.MOD_ID + ":probe_alloy";
        check(ConfigItems.usable(id), "modded registry item missing");
        Item probe = ConfigItems.resolveItem(id, Items.AIR);
        ItemStack sample = new ItemStack(probe, 2);
        check(ItemEconomy.quote(sample).emeralds() == 4, "rare modded fallback");
        var steel = ItemValues.classify(sample, id, Set.of("forge:ingots/steel"), ItemTraits.inspect(sample));
        check(steel.market() == 0.375, "Forge metal classification");
        var gem = ItemValues.classify(sample, id, Set.of("c:gems/diamond"), ItemTraits.inspect(sample));
        check(gem.market() == 4, "common gemstone classification");
        String json = """
                {
                  "items":{
                    "salts_lost_items:probe_alloy":{"emeralds":6,"quantity":2,"recovery_cost":4,
                        "secondary_item":"minecraft:amethyst_shard","secondary_amount":2},
                    "minecraft:oak_log":{"emeralds":5,"quantity":1},
                    "minecraft:bone":{"min_trade_amount":3,"max_trade_amount":3},
                    "minecraft:clay":{"secondary_item":"absent:currency"}
                  },
                  "tags":{"minecraft:logs":{"emeralds":3,"quantity":2}},
                  "blacklist":["minecraft:flint","#minecraft:planks"]
                }
                """;
        try {
            Files.writeString(path, json);
            PriceBook.load(path);
            var offer = ItemEconomy.quote(sample);
            check(offer.emeralds() == 6 && offer.secondary().is(Items.AMETHYST_SHARD)
                    && offer.secondary().getCount() == 2, "modded currency rule");
            check(ItemEconomy.recoveryCost(List.of(entry(probe, 2)), LostItemsConfig.rules()) == 9,
                    "modded recovery override");
            check(ItemEconomy.quote(new ItemStack(Items.OAK_LOG)).emeralds() == 5, "item over tag");
            check(ItemEconomy.quote(new ItemStack(Items.BIRCH_LOG, 2)).emeralds() == 3, "tag rule");
            check(ItemEconomy.tradeQuantity(new ItemStack(Items.BONE, 50), 42L) == 3, "custom range");
            check(!ItemEconomy.marketable(new ItemStack(Items.FLINT)) && !ItemEconomy.marketable(new ItemStack(Items.OAK_PLANKS))
                    && !ItemEconomy.marketable(new ItemStack(Items.CLAY)), "blacklist and missing currency");
            String broken = json.replace("\"max_trade_amount\":3", "\"max_trade_amount\":1");
            Files.writeString(path, broken);
            PriceBook.load(path);
            check(ItemEconomy.quote(sample).emeralds() == 6 && Files.readString(path).equals(broken),
                    "broken rules replaced live settings or damaged file");
        } finally {
            PriceBook.load(original);
        }
    }

    private static List<LostItemEntry> equipment(Item... items) {
        List<LostItemEntry> result = new ArrayList<>();
        for (Item item : items) result.add(entry(item, 1));
        return result;
    }

    private static LostItemEntry entry(Item item, int count) {
        return new LostItemEntry(UUID.randomUUID(), new ItemStack(item, count));
    }
}
