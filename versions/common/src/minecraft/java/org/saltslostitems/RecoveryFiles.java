package org.saltslostitems;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.datafix.fixes.References;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Storage schema independent of the Minecraft item data version. A failed decode
 * rejects the entire file. In particular, DataResult partials and DFU's lenient
 * optional fields must never turn a damaged bucket into an empty, writable list.
 */
final class RecoveryFiles {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int SCHEMA = 1;
    private static final int PRE_COMPONENTS = 3465; // Minecraft 1.20.1
    private static final int FIRST_COMPONENTS = 3955; // First supported component version, 1.21.1
    // A single JAR can run on multiple patches. WORLD_VERSION would be inlined by javac.
    private static final int CURRENT = WorldAccess.dataVersion();

    private final RegistryOps<JsonElement> ops;
    private final DataFixer fixer;

    RecoveryFiles(RegistryOps<JsonElement> ops, DataFixer fixer) {
        this.ops = ops;
        this.fixer = fixer;
    }

    record Snapshot<T>(T data, long checkpoint) {}

    Snapshot<List<LostItemEntry>> loadMarket(Path file) throws IOException {
        if (Files.notExists(file)) {
            return new Snapshot<>(List.of(), 0L);
        }
        JsonObject root = read(file, "items");
        onlyFields(root, Set.of("schema", "data_version", "checkpoint", "items"));
        int version = version(root);
        List<LostItemEntry> items = readEntries(root.get("items"), version, new HashSet<>());
        backupBeforeUpgrade(file, version);
        return new Snapshot<>(items, checkpoint(root));
    }

    void saveMarket(Path file, List<LostItemEntry> items, long checkpoint) throws IOException {
        JsonObject root = header(checkpoint);
        root.add("items", encode(LostItemEntry.CODEC.listOf(), items));
        AtomicFiles.write(file, GSON.toJson(root));
    }

    Snapshot<PlayerRecoveryData> loadPlayer(Path file) throws IOException {
        PlayerRecoveryData data = new PlayerRecoveryData();
        if (Files.notExists(file)) {
            return new Snapshot<>(data, 0L);
        }
        JsonObject root = read(file, "lost_items");
        onlyFields(root, Set.of("schema", "data_version", "checkpoint", "lost_items", "purchased_items",
                "burned_items", "fallen_items", "pending_fetch_items", "tracked_chunks",
                "fetch_return_game_time", "fetch_plan"));
        int version = version(root);
        Set<UUID> ids = new HashSet<>();
        readBucket(root, "lost_items", version, ids, data.lost);
        readBucket(root, "purchased_items", version, ids, data.purchased);
        readBucket(root, "burned_items", version, ids, data.burned);
        readBucket(root, "fallen_items", version, ids, data.fallen);
        readBucket(root, "pending_fetch_items", version, ids, data.pending);
        if (root.has("tracked_chunks")) {
            data.tracked.addAll(new LinkedHashSet<>(decode(TrackedDeathChunk.CODEC.listOf(), root.get("tracked_chunks"))));
        }
        if (root.has("fetch_return_game_time")) {
            data.returnTime = integer(root, "fetch_return_game_time");
            require(data.returnTime >= -1L, "Invalid return time");
        }
        if (root.has("fetch_plan")) {
            JsonObject plan = root.getAsJsonObject("fetch_plan");
            onlyFields(plan, Set.of("chunks", "supplies", "deadline"));
            data.plan = new FetchPlan(decode(TrackedDeathChunk.CODEC.listOf(), plan.get("chunks")),
                    readEntries(plan.get("supplies"), version, ids), integer(plan, "deadline"));
            require(data.plan.deadline() >= 0 && data.returnTime >= 0, "Incomplete fetch plan");
        }
        backupBeforeUpgrade(file, version);
        return new Snapshot<>(data, checkpoint(root));
    }

    void savePlayer(Path file, PlayerRecoveryData data, long checkpoint) throws IOException {
        JsonObject root = header(checkpoint);
        putBucket(root, "lost_items", data.lost);
        putBucket(root, "purchased_items", data.purchased);
        putBucket(root, "burned_items", data.burned);
        putBucket(root, "fallen_items", data.fallen);
        putBucket(root, "pending_fetch_items", data.pending);
        if (!data.tracked.isEmpty()) {
            root.add("tracked_chunks", encode(TrackedDeathChunk.CODEC.listOf(), data.tracked));
        }
        if (data.returnTime >= 0L) {
            root.addProperty("fetch_return_game_time", data.returnTime);
        }
        if (data.plan.deadline() >= 0L) {
            root.add("fetch_plan", encode(FetchPlan.CODEC, data.plan));
        }
        // Even an empty file retains its checkpoint. Deleting it could replay an old claim.
        AtomicFiles.write(file, GSON.toJson(root));
    }

    private void putBucket(JsonObject root, String name, List<LostItemEntry> entries) {
        if (!entries.isEmpty()) {
            root.add(name, encode(LostItemEntry.CODEC.listOf(), entries));
        }
    }

    private void readBucket(JsonObject root, String name, int version, Set<UUID> ids, List<LostItemEntry> target) {
        if (root.has(name)) {
            target.addAll(readEntries(root.get(name), version, ids));
        }
    }

