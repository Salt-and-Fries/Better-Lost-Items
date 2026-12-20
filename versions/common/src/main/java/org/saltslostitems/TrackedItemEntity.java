package org.saltslostitems;

import java.util.UUID;

/**
 * Mixin bridge for item entities that originated from a player's death drops.
 */
public interface TrackedItemEntity {
    /**
     * @return death-owner player UUID, or {@code null} for unclaimed/world drops
     */
    UUID saltsLostItems$getOwnerId();

    /**
     * Tags an item entity as belonging to a player's death loot.
     *
     * @param ownerId player UUID that should receive the item if it is lost
     */
    void saltsLostItems$setOwnerId(UUID ownerId);

    long saltsLostItems$getOwnerSince();

    void saltsLostItems$restoreTracking(long since, boolean cosmetic);

    boolean saltsLostItems$isCosmetic();
}
