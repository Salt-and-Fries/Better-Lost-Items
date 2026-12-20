package org.betterLostItems.better_lost_items.client;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.betterLostItems.better_lost_items.Better_lost_items;
import org.betterLostItems.better_lost_items.LostItemsNetworking;
import org.betterLostItems.better_lost_items.RecoveryScreenPayload;
import org.betterLostItems.better_lost_items.TraderTabStatePayload;

public final class NeoForgeClient {
    private NeoForgeClient() {}

    public static void register(IEventBus bus, ModContainer container) {
        bus.addListener((RegisterMenuScreensEvent event) ->
                event.register(Better_lost_items.recoveryMenu(), LostItemsRecoveryMenuScreen::new));
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (mod, parent) -> new BetterLostItemsConfigScreen(parent));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> LostItemsClientState.tick(Minecraft.getInstance()));
        LostItemsNetworking.registerClient(PacketDistributor::sendToServer);
    }

    public static void receive(TraderTabStatePayload packet) {
        LostItemsClientState.apply(packet);
    }

    public static void receive(RecoveryScreenPayload packet) {
        LostItemsClientState.openOrRefreshRecovery(packet);
    }
}
