package org.saltslostitems;

import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Dispatch points installed separately on the dedicated server and physical client. */
public final class LostItemsNetworking {
    private static Consumer<LostItemsPacket> toServer;
    private static BiConsumer<ServerPlayer, LostItemsPacket> toPlayer;

    // Handlers run on the client main thread, in the same order as the vanilla menu open.
    private static RecoveryRules nextMenuRules;

    private LostItemsNetworking() {}

    public static void sendRules(ServerPlayer player) {
        toPlayer.accept(player, new RecoveryRulesPayload(LostItemsConfig.encode()));
    }

    public static void receiveRules(RecoveryRulesPayload packet) {
        nextMenuRules = LostItemsConfig.decode(packet.json());
    }

    static RecoveryRules consumeRules() {
        RecoveryRules rules = nextMenuRules;
        nextMenuRules = null;
        return rules != null ? rules : LostItemsConfig.rules();
    }

    public static void registerClient(Consumer<LostItemsPacket> sender) {
        toServer = sender;
    }

    public static void registerServer(BiConsumer<ServerPlayer, LostItemsPacket> sender) {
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
            if (player.containerMenu instanceof LostItemsRecoveryMenu menu && menu.containerId == scroll.containerId() && menu.stillValid(player)) {
                menu.setScrollRows(scroll.leftScrollRow(), scroll.rightScrollRow());
            }
        } else if (payload instanceof SwitchTraderTabPayload tab) {
            if (player.containerMenu.containerId == tab.containerId()) {
                LostItemsTradeController.handleTabSwitch(player, tab.recoveryTab());
            }
        }
    }
}
