package org.saltslostitems;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.List;

/** Read real item data on every loader, including the pre-component NBT representations. */
final class TraitChecks {
    private TraitChecks() {}

    static void run(MinecraftServer server) {
        var sword = ItemTraits.inspect(new ItemStack(Items.DIAMOND_SWORD));
        check(sword.attackDamage() == 7 && Math.abs(sword.attackSpeed() - 1.6) < 0.001, "weapon attributes");
        check(sword.miningSpeed() < 2, "special sword rules inflated mining speed");
        var chest = ItemTraits.inspect(new ItemStack(Items.NETHERITE_CHESTPLATE));
        check(chest.armor() == 8 && chest.toughness() == 3, "armor attributes");
        check(ItemTraits.inspect(new ItemStack(Items.DIAMOND_PICKAXE)).miningSpeed() == 8, "tool mining speed");
        check(ItemTraits.inspect(new ItemStack(Items.BONE)).attackDamage() == 0, "ordinary item counted as a weapon");

        var source = JsonParser.parseString("""
                [
                  {"id":[1,2,3,1],"item":{"id":"minecraft:diamond_pickaxe","Count":1,"tag":{"Enchantments":[
                    {"id":"minecraft:efficiency","lvl":5},{"id":"minecraft:unbreaking","lvl":3},
                    {"id":"minecraft:mending","lvl":1},{"id":"minecraft:vanishing_curse","lvl":1}]}}},
                  {"id":[1,2,3,2],"item":{"id":"minecraft:enchanted_book","Count":1,"tag":{"StoredEnchantments":[
                    {"id":"minecraft:mending","lvl":1},{"id":"minecraft:binding_curse","lvl":1}]}}},
                  {"id":[1,2,3,3],"item":{"id":"minecraft:shulker_box","Count":1,"tag":{"BlockEntityTag":{
                    "Items":[{"Slot":1,"id":"minecraft:diamond","Count":7}]}}}},
                  {"id":[1,2,3,4],"item":{"id":"minecraft:bundle","Count":1,"tag":{
                    "Items":[{"id":"minecraft:bread","Count":2}]}}},
                  {"id":[1,2,3,5],"item":{"id":"minecraft:diamond_pickaxe","Count":1,"tag":{
                    "Enchantments":[{"id":"minecraft:vanishing_curse","lvl":1}]}}},
                  {"id":[1,2,3,6],"item":{"id":"minecraft:diamond_pickaxe","Count":1,"tag":{
                    "display":{"Name":"{\\"text\\":\\"Prospector\\"}"}}}}
                ]
                """);
        var files = new RecoveryFiles(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), server.getFixerUpper());
        var entries = files.readEntries(source, 3465, new HashSet<>());
        var pick = ItemTraits.inspect(entries.get(0).stack());
        check(pick.enchantValue() == 14 && pick.recoveryEnchantValue() == 1, "enchanted pickaxe and curse");
        var book = ItemTraits.inspect(entries.get(1).stack());
        check(book.enchantValue() == 6 && book.recoveryEnchantValue() == 0.5, "stored enchantments and curse");
        var box = entries.get(2).stack();
        var saved = box.copy();
        var items = ItemTraits.contents(box).iterator();
        ItemStack diamonds = items.next();
        check(diamonds.is(Items.DIAMOND) && diamonds.getCount() == 7 && !items.hasNext(), "container contents");
        diamonds.shrink(1);
        check(GameVersion.sameStack(box, saved), "reading contents mutated container");
        var bread = ItemTraits.contents(entries.get(3).stack()).iterator().next();
        check(bread.is(Items.BREAD) && bread.getCount() == 2, "bundle contents");
        pricing(entries);
    }

    private static void pricing(List<LostItemEntry> entries) {
        var pick = entries.get(0);
        var offer = ItemEconomy.quote(pick.stack());
        check(offer.emeralds() == 18 && offer.secondary().is(Items.DIAMOND) && offer.secondary().getCount() == 1,
                "premium pickaxe price");
        var box = entries.get(2);
        var boxOffer = ItemEconomy.quote(box.stack());
        check(boxOffer.emeralds() == 20 && boxOffer.secondary().is(Items.DIAMOND)
                && boxOffer.secondary().getCount() == 2, "public container value");
        var rules = LostItemsConfig.rules();
        check(ItemEconomy.recoveryCost(List.of(pick), rules) == 8, "recovery enchantment cap");
        check(ItemEconomy.recoveryCost(List.of(box), rules) == 8, "recovery container value");
        var config = LostItemsConfig.copy();
        config.accountForEnchantments = false;
        check(ItemEconomy.recoveryCost(List.of(pick), new RecoveryRules(config)) == 7, "ignore enchantment value");
        config.includeContainerContents = false;
        check(ItemEconomy.recoveryCost(List.of(box), new RecoveryRules(config)) == 6, "ignore box contents");

        var cursed = entries.get(4);
        var named = entries.get(5);
        check(cursed.stack().isEnchanted() && named.stack().getHoverName().getString().equals("Prospector"),
                "curse or custom name dropped during load");
        for (var entry : List.of(cursed, named)) {
            var ordinary = ItemEconomy.quote(entry.stack());
            check(ordinary.emeralds() == 12 && ordinary.secondary().isEmpty()
                    && ItemEconomy.recoveryCost(List.of(entry), rules) == 7, "name or curse increased price");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
