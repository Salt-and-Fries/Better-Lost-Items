package org.saltslostitems;

import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.saltslostitems.CaptureJournal.Bucket;
import org.saltslostitems.CaptureJournal.Capture;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * All storage mutations are serialized on the server. Captures commit to the
 * write-ahead log before their source entities can be discarded. Other changes
 * publish a new snapshot before reporting success to the caller.
 */
public final class LostItemsStorage {
    private static final int FLUSH_INTERVAL = 100;
    private static final int COMPACT_INTERVAL = 1200;

    public record Counts(int lost, int purchased, int burned, int fallen, int pending, int tracked) {}

    private static final class PlayerFile {
        PlayerRecoveryData data = new PlayerRecoveryData();
        long checkpoint;
        long revision;
        boolean unavailable;
        boolean dirty;
    }

    private final LongSupplier clock;
    private final Predicate<UUID> online;
    private final Path marketFile;
    private final Path playerDirectory;
    private final RecoveryFiles files;
    private final CaptureJournal journal;
    private final MarketStock market = new MarketStock();
    private final Map<UUID, PlayerFile> players = new HashMap<>();
    private long marketCheckpoint;
    private long revisionCounter;
    private boolean marketDirty;
    private boolean marketUnavailable;
    private boolean incompleteReplay;
    private boolean journalUnavailable;
    private int ticks;

    public LostItemsStorage(MinecraftServer server) {
        this(server, server.getWorldPath(LevelResource.ROOT).resolve(SaltsLostItems.MOD_ID));
    }

