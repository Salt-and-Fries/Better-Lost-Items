package org.saltslostitems;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffers;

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

    /**
     * @return currently active Salt's Lost Items tab for this trader
     */
    LostOfferKind saltsLostItems$getActiveTab();

    /**
     * @param kind tab currently represented by the trader's offer/menu state
     */
    void saltsLostItems$setActiveTab(LostOfferKind kind);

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

    /**
     * @return copy of the trader's original vanilla offers before custom offers were applied
     */
    MerchantOffers saltsLostItems$getRegularOffers();

    /**
     * @param offers vanilla wandering-trader offers to restore for the regular trading tab
     */
    void saltsLostItems$setRegularOffers(MerchantOffers offers);
}
