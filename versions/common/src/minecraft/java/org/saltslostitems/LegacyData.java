package org.saltslostitems;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/** Read compatibility for worlds saved before the mod was renamed. */
public final class LegacyData {
    private static final String OLD_ID = "better_lost_items";
    public static final String OWNER = "BetterLostItemsOwner";
    public static final String MARKET_LOCKED = "BetterLostItemsMarketSelectionLocked";
    public static final String MARKET_IDS = "BetterLostItemsMarketSelectionIds";

    private LegacyData() {}

    static Path configSource(Path current) {
        Path previous = current.resolveSibling(OLD_ID + ".json");
        return Files.notExists(current) && Files.isRegularFile(previous) ? previous : current;
    }

    static Path worldDirectory(Path world) {
        Path current = world.resolve(SaltsLostItems.MOD_ID);
        Path previous = world.resolve(OLD_ID);
        if (!Files.notExists(current) || !Files.isDirectory(previous, LinkOption.NOFOLLOW_LINKS)) {
            return current;
        }

        // Publish the complete cache in one move. Never merge old entries into an active
        // world, since players may have already collected some of them.
        try {
            Path staging = Files.createTempDirectory(world, ".salts_lost_items-import-");
            Path market = previous.resolve("unclaimed_items.json");
            if (Files.isRegularFile(market, LinkOption.NOFOLLOW_LINKS)) {
                Files.copy(market, staging.resolve(market.getFileName()));
            }
            Path players = previous.resolve("players");
            if (Files.isDirectory(players, LinkOption.NOFOLLOW_LINKS)) {
                Path target = Files.createDirectory(staging.resolve("players"));
                try (var entries = Files.newDirectoryStream(players, "*.json")) {
                    for (Path entry : entries) {
                        if (Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
                            Files.copy(entry, target.resolve(entry.getFileName()));
                        }
                    }
                }
            }
            Files.move(staging, current);
            return current;
        } catch (IOException exception) {
            SaltsLostItems.LOGGER.error("Could not import lost items from {}. Using the existing cache.", previous, exception);
            return Files.isDirectory(current) ? current : previous;
        }
    }
}
