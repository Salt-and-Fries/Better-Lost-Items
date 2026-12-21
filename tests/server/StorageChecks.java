package org.saltslostitems;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/** Independent cache fixtures. Only the disposable test server's item registries and clock are shared. */
public final class StorageChecks {
    private StorageChecks() {}

    public static void run(MinecraftServer server) throws IOException {
        Path root = Files.createTempDirectory(server.getWorldPath(LevelResource.ROOT), "storage-check-");
        migration(server, root.resolve("upgrade"));
        importRetry(server, root.resolve("rename").resolve(SaltsLostItems.MOD_ID));
        replay(server, root.resolve("captures"));
        priority(server, root.resolve("priority"));
        rollback(server, root.resolve("rollback"));
        unreadable(server, root.resolve("invalid"));
    }

    private static void importRetry(MinecraftServer server, Path current) throws IOException {
        Path old = Files.createDirectories(LegacyData.previousDirectory(current));
        Path original = Files.writeString(old.resolve("unclaimed_items.json"), "[]");
        Path blocked = Files.writeString(old.resolve("players"), "directory unavailable");
        LostItemsStorage storage = new LostItemsStorage(server, current);
        check(!storage.addUnclaimed(new ItemStack(Items.APPLE)), "failed import accepted new stock");
        check(!storage.isPlayerDataAvailable(UUID.randomUUID()), "failed import accepted player access");
        storage.saveAll();
        check(Files.notExists(current) && Files.readString(original).equals("[]"), "failed import mutated live files");
        Files.delete(blocked);
        storage = new LostItemsStorage(server, current);
        check(storage.addUnclaimed(new ItemStack(Items.APPLE)), "import retry failed");
        storage.saveAll();
        check(Files.readString(original).equals("[]"), "unexpected write to the old mod's directory");
        check(new LostItemsStorage(server, current).getUnclaimedItems().size() == 1, "repeated import replaced new stock");
    }

    private static void migration(MinecraftServer server, Path root) throws IOException {
        Path players = Files.createDirectories(root.resolve("players"));
        UUID id = UUID.randomUUID();
        Path file = players.resolve(id + ".json");
        String legacy = """
                {"lost_items":[
                  {"id":[1,2,3,4],"item":{"id":"minecraft:diamond","Count":32,"tag":{"display":{"Name":"\\"old\\""}}}},
                  {"id":[1,2,3,5],"item":{"id":"minecraft:shulker_box","Count":1,
                    "tag":{"BlockEntityTag":{"Items":[{"Slot":0,"id":"minecraft:diamond","Count":7}]}}}}
                ]}
                """;
        Files.writeString(file, legacy);
        LostItemsStorage storage = new LostItemsStorage(server, root);
        check(storage.counts(id).lost() == 2, "legacy file lost a stack");
        check(storage.redeem(id, storage.revision(id)), "legacy redemption failed");
        var purchased = new LostItemsStorage(server, root).getPlayerPurchasedItems(id);
        ItemStack diamonds = purchased.get(0).stack();
        check(diamonds.getCount() == 32 && diamonds.getHoverName().getString().equals("old"), "name/count changed");
        check(purchased.get(1).stack().is(Items.SHULKER_BOX), "box changed type");
        JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        int gameVersion = NbtUtils.getDataVersion(NbtUtils.addCurrentDataVersion(new CompoundTag()), -1);
        check(saved.get("data_version").getAsInt() == gameVersion, "save did not use the running game's data version");
        JsonObject box = saved.getAsJsonArray("purchased_items").get(1).getAsJsonObject().getAsJsonObject("item");
        JsonObject contents = box.has("tag")
                ? box.getAsJsonObject("tag").getAsJsonObject("BlockEntityTag").getAsJsonArray("Items").get(0).getAsJsonObject()
                : box.getAsJsonObject("components").getAsJsonArray("minecraft:container").get(0)
                        .getAsJsonObject().getAsJsonObject("item");
        check(contents.get("id").getAsString().equals("minecraft:diamond")
                && contents.get(contents.has("Count") ? "Count" : "count").getAsInt() == 7, "box lost its contents");
        check(Files.readString(players.resolve(id + ".json.unversioned.bak")).equals(legacy), "missing upgrade backup");
    }

    private static void priority(MinecraftServer server, Path root) {
        var storage = new LostItemsStorage(server, root);
        check(storage.addUnclaimed(new ItemStack(Items.APPLE, 5)), "ordinary apples");
        check(storage.addUnclaimed(new ItemStack(Items.APPLE, 2), UUID.randomUUID(), true), "priority apples");
        check(storage.addUnclaimed(new ItemStack(Items.APPLE, 3), UUID.randomUUID(), true), "merge priority apples");
        check(storage.addUnclaimed(new ItemStack(Items.BREAD)), "ordinary bread");
        storage = new LostItemsStorage(server, root);
        var selection = storage.selectMarketItems(42, 8);
        check(selection.size() == 2 && selection.get(0).deathDrop() && selection.get(0).stack().getCount() == 5
                && selection.get(1).stack().is(Items.BREAD), "journal replay lost priority or mixed stacks");
        UUID id = selection.get(0).id();
        check(storage.removeUnclaimedAmount(id, 1), "partial priority purchase");
        storage.saveAll();
        storage = new LostItemsStorage(server, root);
        var remaining = storage.selectMarketItems(12, 1).get(0);
        check(remaining.id().equals(id) && remaining.deathDrop() && remaining.stack().getCount() == 4,
                "priority did not survive checkpoint");
        check(storage.removeUnclaimed(id), "final priority purchase");
        check(storage.selectMarketItems(42, 8).stream().anyMatch(e -> !e.deathDrop()
                && e.stack().is(Items.APPLE) && e.stack().getCount() == 5), "ordinary stock lost");
        for (var item : List.of(Items.DIAMOND, Items.STRING, Items.FEATHER, Items.CARROT, Items.CLAY,
                Items.GOLD_INGOT, Items.IRON_INGOT, Items.COBBLESTONE, Items.SAND, Items.DIRT)) {
            check(storage.addUnclaimed(new ItemStack(item), UUID.randomUUID(), true), "add priority variant");
        }
        for (int seed = 0; seed < 16; seed++) {
            var offers = storage.selectMarketItems(seed, 8);
            check(offers.size() == 8 && offers.stream().allMatch(LostItemEntry::deathDrop)
                    && offers.stream().map(LostItemEntry::id).distinct().count() == 8, "full priority window");
        }
    }

