package org.saltslostitems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;

/** Registry, food and potion APIs used by the common configuration rules. */
final class ConfigItems {
    private ConfigItems() {}

    static boolean usable(String id) {
        var key = id == null ? null : ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key) && BuiltInRegistries.ITEM.get(key) != Items.AIR;
    }

    static boolean validPotion(Item item, String id) {
        if (!isPotionItem(item)) return true;
        var key = id == null ? null : ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.POTION.containsKey(key);
    }

    static boolean hasFood(ItemStack stack) {
        return stack.isEdible();
    }

    /**
     * Resolves a configured item ID with logging and fallback behavior.
     */
    static Item resolveItem(String itemId, Item fallback) {
        if (itemId == null || itemId.isBlank()) {
            SaltsLostItems.LOGGER.warn("Blank Salt's Lost Items config item, falling back to {}", BuiltInRegistries.ITEM.getKey(fallback));
            return fallback;
        }

        ResourceLocation identifier = ResourceLocation.tryParse(itemId);
        if (!usable(itemId)) {
            SaltsLostItems.LOGGER.warn("Invalid Salt's Lost Items config item '{}', falling back to {}", itemId, BuiltInRegistries.ITEM.getKey(fallback));
            return fallback;
        }

        return BuiltInRegistries.ITEM.get(identifier);
    }

    /**
     * Resolves a configured potion ID for potion-based custom requirements.
     */
    static Potion resolvePotion(String potionId, Potion fallback) {
        if (potionId == null || potionId.isBlank()) {
            SaltsLostItems.LOGGER.warn("Blank Salt's Lost Items config potion, falling back to {}", BuiltInRegistries.POTION.getKey(fallback));
            return fallback;
        }

        ResourceLocation identifier = ResourceLocation.tryParse(potionId);
        if (identifier == null) {
            SaltsLostItems.LOGGER.warn("Invalid Salt's Lost Items config potion '{}', falling back to {}", potionId, BuiltInRegistries.POTION.getKey(fallback));
            return fallback;
        }

        return BuiltInRegistries.POTION.getOptional(identifier).orElseGet(() -> {
            SaltsLostItems.LOGGER.warn("Unknown Salt's Lost Items config potion '{}', falling back to {}", potionId, BuiltInRegistries.POTION.getKey(fallback));
            return fallback;
        });
    }

    /**
     * Builds the display-only stack used by ghost slot rendering.
     */
    static ItemStack ghostStack(Item item, Potion potion) {
        if (isPotionItem(item)) {
            return PotionUtils.setPotion(new ItemStack(item), potion);
        }

        return new ItemStack(item);
    }

    /**
     * Checks configured item identity, including potion contents for potion items.
     */
    static boolean matchesConfiguredItem(ItemStack stack, Item item, Potion potion) {
        if (!stack.is(item)) {
            return false;
        }

        if (!isPotionItem(item)) {
            return true;
        }

        return PotionUtils.getPotion(stack) == potion;
    }

    /**
     * @return whether an item can carry configured potion contents
     */
    private static boolean isPotionItem(Item item) {
        return item == Items.POTION || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION;
    }

}
