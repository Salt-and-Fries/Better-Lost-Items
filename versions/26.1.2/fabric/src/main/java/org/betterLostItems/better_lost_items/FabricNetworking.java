package org.betterLostItems.better_lost_items;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

final class FabricNetworking {
    private FabricNetworking() {}

    static void register() {
        var clientbound = PayloadTypeRegistry.clientboundPlay();
        var serverbound = PayloadTypeRegistry.serverboundPlay();
        clientbound.register(TraderTabStatePayload.TYPE, TraderTabStatePayload.STREAM_CODEC);
        clientbound.register(RecoveryScreenPayload.TYPE, RecoveryScreenPayload.STREAM_CODEC);
        serverbound.register(RecoveryScrollPayload.TYPE, RecoveryScrollPayload.STREAM_CODEC);
        serverbound.register(SwitchTraderTabPayload.TYPE, SwitchTraderTabPayload.STREAM_CODEC);
        serverbound.register(OpenTraderMarketPayload.TYPE, OpenTraderMarketPayload.STREAM_CODEC);
        serverbound.register(PurchaseRecoveryItemsPayload.TYPE, PurchaseRecoveryItemsPayload.STREAM_CODEC);
        serverbound.register(CollectRecoveryItemPayload.TYPE, CollectRecoveryItemPayload.STREAM_CODEC);

        LostItemsNetworking.registerServer(ServerPlayNetworking::send);
        ServerPlayNetworking.registerGlobalReceiver(RecoveryScrollPayload.TYPE,
                (packet, context) -> LostItemsNetworking.handle(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(SwitchTraderTabPayload.TYPE,
                (packet, context) -> LostItemsNetworking.handle(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(OpenTraderMarketPayload.TYPE,
                (packet, context) -> LostItemsNetworking.handle(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(PurchaseRecoveryItemsPayload.TYPE,
                (packet, context) -> LostItemsNetworking.handle(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(CollectRecoveryItemPayload.TYPE,
                (packet, context) -> LostItemsNetworking.handle(context.player(), packet));
    }
}
