package org.saltslostitems.mixin;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.saltslostitems.LegacyData;
import org.saltslostitems.TrackedItemEntity;
import org.saltslostitems.ItemTracking;
import org.saltslostitems.DeathDropTrackingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    /**
     * Persists the custom owner UUID with the vanilla item entity save data.
     */
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void saltsLostItems$writeTrackedOwner(ValueOutput tag, CallbackInfo ci) {
        java.util.UUID owner = ((TrackedItemEntity) this).saltsLostItems$getOwnerId();
        TrackedItemEntity tracked = (TrackedItemEntity) this;
        if (tracked.saltsLostItems$isCosmetic()) tag.putBoolean("SaltsLostItemsCosmetic", true);
        if (owner != null) {
            tag.putLong("SaltsLostItemsOwnerSince", tracked.saltsLostItems$getOwnerSince());
            tag.store("SaltsLostItemsOwner", UUIDUtil.CODEC, owner);
        }
    }

    /**
     * Restores the custom owner UUID when a chunk is loaded.
     */
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void saltsLostItems$readTrackedOwner(ValueInput tag, CallbackInfo ci) {
        ((TrackedItemEntity) this).saltsLostItems$setOwnerId(tag.read("SaltsLostItemsOwner", UUIDUtil.CODEC)
                .or(() -> tag.read(LegacyData.OWNER, UUIDUtil.CODEC)).orElse(null));
        ((TrackedItemEntity) this).saltsLostItems$restoreTracking(
                tag.getLongOr("SaltsLostItemsOwnerSince", -1L), tag.getBooleanOr("SaltsLostItemsCosmetic", false));
    }

    // A failed write must leave the entity in the world for a later retry.
    @Inject(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V"), cancellable = true)
    private void saltsLostItems$storeDestroyedDeathLoot(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (!ItemTracking.destroyed(item, source)) {
            // Cancelling before a return instruction skips the normal RETURN injection.
            DeathDropTrackingContext.pop();
            cir.setReturnValue(false);
        }
    }

    /**
     * Pushes the owner while a destroyed container item emits its contents.
     */
    @Inject(method = "hurtServer", at = @At("HEAD"))
    private void saltsLostItems$pushDestroyedContainerOwner(ServerLevel level, DamageSource damageSource, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (((TrackedItemEntity) this).saltsLostItems$getOwnerId() != null) {
            DeathDropTrackingContext.push(((TrackedItemEntity) this).saltsLostItems$getOwnerId());
        }
    }

    /**
     * Pops the temporary owner after destroyed-container contents have spawned.
     */
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void saltsLostItems$popDestroyedContainerOwner(ServerLevel level, DamageSource damageSource, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (((TrackedItemEntity) this).saltsLostItems$getOwnerId() != null) {
            DeathDropTrackingContext.pop();
        }
    }
}
