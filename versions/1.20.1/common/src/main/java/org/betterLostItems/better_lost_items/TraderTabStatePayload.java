package org.betterLostItems.better_lost_items;


/**
 * Server-to-client state used to render Better Lost Items tabs on trader screens.
 *
 * @param containerId active menu ID
 * @param recoveryTab whether the recovery tab is active
 * @param marketCount count shown on the market tab
 * @param recoveryCount count shown on the recovery tab
 */
public record TraderTabStatePayload(int containerId, boolean recoveryTab, int marketCount, int recoveryCount) implements LostItemsPacket {
}
