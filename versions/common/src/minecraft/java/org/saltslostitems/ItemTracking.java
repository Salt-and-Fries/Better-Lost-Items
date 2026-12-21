package org.saltslostitems;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import java.util.UUID;

/** Server-side item capture and per-owner chunk markers. */
public final class ItemTracking {
    private ItemTracking() {}

    public static boolean isRecoverable(DamageSource source) {
        return LostItemsConfig.isRecoveryEnabled() && (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.CACTUS));
    }

    public static boolean destroyed(ItemEntity item, DamageSource source) {
        if (!(item.level() instanceof ServerLevel level) || item.isRemoved() || item.getItem().isEmpty()
                || !isRecoverable(source)) return true;
        TrackedItemEntity tracked = (TrackedItemEntity) item;
        UUID owner = tracked.saltsLostItems$getOwnerId();
        if (owner == null || tracked.saltsLostItems$isCosmetic()) return true;
        LostItemsStorage data = LostItemsStorageManager.get(level.getServer());
        if (source.is(DamageTypes.CACTUS)) return data.addPlayerLostItem(owner, item.getItem(), item.getUUID());
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) return data.addPlayerFallenItem(owner, item.getItem(), item.getUUID());
        return data.addPlayerBurnedItem(owner, item.getItem(), item.getUUID());
    }

    public static void untrack(ServerLevel level, ItemEntity removed, UUID owner, ChunkPos chunk) {
        if (owner == null) return;
        // The bounds also intersect items whose center belongs to a neighboring chunk.
        boolean occupied = !level.getEntitiesOfClass(ItemEntity.class, WorldAccess.bounds(level, chunk),
                other -> other != removed && !other.isRemoved() && !other.getItem().isEmpty()
                        && chunk.equals(other.chunkPosition())
                        && owner.equals(((TrackedItemEntity) other).saltsLostItems$getOwnerId())).isEmpty();
        if (!occupied) {
            LostItemsStorageManager.get(level.getServer()).removeTrackedDeathChunk(owner, TrackedDeathChunk.of(level.dimension(), chunk));
        }
    }
}