    private static void replay(MinecraftServer server, Path root) {
        UUID id = UUID.randomUUID();
        UUID drop = UUID.randomUUID();
        UUID publicDrop = UUID.randomUUID();
        LostItemsStorage storage = new LostItemsStorage(server, root);
        storage.batchPerTick();
        try {
            check(storage.addPlayerLostItem(id, new ItemStack(Items.IRON_INGOT, 16), drop), "private capture failed");
            check(storage.addUnclaimed(new ItemStack(Items.STICK, 60), publicDrop), "public capture failed");
            check(storage.addUnclaimed(new ItemStack(Items.STICK, 6), UUID.randomUUID()), "second public capture failed");
        } finally {
            storage.tick();
        }

        // Reopen before a checkpoint. Ownership, quantities and entity receipts must be durable.
        storage = new LostItemsStorage(server, root);
        check(storage.wasCaptured(drop) && storage.wasCaptured(publicDrop), "missing entity receipt");
        check(!storage.addPlayerLostItem(id, new ItemStack(Items.IRON_INGOT, 16), drop), "duplicate capture");
        check(storage.counts(id).lost() == 1, "wrong private replay count");
        var stock = storage.getUnclaimedItems();
        check(stock.size() == 2 && stock.get(0).stack().getCount() == 64
                && stock.get(1).stack().getCount() == 2, "market did not compact");
        check(storage.selectMarketItems(1, 8).size() == 1, "duplicate variants offered");
        check(!storage.removeUnclaimedAmount(stock.get(1).id(), 3), "overdraft accepted");
        check(storage.removeUnclaimedAmount(stock.get(1).id(), 2), "market debit failed");

        long stale = storage.revision(id);
        check(storage.addPlayerLostItem(id, new ItemStack(Items.APPLE)), "additional item failed");
        check(!storage.redeem(id, stale), "stale redemption accepted");
        check(storage.redeem(id, storage.revision(id)), "valid redemption rejected");
        var claim = storage.getPlayerPurchasedItems(id, 0, 1).get(0);
        check(storage.claimPurchased(id, claim, 3), "partial withdrawal failed");
        check(!storage.claimPurchased(id, claim, 3), "stale withdrawal accepted");

        // The pre-checkpoint log still exists. Replaying it must not undo the changed balance.
        storage = new LostItemsStorage(server, root);
        check(storage.getPlayerPurchasedItems(id).get(0).stack().getCount() == 13, "replay restored withdrawn items");
        check(storage.getUnclaimedItems().size() == 1, "replay restored sold items");
        check(storage.clearPlayerRecoveryCache(id) == 2, "clear failed");
        storage.saveAll();
        storage = new LostItemsStorage(server, root);
        check(storage.wasCaptured(drop) && storage.counts(id).lost() == 0 && storage.counts(id).purchased() == 0,
                "cleared items resurrected after compaction");
    }

    private static void rollback(MinecraftServer server, Path root) throws IOException {
        UUID id = UUID.randomUUID();
        LostItemsStorage storage = new LostItemsStorage(server, root);
        check(storage.addPlayerLostItem(id, new ItemStack(Items.COAL)), "test setup failed");
        // Occupy the backup destination to simulate a deterministic write failure even as an administrator.
        Path blocked = Files.createDirectory(root.resolve("players").resolve(id + ".json.bak"));
        long revision = storage.revision(id);
        check(!storage.redeem(id, revision), "failed write acknowledged as successful");
        check(storage.counts(id).lost() == 1 && storage.counts(id).purchased() == 0, "failure altered memory");
        check(new LostItemsStorage(server, root).counts(id).lost() == 1, "failure altered disk");
        Files.delete(blocked);
        check(storage.redeem(id, revision), "retry failed after unblocking destination");
    }

    private static void unreadable(MinecraftServer server, Path root) throws IOException {
        Files.createDirectories(root.resolve("players"));
        Path market = root.resolve("unclaimed_items.json");
        Files.writeString(market, "[{");
        LostItemsStorage storage = new LostItemsStorage(server, root);
        check(!storage.addUnclaimed(new ItemStack(Items.DIAMOND)), "damaged market accepted mutation");
        for (String bad : List.of("{\"lost_items\":[", "{\"lost_items\":42}", "{\"schema\":999}",
                "{\"lost_items\":[{\"id\":[0,0,0,1],\"item\":{\"id\":\"missing:item\",\"Count\":1}}]}")) {
            UUID id = UUID.randomUUID();
            Path path = root.resolve("players").resolve(id + ".json");
            Files.writeString(path, bad);
            check(!storage.isPlayerDataAvailable(id), "invalid cache accepted");
            check(storage.clearPlayerRecoveryCache(id) == -1, "damaged cache accepted clear");
            storage.saveAll();
            check(Files.readString(path).equals(bad), "invalid cache overwritten");
        }
        check(Files.readString(market).equals("[{"), "damaged public file overwritten");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
