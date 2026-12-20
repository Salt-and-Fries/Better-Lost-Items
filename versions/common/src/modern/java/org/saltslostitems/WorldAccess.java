package org.saltslostitems;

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
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/** Minecraft operations whose names or signatures differ between API generations. */
public final class WorldAccess {
    // Transient tickets are never serialized. A failed scan must not persist a forced chunk.
    private static final TicketType FETCH = new TicketType(LostItemsFetchManager.TICKET_TTL,
            TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);

    private WorldAccess() {}

    static boolean traderSpawningEnabled(ServerLevel level) {
        return level.getGameRules().get(GameRules.SPAWN_WANDERING_TRADERS)
                && level.getGameRules().get(GameRules.SPAWN_MOBS);
    }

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
        level.getChunkSource().addTicketWithRadius(FETCH, chunk, radius);
    }

    static void releaseChunk(ServerLevel level, ChunkPos chunk, int radius) {
        level.getChunkSource().removeTicketWithRadius(FETCH, chunk, radius);
    }

    public static AABB bounds(ServerLevel level, ChunkPos chunk) {
        return new AABB(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, level.getMaxY() + 1, chunk.getMaxBlockZ() + 1);
    }
}
