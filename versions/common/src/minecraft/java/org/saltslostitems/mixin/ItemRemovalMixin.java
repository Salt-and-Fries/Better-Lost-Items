package org.saltslostitems.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.saltslostitems.ItemTracking;
import org.saltslostitems.TrackedItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class ItemRemovalMixin {
    @Inject(method = "onBelowWorld", at = @At("HEAD"), cancellable = true)
    private void saltsLostItems$void(CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity item && !ItemTracking.destroyed(item, item.damageSources().fellOutOfWorld())) {
            ci.cancel();
        }
    }

    // Player, mob and hopper pickup end in removal. Unloading for a save does not.
    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void saltsLostItems$removed(Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason.shouldDestroy() && (Object) this instanceof ItemEntity item
                && !item.isRemoved() && item.level() instanceof ServerLevel level) {
            ItemTracking.untrack(level, item, ((TrackedItemEntity) item).saltsLostItems$getOwnerId(), item.chunkPosition());
        }
    }
}
