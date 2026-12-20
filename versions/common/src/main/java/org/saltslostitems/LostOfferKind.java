package org.saltslostitems;

/**
 * Identifies which Salt's Lost Items trading surface owns an offer.
 */
public enum LostOfferKind {
    /**
     * Public wandering-trader market populated from unlabeled despawned items.
     */
    MARKET,

    /**
     * Per-player death-loot recovery flow.
     */
    RECOVERY
}
