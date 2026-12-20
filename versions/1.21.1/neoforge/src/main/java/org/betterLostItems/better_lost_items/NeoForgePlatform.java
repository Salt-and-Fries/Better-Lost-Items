package org.betterLostItems.better_lost_items;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.betterLostItems.better_lost_items.client.NeoForgeClient;

final class NeoForgePlatform {
    private NeoForgePlatform() {}

    static void initializeClient(IEventBus bus, ModContainer container) {
        if (FMLEnvironment.dist.isClient()) {
            NeoForgeClient.register(bus, container);
        }
    }

    static void registerClientbound(PayloadRegistrar registrar) {
        registrar.playToClient(TraderTabStatePayload.TYPE, TraderTabStatePayload.STREAM_CODEC,
                (packet, context) -> NeoForgeClient.receive(packet));
        registrar.playToClient(RecoveryScreenPayload.TYPE, RecoveryScreenPayload.STREAM_CODEC,
                (packet, context) -> NeoForgeClient.receive(packet));
    }
}
