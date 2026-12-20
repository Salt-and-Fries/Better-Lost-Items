package org.saltslostitems.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import org.saltslostitems.TrackedItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents mobs from stealing player death drops before the recovery system can track them.
 */
@Mixin(Mob.class)
public abstract class MobMixin {
    /**
     * Cancels mob pickup for item entities tagged with a death owner.
     */
    @Inject(method = "pickUpItem", at = @At("HEAD"), cancellable = true)
    private void saltsLostItems$preventDeathLootPickup(net.minecraft.server.level.ServerLevel level, ItemEntity itemEntity, CallbackInfo ci) {
        if (((TrackedItemEntity) itemEntity).saltsLostItems$getOwnerId() != null) {
            ci.cancel();
        }
    }
}
