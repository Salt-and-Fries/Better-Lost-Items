package org.saltslostitems;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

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

    // Keep stock of identical items separate so a single death drop cannot promote an idle stack.
    private static final class Tier {
        final Map<StackKey, LinkedHashSet<UUID>> partial = new HashMap<>();
        final Map<StackKey, LinkedHashSet<UUID>> variants = new LinkedHashMap<>();
    }

    private final Map<UUID, LostItemEntry> entries = new LinkedHashMap<>();
    private final Tier priority = new Tier();
    private final Tier ordinary = new Tier();

    private Tier tier(LostItemEntry entry) {
        return entry.deathDrop() ? priority : ordinary;
    }

    boolean isEmpty() {
        return entries.isEmpty();
    }

    List<LostItemEntry> snapshot() {
        return List.copyOf(entries.values());
    }

    LostItemEntry get(UUID id) {
        return entries.get(id);
    }

    List<LostItemEntry> select(long seed, int limit, Predicate<ItemStack> eligible) {
        Random random = new Random(seed);
        List<UUID> ids = sample(priority, random, limit, Set.of(), eligible);
        ids.addAll(sample(ordinary, random, limit - ids.size(), priority.variants.keySet(), eligible));
        return copyEntries(ids);
    }

    /** Keep a trader's surviving offers in order, making room only for new death drops. */
    List<LostItemEntry> refresh(List<UUID> locked, long seed, int limit, Predicate<ItemStack> eligible) {
        if (limit <= 0) return List.of();
        List<UUID> selected = new ArrayList<>();
        List<UUID> regular = new ArrayList<>();
        Set<StackKey> chosen = new HashSet<>();
        for (UUID id : locked) {
            LostItemEntry entry = entries.get(id);
            if (entry == null || !eligible.test(entry.stack())) continue;
            StackKey key = new StackKey(entry.stack());
            if (!entry.deathDrop() && priority.variants.containsKey(key)) continue;
            if (chosen.add(key)) {
                if (entry.deathDrop()) {
                    selected.add(id);
                    if (selected.size() == limit) return copyEntries(selected);
                } else {
                    regular.add(id);
                }
            }
        }
        if (!locked.isEmpty() && selected.isEmpty() && regular.isEmpty()) {
            return select(seed, limit, eligible);
        }
        if (selected.size() < priority.variants.size()) {
            selected.addAll(sample(priority, new Random(seed), limit - selected.size(), chosen, eligible));
        }
        for (UUID id : regular) {
            if (selected.size() >= limit) break;
            selected.add(id);
        }
        return copyEntries(selected);
    }

    private List<LostItemEntry> copyEntries(List<UUID> ids) {
        return ids.stream().map(entries::get).map(LostItemEntry::copy).toList();
    }

    /** Uniform reservoir sampling over distinct variants within a tier. */
    private static List<UUID> sample(Tier tier, Random random, int limit, Set<StackKey> excluded,
                                     Predicate<ItemStack> eligible) {
        List<UUID> sample = new ArrayList<>();
        if (limit <= 0) return sample;
        int seen = 0;
        for (var group : tier.variants.entrySet()) {
            if (excluded.contains(group.getKey()) || !eligible.test(group.getKey().stack())) continue;
            int index = random.nextInt(++seen);
            if (index >= limit) continue;
            UUID id = group.getValue().iterator().next();
            if (seen <= limit) {
                sample.add(id);
                sample.set(seen - 1, sample.get(index));
            }
            sample.set(index, id);
        }
        return sample;
    }

    void add(LostItemEntry incoming) {
        ItemStack remaining = incoming.stack().copy();
        if (remaining.isStackable()) {
            StackKey key = new StackKey(remaining);
            var ids = tier(incoming).partial.get(key);
            while (ids != null && !ids.isEmpty() && !remaining.isEmpty()) {
                UUID id = ids.iterator().next();
                ItemStack stack = entries.get(id).stack().copy();
                int amount = Math.min(remaining.getCount(), stack.getMaxStackSize() - stack.getCount());
                remaining.shrink(amount);
                stack.grow(amount);
                replace(new LostItemEntry(id, stack, incoming.deathDrop()));
            }
        }
        if (!remaining.isEmpty()) {
            replace(new LostItemEntry(incoming.id(), remaining, incoming.deathDrop()));
        }
    }

    /** Update the quantity of an existing entry, or insert a new entry. */
    void replace(LostItemEntry entry) {
        UUID id = entry.id();
        ItemStack stack = entry.stack();
        Tier tier = tier(entry);
        LostItemEntry previous = entries.get(id);
        if (previous != null && isPartial(previous.stack())) {
            StackKey key = new StackKey(previous.stack());
            var ids = tier.partial.get(key);
            ids.remove(id);
            if (ids.isEmpty()) {
                tier.partial.remove(key);
            }
        }
        if (stack.isEmpty()) {
            entries.remove(id);
            if (previous != null) {
                StackKey key = new StackKey(previous.stack());
                var ids = tier.variants.get(key);
                ids.remove(id);
                if (ids.isEmpty()) {
                    tier.variants.remove(key);
                }
            }
        } else {
            if (previous == null) {
                tier.variants.computeIfAbsent(new StackKey(stack), ignored -> new LinkedHashSet<>()).add(id);
            }
            entries.put(id, entry);
            if (isPartial(stack)) {
                tier.partial.computeIfAbsent(new StackKey(stack), ignored -> new LinkedHashSet<>()).add(id);
            }
        }
    }

    private static boolean isPartial(ItemStack stack) {
        return stack.isStackable() && stack.getCount() < stack.getMaxStackSize();
    }
}
