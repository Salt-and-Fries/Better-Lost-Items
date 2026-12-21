package org.saltslostitems.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import org.saltslostitems.LostItemsConfig;
import org.saltslostitems.TrackedItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Mob.class)
public abstract class MobMixin {
    // Filter candidates before virtual dispatch, including mobs overriding pickUpItem.
    @Redirect(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;hasPickUpDelay()Z"))
    private boolean saltsLostItems$skipOwnedDrop(ItemEntity item) {
        return item.hasPickUpDelay() || (LostItemsConfig.hasTraderFeatures()
                && ((TrackedItemEntity) item).saltsLostItems$getOwnerId() != null);
    }
}
