package org.saltslostitems;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Ordered public stock with direct lookups by entry ID and by compatible partial stack. */
final class MarketStock {
    private record StackKey(ItemStack stack) {
        @Override
        public boolean equals(Object other) {
            return other instanceof StackKey that && GameVersion.sameStack(stack, that.stack);
        }

        @Override
        public int hashCode() {
            return LostItemEntry.stackHash(stack);
        }
    }

    private final Map<UUID, LostItemEntry> entries = new LinkedHashMap<>();
    private final Map<StackKey, LinkedHashSet<UUID>> partial = new HashMap<>();
    private final Map<StackKey, LinkedHashSet<UUID>> variants = new LinkedHashMap<>();

    boolean isEmpty() {
        return entries.isEmpty();
    }

    List<LostItemEntry> snapshot() {
        return List.copyOf(entries.values());
    }

    LostItemEntry get(UUID id) {
        return entries.get(id);
    }

    /** Uniform reservoir sampling over distinct variants. Copy only the selected offers. */
    List<LostItemEntry> select(long seed, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        Random random = new Random(seed);
        List<UUID> sample = new ArrayList<>();
        int seen = 0;
        for (var group : variants.values()) {
            int index = random.nextInt(++seen);
            if (seen <= limit) {
                sample.add(group.iterator().next());
            }
            if (index < limit) {
                if (seen <= limit) {
                    sample.set(seen - 1, sample.get(index));
                }
                sample.set(index, group.iterator().next());
            }
        }
        return sample.stream().map(entries::get).map(LostItemEntry::copy).toList();
    }

    void add(LostItemEntry incoming) {
        ItemStack remaining = incoming.stack().copy();
        if (remaining.isStackable()) {
            StackKey key = new StackKey(remaining);
            var ids = partial.get(key);
            while (ids != null && !ids.isEmpty() && !remaining.isEmpty()) {
                UUID id = ids.iterator().next();
                ItemStack stack = entries.get(id).stack().copy();
                int amount = Math.min(remaining.getCount(), stack.getMaxStackSize() - stack.getCount());
                remaining.shrink(amount);
                stack.grow(amount);
                replace(id, stack);
            }
        }
        if (!remaining.isEmpty()) {
            replace(incoming.id(), remaining);
        }
    }

    void replace(UUID id, ItemStack stack) {
        LostItemEntry previous = entries.get(id);
        if (previous != null && isPartial(previous.stack())) {
            StackKey key = new StackKey(previous.stack());
            var ids = partial.get(key);
            ids.remove(id);
            if (ids.isEmpty()) {
                partial.remove(key);
            }
        }
        if (stack.isEmpty()) {
            entries.remove(id);
            if (previous != null) {
                StackKey key = new StackKey(previous.stack());
                var ids = variants.get(key);
                ids.remove(id);
                if (ids.isEmpty()) {
                    variants.remove(key);
                }
            }
        } else {
            if (previous == null) {
                variants.computeIfAbsent(new StackKey(stack), ignored -> new LinkedHashSet<>()).add(id);
            }
            entries.put(id, new LostItemEntry(id, stack));
            if (isPartial(stack)) {
                partial.computeIfAbsent(new StackKey(stack), ignored -> new LinkedHashSet<>()).add(id);
            }
        }
    }

    private static boolean isPartial(ItemStack stack) {
        return stack.isStackable() && stack.getCount() < stack.getMaxStackSize();
    }
}
