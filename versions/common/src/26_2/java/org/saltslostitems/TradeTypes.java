package org.saltslostitems;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

/** Registry constants moved to EntityTypes in Minecraft 26.2. */
final class TradeTypes {
    static final EntityType<?> TRADER = EntityTypes.WANDERING_TRADER;
    static final EntityType<?> LLAMA = EntityTypes.TRADER_LLAMA;

    private TradeTypes() {}
}
