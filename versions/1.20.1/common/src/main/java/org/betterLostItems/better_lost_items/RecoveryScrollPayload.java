package org.betterLostItems.better_lost_items;


/**
 * Client-to-server scroll update for the two infinite-feeling recovery grids.
 *
 * @param containerId menu ID to protect against stale packets
 * @param leftScrollRow requested lost-loot grid row
 * @param rightScrollRow requested retrieved-loot grid row
 */
public record RecoveryScrollPayload(int containerId, int leftScrollRow, int rightScrollRow) implements LostItemsPacket {
}
