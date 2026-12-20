package org.betterLostItems.better_lost_items;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import org.betterLostItems.better_lost_items.client.ForgeClient;

@Mod(Better_lost_items.MOD_ID)
public final class BetterLostItemsForge {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(GameVersion.id("recovery"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    public BetterLostItemsForge(FMLJavaModLoadingContext context) {
        var bus = context.getModEventBus();
        DeferredRegister<MenuType<?>> menus = DeferredRegister.create(Registries.MENU, Better_lost_items.MOD_ID);
        var menu = menus.register("lost_items_recovery",
                () -> new MenuType<LostItemsRecoveryMenu>(LostItemsRecoveryMenu::new, FeatureFlags.VANILLA_SET));
        menus.register(bus);
        Better_lost_items.initialize(FMLPaths.CONFIGDIR.get(), menu);
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> DeathLootCacheCommand.register(event.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((ServerStartingEvent event) -> LostItemsStorageManager.onServerStarting(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> Better_lost_items.stop(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                Better_lost_items.tick(event.getServer());
            }
        });
        CHANNEL.messageBuilder(Serverbound.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buf) -> LostItemsPacket.write(message.packet(), buf))
                .decoder(buf -> new Serverbound(LostItemsPacket.readServerbound(buf)))
                .consumerMainThread((message, ctx) -> LostItemsNetworking.handle(ctx.get().getSender(), message.packet()))
                .add();
        CHANNEL.messageBuilder(Clientbound.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buf) -> LostItemsPacket.write(message.packet(), buf))
                .decoder(buf -> new Clientbound(LostItemsPacket.readClientbound(buf)))
                .consumerMainThread((message, ctx) -> ForgeClient.receive(message.packet()))
                .add();
        LostItemsNetworking.registerServer((player, packet) ->
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Clientbound(packet)));
        if (FMLEnvironment.dist.isClient()) {
            LostItemsNetworking.registerClient(packet -> CHANNEL.sendToServer(new Serverbound(packet)));
            ForgeClient.register(context);
        }
    }

    private record Serverbound(LostItemsPacket packet) {}
    private record Clientbound(LostItemsPacket packet) {}
}
