package org.saltslostitems;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-thread worker for a paid scan. FetchPlan is authoritative. The in-memory job
 * owns only the current chunk ticket and a working copy of the remaining coordinates.
 */
public final class LostItemsFetchManager {
    private static final int FETCH_TICKET_RADIUS = 1;
    private static final int MAX_LOAD_TICKS = 20 * 10;
    // Expiry is a backstop for unexpected exits. Successful scans release immediately.
    static final int TICKET_TTL = MAX_LOAD_TICKS + 40;
    private static final Map<UUID, FetchJob> ACTIVE_JOBS = new HashMap<>();
    private static final Map<TrackedDeathChunk, ChunkLease> LEASES = new HashMap<>();

    private LostItemsFetchManager() {}

    public static boolean isFetchActive(UUID playerId) {
        return ACTIVE_JOBS.containsKey(playerId);
    }

    static void resume(UUID playerId, FetchPlan plan) {
        if (!plan.chunks().isEmpty()) {
            ACTIVE_JOBS.computeIfAbsent(playerId, ignored -> new FetchJob(plan));
        }
    }

    /** Called before an explicit cache clear. A failed clear can safely resume the saved plan. */
    public static void cancel(UUID playerId) {
        FetchJob job = ACTIVE_JOBS.remove(playerId);
        if (job != null) {
            job.release();
        }
        LostItemsTraderJourneyManager.cancelDeparture(playerId);
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE_JOBS.isEmpty()) {
            return;
        }

        if (!LostItemsConfig.isRecoveryEnabled()) {
            // Release transient tickets. Paid plans remain in storage for the next enabled tick.
            releaseJobs();
            return;
        }
        for (UUID playerId : List.copyOf(ACTIVE_JOBS.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                tickPlayer(player);
            } else {
                // An offline player's unscanned chunks stay paid in storage.
                ACTIVE_JOBS.remove(playerId).release();
            }
        }
    }

    static void tickPlayer(ServerPlayer player) {
        UUID playerId = player.getUUID();
        FetchJob job = ACTIVE_JOBS.get(playerId);
        if (job == null) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        LostItemsStorage storage = LostItemsStorageManager.get(server);
        boolean finished = true;
        try {
            if (storage.getFetchReturnGameTime(playerId) >= 0L) {
                finished = job.tick(server, storage, playerId);
            }
        } finally {
            if (finished) {
                ACTIVE_JOBS.remove(playerId, job);
                job.release();
            }
        }
    }

    public static void onServerStopping() {
        releaseJobs();
    }

    private static void releaseJobs() {
        for (FetchJob job : ACTIVE_JOBS.values()) {
            job.release();
        }
        ACTIVE_JOBS.clear();
    }

    /** Ticket types are shared per dimension and chunk. Release only after the last reader. */
    private static final class ChunkLease {
        final ServerLevel level;
        final TrackedDeathChunk chunk;
        int readers;

        ChunkLease(ServerLevel level, TrackedDeathChunk chunk) {
            this.level = level;
            this.chunk = chunk;
        }

        static ChunkLease acquire(ServerLevel level, TrackedDeathChunk chunk) {
            // Adding the same ticket renews its timeout when a second reader arrives.
            WorldAccess.loadChunk(level, chunk.chunkPos(), FETCH_TICKET_RADIUS);
            ChunkLease lease = LEASES.computeIfAbsent(chunk, ignored -> new ChunkLease(level, chunk));
            lease.readers++;
            return lease;
        }

        void release() {
            if (--readers == 0) {
                LEASES.remove(chunk);
                WorldAccess.releaseChunk(level, chunk.chunkPos(), FETCH_TICKET_RADIUS);
            }
        }
    }

    private static final class FetchJob {
        private final ArrayDeque<TrackedDeathChunk> remaining;
        private final long purchasedAt;
        private ChunkLease lease;
        private int waitingTicks;
        private boolean retried;

        FetchJob(FetchPlan plan) {
            remaining = new ArrayDeque<>(plan.chunks());
            purchasedAt = plan.purchasedAt();
        }

        /** Process at most one chunk per player per tick, including already loaded chunks. */
        boolean tick(MinecraftServer server, LostItemsStorage storage, UUID playerId) {
            TrackedDeathChunk chunk = remaining.getFirst();
            ServerLevel level = server.getLevel(chunk.dimension());
            if (lease == null && level != null) {
                lease = ChunkLease.acquire(level, chunk);
                waitingTicks = 0;
                return false;
            }

            boolean available = level != null && lease != null && lease.level == level;
            if (available && !level.areEntitiesLoaded(chunk.toLong())) {
                if (++waitingTicks < MAX_LOAD_TICKS) {
                    return false;
                }
                // Retry once with a new lease. A shutdown at either point keeps
                // the uncommitted chunk in the paid queue.
                if (!retried) {
                    retried = true;
                    release();
                    return false;
                }
                available = false;
            }

            // Missing dimensions and timeouts keep their marker for another attempt.
            // A completely fruitless scan is refunded from the saved supply stacks.
            boolean committed = available
                    ? collect(level, chunk, storage, playerId)
                    : storage.completeFetchChunk(playerId, chunk, List.of(), List.of(), true);
            release();
            if (!committed) {
                // Retry from the durable snapshot. No uncommitted entity has been removed.
                return true;
            }
            retried = false;
            remaining.removeFirst();
            return remaining.isEmpty();
        }

        private boolean collect(ServerLevel level, TrackedDeathChunk chunk, LostItemsStorage storage, UUID playerId) {
            var pos = chunk.chunkPos();
            var drops = new ArrayList<ItemEntity>();
            boolean keepMarker = false;
            for (ItemEntity item : level.getEntities(EntityTypeTest.forClass(ItemEntity.class),
                    WorldAccess.bounds(level, pos), entity -> pos.equals(entity.chunkPosition()))) {
                TrackedItemEntity tracked = (TrackedItemEntity) item;
                if (item.isRemoved() || item.getItem().isEmpty() || tracked.saltsLostItems$isCosmetic()
                        || !playerId.equals(tracked.saltsLostItems$getOwnerId())) {
                    continue;
                }
                if (storage.wasCaptured(item.getUUID())) {
                    // The cache was saved before a previous shutdown persisted entity removal.
                    item.discard();
                    continue;
                }
                if (tracked.saltsLostItems$getOwnerSince() > purchasedAt) {
                    keepMarker = true;
                    continue;
                }
                drops.add(item);
            }

            if (!storage.completeFetchChunk(playerId, chunk,
                    drops.stream().map(item -> item.getItem().copy()).toList(),
                    drops.stream().map(ItemEntity::getUUID).toList(), keepMarker)) {
                return false;
            }
            drops.forEach(ItemEntity::discard);
            return true;
        }

        void release() {
            if (lease != null) {
                lease.release();
                lease = null;
            }
        }
    }
}
