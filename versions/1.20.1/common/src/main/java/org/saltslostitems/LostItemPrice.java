package org.saltslostitems;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;

/**
 * Price estimate for one public wandering-trader lost-item offer.
 *
 * <p>The public market uses per-item pricing instead of the flat death-loot recovery cost. The
 * estimate is intentionally simple and deterministic: rarity, enchantments, custom names,
 * durability, and stack count nudge the emerald value while the final price is capped so no
 * generated trade becomes absurdly expensive.</p>
 *
 * @param primaryCost primary merchant cost slot
 * @param secondaryCost optional secondary cost slot
 * @param emeraldValue final price after applying the market cap
 */
public record LostItemPrice(ItemStack primaryCost, Optional<ItemStack> secondaryCost, int emeraldValue) {
    private static final int MAX_EMERALD_VALUE = 32;

    /**
     * Builds a merchant price for a concrete result stack.
     *
     * @param stack item stack being sold by the wandering trader
     * @return one emerald-based price definition
     */
    public static LostItemPrice fromStack(ItemStack stack) {
        int emeraldValue = Math.max(1, Math.min(estimateEmeraldValue(stack), MAX_EMERALD_VALUE));
        return new LostItemPrice(new ItemStack(Items.EMERALD, emeraldValue), Optional.empty(), emeraldValue);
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

        for (var tag : stack.getEnchantmentTags()) {
            value += 1.1D * ((net.minecraft.nbt.CompoundTag) tag).getShort("lvl");
        }
        for (var tag : net.minecraft.world.item.EnchantedBookItem.getEnchantments(stack)) {
            value += 1.4D * ((net.minecraft.nbt.CompoundTag) tag).getShort("lvl");
        }

        if (stack.hasCustomHoverName()) {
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
