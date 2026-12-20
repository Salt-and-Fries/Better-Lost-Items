package org.saltslostitems;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public final class SaltsLostItemsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        var menu = Registry.register(BuiltInRegistries.MENU, GameVersion.id("lost_items_recovery"),
                new MenuType<LostItemsRecoveryMenu>(LostItemsRecoveryMenu::new, FeatureFlags.VANILLA_SET));
        SaltsLostItems.initialize(FabricLoader.getInstance().getConfigDir(), () -> menu);
        FabricNetworking.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                DeathLootCacheCommand.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(LostItemsStorageManager::onServerStarting);
        ServerLifecycleEvents.SERVER_STOPPING.register(SaltsLostItems::stop);
        ServerTickEvents.END_SERVER_TICK.register(SaltsLostItems::tick);
    }
}
