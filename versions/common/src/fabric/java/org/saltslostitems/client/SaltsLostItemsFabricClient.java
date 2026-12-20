package org.saltslostitems.client;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

public final class SaltsLostItemsFabricClient implements ClientModInitializer {
    private static boolean openConfig;

    @Override
    public void onInitializeClient() {
        RecoveryScreenRegistration.register();
        FabricClientNetworking.register();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> dispatcher.register(
                LiteralArgumentBuilder.<FabricClientCommandSource>literal("saltslostitems")
                        .requires(source -> AdminConfigScreen.canEdit())
                        .executes(context -> {
                            // Wait until the chat screen has finished closing.
                            openConfig = true;
                            return 1;
                        })));
        ClientTickEvents.END_CLIENT_TICK.register(SaltsLostItemsFabricClient::onTick);
    }

    private static void onTick(Minecraft client) {
        LostItemsClientState.tick(client);
        if (openConfig) {
            openConfig = false;
            if (AdminConfigScreen.canEdit()) {
                ClientScreens.open(client, AdminConfigScreen.create(ClientScreens.current(client)));
            }
        }
    }
}
