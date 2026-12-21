package org.saltslostitems;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Random;
import java.util.Set;

/** Server valuation for public offers and for the separate, one-time private retrieval payment. */
public final class ItemEconomy {
    private static final int DIAMOND_VALUE = 8;
    private static final int MAX_MARKET_VALUE = 64 + 2 * DIAMOND_VALUE;
    private static final int MAX_DEPTH = 4;
    private static final Set<String> EXCLUDED = Set.of("minecraft:emerald", "minecraft:emerald_block",
            "minecraft:barrier", "minecraft:light", "minecraft:structure_void", "minecraft:structure_block",
            "minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block",
            "minecraft:command_block_minecart", "minecraft:jigsaw", "minecraft:debug_stick", "minecraft:bedrock");

    private ItemEconomy() {}

    record Quote(int emeralds, ItemStack secondary) {}

    public static boolean marketable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String key = PriceBook.key(stack);
        return !EXCLUDED.contains(key) && PriceBook.current().allows(stack, key);
    }

    private record Valuation(ItemValues values, ItemTraits traits, PriceBook.Rule rule) {
        static Valuation of(ItemStack stack) {
            String key = PriceBook.key(stack);
            Set<String> tags = PriceBook.tags(stack);
            ItemTraits traits = ItemTraits.inspect(stack);
            return new Valuation(ItemValues.classify(stack, key, tags, traits), traits, PriceBook.current().rule(key, tags));
        }

        double unitPrice(ItemStack stack) {
            if (rule.emeralds() > 0) return rule.emeralds() / rule.quantity();
            return values.market() * (1 - 0.6 * wear(stack)) + Math.min(16, traits.enchantValue());
        }
    }

    /** Bounded by the real stock, natural stack size, administrator limits and a payable primary cost. */
    static int tradeQuantity(ItemStack stock, long seed) {
        if (stock.isEmpty()) return 0;
        Valuation item = Valuation.of(stock);
        PriceBook.Rule rule = item.rule();
        double price = item.unitPrice(stock);
        int max = item.values().max();
        if (rule.emeralds() > 0 && rule.minimum() == 0 && rule.maximum() == 0) {
            max = price < 0.1 ? 32 : price < 0.25 ? 16 : price < 0.5 ? 8 : price < 1 ? 4 : price < 3 ? 2 : 1;
        }
        if (rule.maximum() > 0) max = rule.maximum();
        else max = Math.max(max, rule.minimum());
        int min = rule.minimum() > 0 ? rule.minimum() : item.values().min();
        max = Math.min(max, stock.getMaxStackSize());
        max = Math.min(max, Math.max(1, (int) Math.floor(64 / price)));
        min = Math.min(min, max);
        // Roll independently of live stock so adding to a partial stack cannot shrink a locked offer.
        return Math.min(stock.getCount(), min + new Random(seed).nextInt(max - min + 1));
    }

    /** Quote the actual lot. Convert part of a premium price to diamonds without adding a surcharge. */
    static Quote quote(ItemStack result) {
        Valuation item = Valuation.of(result);
        PriceBook.Rule rule = item.rule();
        double total = item.unitPrice(result) * result.getCount();
        if (rule.emeralds() == 0) total += new Contents(256).market(result, 0) * result.getCount();
        int points = Math.max(1, (int) Math.ceil(Math.min(MAX_MARKET_VALUE, total)));
        if (rule.secondaryItem() != null || rule.emeralds() > 0) {
            return new Quote(Math.min(64, points), rule.secondary());
        }
        int diamonds = points < 24 || result.is(Items.DIAMOND) || result.is(Items.DIAMOND_BLOCK)
                ? 0 : Math.min(2, (points - 16) / DIAMOND_VALUE);
        return new Quote(Math.min(64, points - diamonds * DIAMOND_VALUE),
                diamonds == 0 ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND, diamonds));
    }

    private static double wear(ItemStack stack) {
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return 0;
        return Math.max(0, Math.min(1, (double) stack.getDamageValue() / stack.getMaxDamage()));
    }

    /** Count every unretrieved stack once, including off-screen rows. Round only the final total. */
    static int recoveryCost(List<LostItemEntry> items, RecoveryRules rules) {
        if (!rules.dynamicRecoveryCost()) return rules.deathLootPaymentAmount();
        int minimum = rules.minimumRecoveryCost();
        int maximum = rules.maximumRecoveryCost();
        double multiplier = rules.recoveryCostMultiplier();
        Recovery total = new Recovery(rules, maximum / multiplier);
        for (LostItemEntry entry : items) {
            total.add(entry.stack(), 1, 0);
            if (total.amount() >= total.limit) return maximum;
        }
        double cost = (minimum + total.amount()) * multiplier;
        return (int) Math.max(minimum, Math.min(maximum, Math.round(cost)));
    }

    /** Containers that exceed the inspection budget reach the cap instead of being priced as empty. */
    private static final class Contents {
        private int remaining;

        Contents(int remaining) {
            this.remaining = remaining;
        }

        boolean canRead(int depth) {
            return depth < MAX_DEPTH && remaining-- > 0;
        }

        double market(ItemStack parent, int depth) {
            double value = 0;
            for (ItemStack child : ItemTraits.contents(parent)) {
                if (child.isEmpty()) continue;
                if (!canRead(depth)) return MAX_MARKET_VALUE;
                value += (Valuation.of(child).unitPrice(child) + market(child, depth + 1)) * child.getCount();
                if (value >= MAX_MARKET_VALUE) break;
            }
            return value;
        }
    }

    private static final class Recovery {
        private final RecoveryRules rules;
        private final double limit;
        private final Contents contents = new Contents(ItemTraits.RECOVERY_CONTENT_LIMIT);
        private double goods;
        private double blocks;

        Recovery(RecoveryRules rules, double limit) {
            this.rules = rules;
            this.limit = limit;
        }

        double amount() {
            return goods + Math.min(3, blocks);
        }

        void add(ItemStack stack, double copies, int depth) {
            if (stack.isEmpty()) return;
            Valuation item = Valuation.of(stack);
            double count = copies * stack.getCount();
            if (item.rule().recoveryCost() >= 0) {
                goods += count * item.rule().recoveryCost() / item.rule().quantity();
            } else {
                double value = item.values().recovery() * count;
                if (rules.accountForDurability()) value *= 1 - 0.25 * wear(stack);
                if (item.values().building()) blocks += value;
                else goods += value;
                if (rules.accountForEnchantments()) goods += count * item.traits().recoveryEnchantValue();
            }
            if (!rules.includeContainerContents() || amount() >= limit) return;
            for (ItemStack child : ItemTraits.contents(stack)) {
                if (child.isEmpty()) continue;
                if (!contents.canRead(depth)) {
                    goods = limit;
                    return;
                }
                add(child, count, depth + 1);
                if (amount() >= limit) break;
            }
        }
    }
}
