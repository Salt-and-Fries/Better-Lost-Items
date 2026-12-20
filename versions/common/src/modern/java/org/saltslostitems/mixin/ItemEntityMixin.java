package org.saltslostitems.mixin;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.saltslostitems.LegacyData;
import org.saltslostitems.SaltsLostItems;
import org.saltslostitems.DeathDropTrackingContext;
import org.saltslostitems.GameVersion;
import org.saltslostitems.LostItemsConfig;
import org.saltslostitems.LostItemsDebug;
import org.saltslostitems.LostItemsStorage;
import org.saltslostitems.LostItemsStorageManager;
import org.saltslostitems.TrackedDeathChunk;
import org.saltslostitems.TrackedItemEntity;
import org.saltslostitems.WorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;
import java.util.UUID;

/**
 * Adds ownership and loss handling to item entities.
 *
 * <p>This is the core of the mod's item tracking. Untagged despawns become public market items.
 * Tagged death drops are routed to a player's visible lost loot, hidden burned loot, hidden fallen
 * loot, or pending fetch tracking depending on how the entity disappears.</p>
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin implements TrackedItemEntity {
    @Shadow private int age;

    @Unique
    private UUID saltsLostItems$ownerId;
    @Unique
    private long saltsLostItems$trackedChunkLong = Long.MIN_VALUE;
    @Unique
    private boolean saltsLostItems$hasTrackedChunk;

    /**
     * @return player UUID attached to this item entity, or {@code null}
     */
    @Override
    public UUID saltsLostItems$getOwnerId() {
        return this.saltsLostItems$ownerId;
    }

    /**
     * Stores the death-owner UUID on this item entity.
     */
    @Override
    public void saltsLostItems$setOwnerId(UUID ownerId) {
        this.saltsLostItems$ownerId = ownerId;
    }

    /**
     * Persists the custom owner UUID with the vanilla item entity save data.
     */
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void saltsLostItems$writeTrackedOwner(ValueOutput tag, CallbackInfo ci) {
        if (this.saltsLostItems$ownerId != null) {
            tag.store("SaltsLostItemsOwner", UUIDUtil.CODEC, this.saltsLostItems$ownerId);
        }
    }

    /**
     * Restores the custom owner UUID when a chunk is loaded.
     */
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void saltsLostItems$readTrackedOwner(ValueInput tag, CallbackInfo ci) {
        this.saltsLostItems$ownerId = tag.read("SaltsLostItemsOwner", UUIDUtil.CODEC)
                .or(() -> tag.read(LegacyData.OWNER, UUIDUtil.CODEC)).orElse(null);
    }

    /**
     * Captures item stacks at the exact vanilla despawn discard point.
     */
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V", ordinal = 1))
    private void saltsLostItems$storeDespawningStack(CallbackInfo ci) {
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        if (!(itemEntity.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty() || this.age < 6000) {
            return;
        }

        if (this.saltsLostItems$ownerId == null) {
            if (!LostItemsConfig.isIdleDroppedItemsLootTableEnabled()) {
                return;
            }

            SaltsLostItems.LOGGER.info("[SLI DEBUG] Despawn storing UNCLAIMED entityId={} age={} stack={}", itemEntity.getId(), this.age, LostItemsDebug.stack(stack));
            LostItemsStorageManager.get(serverLevel.getServer()).addUnclaimed(stack);
        } else {
            SaltsLostItems.LOGGER.info("[SLI DEBUG] Despawn storing PLAYER entityId={} age={} owner={} stack={}", itemEntity.getId(), this.age, this.saltsLostItems$ownerId, LostItemsDebug.stack(stack));
            LostItemsStorage storage = LostItemsStorageManager.get(serverLevel.getServer());
            storage.addPlayerLostItem(this.saltsLostItems$ownerId, stack);
            this.saltsLostItems$untrackChunkIfEmpty(serverLevel, itemEntity.chunkPosition(), itemEntity.getId());
        }
    }

    /**
     * Captures tagged death loot that falls below the world before normal despawn.
     */
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V", shift = At.Shift.AFTER))
    private void saltsLostItems$storeBelowWorldDeathLoot(CallbackInfo ci) {
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        if (!(itemEntity.level() instanceof ServerLevel serverLevel) || this.saltsLostItems$ownerId == null) {
            return;
        }

        if (!itemEntity.isRemoved() || itemEntity.getY() >= serverLevel.getMinY() - 64.0D) {
            return;
        }

        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) {
            return;
        }

        SaltsLostItems.LOGGER.info(
                "[SLI DEBUG] BelowWorld storing FALLEN entityId={} owner={} y={} stack={}",
                itemEntity.getId(),
                this.saltsLostItems$ownerId,
                itemEntity.getY(),
                LostItemsDebug.stack(stack)
        );
        LostItemsStorage storage = LostItemsStorageManager.get(serverLevel.getServer());
        storage.addPlayerFallenItem(this.saltsLostItems$ownerId, stack);
        this.saltsLostItems$untrackChunkIfEmpty(serverLevel, itemEntity.chunkPosition(), itemEntity.getId());
    }

    /**
     * Captures tagged death loot destroyed by environmental damage.
     */
    @Inject(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V"))
    private void saltsLostItems$storeDestroyedDeathLoot(ServerLevel level, DamageSource damageSource, float amount, CallbackInfoReturnable<Boolean> cir) {
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        if (this.saltsLostItems$ownerId == null || !(itemEntity.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) {
            return;
        }

        LostItemsStorage storage = LostItemsStorageManager.get(serverLevel.getServer());
        if (this.saltsLostItems$isBurnDamage(damageSource)) {
            SaltsLostItems.LOGGER.info("[SLI DEBUG] Destroyed storing BURNED entityId={} owner={} source={} stack={}", itemEntity.getId(), this.saltsLostItems$ownerId, damageSource.type().msgId(), LostItemsDebug.stack(stack));
            storage.addPlayerBurnedItem(this.saltsLostItems$ownerId, stack);
            this.saltsLostItems$untrackChunkIfEmpty(serverLevel, itemEntity.chunkPosition(), itemEntity.getId());
        } else if (damageSource.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            SaltsLostItems.LOGGER.info("[SLI DEBUG] Destroyed storing FALLEN entityId={} owner={} source={} stack={}", itemEntity.getId(), this.saltsLostItems$ownerId, damageSource.type().msgId(), LostItemsDebug.stack(stack));
            storage.addPlayerFallenItem(this.saltsLostItems$ownerId, stack);
            this.saltsLostItems$untrackChunkIfEmpty(serverLevel, itemEntity.chunkPosition(), itemEntity.getId());
        } else if (damageSource.is(DamageTypes.CACTUS)) {
            SaltsLostItems.LOGGER.info("[SLI DEBUG] Destroyed storing LOST entityId={} owner={} source={} stack={}", itemEntity.getId(), this.saltsLostItems$ownerId, damageSource.type().msgId(), LostItemsDebug.stack(stack));
            storage.addPlayerLostItem(this.saltsLostItems$ownerId, stack);
            this.saltsLostItems$untrackChunkIfEmpty(serverLevel, itemEntity.chunkPosition(), itemEntity.getId());
        }
    }

    /**
     * Pushes the owner while a destroyed container item emits its contents.
     */
    @Inject(method = "hurtServer", at = @At("HEAD"))
    private void saltsLostItems$pushDestroyedContainerOwner(ServerLevel level, DamageSource damageSource, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (this.saltsLostItems$ownerId != null) {
            DeathDropTrackingContext.push(this.saltsLostItems$ownerId);
        }
    }

    /**
     * Pops the temporary owner after destroyed-container contents have spawned.
     */
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void saltsLostItems$popDestroyedContainerOwner(ServerLevel level, DamageSource damageSource, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (this.saltsLostItems$ownerId != null) {
            DeathDropTrackingContext.pop();
        }
    }

    /**
     * Prevents owned death drops from merging with unowned or differently owned items.
     */
    @Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
    private void saltsLostItems$stopMixedOwnershipMerges(ItemEntity other, CallbackInfo ci) {
        UUID otherOwner = ((TrackedItemEntity) other).saltsLostItems$getOwnerId();
        if (!Objects.equals(this.saltsLostItems$ownerId, otherOwner)) {
            ci.cancel();
        }
    }

    /**
     * Records the chunk containing this owned item so a future fetch can load it.
     */
    @Inject(method = "tick", at = @At("TAIL"))
    private void saltsLostItems$trackOwnerChunk(CallbackInfo ci) {
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        if (this.saltsLostItems$ownerId == null || !(itemEntity.level() instanceof ServerLevel serverLevel) || itemEntity.isRemoved()) {
            return;
        }

        ChunkPos currentChunk = itemEntity.chunkPosition();
        long currentChunkLong = GameVersion.pack(currentChunk);
        if (this.saltsLostItems$hasTrackedChunk && this.saltsLostItems$trackedChunkLong == currentChunkLong) {
            return;
        }

        if (this.saltsLostItems$hasTrackedChunk) {
            this.saltsLostItems$untrackChunkIfEmpty(serverLevel, GameVersion.unpack(this.saltsLostItems$trackedChunkLong), itemEntity.getId());
        }

        LostItemsStorageManager.get(serverLevel.getServer()).addTrackedDeathChunk(this.saltsLostItems$ownerId, serverLevel.dimension(), currentChunk.getMinBlockX() >> 4, currentChunk.getMinBlockZ() >> 4);
        this.saltsLostItems$trackedChunkLong = currentChunkLong;
        this.saltsLostItems$hasTrackedChunk = true;
    }

    /**
     * Removes a chunk marker when no other owned items remain in that chunk.
     */
    @Unique
    private void saltsLostItems$untrackChunkIfEmpty(ServerLevel serverLevel, ChunkPos chunkPos, int ignoredEntityId) {
        if (this.saltsLostItems$ownerId == null) {
            return;
        }

        AABB bounds = WorldAccess.bounds(serverLevel, chunkPos);

        boolean hasOtherOwnedItems = !serverLevel.getEntities(EntityTypeTest.forClass(ItemEntity.class), bounds,
                item -> item.getId() != ignoredEntityId && this.saltsLostItems$ownerId.equals(((TrackedItemEntity) item).saltsLostItems$getOwnerId())).isEmpty();
        if (!hasOtherOwnedItems) {
            LostItemsStorageManager.get(serverLevel.getServer()).removeTrackedDeathChunk(
                    this.saltsLostItems$ownerId,
                    TrackedDeathChunk.of(serverLevel.dimension(), chunkPos)
            );
        }
    }

    /**
     * @return whether a damage source should route death loot into burned storage
     */
    @Unique
    private boolean saltsLostItems$isBurnDamage(DamageSource damageSource) {
        return damageSource.is(DamageTypes.IN_FIRE)
                || damageSource.is(DamageTypes.ON_FIRE)
                || damageSource.is(DamageTypes.CAMPFIRE)
                || damageSource.is(DamageTypes.LAVA);
    }
}
