package org.betterLostItems.better_lost_items;

import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Dispatch points installed separately on the dedicated server and physical client. */
public final class LostItemsNetworking {
    private static Consumer<LostItemsPacket> toServer;
    private static BiConsumer<ServerPlayer, TraderTabStatePayload> toPlayer;

    private LostItemsNetworking() {}

    public static void registerClient(Consumer<LostItemsPacket> sender) {
        toServer = sender;
    }

    public static void registerServer(BiConsumer<ServerPlayer, TraderTabStatePayload> sender) {
        toPlayer = sender;
    }

    public static void sendToServer(LostItemsPacket payload) {
        toServer.accept(payload);
    }

    public static void sendToPlayer(ServerPlayer player, TraderTabStatePayload payload) {
        toPlayer.accept(player, payload);
    }

    public static void handle(ServerPlayer player, LostItemsPacket payload) {
        if (payload instanceof RecoveryScrollPayload scroll) {
            if (player.containerMenu instanceof LostItemsRecoveryMenu menu && menu.containerId == scroll.containerId()) {
                menu.setScrollRows(scroll.leftScrollRow(), scroll.rightScrollRow());
            }
        } else if (payload instanceof SwitchTraderTabPayload tab) {
            if (player.containerMenu.containerId == tab.containerId()) {
                LostItemsTradeController.handleTabSwitch(player, tab.recoveryTab());
            }
        } else if (payload instanceof OpenTraderMarketPayload market) {
            LostItemsTradeController.handleOpenMarket(player, market.traderEntityId());
        } else if (payload instanceof PurchaseRecoveryItemsPayload purchase) {
            LostItemsTradeController.handlePurchaseRecovery(player, purchase.traderEntityId(), purchase.emeraldOffer());
        } else if (payload instanceof CollectRecoveryItemPayload collect) {
            LostItemsTradeController.handleCollectRecoveryItem(player, collect.traderEntityId(), collect.entryId());
        }
    }
}
