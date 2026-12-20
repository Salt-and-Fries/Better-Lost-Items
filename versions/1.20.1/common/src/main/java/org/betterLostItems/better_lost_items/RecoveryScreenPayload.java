package org.betterLostItems.better_lost_items;

import java.util.List;

/**
 * Legacy clientbound state packet for the old non-container recovery screen.
 *
 * <p>The active recovery UI is {@link LostItemsRecoveryMenu}; this payload is kept registered so
 * development worlds or stale client state do not crash if the old flow is opened.</p>
 *
 * @param traderEntityId trader entity backing the screen
 * @param marketCount number of public market offers available on the trader
 * @param lostItems copied lost-loot preview list
 * @param purchasedItems copied retrieved-loot list
 */
public record RecoveryScreenPayload(int traderEntityId, int marketCount, List<LostItemEntry> lostItems, List<LostItemEntry> purchasedItems) implements LostItemsPacket {
}
