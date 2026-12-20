package org.saltslostitems.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import org.saltslostitems.LostItemsNetworking;
import org.saltslostitems.LostItemsPacket;
import org.saltslostitems.RecoveryRulesPayload;
import org.saltslostitems.TraderTabStatePayload;

final class FabricClientNetworking {
    private FabricClientNetworking() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LostItemsPacket.CLIENTBOUND, (client, handler, buf, sender) -> {
            var packet = LostItemsPacket.readClientbound(buf);
            client.execute(() -> {
                if (packet instanceof TraderTabStatePayload tab) {
                    LostItemsClientState.apply(tab);
                } else if (packet instanceof RecoveryRulesPayload screen) {
                    LostItemsNetworking.receiveRules(screen);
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
