package org.betterLostItems.better_lost_items;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/** Minecraft operations whose names or signatures differ between API generations. */
public final class WorldAccess {
    private WorldAccess() {}

    static Predicate<CommandSourceStack> canManageCache() {
        return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
    }

    static WanderingTrader trader(Entity entity) {
        return entity instanceof WanderingTrader trader ? trader : null;
    }

    static WanderingTrader spawnTrader(ServerLevel level, BlockPos pos) {
        return EntityType.WANDERING_TRADER.spawn(level, pos, EntitySpawnReason.EVENT);
    }

    static void spawnLlama(ServerLevel level, BlockPos pos, Entity trader) {
        var llama = EntityType.TRADER_LLAMA.spawn(level, pos, EntitySpawnReason.EVENT);
        if (llama != null) {
            llama.setLeashedTo(trader, true);
        }
    }

    static void loadChunk(ServerLevel level, ChunkPos chunk, int radius) {
        level.getChunkSource().addTicketWithRadius(TicketType.FORCED, chunk, radius);
    }

    static void releaseChunk(ServerLevel level, ChunkPos chunk, int radius) {
        level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, chunk, radius);
    }

    public static AABB bounds(ServerLevel level, ChunkPos chunk) {
        return new AABB(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, level.getMaxY() + 1, chunk.getMaxBlockZ() + 1);
    }
}
