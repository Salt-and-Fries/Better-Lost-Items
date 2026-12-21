package org.saltslostitems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Coordinates paid fetches and the visible departure and return of wandering traders. */
public final class LostItemsTraderJourneyManager {
    private static final int RESPAWN_TRADER_RADIUS = 96;
    private static final int RETURN_SPAWN_RADIUS = 48;
    private static final int LLAMA_SPAWN_RADIUS = 4;
    private static final int DEPARTURE_TARGET_DISTANCE = 72;
    private static final double DEPARTURE_DESPAWN_DISTANCE_SQR = 48.0D * 48.0D;
    private static final int DEPARTURE_TIMEOUT_TICKS = 20 * 25;
    private static final int SPAWN_RETRIES = 3;
    private static final int SPAWN_RETRY_DELAY = 20 * 5;
    private static final long DAY_LENGTH = 24_000L;

    private static final Map<UUID, SpawnCheck> SPAWN_CHECKS = new HashMap<>();
    private static final Map<UUID, Departure> DEPARTURES = new ConcurrentHashMap<>();

    private LostItemsTraderJourneyManager() {}

    public static void scheduleRespawnTraderCheck(ServerPlayer player) {
        if (!LostItemsConfig.isRecoveryEnabled()) return;
        SPAWN_CHECKS.put(player.getUUID(), new SpawnCheck(20, SPAWN_RETRIES));
    }

    public static boolean isFetchJourneyActive(MinecraftServer server, UUID playerId) {
        return LostItemsFetchManager.isFetchActive(playerId)
                || LostItemsStorageManager.get(server).getFetchReturnGameTime(playerId) >= 0L;
    }

    public static boolean isDeparting(Entity trader) {
        return DEPARTURES.containsKey(trader.getUUID());
    }

    /**
     * The caller charges only after the queue, return clocks, exact supplies and any
     * hidden loot have been written together. The plan can resume even if the config
     * changes while the player is offline.
     */
    public static boolean startFetchJourney(ServerPlayer player, int traderEntityId, boolean fetchBurned,
                                            boolean fetchFallen, List<ItemStack> supplies) {
        if (!LostItemsConfig.isFetchEnabled()
                || !(player.level().getEntity(traderEntityId) instanceof LostTraderSession trader)
                || !LostItemsTradeController.isCustomer(player, trader)) {
            return false;
        }

        MinecraftServer server = player.level().getServer();
        UUID playerId = player.getUUID();
        if (isFetchJourneyActive(server, playerId)) {
            return false;
        }

        LostItemsStorage storage = LostItemsStorageManager.get(server);
        var counts = storage.counts(playerId);
        if (counts.pending() > 0
                || (fetchBurned && (!LostItemsConfig.isBurnedFetchEnabled() || counts.burned() == 0))
                || (fetchFallen && (!LostItemsConfig.isVoidFetchEnabled() || counts.fallen() == 0))
                || (!fetchBurned && !fetchFallen && counts.tracked() == 0)) {
            return false;
        }

        List<LostItemEntry> paid = supplies.stream()
                .map(stack -> new LostItemEntry(UUID.randomUUID(), stack.copy())).toList();
        FetchPlan plan = new FetchPlan(List.copyOf(new LinkedHashSet<>(storage.getTrackedDeathChunks(playerId))),
                paid, server.overworld().getGameTime() + FetchPlan.MAX_WAIT_TICKS);
        long dayTime = GameVersion.dayTime(server.overworld());
        long morning = dayTime + DAY_LENGTH - Math.floorMod(dayTime, DAY_LENGTH);
        if (!storage.beginFetch(playerId, fetchBurned, fetchFallen, morning, plan)) {
            return false;
        }

        LostItemsFetchManager.resume(playerId, plan);
        Entity entity = trader.saltsLostItems$entity();
        DEPARTURES.put(entity.getUUID(), new Departure(playerId, entity, departureTarget(player, entity), 0));
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (!LostItemsConfig.isRecoveryEnabled()) {
            SPAWN_CHECKS.clear();
            DEPARTURES.values().forEach(LostItemsTraderJourneyManager::stopDeparture);
            DEPARTURES.clear();
            return;
        }
        tickSpawnChecks(server);
        tickDepartures(server);
        // Polling once per second also bounds retries if storage isn't writable.
        if (server.getTickCount() % 20 == 0) {
            tickFetchReturns(server);
        }
    }

