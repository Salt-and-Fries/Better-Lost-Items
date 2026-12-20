package org.saltslostitems;

import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;


/** Minecraft operations whose names or signatures differ between API generations. */
public final class WorldAccess {
    // Transient tickets are never serialized. A failed scan must not persist a forced chunk.
    private static final TicketType FETCH = new TicketType(LostItemsFetchManager.TICKET_TTL,
            TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);

    private WorldAccess() {}

    static int dataVersion() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    static boolean traderSpawningEnabled(ServerLevel level) {
        return level.getGameRules().get(GameRules.SPAWN_WANDERING_TRADERS)
                && level.getGameRules().get(GameRules.SPAWN_MOBS);
    }

    static PermissionProviderCheck<CommandSourceStack> canManageCache() {
        return Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_ADMIN));
    }

    public static boolean isAdmin(Player player) {
        return player.permissions().hasPermission(Permissions.COMMANDS_ADMIN);
    }

    static WanderingTrader trader(Entity entity) {
        return entity instanceof WanderingTrader trader ? trader : null;
    }

    static WanderingTrader spawnTrader(ServerLevel level, BlockPos pos) {
        return trader(TradeTypes.TRADER.spawn(level, pos, EntitySpawnReason.EVENT));
    }

    static void spawnLlama(ServerLevel level, BlockPos pos, Entity trader) {
        if (TradeTypes.LLAMA.spawn(level, pos, EntitySpawnReason.EVENT) instanceof TraderLlama llama) {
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
