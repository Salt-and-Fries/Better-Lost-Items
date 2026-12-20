package org.betterLostItems.better_lost_items;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/** Minecraft operations whose names or signatures differ between API generations. */
public final class WorldAccess {
    private WorldAccess() {}

    static Predicate<CommandSourceStack> canManageCache() {
        return source -> source.hasPermission(2);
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
        level.getChunkSource().addRegionTicket(TicketType.FORCED, chunk, radius, chunk);
    }

    static void releaseChunk(ServerLevel level, ChunkPos chunk, int radius) {
        level.getChunkSource().removeRegionTicket(TicketType.FORCED, chunk, radius, chunk);
    }

    public static AABB bounds(ServerLevel level, ChunkPos chunk) {
        return new AABB(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
    }
}
