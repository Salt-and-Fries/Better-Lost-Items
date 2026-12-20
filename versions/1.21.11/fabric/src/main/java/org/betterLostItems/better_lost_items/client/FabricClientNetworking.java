package org.betterLostItems.better_lost_items.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.betterLostItems.better_lost_items.LostItemsNetworking;
import org.betterLostItems.better_lost_items.RecoveryScreenPayload;
import org.betterLostItems.better_lost_items.TraderTabStatePayload;

final class FabricClientNetworking {
    private FabricClientNetworking() {}

    static void register() {
        LostItemsNetworking.registerClient(ClientPlayNetworking::send);
        ClientPlayNetworking.registerGlobalReceiver(TraderTabStatePayload.TYPE,
                (packet, context) -> LostItemsClientState.apply(packet));
        ClientPlayNetworking.registerGlobalReceiver(RecoveryScreenPayload.TYPE,
                (packet, context) -> LostItemsClientState.openOrRefreshRecovery(packet));
    }
}