    public static void onServerStopping() {
        SPAWN_CHECKS.clear();
        DEPARTURES.clear();
    }

    /** Delivery doesn't depend on finding a safe spawn, and paid jobs survive logout. */
    private static void tickFetchReturns(MinecraftServer server) {
        long daylight = GameVersion.dayTime(server.overworld());
        long elapsed = server.overworld().getGameTime();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tickFetchReturn(player, daylight, elapsed);
        }
    }

    static void tickFetchReturn(ServerPlayer player, long daylight, long elapsed) {
        LostItemsStorage storage = LostItemsStorageManager.get(player.level().getServer());
        UUID id = player.getUUID();
        long morning = storage.getFetchReturnGameTime(id);
        if (morning < 0L || LostItemsFetchManager.isFetchActive(id)) {
            return;
        }

        FetchPlan plan = storage.getFetchPlan(id);
        if (!plan.chunks().isEmpty()) {
            LostItemsFetchManager.resume(id, plan);
            return;
        }

        boolean empty = storage.counts(id).pending() == 0;
        if (!empty && daylight < morning && elapsed < plan.deadline()) {
            return;
        }
        if (!storage.finishFetch(id, empty)) {
            return;
        }

        // A dawn skip may occur before the original trader has walked away.
        cancelDeparture(id);
        refreshOpenView(player);
        if (empty && !plan.supplies().isEmpty()) {
            player.sendSystemMessage(Component.literal("No lost items were found. Your supplies are in Retrieved Loot."));
        } else if (!empty) {
            player.sendSystemMessage(Component.literal("Your fetched items are ready in Lost Loot."));
        }
        SPAWN_CHECKS.put(id, new SpawnCheck(1, SPAWN_RETRIES));
    }

    private static void refreshOpenView(ServerPlayer player) {
        if (player.containerMenu instanceof LostItemsRecoveryMenu menu) {
            menu.refreshFromServer();
        } else if (player.containerMenu instanceof MerchantMenu menu
                && LostItemsTradeController.getTrader(menu) instanceof LostTraderSession trader) {
            LostItemsTradeController.sendCurrentTabState(player, trader);
        }
    }

    static void cancelDeparture(UUID playerId) {
        DEPARTURES.values().removeIf(departure -> {
            if (!departure.playerId().equals(playerId)) {
                return false;
            }
            stopDeparture(departure);
            return true;
        });
    }

    private static void stopDeparture(Departure departure) {
        var trader = WorldAccess.trader(departure.entity());
        if (trader != null && trader.isAlive()) {
            trader.getNavigation().stop();
            trader.setWanderTarget(trader.blockPosition());
        }
    }

    private static void tickDepartures(MinecraftServer server) {
        var iterator = DEPARTURES.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Departure departure = entry.getValue();
            var trader = WorldAccess.trader(departure.entity());
            if (trader == null || !trader.isAlive()) {
                iterator.remove();
                continue;
            }

            if (departure.ticks() == 0) {
                trader.setTradingPlayer(null);
                trader.setWanderTarget(departure.target());
            }
            ServerPlayer player = server.getPlayerList().getPlayer(departure.playerId());
            if (departure.ticks() >= DEPARTURE_TIMEOUT_TICKS
                    || (player != null && trader.level() == player.level()
                    && trader.distanceToSqr(player) >= DEPARTURE_DESPAWN_DISTANCE_SQR)) {
                trader.discard();
                iterator.remove();
            } else {
                entry.setValue(new Departure(departure.playerId(), trader, departure.target(), departure.ticks() + 1));
            }
        }
    }

    private static BlockPos departureTarget(ServerPlayer player, Entity trader) {
        Vec3 away = trader.position().subtract(player.position());
        Vec3 direction = away.horizontalDistanceSqr() < 1.0E-4D
                ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(away.x, 0.0D, away.z).normalize();
        return BlockPos.containing(trader.getX() + direction.x * DEPARTURE_TARGET_DISTANCE, trader.getY(),
                trader.getZ() + direction.z * DEPARTURE_TARGET_DISTANCE);
    }

    private static void tickSpawnChecks(MinecraftServer server) {
        var iterator = SPAWN_CHECKS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            SpawnCheck check = entry.getValue();
            if (check.delay() > 1) {
                entry.setValue(new SpawnCheck(check.delay() - 1, check.retries()));
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !player.isAlive() || player.isSpectator()
                    || !WorldAccess.traderSpawningEnabled((ServerLevel) player.level())
                    || hasNearbyTrader(player) || spawnTraderNear(player) || check.retries() == 0) {
                iterator.remove();
            } else {
                entry.setValue(new SpawnCheck(SPAWN_RETRY_DELAY, check.retries() - 1));
            }
        }
    }

    private static boolean hasNearbyTrader(ServerPlayer player) {
        var area = player.getBoundingBox().inflate(RESPAWN_TRADER_RADIUS, 16, RESPAWN_TRADER_RADIUS);
        return !player.level().getEntities(TradeTypes.TRADER, area,
                entity -> entity.isAlive() && !isDeparting(entity)).isEmpty();
    }

    private static boolean spawnTraderNear(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos spawnPos = findSpawnPositionNear(level, player.blockPosition(), RETURN_SPAWN_RADIUS, TradeTypes.TRADER);
        if (spawnPos == null) {
            return false;
        }
        var trader = WorldAccess.spawnTrader(level, spawnPos);
        if (trader == null || !trader.isAlive()) {
            return false;
        }
        for (int index = 0; index < 2; index++) {
            BlockPos pos = findSpawnPositionNear(level, trader.blockPosition(), LLAMA_SPAWN_RADIUS, TradeTypes.LLAMA);
            if (pos != null) {
                WorldAccess.spawnLlama(level, pos, trader);
            }
        }
        trader.setDespawnDelay(48_000);
        trader.setWanderTarget(player.blockPosition());
        return true;
    }

    /**
     * Search only loaded columns near the player's elevation. This works underground
     * and avoids teleporting the trader to an unrelated surface or Nether roof.
     */
    private static BlockPos findSpawnPositionNear(ServerLevel level, BlockPos center, int radius, EntityType<?> type) {
        int vertical = Math.min(10, radius);
        for (int attempt = 0; attempt < 16; attempt++) {
            int x = center.getX() + level.getRandom().nextInt(radius * 2 + 1) - radius;
            int z = center.getZ() + level.getRandom().nextInt(radius * 2 + 1) - radius;
            if (!level.hasChunkAt(x, z) || !level.areEntitiesLoaded(GameVersion.pack(new ChunkPos(x >> 4, z >> 4)))) {
                continue;
            }
            for (int i = 0; i <= 2 * vertical; i++) {
                int offset = (i & 1) == 0 ? i / 2 : -(i + 1) / 2;
                BlockPos pos = new BlockPos(x, center.getY() + offset, z);
                if (isSafeSpawn(level, pos, type)) {
                    return pos;
                }
            }
        }
        return null;
    }

    static boolean isSafeSpawn(ServerLevel level, BlockPos pos, EntityType<?> type) {
        BlockPos floor = pos.below();
        if (!level.isInWorldBounds(floor) || !level.isInWorldBounds(pos.above(2))
                || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        var ground = level.getBlockState(floor);
        if (!ground.isFaceSturdy(level, floor, Direction.UP) || !ground.isValidSpawn(level, floor, type)
                || type.isBlockDangerous(ground) || !GameVersion.canSpawn(level, pos, type)) {
            return false;
        }
        var bounds = type.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return !type.isBlockDangerous(level.getBlockState(pos))
                && !type.isBlockDangerous(level.getBlockState(pos.above()))
                && !level.containsAnyLiquid(bounds) && level.noCollision(bounds)
                && level.getEntities((Entity) null, bounds, Entity::isAlive).isEmpty();
    }

    private record SpawnCheck(int delay, int retries) {}
    private record Departure(UUID playerId, Entity entity, BlockPos target, int ticks) {}
}
