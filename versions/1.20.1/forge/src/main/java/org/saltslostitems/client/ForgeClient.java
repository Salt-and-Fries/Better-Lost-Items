package org.saltslostitems.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.saltslostitems.SaltsLostItems;
import org.saltslostitems.LostItemsPacket;
import org.saltslostitems.RecoveryRulesPayload;
import org.saltslostitems.LostItemsNetworking;
import org.saltslostitems.TraderTabStatePayload;

public final class ForgeClient {
    private ForgeClient() {}

    public static void register(FMLJavaModLoadingContext context) {
        context.getModEventBus().addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
                MenuScreens.register(SaltsLostItems.recoveryMenu(), LostItemsRecoveryMenuScreen::new)));
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> new SaltsLostItemsConfigScreen(parent)));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                LostItemsClientState.tick(Minecraft.getInstance());
            }
        });
    }

    public static void receive(LostItemsPacket packet) {
        if (packet instanceof TraderTabStatePayload tab) {
            LostItemsClientState.apply(tab);
        } else if (packet instanceof RecoveryRulesPayload screen) {
            LostItemsNetworking.receiveRules(screen);
        }
    }
}