    LostItemsStorage(MinecraftServer server, Path root) {
        this(root, new RecoveryFiles(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), server.getFixerUpper()),
                () -> server.overworld().getGameTime(), id -> server.getPlayerList().getPlayer(id) != null);
    }

    LostItemsStorage(Path root, RecoveryFiles files, LongSupplier clock, Predicate<UUID> online) {
        this.clock = clock;
        this.online = online;
        this.files = files;
        marketFile = root.resolve("unclaimed_items.json");
        playerDirectory = root.resolve("players");
        journal = new CaptureJournal(files, root.resolve("captures.jsonl"));
        if (root.endsWith(SaltsLostItems.MOD_ID) && !LegacyData.prepareWorldDirectory(root)) {
            marketUnavailable = true;
            journalUnavailable = true;
            return;
        }
        try {
            var snapshot = files.loadMarket(marketFile);
            marketCheckpoint = snapshot.checkpoint();
            snapshot.data().forEach(market::add);
        } catch (IOException | RuntimeException error) {
            marketUnavailable = true;
            reportUnreadable(marketFile, error);
        }
        try {
            journal.replay(this::applyCapture);
        } catch (IOException | RuntimeException error) {
            // Checkpoints cannot be trusted until all uncheckpointed records are accounted for.
            journalUnavailable = true;
            marketUnavailable = true;
            players.clear();
            reportUnreadable(root.resolve("captures.jsonl"), error);
        }
    }

    private static void reportUnreadable(Path path, Exception error) {
        SaltsLostItems.LOGGER.error("Preserving unreadable lost-item data at {}. Repair it and restart to enable access.", path, error);
    }

    private long gameTime() {
        return clock.getAsLong();
    }

    private Path path(UUID player) {
        return playerDirectory.resolve(player + ".json");
    }

    private PlayerFile playerFile(UUID id) {
        return players.computeIfAbsent(id, player -> {
            PlayerFile file = new PlayerFile();
            file.revision = ++revisionCounter;
            if (journalUnavailable) {
                file.unavailable = true;
                return file;
            }
            try {
                var snapshot = files.loadPlayer(path(player));
                PlayerRecoveryData data = snapshot.data();
                file.checkpoint = snapshot.checkpoint();
                if (data.returnTime < 0 && !data.pending.isEmpty()) {
                    // Older interrupted journeys sometimes saved pending loot without a deadline.
                    data.lost.addAll(data.pending);
                    data.pending.clear();
                    file.dirty = true;
                } else if (data.returnTime >= 0 && data.plan.deadline() < 0) {
                    data.plan = new FetchPlan(data.tracked, List.of(), gameTime() + FetchPlan.MAX_WAIT_TICKS);
                    file.dirty = true;
                }
                file.data = data;
            } catch (IOException | RuntimeException error) {
                file.unavailable = true;
                reportUnreadable(path(player), error);
            }
            return file;
        });
    }

    private PlayerRecoveryData data(UUID id) {
        return playerFile(id).data;
    }

    public synchronized boolean isPlayerDataAvailable(UUID id) {
        return !playerFile(id).unavailable;
    }

    public synchronized long revision(UUID id) {
        return playerFile(id).revision;
    }

    /** Flush captures in batches. Never compact past a failed write or unreadable file. */
    public synchronized void saveAll() {
        syncCaptures();
        flush(true);
    }

    synchronized void batchPerTick() {
        journal.batchPerTick();
    }

    private void syncCaptures() {
        try {
            journal.sync();
        } catch (IOException error) {
            SaltsLostItems.LOGGER.error("Could not flush captured items. Attempting a full snapshot.", error);
            flush(false);
        }
    }

    synchronized void tick() {
        syncCaptures();
        if (++ticks % FLUSH_INTERVAL == 0) {
            boolean compact = ticks == COMPACT_INTERVAL;
            flush(compact);
            if (compact) {
                ticks = 0;
                players.entrySet().removeIf(entry -> !entry.getValue().dirty && !entry.getValue().unavailable
                        && !online.test(entry.getKey()));
            }
        }
    }

    private void flush(boolean compact) {
        if (journalUnavailable) {
            return;
        }
        boolean complete = !incompleteReplay;
        if (marketDirty) {
            complete &= saveMarket();
        }
        for (var entry : players.entrySet()) {
            PlayerFile file = entry.getValue();
            if (file.dirty) {
                complete &= savePlayer(entry.getKey(), file, file.data);
            }
        }
        if (compact && complete) {
            try {
                journal.compact(gameTime());
            } catch (IOException | RuntimeException error) {
                SaltsLostItems.LOGGER.error("Cannot compact lost-item journal. Retaining records for replay.", error);
            }
        }
    }

    private boolean saveMarket() {
        if (marketUnavailable) {
            return false;
        }
        try {
            files.saveMarket(marketFile, market.snapshot(), marketCheckpoint);
            marketDirty = false;
            return true;
        } catch (IOException | RuntimeException error) {
            SaltsLostItems.LOGGER.error("Could not commit public market stock to {}", marketFile, error);
            return false;
        }
    }

    private boolean savePlayer(UUID id, PlayerFile file, PlayerRecoveryData next) {
        if (file.unavailable) {
            return false;
        }
        try {
            files.savePlayer(path(id), next, file.checkpoint);
            file.dirty = false;
            if (next != file.data) {
                file.data = next;
                file.revision = ++revisionCounter;
            }
            return true;
        } catch (IOException | RuntimeException error) {
            SaltsLostItems.LOGGER.error("Could not commit recovery data to {}", path(id), error);
            return false;
        }
    }

    private boolean update(UUID id, Predicate<PlayerRecoveryData> change) {
        PlayerFile file = playerFile(id);
        if (file.unavailable) {
            return false;
        }
        PlayerRecoveryData next = file.data.copy();
        return change.test(next) && savePlayer(id, file, next);
    }

    public synchronized boolean wasCaptured(UUID entity) {
        return journal.contains(entity);
    }

    private boolean capture(UUID player, Bucket bucket, ItemStack stack, UUID entity) {
        if (stack.isEmpty()) {
            return false;
        }
        if (entity == null) {
            return update(player, next -> bucket(next, bucket).addAll(split(List.of(stack))));
        }
        return record(new Capture(player, bucket, split(List.of(stack)), List.of(entity), null, false));
    }

    private boolean record(Capture capture) {
        UUID player = capture.player();
        if (player == null ? marketUnavailable : playerFile(player).unavailable) {
            return false;
        }
        if (capture.entities().stream().anyMatch(journal::contains)) {
            return false;
        }
        long checkpoint = player == null ? marketCheckpoint : playerFile(player).checkpoint;
        long id;
        try {
            id = journal.append(capture, gameTime(), checkpoint);
        } catch (IOException | RuntimeException error) {
            SaltsLostItems.LOGGER.error("Could not commit lost-item capture", error);
            return false;
        }
        applyCapture(id, capture);
        return true;
    }

    private void applyCapture(long sequence, Capture capture) {
        if (capture.bucket() == Bucket.MARKET) {
            if (marketUnavailable) {
                incompleteReplay = true;
            } else if (sequence > marketCheckpoint) {
                capture.entries().forEach(market::add);
                marketCheckpoint = sequence;
                marketDirty = true;
            }
            return;
        }

        PlayerFile file = playerFile(capture.player());
        if (file.unavailable) {
            incompleteReplay = true;
            return;
        }
        if (sequence <= file.checkpoint) {
            return;
        }
        PlayerRecoveryData data = file.data;
        if (capture.bucket() == Bucket.FETCH) {
            var chunks = new ArrayList<>(data.plan.chunks());
            if (!chunks.remove(capture.chunk())) {
                throw new IllegalStateException("Missing paid fetch chunk during replay");
            }
            data.plan = new FetchPlan(chunks, data.plan.supplies(), data.plan.deadline());
            if (!capture.keepMarker()) {
                data.tracked.remove(capture.chunk());
            }
        }
        bucket(data, capture.bucket()).addAll(capture.entries());
        file.checkpoint = sequence;
        file.revision = ++revisionCounter;
        file.dirty = true;
    }

    private static List<LostItemEntry> bucket(PlayerRecoveryData data, Bucket bucket) {
        return switch (bucket) {
            case LOST -> data.lost;
            case BURNED -> data.burned;
            case FALLEN -> data.fallen;
            case FETCH -> data.pending;
            case MARKET -> throw new IllegalArgumentException("Not a player bucket");
        };
    }

    private static List<LostItemEntry> split(List<ItemStack> stacks) {
        return split(stacks, false);
    }

    private static List<LostItemEntry> split(List<ItemStack> stacks, boolean deathDrop) {
        List<LostItemEntry> result = new ArrayList<>();
        for (ItemStack stack : stacks) {
            ItemStack remaining = stack.copy();
            while (!remaining.isEmpty()) {
                result.add(new LostItemEntry(UUID.randomUUID(), remaining.split(Math.max(1, remaining.getMaxStackSize())), deathDrop));
            }
        }
        return result;
    }

    public synchronized boolean addUnclaimed(ItemStack stack) {
        return addUnclaimed(stack, null);
    }

    public synchronized boolean addUnclaimed(ItemStack stack, UUID entity) {
        return addUnclaimed(stack, entity, false);
    }

    public synchronized boolean addUnclaimed(ItemStack stack, UUID entity, boolean deathDrop) {
        if (stack.isEmpty()) return false;
        return record(new Capture(null, Bucket.MARKET, split(List.of(stack), deathDrop),
                entity == null ? List.of() : List.of(entity), null, false));
    }

    public synchronized boolean addPlayerLostItem(UUID player, ItemStack stack) {
        return addPlayerLostItem(player, stack, null);
    }

    public synchronized boolean addPlayerLostItem(UUID player, ItemStack stack, UUID entity) {
        return capture(player, Bucket.LOST, stack, entity);
    }

    public synchronized boolean addPlayerBurnedItem(UUID player, ItemStack stack) {
        return addPlayerBurnedItem(player, stack, null);
    }

    public synchronized boolean addPlayerBurnedItem(UUID player, ItemStack stack, UUID entity) {
        return capture(player, Bucket.BURNED, stack, entity);
    }

    public synchronized boolean addPlayerFallenItem(UUID player, ItemStack stack) {
        return addPlayerFallenItem(player, stack, null);
    }

    public synchronized boolean addPlayerFallenItem(UUID player, ItemStack stack, UUID entity) {
        return capture(player, Bucket.FALLEN, stack, entity);
    }

    /** Returns -1 on failure so callers can keep the original inventory intact. */
    public synchronized int addPlayerLostItems(UUID player, List<ItemStack> stacks) {
        List<LostItemEntry> added = split(stacks);
        if (added.isEmpty()) {
            return 0;
        }
        return update(player, data -> data.lost.addAll(added)) ? added.size() : -1;
    }

    public synchronized boolean hasUnclaimedItems() {
        return !marketUnavailable && !market.isEmpty();
    }

    public synchronized List<LostItemEntry> selectMarketItems(long seed, int limit) {
        return marketUnavailable ? List.of() : market.select(seed, limit, ItemEconomy::marketable);
    }

    synchronized List<LostItemEntry> refreshMarketItems(List<UUID> locked, long seed, int limit,
                                                        Predicate<ItemStack> eligible) {
        return marketUnavailable ? List.of() : market.refresh(locked, seed, limit, eligible);
    }

    public synchronized List<LostItemEntry> getUnclaimedItems() {
        return marketUnavailable ? List.of() : copy(market.snapshot());
    }

    public synchronized List<LostItemEntry> getUnclaimedItems(List<UUID> ids) {
        if (marketUnavailable) {
            return List.of();
        }
        List<LostItemEntry> result = new ArrayList<>();
        for (UUID id : new LinkedHashSet<>(ids)) {
            getUnclaimedItem(id).ifPresent(result::add);
        }
        return result;
    }

    public synchronized Optional<LostItemEntry> getUnclaimedItem(UUID id) {
        return marketUnavailable ? Optional.empty() : Optional.ofNullable(market.get(id)).map(LostItemEntry::copy);
    }

    public synchronized boolean removeUnclaimed(UUID id) {
        LostItemEntry entry = market.get(id);
        return entry != null && removeUnclaimedAmount(id, entry.stack().getCount());
    }

    public synchronized boolean removeUnclaimedAmount(UUID id, int amount) {
        LostItemEntry entry = market.get(id);
        if (marketUnavailable || amount <= 0 || entry == null || entry.stack().getCount() < amount) {
            return false;
        }
        ItemStack remaining = entry.stack().copy();
        remaining.shrink(amount);
        market.replace(new LostItemEntry(id, remaining, entry.deathDrop()));
        if (saveMarket()) {
            return true;
        }
        market.replace(entry);
        return false;
    }

    public synchronized Counts counts(UUID id) {
        PlayerRecoveryData p = data(id);
        return new Counts(p.lost.size(), p.purchased.size(), p.burned.size(),
                p.fallen.size(), p.pending.size(), p.tracked.size());
    }

    private static List<LostItemEntry> copy(List<LostItemEntry> entries) {
        return entries.stream().map(LostItemEntry::copy).toList();
    }

    private static List<LostItemEntry> page(List<LostItemEntry> entries, int start, int size) {
        if (start < 0 || start >= entries.size() || size <= 0) {
            return List.of();
        }
        return copy(entries.subList(start, start + Math.min(size, entries.size() - start)));
    }

    synchronized int recoveryCost(UUID id, RecoveryRules rules) {
        return ItemEconomy.recoveryCost(data(id).lost, rules);
    }

    public synchronized List<LostItemEntry> getPlayerLostItems(UUID id) {
        return copy(data(id).lost);
    }

    public synchronized List<LostItemEntry> getPlayerLostItems(UUID id, int offset, int limit) {
        return page(data(id).lost, offset, limit);
    }

    public synchronized List<LostItemEntry> getPlayerPurchasedItems(UUID id) {
        return copy(data(id).purchased);
    }

    public synchronized List<LostItemEntry> getPlayerPurchasedItems(UUID id, int offset, int limit) {
        return page(data(id).purchased, offset, limit);
    }

    public synchronized List<LostItemEntry> getPlayerBurnedItems(UUID id) {
        return copy(data(id).burned);
    }

    public synchronized List<LostItemEntry> getPlayerFallenItems(UUID id) {
        return copy(data(id).fallen);
    }

    public synchronized List<LostItemEntry> getPlayerPendingFetchItems(UUID id) {
        return copy(data(id).pending);
    }

    public synchronized List<TrackedDeathChunk> getTrackedDeathChunks(UUID id) {
        return List.copyOf(data(id).tracked);
    }

    public synchronized Optional<LostItemEntry> getPlayerLostItem(UUID id, UUID entryId) {
        return data(id).lost.stream().filter(item -> item.id().equals(entryId)).findFirst().map(LostItemEntry::copy);
    }

    public synchronized Optional<LostItemEntry> getPlayerPurchasedItem(UUID id, UUID entryId) {
        return data(id).purchased.stream().filter(item -> item.id().equals(entryId)).findFirst().map(LostItemEntry::copy);
    }

    public synchronized boolean removePlayerLostItem(UUID id, UUID entryId) {
        return update(id, next -> next.lost.removeIf(entry -> entry.id().equals(entryId)));
    }

    public synchronized boolean removePlayerPurchasedItem(UUID id, UUID entryId) {
        return update(id, next -> next.purchased.removeIf(entry -> entry.id().equals(entryId)));
    }

    public synchronized boolean replacePlayerPurchasedItem(UUID id, UUID entryId, ItemStack replacement) {
        Optional<LostItemEntry> entry = getPlayerPurchasedItem(id, entryId);
        if (entry.isEmpty() || (!replacement.isEmpty() && !GameVersion.sameStack(entry.get().stack(), replacement))) {
            return false;
        }
        return claimPurchased(id, entry.get(), entry.get().stack().getCount() - replacement.getCount());
    }

    /** Compare both identity and exact contents before reducing a displayed claim. */
    public synchronized boolean claimPurchased(UUID id, LostItemEntry expected, int amount) {
        if (amount <= 0 || amount > expected.stack().getCount()) {
            return false;
        }
        return update(id, next -> {
            for (int i = 0; i < next.purchased.size(); ++i) {
                LostItemEntry entry = next.purchased.get(i);
                if (!entry.id().equals(expected.id())) {
                    continue;
                }
                ItemStack current = entry.stack();
                if (!GameVersion.sameStack(current, expected.stack()) || current.getCount() != expected.stack().getCount()) {
                    return false;
                }
                if (amount == current.getCount()) {
                    next.purchased.remove(i);
                } else {
                    next.purchased.set(i, new LostItemEntry(entry.id(), current.copyWithCount(current.getCount() - amount)));
                }
                return true;
            }
            return false;
        });
    }

    public synchronized boolean movePlayerLostItemsToPurchased(UUID id) {
        return redeem(id, revision(id));
    }

    public synchronized boolean redeem(UUID id, long revision) {
        if (revision != revision(id)) {
            return false;
        }
        return update(id, next -> {
            if (next.lost.isEmpty()) {
                return false;
            }
            next.purchased.addAll(next.lost);
            next.lost.clear();
            return true;
        });
    }

    /** Returns -1 on failure. An empty snapshot retains the last capture checkpoint. */
    public synchronized int clearPlayerRecoveryCache(UUID id) {
        PlayerFile file = playerFile(id);
        int removed = file.data.totalStacks();
        return savePlayer(id, file, new PlayerRecoveryData()) ? removed : -1;
    }

    public synchronized boolean addTrackedDeathChunk(UUID id, ResourceKey<Level> dimension, int x, int z) {
        TrackedDeathChunk chunk = new TrackedDeathChunk(dimension, x, z);
        if (data(id).tracked.contains(chunk)) {
            return false;
        }
        return update(id, next -> next.tracked.add(chunk));
    }

    public synchronized boolean removeTrackedDeathChunk(UUID id, TrackedDeathChunk chunk) {
        return update(id, next -> next.tracked.remove(chunk));
    }

    public synchronized long getFetchReturnGameTime(UUID id) {
        return data(id).returnTime;
    }

    public synchronized FetchPlan getFetchPlan(UUID id) {
        return data(id).plan.copy();
    }

    /** Commit the paid queue, hidden items, supplies and both deadlines together. */
    public synchronized boolean beginFetch(UUID id, boolean burned, boolean fallen, long nextMorning, FetchPlan plan) {
        return update(id, next -> {
            if (next.returnTime >= 0 || !next.pending.isEmpty() || nextMorning < 0 || plan.deadline() < 0
                    || !next.tracked.containsAll(plan.chunks())) {
                return false;
            }
            if (burned) {
                next.pending.addAll(next.burned);
                next.burned.clear();
            }
            if (fallen) {
                next.pending.addAll(next.fallen);
                next.fallen.clear();
            }
            if (next.pending.isEmpty() && plan.chunks().isEmpty()) {
                return false;
            }
            next.returnTime = nextMorning;
            next.plan = plan.copy();
            return true;
        });
    }

    /** Capture every stack and advance the scan in the same durable record. */
    public synchronized boolean completeFetchChunk(UUID id, TrackedDeathChunk chunk, List<ItemStack> items,
                                                   List<UUID> entities, boolean keepMarker) {
        PlayerRecoveryData data = data(id);
        if (data.returnTime < 0 || !data.plan.chunks().contains(chunk) || items.size() != entities.size()
                || new LinkedHashSet<>(entities).size() != entities.size() || items.stream().anyMatch(ItemStack::isEmpty)) {
            return false;
        }
        return record(new Capture(id, Bucket.FETCH, split(items), List.copyOf(entities), chunk, keepMarker));
    }

    public synchronized boolean finishFetch(UUID id, boolean refund) {
        return update(id, next -> {
            if (next.returnTime < 0) {
                return false;
            }
            next.lost.addAll(next.pending);
            next.pending.clear();
            if (refund) {
                next.purchased.addAll(next.plan.supplies());
            }
            next.returnTime = -1L;
            next.plan = FetchPlan.EMPTY;
            return true;
        });
    }
}
