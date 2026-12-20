package org.saltslostitems.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.saltslostitems.ItemTracking;
import org.saltslostitems.TrackedItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemEntity.class)
public abstract class LegacyContainerMixin {
    // 1.20.1 emits the contents without clearing their NBT. Recover the intact
    // parent instead. Unowned items and unsupported damage keep vanilla drops.
    @Redirect(method = "hurt", at = @At(value = "INVOKE",
            remap = false, target = "Lnet/minecraft/world/item/ItemStack;onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void saltsLostItems$keepContents(ItemStack stack, ItemEntity item, DamageSource source) {
        boolean container = stack.getItem() instanceof BundleItem
                || stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock;
        if (!container || ((TrackedItemEntity) item).saltsLostItems$getOwnerId() == null || !ItemTracking.isRecoverable(source)) {
            stack.onDestroyed(item, source);
        }
    }
}
