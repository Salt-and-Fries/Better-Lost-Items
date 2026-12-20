package org.saltslostitems;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.saltslostitems.mixin.AbstractVillagerAccessor;
import org.saltslostitems.mixin.MerchantMenuAccessor;

import java.util.List;
import java.util.UUID;

/**
 * Server-side coordinator for all wandering-trader interactions added by this mod.
 *
 * <p>The controller owns the boundary between vanilla merchant screens and the custom recovery
 * menu. Wandering traders keep their public market selection on the entity itself, while each
 * player sees their own death-loot recovery state pulled from {@link LostItemsStorage}.</p>
 */
public final class LostItemsTradeController {
    private static final int MARKET_LIMIT = 8;
    private static final double TRADER_INTERACTION_RANGE_SQR = 64.0D;

    private LostItemsTradeController() {
    }

    /** A custom market keeps a private offer list while the entity continues to own its vanilla trades. */
    public static Merchant getTrader(MerchantMenu menu) {
        return menu instanceof MarketMenu market ? market.trader() : ((MerchantMenuAccessor) menu).saltsLostItems$getTrader();
    }

    private static boolean inRange(ServerPlayer player, LostTraderSession trader) {
        Entity entity = trader.saltsLostItems$entity();
        return player.isAlive() && !player.isSpectator() && entity.isAlive() && entity.level() == player.level()
                && player.distanceToSqr(entity) <= TRADER_INTERACTION_RANGE_SQR
                && !LostItemsTraderJourneyManager.isDeparting(entity);
    }

    static boolean isCustomer(ServerPlayer player, LostTraderSession trader) {
        return trader.getTradingPlayer() == player && inRange(player, trader);
    }

    public static boolean openPreferredScreen(LostTraderSession trader, ServerPlayer player) {
        if (!inRange(player, trader) || trader.getTradingPlayer() != null) {
            return false;
        }

        LostItemsStorage storage = LostItemsStorageManager.get(player.level().getServer());
        List<LostItemEntry> entries = getLockedMarketEntries(trader, storage);
        if (entries.isEmpty() && LostItemsConfig.isIdleDroppedItemsLootTableEnabled()) {
            openRecoveryScreen(player, trader, 0);
        } else {
            openMarket(player, trader, entries);
        }
        return true;
    }

    /** Refresh tab badges only for the menu that still owns this trader. */
    public static void sendCurrentTabState(ServerPlayer player, LostTraderSession trader) {
        if (!(player.containerMenu instanceof MerchantMenu menu) || getTrader(menu) != trader || !isCustomer(player, trader)) {
            return;
        }
        LostItemsStorage storage = LostItemsStorageManager.get(player.level().getServer());
        int offers = menu instanceof MarketMenu market ? market.availableOffers() : 0;
        LostItemsNetworking.sendToPlayer(player, new TraderTabStatePayload(
                menu.containerId, false, offers, getRecoveryTabCount(storage, player.getUUID())));
    }

    public static void handleTabSwitch(ServerPlayer player, boolean recoveryTab) {
        if (!recoveryTab || !(player.containerMenu instanceof MerchantMenu menu)
                || !(getTrader(menu) instanceof LostTraderSession trader)
                || !isCustomer(player, trader) || !menu.stillValid(player)) {
            return;
        }
        player.closeContainer();
        openRecoveryScreen(player, trader, getMarketCount(trader, player.level().getServer()));
    }

    public static void handleOpenMarket(ServerPlayer player, int traderEntityId) {
        if (!(player.containerMenu instanceof LostItemsRecoveryMenu menu)
                || menu.getTraderEntityId() != traderEntityId
                || !(player.level().getEntity(traderEntityId) instanceof LostTraderSession trader)
                || !isCustomer(player, trader) || !menu.stillValid(player)) {
            return;
        }
        // Closing the old menu clears its customer synchronously. Assign the new customer afterwards.
        player.closeContainer();
        openMarket(player, trader, getLockedMarketEntries(trader, LostItemsStorageManager.get(player.level().getServer())));
    }

    private static void openMarket(ServerPlayer player, LostTraderSession trader, List<LostItemEntry> entries) {
        if (!inRange(player, trader) || trader.getTradingPlayer() != null) {
            return;
        }
        trader.setTradingPlayer(player);
        Component name = trader.saltsLostItems$entity().getDisplayName();
        if (entries.isEmpty()) {
            trader.openTradingScreen(player, name, 1);
        } else {
            player.openMenu(new SimpleMenuProvider(
                    (id, inventory, ignored) -> new LostMarketMenu(id, inventory, player, trader, entries), name));
        }

        if (player.containerMenu instanceof MerchantMenu menu && getTrader(menu) == trader) {
            if (menu instanceof MarketMenu market) {
                market.sendOffers();
            } else {
                sendCurrentTabState(player, trader);
            }
        } else if (trader.getTradingPlayer() == player) {
            trader.setTradingPlayer(null);
        }
    }

