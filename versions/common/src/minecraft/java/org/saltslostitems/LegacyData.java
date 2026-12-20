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

    static Path previousDirectory(Path current) {
        return current.resolveSibling(OLD_ID);
    }

    static boolean prepareWorldDirectory(Path current) {
        Path previous = previousDirectory(current);
        if (Files.isDirectory(current) || Files.notExists(previous)) {
            return true;
        }

        // Publish the complete cache in one move. Never merge old entries into an active
        // world, since players may have already collected some of them.
        try {
            if (!Files.isDirectory(previous, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Unable to read the previous lost-items directory");
            }
            Path staging = Files.createTempDirectory(current.getParent(), ".salts_lost_items-import-");
            Path market = previous.resolve("unclaimed_items.json");
            if (!Files.notExists(market)) {
                copyRecord(market, staging);
            }
            Path players = previous.resolve("players");
            if (!Files.notExists(players)) {
                if (!Files.isDirectory(players, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Unable to read previous player files");
                }
                Path target = Files.createDirectory(staging.resolve("players"));
                try (var entries = Files.newDirectoryStream(players, "*.json")) {
                    for (Path entry : entries) {
                        copyRecord(entry, target);
                    }
                }
            }
            Files.move(staging, current);
            return true;
        } catch (IOException | java.nio.file.DirectoryIteratorException exception) {
            // Never write new snapshots or a capture journal into the previous mod's folder.
            SaltsLostItems.LOGGER.error("Lost-item import from {} failed. Repair the source and restart to retry.", previous, exception);
            return false;
        }
    }

    private static void copyRecord(Path file, Path target) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Cannot import " + file);
        }
        Files.copy(file, target.resolve(file.getFileName()));
    }
}
