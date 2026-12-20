package org.betterLostItems.better_lost_items;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

final class FabricNetworking {
    private FabricNetworking() {}

    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(LostItemsPacket.SERVERBOUND, (server, player, handler, buf, sender) -> {
            var packet = LostItemsPacket.readServerbound(buf);
            server.execute(() -> LostItemsNetworking.handle(player, packet));
        });
        LostItemsNetworking.registerServer((player, packet) -> {
            var buf = PacketByteBufs.create();
            LostItemsPacket.write(packet, buf);
            ServerPlayNetworking.send(player, LostItemsPacket.CLIENTBOUND, buf);
        });
    }
}