    private static void openRecoveryScreen(ServerPlayer player, LostTraderSession trader, int marketCount) {
        if (!inRange(player, trader) || trader.getTradingPlayer() != null) {
            return;
        }
        trader.setTradingPlayer(player);
        LostItemsNetworking.sendRules(player);
        if (player.openMenu(new SimpleMenuProvider(
                (id, inventory, ignored) -> new LostItemsRecoveryMenu(id, inventory, player, trader.saltsLostItems$entity().getId(), marketCount),
                Component.literal("Lost Item Recovery")
        )).isEmpty() && trader.getTradingPlayer() == player) {
            trader.setTradingPlayer(null);
        }
    }

    /**
     * Older versions sometimes serialized the active public menu into vanilla Offers. Only
     * reset lists matching the complete old one-use market signature on legacy tagged traders.
     * New saves always keep their own vanilla offers and remaining uses.
     */
    public static void repairLegacyOffers(LostTraderSession trader) {
        AbstractVillagerAccessor access = (AbstractVillagerAccessor) trader;
        MerchantOffers offers = access.saltsLostItems$getOffers();
        if (offers == null || offers.isEmpty() || offers.size() > MARKET_LIMIT
                || offers.size() > trader.saltsLostItems$getMarketSelectionIds().size()) {
            return;
        }
        for (MerchantOffer offer : offers) {
            if (offer.getMaxUses() != 1 || offer.getXp() != 0 || offer.getPriceMultiplier() != 0.0F
                    || !offer.getCostB().isEmpty() || !offer.getBaseCostA().is(Items.EMERALD)
                    || offer.getBaseCostA().getCount() != LostItemPrice.fromStack(offer.getResult()).emeraldValue()) {
                return;
            }
        }
        access.saltsLostItems$setOffers(null);
    }

    /**
     * Returns the persisted market selection for a trader, repairing stale IDs when needed.
     */
    private static List<LostItemEntry> getLockedMarketEntries(LostTraderSession trader, LostItemsStorage storage) {
        if (!LostItemsConfig.isIdleDroppedItemsLootTableEnabled()) {
            return List.of();
        }

        lockMarketSelectionIfNeeded(trader, storage);

        List<UUID> selectionIds = trader.saltsLostItems$getMarketSelectionIds();
        List<LostItemEntry> selectedEntries = storage.getUnclaimedItems(selectionIds);
        if (!selectedEntries.isEmpty() || selectionIds.isEmpty() || !storage.hasUnclaimedItems()) {
            return selectedEntries;
        }

        trader.saltsLostItems$setMarketSelectionIds(List.of());
        trader.saltsLostItems$setLockedMarketSelection(false);
        lockMarketSelectionIfNeeded(trader, storage);
        return storage.getUnclaimedItems(trader.saltsLostItems$getMarketSelectionIds());
    }

    /**
     * Ensures a trader spawned by vanilla has selected its Salt's Lost Items market entries.
     */
    public static void ensureMarketSelectionLocked(LostTraderSession trader, MinecraftServer server) {
        if (!LostItemsConfig.isIdleDroppedItemsLootTableEnabled()) {
            return;
        }

        lockMarketSelectionIfNeeded(trader, LostItemsStorageManager.get(server));
    }

    /**
     * @return number of custom market offers currently available from a trader
     */
    public static int getMarketCount(LostTraderSession trader, MinecraftServer server) {
        return getLockedMarketEntries(trader, LostItemsStorageManager.get(server)).size();
    }

    /**
     * Computes the count shown on the recovery tab badge.
     */
    private static int getRecoveryTabCount(LostItemsStorage storage, UUID playerId) {
        var counts = storage.counts(playerId);
        return counts.lost() + counts.purchased()
                + (LostItemsConfig.isBurnedFetchEnabled() ? counts.burned() : 0)
                + (LostItemsConfig.isVoidFetchEnabled() ? counts.fallen() : 0)
                + (LostItemsConfig.isFetchEnabled() ? counts.pending() + counts.tracked() : 0);
    }

    /**
     * Randomly chooses up to eight unique item stacks for one wandering trader.
     *
     * <p>The sampling seed is derived from the trader UUID so the selection is stable if the method
     * is called more than once before entity save data is written.</p>
     */
    private static void lockMarketSelectionIfNeeded(LostTraderSession trader, LostItemsStorage storage) {
        if (!LostItemsConfig.isIdleDroppedItemsLootTableEnabled()) {
            return;
        }

        if (trader.saltsLostItems$hasLockedMarketSelection()) {
            return;
        }

        UUID traderId = trader.saltsLostItems$entity().getUUID();
        long seed = traderId.getMostSignificantBits() ^ traderId.getLeastSignificantBits();
        List<UUID> ids = storage.selectMarketItems(seed, MARKET_LIMIT).stream().map(LostItemEntry::id).toList();
        trader.saltsLostItems$setMarketSelectionIds(ids);
        trader.saltsLostItems$setLockedMarketSelection(true);
    }
}
