package org.saltslostitems.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.saltslostitems.LegacyData;
import org.saltslostitems.LostItemsConfig;
import org.saltslostitems.LostItemsTradeController;
import org.saltslostitems.LostItemsTraderJourneyManager;
import org.saltslostitems.LostTraderSession;
import org.saltslostitems.MarketHistory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Replaces wandering-trader interaction with Salt's Lost Items tab-aware behavior.
 *
 * <p>The mixin also stores each trader's locked public market selection. That makes offers stable
 * across closing/reopening the UI and across world saves.</p>
 */
@Mixin(WanderingTrader.class)
public abstract class WanderingTraderMixin implements LostTraderSession {
    @Unique
    private boolean saltsLostItems$marketSelectionLocked;
    @Unique
    private final List<UUID> saltsLostItems$marketSelectionIds = new ArrayList<>();

    @Unique
    private MarketHistory saltsLostItems$marketHistory = MarketHistory.EMPTY;

    @Override
    public MarketHistory saltsLostItems$getMarketHistory() {
        return this.saltsLostItems$marketHistory;
    }

    @Override
    public void saltsLostItems$setMarketHistory(MarketHistory history) {
        this.saltsLostItems$marketHistory = history;
    }

    /**
     * @return whether this trader has chosen and locked its market entries
     */
    @Override
    public boolean saltsLostItems$hasLockedMarketSelection() {
        return this.saltsLostItems$marketSelectionLocked;
    }

    /**
     * Sets whether the market selection should be reused.
     */
    @Override
    public void saltsLostItems$setLockedMarketSelection(boolean locked) {
        this.saltsLostItems$marketSelectionLocked = locked;
    }

    /**
     * @return copied storage entry IDs for this trader's market offers
     */
    @Override
    public List<UUID> saltsLostItems$getMarketSelectionIds() {
        return new ArrayList<>(this.saltsLostItems$marketSelectionIds);
    }

    /**
     * Replaces the locked market entry IDs.
     */
    @Override
    public void saltsLostItems$setMarketSelectionIds(List<UUID> ids) {
        this.saltsLostItems$marketSelectionIds.clear();
        this.saltsLostItems$marketSelectionIds.addAll(ids);
    }

    /**
     * Opens either the market tab or recovery tab instead of vanilla wandering-trader behavior.
     */
    @Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
    private void saltsLostItems$handleLostItemsTrading(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        // The server owns the settings. Leave client prediction and fully disabled traders to vanilla.
        if (player.level().isClientSide() || !LostItemsConfig.hasTraderFeatures()) return;
        WanderingTrader trader = (WanderingTrader) (Object) this;
        if (LostItemsTraderJourneyManager.isDeparting(trader)) {
            cir.setReturnValue(InteractionResult.CONSUME);
            return;
        }

        ItemStack heldItem = player.getItemInHand(hand);
        if (heldItem.is(Items.VILLAGER_SPAWN_EGG) || !trader.isAlive() || trader.isTrading() || trader.isBaby()) {
            return;
        }

        if (hand == InteractionHand.MAIN_HAND) {
            player.awardStat(Stats.TALKED_TO_VILLAGER);
        }

        if (player instanceof ServerPlayer serverPlayer && LostItemsTradeController.openPreferredScreen(this, serverPlayer)) {
            cir.setReturnValue(InteractionResult.SUCCESS);
            return;
        }

        cir.setReturnValue(InteractionResult.CONSUME);
    }

    /**
     * Locks a market selection when vanilla generates trader offers during spawn.
     */
    @Inject(method = "updateTrades", at = @At("TAIL"))
    private void saltsLostItems$lockMarketSelectionOnTradeGeneration(CallbackInfo ci) {
        WanderingTrader trader = (WanderingTrader) (Object) this;
        if (!this.saltsLostItems$marketSelectionLocked && trader.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            LostItemsTradeController.ensureMarketSelectionLocked(this, serverLevel.getServer());
        }
    }

    /**
     * Persists custom market selection data on the trader entity.
     */
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void saltsLostItems$saveMarketSelection(CompoundTag tag, CallbackInfo ci) {
        tag.putBoolean("SaltsLostItemsSeparateOffers", true);
        tag.putBoolean("SaltsLostItemsMarketSelectionLocked", this.saltsLostItems$marketSelectionLocked);
        ListTag ids = new ListTag();
        for (UUID id : this.saltsLostItems$marketSelectionIds) {
            ids.add(StringTag.valueOf(id.toString()));
        }
        tag.put("SaltsLostItemsMarketSelectionIds", ids);
        MarketHistory.CODEC.encodeStart(NbtOps.INSTANCE, this.saltsLostItems$marketHistory).result()
                .ifPresent(value -> tag.put("SaltsLostItemsMarketHistory", value));
    }

    /**
     * Restores custom market selection data from the trader entity save data.
     */
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void saltsLostItems$loadMarketSelection(CompoundTag tag, CallbackInfo ci) {
        this.saltsLostItems$marketHistory = tag.contains("SaltsLostItemsMarketHistory")
                ? MarketHistory.CODEC.parse(NbtOps.INSTANCE, tag.get("SaltsLostItemsMarketHistory")).result().orElse(MarketHistory.EMPTY)
                : MarketHistory.EMPTY;
        this.saltsLostItems$marketSelectionLocked = tag.getBoolean(tag.contains("SaltsLostItemsMarketSelectionLocked")
                ? "SaltsLostItemsMarketSelectionLocked" : LegacyData.MARKET_LOCKED);
        this.saltsLostItems$marketSelectionIds.clear();
        ListTag ids = tag.getList(tag.contains("SaltsLostItemsMarketSelectionIds")
                ? "SaltsLostItemsMarketSelectionIds" : LegacyData.MARKET_IDS, 8);
        for (int index = 0; index < ids.size(); index++) {
            try {
                this.saltsLostItems$marketSelectionIds.add(UUID.fromString(ids.getString(index)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (this.saltsLostItems$marketSelectionLocked && !tag.getBoolean("SaltsLostItemsSeparateOffers")) {
            LostItemsTradeController.repairLegacyOffers(this);
        }
    }
}
