package org.saltslostitems;

/**
 * Mixin bridge for attaching {@link LostOfferData} to vanilla merchant offers.
 */
public interface LostOfferTracking {
    /**
     * @return Salt's Lost Items metadata for this offer, or {@code null} for vanilla offers
     */
    LostOfferData saltsLostItems$getOfferData();

    /**
     * Stores metadata on a merchant offer so trade-completion hooks can update storage.
     *
     * @param data metadata to attach
     */
    void saltsLostItems$setOfferData(LostOfferData data);
}
