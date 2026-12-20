package org.saltslostitems;

import net.minecraft.world.entity.EntityType;

/** Registry constants moved to EntityTypes in Minecraft 26.2. */
final class TradeTypes {
    static final EntityType<?> TRADER = EntityType.WANDERING_TRADER;
    static final EntityType<?> LLAMA = EntityType.TRADER_LLAMA;

    private TradeTypes() {}
}