    List<LostItemEntry> readEntries(JsonElement array, int version, Set<UUID> ids) {
        JsonArray entries = array.getAsJsonArray();
        for (JsonElement raw : entries) {
            JsonObject entry = raw.getAsJsonObject();
            onlyFields(entry, Set.of("id", "item", "death_drop"));
            if (entry.has("death_drop")) {
                require(entry.get("death_drop").isJsonPrimitive() && entry.getAsJsonPrimitive("death_drop").isBoolean(),
                        "Invalid death drop flag");
            }
            JsonObject source = entry.getAsJsonObject("item");
            int from = version == 0 ? inferVersion(source) : version;
            require(from <= CURRENT, "Downgrading item data is unsupported");
            boolean old = from < FIRST_COMPONENTS;
            onlyFields(source, old ? Set.of("id", "Count", "tag") : Set.of("id", "count", "components"));
            require(source.has("id"), "Missing item identifier");
            if (old) {
                require(source.has("Count"), "Missing legacy item count");
            }
            if (from < CURRENT) {
                JsonObject fixed = fixer.update(References.ITEM_STACK, new Dynamic<>(JsonOps.INSTANCE, source),
                        from, CURRENT).getValue().getAsJsonObject();
                if (old && source.has("tag") && source.getAsJsonObject("tag").size() > 0) {
                    require(fixed.has("components"), "Upgrade dropped item metadata");
                }
                require(count(source) == count(fixed), "Upgrade changed item quantity");
                entry.add("item", fixed);
            }
        }

        List<LostItemEntry> result = decode(LostItemEntry.CODEC.listOf(), entries);
        require(result.size() == entries.size(), "Incomplete item list");
        for (int i = 0; i < result.size(); ++i) {
            LostItemEntry entry = result.get(i);
            JsonObject item = entries.get(i).getAsJsonObject().getAsJsonObject("item");
            require(ids.add(entry.id()), "Duplicate stored entry ID");
            require(!entry.stack().isEmpty() && entry.stack().getCount() == count(item), "Invalid item or count");
            require(entry.stack().getCount() <= entry.stack().getMaxStackSize(), "Overfull item stack");
        }
        return result;
    }

    private static long count(JsonObject stack) {
        if (stack.has("Count")) {
            return integer(stack, "Count");
        }
        return stack.has("count") ? integer(stack, "count") : 1L;
    }

    private static int inferVersion(JsonObject item) {
        // Unversioned Count/tag files predate components. Unversioned component
        // files may already contain the newest component syntax. Never run old
        // fixes over these blindly, as that could reinterpret a valid new item.
        if (item.has("Count") || item.has("tag")) {
            return PRE_COMPONENTS;
        }
        require(CURRENT >= FIRST_COMPONENTS, "Cannot load component data in 1.20.1");
        return CURRENT;
    }

    private static JsonObject read(Path file, String legacyField) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Expected a regular file at " + file);
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            JsonElement raw = JsonParser.parseReader(reader);
            if (raw.isJsonArray()) {
                JsonObject legacy = new JsonObject();
                legacy.add(legacyField, raw);
                return legacy;
            }
            return raw.getAsJsonObject();
        }
    }

    private static void backupBeforeUpgrade(Path file, int version) throws IOException {
        if (version != CURRENT) {
            String suffix = version == 0 ? ".unversioned.bak" : ".v" + version + ".bak";
            Path backup = file.resolveSibling(file.getFileName() + suffix);
            if (Files.notExists(backup)) {
                Files.copy(file, backup);
            }
        }
    }

    static JsonObject header(long checkpoint) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA);
        root.addProperty("data_version", CURRENT);
        root.addProperty("checkpoint", checkpoint);
        return root;
    }

    static int version(JsonObject root) {
        if (!root.has("schema") && !root.has("data_version") && !root.has("checkpoint")) {
            return 0;
        }
        require(integer(root, "schema") == SCHEMA, "Unsupported cache schema");
        int version = Math.toIntExact(integer(root, "data_version"));
        require(version >= PRE_COMPONENTS && version <= CURRENT, "Unsupported Minecraft data version");
        return version;
    }

    static long checkpoint(JsonObject root) {
        if (!root.has("schema")) {
            return 0L;
        }
        long checkpoint = integer(root, "checkpoint");
        require(checkpoint >= 0L, "Negative checkpoint");
        return checkpoint;
    }

    static long integer(JsonObject root, String key) {
        require(root.has(key) && root.getAsJsonPrimitive(key).isNumber(), "Missing number " + key);
        return root.getAsJsonPrimitive(key).getAsBigDecimal().longValueExact();
    }

    static void onlyFields(JsonObject object, Set<String> allowed) {
        require(allowed.containsAll(object.keySet()), "Unexpected field in saved data");
    }

    static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }

    <T> T decode(Codec<T> codec, JsonElement element) {
        var decoded = codec.parse(ops, element);
        return decoded.result().orElseThrow(() -> new IllegalArgumentException("Invalid saved data: " + decoded.error()));
    }

    <T> JsonElement encode(Codec<T> codec, T value) {
        var encoded = codec.encodeStart(ops, value);
        return encoded.result().orElseThrow(() -> new IllegalArgumentException("Cannot encode saved data: " + encoded.error()));
    }
}
