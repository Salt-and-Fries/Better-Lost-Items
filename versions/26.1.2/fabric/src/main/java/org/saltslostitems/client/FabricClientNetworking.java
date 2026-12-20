package org.saltslostitems.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.saltslostitems.LostItemsNetworking;
import org.saltslostitems.RecoveryScreenPayload;
import org.saltslostitems.TraderTabStatePayload;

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
