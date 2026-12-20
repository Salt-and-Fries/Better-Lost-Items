package org.saltslostitems;

import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/** Minecraft operations whose names or signatures differ between API generations. */
public final class WorldAccess {
    private static final TicketType<ChunkPos> FETCH = TicketType.create(SaltsLostItems.MOD_ID + ":fetch",
            java.util.Comparator.comparingLong(GameVersion::pack), LostItemsFetchManager.TICKET_TTL);

    private static final int ADMIN_LEVEL = 3;

    private WorldAccess() {}

    static int dataVersion() {
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
    }

    static boolean traderSpawningEnabled(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_DO_TRADER_SPAWNING)
                && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }

    static Predicate<CommandSourceStack> canManageCache() {
        return source -> source.hasPermission(ADMIN_LEVEL);
    }

    public static boolean isAdmin(Player player) {
        return player.hasPermissions(ADMIN_LEVEL);
    }

    static WanderingTrader trader(Entity entity) {
        return entity instanceof WanderingTrader trader ? trader : null;
    }

    static WanderingTrader spawnTrader(ServerLevel level, BlockPos pos) {
        return EntityType.WANDERING_TRADER.spawn(level, pos, MobSpawnType.EVENT);
    }

    static void spawnLlama(ServerLevel level, BlockPos pos, Entity trader) {
        var llama = EntityType.TRADER_LLAMA.spawn(level, pos, MobSpawnType.EVENT);
        if (llama != null) {
            llama.setLeashedTo(trader, true);
        }
    }

    static void loadChunk(ServerLevel level, ChunkPos chunk, int radius) {
        level.getChunkSource().addRegionTicket(FETCH, chunk, radius, chunk);
    }

    static void releaseChunk(ServerLevel level, ChunkPos chunk, int radius) {
        level.getChunkSource().removeRegionTicket(FETCH, chunk, radius, chunk);
    }

    public static AABB bounds(ServerLevel level, ChunkPos chunk) {
        return new AABB(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
    }
}
