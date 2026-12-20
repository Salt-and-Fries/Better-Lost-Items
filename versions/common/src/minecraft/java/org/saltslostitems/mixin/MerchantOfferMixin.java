package org.saltslostitems.mixin;

import net.minecraft.world.item.trading.MerchantOffer;
import org.saltslostitems.SaltsLostItems;
import org.saltslostitems.LostItemsDebug;
import org.saltslostitems.LostOfferData;
import org.saltslostitems.LostOfferTracking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds Salt's Lost Items metadata to vanilla merchant offers.
 *
 * <p>The debug hooks around {@code take} were useful for payment-slot bugs and remain guarded so
 * they only log custom offers.</p>
 */
@Mixin(MerchantOffer.class)
public abstract class MerchantOfferMixin implements LostOfferTracking {
    @Unique
    private LostOfferData saltsLostItems$offerData;

    /**
     * @return metadata attached by {@link org.saltslostitems.LostItemsTradeController}
     */
    @Override
    public LostOfferData saltsLostItems$getOfferData() {
        return this.saltsLostItems$offerData;
    }

    /**
     * Stores metadata on a custom offer.
     */
    @Override
    public void saltsLostItems$setOfferData(LostOfferData data) {
        this.saltsLostItems$offerData = data;
    }

    /**
     * Logs payment slot state before Minecraft consumes a custom offer's costs.
     */
    @Inject(method = "take", at = @At("HEAD"))
    private void saltsLostItems$logBeforeTake(net.minecraft.world.item.ItemStack costAStack, net.minecraft.world.item.ItemStack costBStack, CallbackInfoReturnable<Boolean> cir) {
        if (this.saltsLostItems$offerData == null) {
            return;
        }

        MerchantOffer offer = (MerchantOffer) (Object) this;
        SaltsLostItems.LOGGER.info(
                "[SLI DEBUG] MerchantOffer.take BEFORE offerKind={} entryId={} inputA={} inputB={} offerCostA={} offerCostB={} result={} uses={}/{}",
                this.saltsLostItems$offerData.kind(),
                this.saltsLostItems$offerData.entryId(),
                LostItemsDebug.stack(costAStack),
                LostItemsDebug.stack(costBStack),
                LostItemsDebug.stack(offer.getCostA()),
                LostItemsDebug.stack(offer.getCostB()),
                LostItemsDebug.stack(offer.getResult()),
                offer.getUses(),
                offer.getMaxUses()
        );
    }

    /**
     * Logs payment slot state after Minecraft attempts to consume a custom offer's costs.
     */
    @Inject(method = "take", at = @At("RETURN"))
    private void saltsLostItems$logAfterTake(net.minecraft.world.item.ItemStack costAStack, net.minecraft.world.item.ItemStack costBStack, CallbackInfoReturnable<Boolean> cir) {
        if (this.saltsLostItems$offerData == null) {
            return;
        }

        MerchantOffer offer = (MerchantOffer) (Object) this;
        SaltsLostItems.LOGGER.info(
                "[SLI DEBUG] MerchantOffer.take AFTER offerKind={} entryId={} success={} remainingA={} remainingB={} uses={}/{}",
                this.saltsLostItems$offerData.kind(),
                this.saltsLostItems$offerData.entryId(),
                cir.getReturnValue(),
                LostItemsDebug.stack(costAStack),
                LostItemsDebug.stack(costBStack),
                offer.getUses(),
                offer.getMaxUses()
        );
    }
}
