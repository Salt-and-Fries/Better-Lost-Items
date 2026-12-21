package org.saltslostitems;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/** Server-side observations about a stack, independent of its registered name and price. */
record ItemTraits(int rarity, double attackDamage, double attackSpeed, double armor, double toughness,
                  double miningSpeed, double enchantValue, double recoveryEnchantValue) {
    static final int RECOVERY_CONTENT_LIMIT = 4096;
    // One lookahead item lets the pricing walk detect overflow and charge the cap.
    static final int CONTENT_LIMIT = RECOVERY_CONTENT_LIMIT + 1;

    static ItemTraits inspect(ItemStack stack) {
        Inspection stats = new Inspection();
        ItemTraitReader.read(stack, stats);
        return new ItemTraits(Math.min(3, stats.rarity.ordinal()), stats.attackDamage, stats.attackSpeed,
                stats.armor, stats.toughness, stats.miningSpeed, stats.enchantValue, stats.recoveryEnchantValue);
    }

    /** Lazy, non-recursive. The pricing walk also limits aggregate work across nested containers. */
    static Iterable<ItemStack> contents(ItemStack stack) {
        return ItemTraitReader.contents(stack);
    }

    static final class Inspection {
        Rarity rarity = Rarity.COMMON;
        double miningSpeed;
        private double attackDamage, attackSpeed, armor, toughness, enchantValue, recoveryEnchantValue;
        private AttributeInstance damage, speed, protection, resilience;

        void enchant(int level, boolean mending, boolean treasure) {
            if (level <= 0) return;
            enchantValue += mending ? 6 : level;
            recoveryEnchantValue = Math.min(1, recoveryEnchantValue + (mending ? 0.5 : treasure ? 0.4 : 0.1 * level));
        }

        // Use the game's additive and multiplicative modifier rules with unarmed player base stats.
        // Minecraft 1.20 passes direct attributes, newer versions pass holders.
        void modifier(Object attribute, AttributeModifier modifier) {
            AttributeInstance value;
            if (Attributes.ATTACK_DAMAGE.equals(attribute)) {
                if (damage == null) {
                    damage = new AttributeInstance(Attributes.ATTACK_DAMAGE, ignored -> {});
                    damage.setBaseValue(1);
                }
                value = damage;
            } else if (Attributes.ATTACK_SPEED.equals(attribute)) {
                if (speed == null) speed = new AttributeInstance(Attributes.ATTACK_SPEED, ignored -> {});
                value = speed;
            } else if (Attributes.ARMOR.equals(attribute)) {
                if (protection == null) protection = new AttributeInstance(Attributes.ARMOR, ignored -> {});
                value = protection;
            } else if (Attributes.ARMOR_TOUGHNESS.equals(attribute)) {
                if (resilience == null) resilience = new AttributeInstance(Attributes.ARMOR_TOUGHNESS, ignored -> {});
                value = resilience;
            } else {
                return;
            }
            value.removeModifier(modifier);
            value.addTransientModifier(modifier);
        }

        // A modded item may advertise the same modifiers for multiple equipment slots.
        void finishSlot() {
            if (damage != null || speed != null) {
                double hit = damage == null ? 1 : damage.getValue();
                double rate = speed == null ? 4 : speed.getValue();
                if (hit * rate > attackDamage * attackSpeed) {
                    attackDamage = hit;
                    attackSpeed = rate;
                }
            }
            if (protection != null) armor = Math.max(armor, protection.getValue());
            if (resilience != null) toughness = Math.max(toughness, resilience.getValue());
            damage = speed = protection = resilience = null;
        }
    }
}
