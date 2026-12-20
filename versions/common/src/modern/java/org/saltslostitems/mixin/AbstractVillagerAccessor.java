package org.saltslostitems.mixin;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Examines legacy trader saves without triggering lazy offer generation.
 */
@Mixin(AbstractVillager.class)
public interface AbstractVillagerAccessor {
    /**
     * Reads the target villager's current trade offers.
     */
    @Accessor("offers")
    MerchantOffers saltsLostItems$getOffers();

    /**
     * Resets a legacy market snapshot so vanilla can generate regular offers.
     */
    @Accessor("offers")
    void saltsLostItems$setOffers(MerchantOffers offers);
}
