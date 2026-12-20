package org.betterLostItems.better_lost_items;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.inventory.MenuType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.function.Supplier;

/** Loader-independent lifecycle. The menu supplier supports deferred registries. */
public final class Better_lost_items {
    public static final String MOD_ID = "better_lost_items";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static Path configDirectory;
    private static Supplier<MenuType<LostItemsRecoveryMenu>> recoveryMenu;

    private Better_lost_items() {}

    public static void initialize(Path configPath, Supplier<MenuType<LostItemsRecoveryMenu>> menu) {
        configDirectory = configPath;
        recoveryMenu = menu;
        LostItemsConfig.load();
    }

    static Path configDirectory() {
        return configDirectory;
    }

    public static MenuType<LostItemsRecoveryMenu> recoveryMenu() {
        return recoveryMenu.get();
    }

    public static void tick(MinecraftServer server) {
        LostItemsFetchManager.tick(server);
        LostItemsTraderJourneyManager.tick(server);
    }

    public static void stop(MinecraftServer server) {
        LostItemsFetchManager.onServerStopping();
        LostItemsTraderJourneyManager.onServerStopping();
        LostItemsStorageManager.onServerStopping(server);
    }
}
