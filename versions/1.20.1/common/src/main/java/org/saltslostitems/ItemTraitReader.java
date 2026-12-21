package org.saltslostitems;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.stream.IntStream;

final class ItemTraitReader {
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private ItemTraitReader() {}

    static void read(ItemStack stack, ItemTraits.Inspection stats) {
        stats.rarity = stack.isEnchanted() ? stack.getItem().getDefaultInstance().getRarity() : stack.getRarity();
        for (var slot : SLOTS) {
            stack.getAttributeModifiers(slot).forEach(stats::modifier);
            stats.finishSlot();
        }

        // Before tool components, a tool's speed is a function of the target block.
        double fastest = Math.max(stack.getDestroySpeed(Blocks.STONE.defaultBlockState()),
                Math.max(stack.getDestroySpeed(Blocks.DIRT.defaultBlockState()),
                        stack.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState())));
        if (Double.isFinite(fastest) && fastest > 1) stats.miningSpeed = fastest;
        enchantments(stack.getEnchantmentTags(), stats);
        enchantments(EnchantedBookItem.getEnchantments(stack), stats);
    }

    private static void enchantments(ListTag tags, ItemTraits.Inspection stats) {
        if (tags.isEmpty()) return;
        EnchantmentHelper.deserializeEnchantments(tags).forEach((enchantment, level) -> {
            if (!enchantment.isCurse()) {
                stats.enchant(level, enchantment == Enchantments.MENDING, enchantment.isTreasureOnly());
            }
        });
    }

    static Iterable<ItemStack> contents(ItemStack stack) {
        var root = stack.getTag();
        if (root == null) return List.of();
        var block = stack.getTagElement("BlockEntityTag");
        var list = (block != null && block.contains("Items", Tag.TAG_LIST) ? block : root)
                .getList("Items", Tag.TAG_COMPOUND);
        if (list.isEmpty()) return List.of();
        // ItemStack.of can normalize the passed tag in place. Never mutate stored loot.
        return () -> IntStream.range(0, Math.min(list.size(), ItemTraits.CONTENT_LIMIT))
                .mapToObj(i -> ItemStack.of(list.getCompound(i).copy()))
                .filter(item -> !item.isEmpty()).iterator();
    }
}
