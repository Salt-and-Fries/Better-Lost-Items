package org.saltslostitems;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Write-ahead log for item entities. File checkpoints make replay idempotent even
 * if the server stopped after saving just some of the affected players. A short
 * receipt outlives a purchase, preventing an older chunk save from yielding the
 * same entity again. Retain two game days of receipts across normal saves.
 */
final class CaptureJournal {
    enum Bucket { MARKET, LOST, BURNED, FALLEN, FETCH }

    record Capture(UUID player, Bucket bucket, List<LostItemEntry> entries, List<UUID> entities,
                   TrackedDeathChunk chunk, boolean keepMarker) {}

    private static final long RECEIPT_TICKS = 48000L;
    private final Map<UUID, Long> receipts = new HashMap<>();
    private final RecoveryFiles codec;
    private final Path file;
    private long sequence;
    private long length;
    private boolean hasRecords;
    private boolean batch;
    private FileChannel activeOutput;

    CaptureJournal(RecoveryFiles codec, Path file) {
        this.codec = codec;
        this.file = file;
    }

    boolean contains(UUID entity) {
        return receipts.containsKey(entity);
    }

    // Only the server-owned instance can rely on an end-of-tick/stop callback.
    // Independent readers and test instances open and close within append().
    void batchPerTick() {
        batch = true;
    }

    void replay(BiConsumer<Long, Capture> apply) throws IOException {
        if (Files.notExists(file)) {
            return;
        }
        length = Files.size(file);
        if (length > 0) {
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
                ByteBuffer lastByte = ByteBuffer.allocate(1);
                if (channel.read(lastByte, length - 1) != 1 || lastByte.get(0) != '\n') {
                    throw new IOException("Incomplete final capture record");
                }
            }
        }
        try (BufferedReader input = Files.newBufferedReader(file)) {
            String line;
            while ((line = input.readLine()) != null) {
                JsonObject root = JsonParser.parseString(line).getAsJsonObject();
                int version = RecoveryFiles.version(root);
                RecoveryFiles.require(version > 0, "Unversioned capture");
                long id = RecoveryFiles.checkpoint(root);
                if (root.has("receipts")) {
                    RecoveryFiles.require(sequence == 0 && receipts.isEmpty(), "Unexpected journal header");
                    RecoveryFiles.onlyFields(root, Set.of("schema", "data_version", "checkpoint", "receipts"));
                    JsonObject saved = root.getAsJsonObject("receipts");
                    for (String key : saved.keySet()) {
                        receipts.put(UUID.fromString(key), RecoveryFiles.integer(saved, key));
                    }
                } else {
                    RecoveryFiles.require(id > sequence, "Capture ordering is invalid");
                    Capture capture = read(root, version);
                    apply.accept(id, capture);
                    remember(capture, RecoveryFiles.integer(root, "tick"));
                }
                sequence = id;
            }
        }
    }

    private Capture read(JsonObject root, int version) {
        RecoveryFiles.onlyFields(root, Set.of("schema", "data_version", "checkpoint", "tick",
                "bucket", "player", "entities", "items", "chunk", "keep_marker"));
        Bucket bucket = Bucket.valueOf(root.get("bucket").getAsString());
        UUID player = root.has("player") ? UUID.fromString(root.get("player").getAsString()) : null;
        RecoveryFiles.require((player == null) == (bucket == Bucket.MARKET), "Invalid capture owner");
        List<LostItemEntry> items = codec.readEntries(root.get("items"), version, new HashSet<>());
        List<UUID> entities = root.getAsJsonArray("entities").asList().stream()
                .map(value -> UUID.fromString(value.getAsString())).toList();
        TrackedDeathChunk chunk = bucket == Bucket.FETCH ? codec.decode(TrackedDeathChunk.CODEC, root.get("chunk")) : null;
        return new Capture(player, bucket, items, entities, chunk, chunk != null && root.get("keep_marker").getAsBoolean());
    }

    long append(Capture capture, long gameTime, long checkpoint) throws IOException {
        long id = Math.incrementExact(Math.max(sequence, checkpoint));
        JsonObject root = RecoveryFiles.header(id);
        root.addProperty("tick", gameTime);
        root.addProperty("bucket", capture.bucket().name());
        if (capture.player() != null) {
            root.addProperty("player", capture.player().toString());
        }
        JsonArray entities = new JsonArray();
        for (UUID entity : capture.entities()) {
            entities.add(entity.toString());
        }
        root.add("entities", entities);
        root.add("items", codec.encode(LostItemEntry.CODEC.listOf(), capture.entries()));
        if (capture.chunk() != null) {
            root.add("chunk", codec.encode(TrackedDeathChunk.CODEC, capture.chunk()));
            root.addProperty("keep_marker", capture.keepMarker());
        }

        ByteBuffer bytes = StandardCharsets.UTF_8.encode(root + "\n");
        if (batch) {
            if (activeOutput == null) {
                activeOutput = open();
            }
            append(activeOutput, bytes, false);
        } else {
            try (FileChannel output = open()) {
                append(output, bytes, true);
            }
        }
        remember(capture, gameTime);
        sequence = id;
        return id;
    }

    private FileChannel open() throws IOException {
        Files.createDirectories(file.getParent());
        return FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    }

    private void append(FileChannel output, ByteBuffer bytes, boolean force) throws IOException {
        if (output.size() != length) {
            throw new IOException("Capture journal changed on disk");
        }
        output.position(length);
        try {
            while (bytes.hasRemaining()) {
                output.write(bytes);
            }
            if (force) {
                output.force(true);
            }
            length = output.position();
        } catch (IOException failure) {
            output.truncate(length);
            throw failure;
        }
    }

    /**
     * Each append reaches the OS before the entity is removed. Issue a single
     * disk flush at the tick boundary, including on an orderly server stop.
     * This avoids forcing a separate device write for every item in a burst.
     */
    void sync() throws IOException {
        if (activeOutput != null) {
            try (FileChannel channel = activeOutput) {
                channel.force(true);
            } finally {
                activeOutput = null;
            }
        }
    }

    private void remember(Capture capture, long tick) {
        hasRecords = true;
        for (UUID entity : capture.entities()) {
            receipts.put(entity, tick);
        }
    }

    /** Called only after every file touched by these records has been flushed. */
    void compact(long gameTime) throws IOException {
        boolean expired = receipts.values().removeIf(tick -> gameTime - tick > RECEIPT_TICKS);
        if (!hasRecords && !expired) {
            return;
        }
        JsonObject root = RecoveryFiles.header(sequence);
        JsonObject saved = new JsonObject();
        receipts.forEach((id, tick) -> saved.addProperty(id.toString(), tick));
        root.add("receipts", saved);
        String contents = root + "\n";
        AtomicFiles.write(file, contents);
        length = contents.getBytes(StandardCharsets.UTF_8).length;
        hasRecords = false;
    }
}
