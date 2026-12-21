package org.saltslostitems;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.UUID;

/** Run inside the isolated fixture server with two synthetic players and loaded chunk (0, 0). */
public final class FetchChecks {
    private FetchChecks() {}

    public static void run(MinecraftServer server, ServerPlayer player, ServerPlayer second) throws Exception {
        ServerLevel level = server.overworld();
        LostItemsStorage storage = LostItemsStorageManager.get(server);
        UUID id = player.getUUID();
        UUID other = second.getUUID();
        check(level.areEntitiesLoaded(GameVersion.pack(new ChunkPos(0, 0))), "fixture chunk");
        checkSpawnPositions(level);
        storage.clearPlayerRecoveryCache(id);
        storage.clearPlayerRecoveryCache(other);

        Entity trader = WorldAccess.spawnTrader(level, new BlockPos(4, 78, 4));
        Entity another = WorldAccess.spawnTrader(level, new BlockPos(5, 78, 4));
        check(trader != null && another != null, "fixture traders");
        ItemEntity first = drop(level, id, Items.DIAMOND);
        ItemEntity untouched = drop(level, other, Items.PAPER);
        try {
            storage.addPlayerBurnedItem(id, new ItemStack(Items.REDSTONE), UUID.randomUUID());
            storage.addPlayerFallenItem(id, new ItemStack(Items.GOLD_INGOT), UUID.randomUUID());
            storage.addTrackedDeathChunk(id, level.dimension(), 0, 0);
            storage.addTrackedDeathChunk(other, level.dimension(), 0, 0);
            pay(player, trader, true);
            pay(second, another, false);
            check(storage.counts(id).pending() == 2 && storage.getFetchPlan(id).supplies().size() == 3,
                    "hidden stacks and supplies saved together");

            // Two jobs sharing a ticket. A cache clear must not let the cancelled job claim a drop.
            LostItemsFetchManager.tickPlayer(player);
            LostItemsFetchManager.tickPlayer(second);
            LostItemsFetchManager.cancel(other);
            storage.clearPlayerRecoveryCache(other);
            LostItemsFetchManager.tickPlayer(second);
            check(!untouched.isRemoved() && storage.counts(other).pending() == 0 && !LostItemsFetchManager.isFetchActive(other),
                    "cancel and clear during loading");

            // Turning off Recovery pauses a paid journey without consuming items or losing supplies.
            var original = LostItemsConfig.copy();
            try {
                var paused = original.copy();
                paused.recoveryEnabled = false;
                check(LostItemsConfig.apply(paused), "pause recovery");
                LostItemsFetchManager.tick(server);
                LostItemsTraderJourneyManager.tick(server);
                check(!LostItemsFetchManager.isFetchActive(id) && !LostItemsTraderJourneyManager.isDeparting(trader)
                        && !first.isRemoved() && storage.getFetchPlan(id).supplies().size() == 3
                        && storage.counts(id).pending() == 2, "paused journey changed stock or kept trader busy");
            } finally {
                check(LostItemsConfig.apply(original), "restore recovery");
            }
            LostItemsTraderJourneyManager.tickFetchReturn(player, 0L, level.getGameTime());
            check(LostItemsFetchManager.isFetchActive(id), "paid journey did not resume");
            LostItemsFetchManager.tickPlayer(player);

            // Neither synthetic player is connected. The production tick should release the lease.
            LostItemsFetchManager.tick(server);
            check(!LostItemsFetchManager.isFetchActive(id), "logout releases active worker");
            LostItemsStorage reloaded = new LostItemsStorage(server);
            FetchPlan saved = reloaded.getFetchPlan(id);
            check(saved.chunks().size() == 1 && saved.supplies().size() == 3 && reloaded.counts(id).pending() == 2,
                    "paid queue survives reload");
            check(saved.deadline() == level.getGameTime() + FetchPlan.MAX_WAIT_TICKS, "persisted elapsed deadline");
            check(GameVersion.sameStack(saved.supplies().get(1).stack(), LostItemsConfig.rules().burnedGhostStack()),
                    "paid potion metadata survives reload");

            LostItemsTraderJourneyManager.tickFetchReturn(player, 0L, level.getGameTime());
            check(LostItemsFetchManager.isFetchActive(id), "resume before delivery");
            LostItemsFetchManager.tickPlayer(player);
            LostItemsFetchManager.onServerStopping();
            check(!LostItemsFetchManager.isFetchActive(id) && !first.isRemoved(), "clean stop before collection");
            LostItemsTraderJourneyManager.tickFetchReturn(player, 0L, level.getGameTime());
            scan(player);
            check(first.isRemoved() && !untouched.isRemoved() && storage.counts(id).pending() == 3,
                    "owner-only collection after restart");
            check(storage.getFetchPlan(id).chunks().isEmpty() && storage.wasCaptured(first.getUUID()),
                    "queue and receipt committed");

            var view = open(player, another);
            LostItemsTraderJourneyManager.tickFetchReturn(player, 0L, saved.deadline() - 1L);
            check(storage.counts(id).lost() == 0 && view.isFetchActive(), "wait before deadline");
            LostItemsTraderJourneyManager.tickFetchReturn(player, 0L, saved.deadline());
            check(storage.counts(id).lost() == 3 && storage.counts(id).pending() == 0
                    && view.getLostCount() == 3 && !view.isFetchActive(), "frozen daylight delivery and open view refresh");
            check(storage.getFetchReturnGameTime(id) < 0L && storage.getFetchPlan(id).supplies().isEmpty(),
                    "delivery settles payment once");
            player.closeContainer();

            // A newer death in the same chunk must survive. Refund a scan with no eligible drops.
            untouched.discard();
            storage.addTrackedDeathChunk(other, level.dimension(), 0, 0);
            pay(second, another, false);
            ItemEntity later = drop(level, other, Items.APPLE);
            ((TrackedItemEntity) later).saltsLostItems$restoreTracking(level.getGameTime() + 1L, false);
            scan(second);
            LostItemsTraderJourneyManager.tickFetchReturn(second, 0L, level.getGameTime());
            LostItemsTraderJourneyManager.tickFetchReturn(second, 0L, level.getGameTime());
            check(!later.isRemoved() && storage.counts(other).tracked() == 1, "later death remains tracked");
            check(storage.counts(other).purchased() == 1 && storage.counts(other).pending() == 0,
                    "empty scan refunded exactly once");
            ItemStack refund = storage.getPlayerPurchasedItems(other).get(0).stack();
            check(GameVersion.sameStack(refund, LostItemsConfig.rules().journeyGhostStack())
                    && refund.getCount() == LostItemsConfig.rules().journeySupplyAmount(), "exact supply refund");
            later.discard();

            // Hidden-only journeys need no worker and may return early when sleep reaches morning.
            storage.clearPlayerRecoveryCache(id);
            storage.addPlayerBurnedItem(id, new ItemStack(Items.COAL), UUID.randomUUID());
            storage.addPlayerFallenItem(id, new ItemStack(Items.BOOK), UUID.randomUUID());
            pay(player, trader, true);
            check(!LostItemsFetchManager.isFetchActive(id), "hidden-only journey");
            LostItemsTraderJourneyManager.tickFetchReturn(player, storage.getFetchReturnGameTime(id), level.getGameTime());
            check(storage.counts(id).lost() == 2 && !LostItemsTraderJourneyManager.isDeparting(trader),
                    "early dawn releases loot and existing trader");
        } finally {
            LostItemsFetchManager.onServerStopping();
            LostItemsTraderJourneyManager.onServerStopping();
            if (player.containerMenu instanceof LostItemsRecoveryMenu) player.closeContainer();
            if (second.containerMenu instanceof LostItemsRecoveryMenu) second.closeContainer();
            trader.discard();
            another.discard();
            first.discard();
            untouched.discard();
            storage.clearPlayerRecoveryCache(id);
            storage.clearPlayerRecoveryCache(other);
        }
    }

