package org.betterLostItems.better_lost_items;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Better_lost_items.MOD_ID)
public final class BetterLostItemsNeoForge {
    public BetterLostItemsNeoForge(IEventBus modBus, ModContainer container) {
        DeferredRegister<MenuType<?>> menus = DeferredRegister.create(Registries.MENU, Better_lost_items.MOD_ID);
        var menu = menus.register("lost_items_recovery",
                () -> new MenuType<LostItemsRecoveryMenu>(LostItemsRecoveryMenu::new, FeatureFlags.VANILLA_SET));
        menus.register(modBus);
        Better_lost_items.initialize(FMLPaths.CONFIGDIR.get(), menu);
        LostItemsNetworking.registerServer(PacketDistributor::sendToPlayer);
        modBus.addListener(BetterLostItemsNeoForge::registerPackets);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> DeathLootCacheCommand.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> LostItemsStorageManager.onServerStarting(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> Better_lost_items.stop(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> Better_lost_items.tick(event.getServer()));
        NeoForgePlatform.initializeClient(modBus, container);
    }

    private static void registerPackets(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(Better_lost_items.MOD_ID);
        NeoForgePlatform.registerClientbound(registrar);
        registrar.playToServer(RecoveryScrollPayload.TYPE, RecoveryScrollPayload.STREAM_CODEC,
                (packet, context) -> LostItemsNetworking.handle((net.minecraft.server.level.ServerPlayer) context.player(), packet));
        registrar.playToServer(SwitchTraderTabPayload.TYPE, SwitchTraderTabPayload.STREAM_CODEC,
                (packet, context) -> LostItemsNetworking.handle((net.minecraft.server.level.ServerPlayer) context.player(), packet));
        registrar.playToServer(OpenTraderMarketPayload.TYPE, OpenTraderMarketPayload.STREAM_CODEC,
                (packet, context) -> LostItemsNetworking.handle((net.minecraft.server.level.ServerPlayer) context.player(), packet));
        registrar.playToServer(PurchaseRecoveryItemsPayload.TYPE, PurchaseRecoveryItemsPayload.STREAM_CODEC,
                (packet, context) -> LostItemsNetworking.handle((net.minecraft.server.level.ServerPlayer) context.player(), packet));
        registrar.playToServer(CollectRecoveryItemPayload.TYPE, CollectRecoveryItemPayload.STREAM_CODEC,
                (packet, context) -> LostItemsNetworking.handle((net.minecraft.server.level.ServerPlayer) context.player(), packet));
    }
}
