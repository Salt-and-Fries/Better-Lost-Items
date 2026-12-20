package org.betterLostItems.better_lost_items;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;

/** Small API differences used by shared game code. */
public final class GameVersion {
    private GameVersion() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.tryBuild(Better_lost_items.MOD_ID, path);
    }

    public static boolean sameStack(ItemStack first, ItemStack second) {
        return ItemStack.isSameItemSameTags(first, second);
    }

    public static long pack(ChunkPos chunk) {
        return chunk.toLong();
    }

    public static ChunkPos unpack(long packed) {
        return new ChunkPos(packed);
    }

    static MerchantOffer marketOffer(LostItemPrice price, ItemStack result) {
        return new MerchantOffer(price.primaryCost(), price.secondaryCost().orElse(ItemStack.EMPTY), result, 1, 0, 0.0F);
    }

    static long dayTime(ServerLevel level) {
        return level.getDayTime();
    }

    static boolean canSpawnTrader(ServerLevel level, BlockPos pos) {
        return net.minecraft.world.level.NaturalSpawner.isSpawnPositionOk(
                SpawnPlacements.getPlacementType(EntityType.WANDERING_TRADER), level, pos, EntityType.WANDERING_TRADER);
    }
}
