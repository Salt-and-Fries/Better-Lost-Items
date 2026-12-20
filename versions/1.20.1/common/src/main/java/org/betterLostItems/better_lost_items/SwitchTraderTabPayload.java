package org.betterLostItems.better_lost_items;


/**
 * Client-to-server request from the vanilla merchant screen to open the custom recovery tab.
 *
 * @param containerId merchant menu ID to protect against stale packets
 * @param recoveryTab {@code true} when switching to recovery; reserved for future tab states
 */
public record SwitchTraderTabPayload(int containerId, boolean recoveryTab) implements LostItemsPacket {
}
