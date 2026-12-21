package org.saltslostitems;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.trading.Merchant;

import java.util.List;
import java.util.UUID;

/**
 * Mixin bridge for persistent wandering-trader state added by this mod.
 *
 * <p>The market selection is stored on the trader entity so a specific trader
 * keeps the same offered items between screen opens and world saves.</p>
 */
public interface LostTraderSession extends Merchant {
    /** Access to the entity without importing the version-specific trader class. */
    default Entity saltsLostItems$entity() {
        return (Entity) this;
    }

    MarketHistory saltsLostItems$getMarketHistory();

    void saltsLostItems$setMarketHistory(MarketHistory history);

    /**
     * @return {@code true} once the trader has chosen its random market entries
     */
    boolean saltsLostItems$hasLockedMarketSelection();

    /**
     * @param locked whether this trader should keep its current market IDs
     */
    void saltsLostItems$setLockedMarketSelection(boolean locked);

    /**
     * @return storage entry IDs currently offered by this trader's market tab
     */
    List<UUID> saltsLostItems$getMarketSelectionIds();

    /**
     * @param ids storage entry IDs this trader should offer
     */
    void saltsLostItems$setMarketSelectionIds(List<UUID> ids);
}
