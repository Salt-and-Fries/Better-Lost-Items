package org.saltslostitems.client;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.saltslostitems.SaltsLostItems;
import org.saltslostitems.LostItemsNetworking;
import org.saltslostitems.RecoveryScreenPayload;
import org.saltslostitems.TraderTabStatePayload;

public final class NeoForgeClient {
    private NeoForgeClient() {}

    public static void register(IEventBus bus, ModContainer container) {
        bus.addListener((RegisterMenuScreensEvent event) ->
                event.register(SaltsLostItems.recoveryMenu(), LostItemsRecoveryMenuScreen::new));
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (mod, parent) -> new SaltsLostItemsConfigScreen(parent));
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
