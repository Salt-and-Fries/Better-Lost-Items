package org.saltslostitems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;

import java.util.Optional;

/** Version-specific merchant costs for the quantity shown in a public offer. */
public record LostItemPrice(ItemCost primaryCost, Optional<ItemCost> secondaryCost, int emeraldValue) {
    private static final int MAX_EMERALD_VALUE = 32;

    public static LostItemPrice fromStack(ItemStack stack) {
        ItemEconomy.Quote quote = ItemEconomy.quote(stack);
        ItemStack secondary = quote.secondary();
        return new LostItemPrice(new ItemCost(Items.EMERALD, quote.emeralds()),
                secondary.isEmpty() ? Optional.empty() : Optional.of(new ItemCost(secondary.getItem(), secondary.getCount())),
                quote.emeralds());
    }

    /** Only for detecting pre-1.4 markets accidentally saved as vanilla trades. */
    static LostItemPrice legacy(ItemStack stack) {
        int emeraldValue = Math.clamp(estimateEmeraldValue(stack), 1, MAX_EMERALD_VALUE);
        return new LostItemPrice(new ItemCost(Items.EMERALD, emeraldValue), Optional.empty(), emeraldValue);
    }

    /**
     * Estimates item worth using only stable item-stack data available server-side.
     */
    private static int estimateEmeraldValue(ItemStack stack) {
        double value = switch (stack.getRarity()) {
            case COMMON -> 1.0D;
            case UNCOMMON -> 2.5D;
            case RARE -> 5.0D;
            case EPIC -> 9.0D;
            default -> 1.0D; // Forge and NeoForge may extend Rarity.
        };

        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments storedEnchantments = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        value += enchantments.entrySet().stream().mapToDouble(entry -> 1.1D * entry.getIntValue()).sum();
        value += storedEnchantments.entrySet().stream().mapToDouble(entry -> 1.4D * entry.getIntValue()).sum();

        if (stack.has(DataComponents.CUSTOM_NAME)) {
            value += 0.75D;
        }

        if (stack.isDamageableItem()) {
            double durabilityRatio = 1.0D - ((double) stack.getDamageValue() / Math.max(1, stack.getMaxDamage()));
            value += Math.min(4.0D, stack.getMaxDamage() / 350.0D);
            value *= Math.max(0.35D, durabilityRatio);
        }

        if (!stack.isStackable()) {
            value += switch (stack.getRarity()) {
                case COMMON -> 0.5D;
                case UNCOMMON -> 1.0D;
                case RARE -> 1.5D;
                case EPIC -> 2.5D;
                default -> 0.5D;
            };
        }

        if (stack.getCount() > 1) {
            double countBonus = Math.min(2.4D, (Math.log(stack.getCount()) / Math.log(2.0D)) * 0.35D);
            value *= 1.0D + countBonus;
        }

        return (int) Math.ceil(value);
    }
}
