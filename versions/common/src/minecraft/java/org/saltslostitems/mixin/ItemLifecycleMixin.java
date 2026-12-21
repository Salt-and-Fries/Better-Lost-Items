package org.saltslostitems.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import org.saltslostitems.ItemEconomy;
import org.saltslostitems.ItemTracking;
import org.saltslostitems.LostItemsConfig;
import org.saltslostitems.LostItemsStorage;
import org.saltslostitems.LostItemsStorageManager;
import org.saltslostitems.TrackedItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;
import java.util.UUID;

@Mixin(ItemEntity.class)
public abstract class ItemLifecycleMixin implements TrackedItemEntity {
    @Unique private UUID saltsLostItems$owner;
    @Unique private long saltsLostItems$since = -1L;
    @Unique private ChunkPos saltsLostItems$tracked;
    @Unique private boolean saltsLostItems$cosmetic;
    @Unique private boolean saltsLostItems$restored;

    @Override public UUID saltsLostItems$getOwnerId() { return saltsLostItems$owner; }
    @Override public long saltsLostItems$getOwnerSince() { return saltsLostItems$since; }
    @Override public boolean saltsLostItems$isCosmetic() { return saltsLostItems$cosmetic; }

    @Override
    public void saltsLostItems$setOwnerId(UUID owner) {
        if (Objects.equals(owner, saltsLostItems$owner)) return;
        saltsLostItems$owner = owner;
        saltsLostItems$since = owner != null && ((ItemEntity) (Object) this).level() instanceof ServerLevel level
                ? level.getServer().overworld().getGameTime() : -1L;
    }

    @Override
    public void saltsLostItems$restoreTracking(long since, boolean cosmetic) {
        saltsLostItems$since = since;
        saltsLostItems$cosmetic = cosmetic;
        saltsLostItems$restored = true;
    }

    @Inject(method = "makeFakeItem", at = @At("HEAD"))
    private void saltsLostItems$markCosmetic(CallbackInfo ci) {
        saltsLostItems$cosmetic = true;
    }

    @Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
    private void saltsLostItems$checkOwnership(ItemEntity candidate, CallbackInfo ci) {
        if (!LostItemsConfig.hasTraderFeatures()) return;
        TrackedItemEntity other = (TrackedItemEntity) candidate;
        if (saltsLostItems$cosmetic || other.saltsLostItems$isCosmetic()
                || !Objects.equals(saltsLostItems$owner, other.saltsLostItems$getOwnerId())
                || saltsLostItems$since != other.saltsLostItems$getOwnerSince()) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void saltsLostItems$checkReceipt(CallbackInfo ci) {
        if (!saltsLostItems$restored) return;
        saltsLostItems$restored = false;
        ItemEntity item = (ItemEntity) (Object) this;
        if (item.level() instanceof ServerLevel level && LostItemsStorageManager.get(level.getServer()).wasCaptured(item.getUUID())) {
            item.discard();
            ci.cancel();
        }
    }

    // This is the actual expiry point, which respects loader-specific lifespans.
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V", ordinal = 1), cancellable = true)
    private void saltsLostItems$expire(CallbackInfo ci) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (item.isRemoved() || saltsLostItems$cosmetic || item.getItem().isEmpty()
                || !(item.level() instanceof ServerLevel level)) return;
        boolean recover = saltsLostItems$owner != null && LostItemsConfig.isRecoveryEnabled();
        if (!recover && (!LostItemsConfig.isIdleDroppedItemsLootTableEnabled()
                || !ItemEconomy.marketable(item.getItem()))) return;

        LostItemsStorage data = LostItemsStorageManager.get(level.getServer());
        boolean saved = recover
                ? data.addPlayerLostItem(saltsLostItems$owner, item.getItem(), item.getUUID())
                : data.addUnclaimed(item.getItem(), item.getUUID(), saltsLostItems$owner != null);
        if (!saved) ci.cancel();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void saltsLostItems$track(CallbackInfo ci) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (saltsLostItems$owner == null || saltsLostItems$cosmetic || item.isRemoved()
                || !(item.level() instanceof ServerLevel level)) return;
        if (!LostItemsConfig.isRecoveryEnabled()) {
            if (saltsLostItems$tracked != null) {
                ItemTracking.untrack(level, item, saltsLostItems$owner, saltsLostItems$tracked);
                saltsLostItems$tracked = null;
            }
            return;
        }
        ChunkPos chunk = item.chunkPosition();
        if (chunk.equals(saltsLostItems$tracked)) return;
        if (saltsLostItems$tracked != null) ItemTracking.untrack(level, item, saltsLostItems$owner, saltsLostItems$tracked);
        LostItemsStorageManager.get(level.getServer()).addTrackedDeathChunk(saltsLostItems$owner, level.dimension(),
                chunk.getMinBlockX() >> 4, chunk.getMinBlockZ() >> 4);
        saltsLostItems$tracked = chunk;
    }
}
