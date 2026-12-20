package org.betterLostItems.better_lost_items;


/**
 * Client-to-server request to switch from the custom recovery menu back to the trader market.
 *
 * @param traderEntityId wandering trader entity ID backing the open recovery menu
 */
public record OpenTraderMarketPayload(int traderEntityId) implements LostItemsPacket {
}