    private static void checkSpawnPositions(ServerLevel level) {
        // The disposable world is a grass superflat. Avoid assuming any particular build height.
        for (var type : List.of(TradeTypes.TRADER, TradeTypes.LLAMA)) {
            boolean found = false;
            for (int x = 1; x <= 14; x++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, 10);
                BlockPos surface = new BlockPos(x, y, 10);
                if (LostItemsTraderJourneyManager.isSafeSpawn(level, surface, type)) {
                    check(!LostItemsTraderJourneyManager.isSafeSpawn(level, surface.above(), type), "reject unsupported position");
                    check(!LostItemsTraderJourneyManager.isSafeSpawn(level, surface.below(), type), "reject blocked position");
                    found = true;
                    break;
                }
            }
            check(found, "safe spawn on level ground for " + type);
        }
    }

    private static ItemEntity drop(ServerLevel level, UUID id, Item item) {
        var drop = new ItemEntity(level, 7, 78, 7, new ItemStack(item));
        ((TrackedItemEntity) drop).saltsLostItems$setOwnerId(id);
        check(level.addFreshEntity(drop), "fixture drop");
        return drop;
    }

    private static LostItemsRecoveryMenu open(ServerPlayer player, Entity trader) {
        var menu = new LostItemsRecoveryMenu(9, player.getInventory(), player, trader.getId(), 0);
        player.containerMenu = menu;
        check(menu.stillValid(player), "customer can use trader");
        return menu;
    }

    private static void pay(ServerPlayer player, Entity trader, boolean hidden) {
        var menu = open(player, trader);
        var rules = LostItemsConfig.rules();
        menu.getSlot(13).set(rules.journeyGhostStack().copyWithCount(rules.journeySupplyAmount()));
        if (hidden) {
            menu.getSlot(14).set(rules.burnedGhostStack().copyWithCount(rules.burnedFetchAmount()));
            menu.getSlot(15).set(rules.voidGhostStack().copyWithCount(rules.voidFetchAmount()));
        }
        check(menu.clickMenuButton(player, LostItemsRecoveryMenu.FETCH_BUTTON_ID), "fetch accepted");
        check(!menu.getSlot(13).hasItem() && !menu.getSlot(14).hasItem() && !menu.getSlot(15).hasItem(),
                "supplies consumed");
        player.closeContainer();
    }

    private static void scan(ServerPlayer player) {
        LostItemsFetchManager.tickPlayer(player);
        LostItemsFetchManager.tickPlayer(player);
        check(!LostItemsFetchManager.isFetchActive(player.getUUID()), "loaded chunk scanned");
    }

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError("Fetch regression: " + detail);
    }
}
