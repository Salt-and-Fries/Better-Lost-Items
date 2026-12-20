package org.saltslostitems;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * Durable state of a paid journey. The queue contains only the coordinates outstanding
 * from the original purchase. The exact supplies, including components, can be refunded
 * into retrieved loot. The deadline is measured in overworld game ticks, independent of
 * daylight. The preferred next morning is stored separately in PlayerRecoveryData.
 */
public record FetchPlan(List<TrackedDeathChunk> chunks, List<LostItemEntry> supplies, long deadline) {
    static final long MAX_WAIT_TICKS = 24_000L;
    public static final FetchPlan EMPTY = new FetchPlan(List.of(), List.of(), -1L);
    public static final Codec<FetchPlan> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TrackedDeathChunk.CODEC.listOf().fieldOf("chunks").forGetter(FetchPlan::chunks),
            LostItemEntry.CODEC.listOf().fieldOf("supplies").forGetter(FetchPlan::supplies),
            Codec.LONG.fieldOf("deadline").forGetter(FetchPlan::deadline)
    ).apply(instance, FetchPlan::new));

    public FetchPlan {
        chunks = List.copyOf(chunks);
        supplies = List.copyOf(supplies);
    }

    public FetchPlan copy() {
        return new FetchPlan(chunks, supplies.stream().map(LostItemEntry::copy).toList(), deadline);
    }

    long purchasedAt() {
        return deadline - MAX_WAIT_TICKS;
    }
}
