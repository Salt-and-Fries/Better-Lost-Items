package org.saltslostitems;

import com.google.common.collect.Iterables;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

final class ItemTraitReader {
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private ItemTraitReader() {}

    static void read(ItemStack stack, ItemTraits.Inspection stats) {
        // getRarity() upgrades even cursed items. Value enchantments separately.
        stats.rarity = stack.getOrDefault(DataComponents.RARITY, Rarity.COMMON);
        var modifiers = TraitComponents.modifiers(stack);
        if (!modifiers.modifiers().isEmpty()) {
            for (var slot : SLOTS) {
                modifiers.forEach(slot, stats::modifier);
                stats.finishSlot();
            }
        }

        var tool = stack.get(DataComponents.TOOL);
        if (tool != null) {
            double fastest = tool.defaultMiningSpeed();
            for (var rule : tool.rules()) {
                // Swords cut webs at speed 15 and some plants instantly (Float.MAX_VALUE).
                // Neither special case reflects a modded weapon's general mining ability.
                float speed = rule.speed().orElse(0.0F);
                if (speed == Float.MAX_VALUE || speed <= fastest) continue;
                if (rule.blocks().size() == 1 && rule.blocks().get(0).value() == Blocks.COBWEB) continue;
                fastest = speed;
            }
            if (Double.isFinite(fastest) && fastest > 1) stats.miningSpeed = fastest;
        }
        enchantments(stack.get(DataComponents.ENCHANTMENTS), stats);
        enchantments(stack.get(DataComponents.STORED_ENCHANTMENTS), stats);
    }

    private static void enchantments(ItemEnchantments enchantments, ItemTraits.Inspection stats) {
        if (enchantments == null) return;
        for (var entry : enchantments.entrySet()) {
            var enchantment = entry.getKey();
            if (!enchantment.is(EnchantmentTags.CURSE)) {
                stats.enchant(entry.getIntValue(), enchantment.is(Enchantments.MENDING),
                        enchantment.is(EnchantmentTags.TREASURE));
            }
        }
    }

    static Iterable<ItemStack> contents(ItemStack stack) {
        var inventory = stack.get(DataComponents.CONTAINER);
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (inventory == null && bundle == null) return List.of();

        Iterable<ItemStack> boxes = inventory == null ? List.of()
                : Iterables.transform(inventory.nonEmptyItems(), TraitComponents::copy);
        Iterable<ItemStack> bundles = bundle == null ? List.of()
                : Iterables.transform(bundle.items(), TraitComponents::copy);
        return Iterables.limit(Iterables.concat(boxes, bundles), ItemTraits.CONTENT_LIMIT);
    }
}
