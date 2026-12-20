package org.betterLostItems.better_lost_items.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import org.betterLostItems.better_lost_items.LostItemsNetworking;
import org.betterLostItems.better_lost_items.LostItemsPacket;
import org.betterLostItems.better_lost_items.RecoveryScreenPayload;
import org.betterLostItems.better_lost_items.TraderTabStatePayload;

final class FabricClientNetworking {
    private FabricClientNetworking() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LostItemsPacket.CLIENTBOUND, (client, handler, buf, sender) -> {
            var packet = LostItemsPacket.readClientbound(buf);
            client.execute(() -> {
                if (packet instanceof TraderTabStatePayload tab) {
                    LostItemsClientState.apply(tab);
                } else if (packet instanceof RecoveryScreenPayload screen) {
                    LostItemsClientState.openOrRefreshRecovery(screen);
                }
            });
        });
        LostItemsNetworking.registerClient(packet -> {
            var buf = PacketByteBufs.create();
            LostItemsPacket.write(packet, buf);
            ClientPlayNetworking.send(LostItemsPacket.SERVERBOUND, buf);
        });
    }
}
