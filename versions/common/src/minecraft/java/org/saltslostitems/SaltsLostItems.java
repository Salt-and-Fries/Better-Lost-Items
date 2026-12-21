package org.saltslostitems;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.inventory.MenuType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.function.Supplier;

/** Loader-independent lifecycle. The menu supplier supports deferred registries. */
public final class SaltsLostItems {
    public static final String MOD_ID = "salts_lost_items";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static Path configDirectory;
    private static Supplier<MenuType<LostItemsRecoveryMenu>> recoveryMenu;

    private SaltsLostItems() {}

    public static void initialize(Path configPath, Supplier<MenuType<LostItemsRecoveryMenu>> menu) {
        configDirectory = configPath;
        recoveryMenu = menu;
        LostItemsConfig.load();
        PriceBook.load(configPath.resolve(MOD_ID).resolve("item_prices.json"));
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
        LostItemsStorageManager.tick(server);
    }

    public static void stop(MinecraftServer server) {
        LostItemsFetchManager.onServerStopping();
        LostItemsTraderJourneyManager.onServerStopping();
        LostItemsStorageManager.onServerStopping(server);
    }
}
