package org.saltslostitems;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bounded, per-trader records. Quantities belong to stock IDs. Sales belong to
 * item variants, even if another matching stack becomes available under a new ID.
 */
public record MarketHistory(Map<UUID, Integer> quantities, Map<UUID, String> sales) {
    public static final MarketHistory EMPTY = new MarketHistory(Map.of(), Map.of());
    public static final Codec<MarketHistory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.intRange(1, Integer.MAX_VALUE))
                    .fieldOf("quantities").forGetter(MarketHistory::quantities),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING).fieldOf("sales").forGetter(MarketHistory::sales)
    ).apply(instance, MarketHistory::new));

    public MarketHistory {
        quantities = Map.copyOf(quantities);
        sales = Map.copyOf(sales);
    }

    /** Keep only lots still on display. Never grow a previously offered lot after a stock merge. */
    MarketHistory lock(List<LostItemEntry> selection, long traderSeed) {
        Map<UUID, Integer> next = new HashMap<>();
        for (LostItemEntry entry : selection) {
            UUID id = entry.id();
            long seed = traderSeed ^ id.getMostSignificantBits() ^ id.getLeastSignificantBits();
            int limit = ItemEconomy.tradeQuantity(entry.stack(), seed);
            next.put(id, Math.min(limit, quantities.getOrDefault(id, limit)));
        }
        return new MarketHistory(next, sales);
    }

    boolean unsold(ItemStack stack, RegistryAccess registries) {
        // Only serialize candidates of an already sold item type.
        if (sales.isEmpty() || !sales.containsValue(PriceBook.key(stack))) return true;
        UUID key = variant(stack, registries);
        return key != null && !sales.containsKey(key);
    }

    /** Prepare the history update before taking stock or payment. */
    MarketHistory sell(UUID id, ItemStack result, RegistryAccess registries) {
        if (quantities.getOrDefault(id, 0) != result.getCount()) return null;
        UUID key = variant(result, registries);
        if (key == null || sales.containsKey(key)) return null;
        Map<UUID, Integer> remaining = new HashMap<>(quantities);
        remaining.remove(id);
        Map<UUID, String> sold = new HashMap<>(sales);
        sold.put(key, PriceBook.key(result));
        return new MarketHistory(remaining, sold);
    }

    // SNBT sorts compound keys. Normalize the count and store only a stable identifier,
    // so a sold backpack or written book never gets copied into the trader's save.
    private static UUID variant(ItemStack stack, RegistryAccess registries) {
        return ItemStack.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), stack.copyWithCount(1))
                .result().map(tag -> UUID.nameUUIDFromBytes(tag.toString().getBytes(StandardCharsets.UTF_8)))
                .orElse(null);
    }
}
