package org.betterLostItems.better_lost_items;


/**
 * Legacy client-to-server request to purchase all death loot from the older standalone screen.
 *
 * <p>The container menu now performs payment through a real slot and vanilla button packet. This
 * payload remains registered for compatibility with the old screen class.</p>
 *
 * @param traderEntityId trader entity the client is interacting with
 * @param emeraldOffer amount the old screen offered; historically emerald-specific
 */
public record PurchaseRecoveryItemsPayload(int traderEntityId, int emeraldOffer) implements LostItemsPacket {
}
