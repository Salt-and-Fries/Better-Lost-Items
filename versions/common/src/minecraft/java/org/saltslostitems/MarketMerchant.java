package org.saltslostitems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Per-menu public offers. The real trader remains the customer and AI owner, but its
 * persistent vanilla Offers list is never replaced, even briefly during a world save.
 */
final class MarketMerchant implements Merchant {
    final ServerPlayer customer;
    final LostTraderSession trader;
    private final boolean recoveryEnabled = LostItemsConfig.isRecoveryEnabled();
    private final MerchantOffers offers = new MerchantOffers();
    private final Map<MerchantOffer, UUID> entries = new IdentityHashMap<>();

    MarketMerchant(ServerPlayer customer, LostTraderSession trader, List<LostItemEntry> stock) {
        this.customer = customer;
        this.trader = trader;
        MarketHistory history = trader.saltsLostItems$getMarketHistory();
        for (LostItemEntry entry : stock) {
            int quantity = history.quantities().get(entry.id());
            ItemStack result = entry.stack().copyWithCount(quantity);
            MerchantOffer offer = GameVersion.marketOffer(LostItemPrice.fromStack(result), result);
            offers.add(offer);
            entries.put(offer, entry.id());
        }
    }

    UUID entryId(MerchantOffer offer) {
        return entries.get(offer);
    }

    void completeSale(UUID id, MarketHistory updated) {
        trader.saltsLostItems$setMarketHistory(updated);
        offers.removeIf(offer -> id.equals(entries.get(offer)));
        entries.values().removeIf(id::equals);
        List<UUID> ids = trader.saltsLostItems$getMarketSelectionIds();
        ids.removeIf(id::equals);
        trader.saltsLostItems$setMarketSelectionIds(ids);
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers ignored) {
        // Only client-side merchants accept replacement offers from a synchronization packet.
    }

    @Override
    public void setTradingPlayer(Player player) {
        if (player == null && trader.getTradingPlayer() == customer) {
            trader.setTradingPlayer(null);
        }
    }

    @Override
    public Player getTradingPlayer() {
        return trader.getTradingPlayer() == customer ? customer : null;
    }

    // Part of Merchant on newer versions, called by MarketMenu on all versions.
    public boolean stillValid(Player player) {
        return player == customer && LostItemsConfig.isIdleDroppedItemsLootTableEnabled()
                && recoveryEnabled == LostItemsConfig.isRecoveryEnabled()
                && LostItemsTradeController.isCustomer(customer, trader);
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        trader.notifyTrade(offer);
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
        trader.notifyTradeUpdated(stack);
    }

    @Override
    public int getVillagerXp() {
        return trader.getVillagerXp();
    }

    @Override
    public void overrideXp(int xp) {
        trader.overrideXp(xp);
    }

    @Override
    public boolean showProgressBar() {
        return trader.showProgressBar();
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return trader.getNotifyTradeSound();
    }

    @Override
    public boolean isClientSide() {
        return false;
    }
}
