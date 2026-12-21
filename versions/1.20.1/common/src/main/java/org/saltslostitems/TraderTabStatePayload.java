package org.saltslostitems;


/**
 * Server-to-client state used to render Salt's Lost Items tabs on trader screens.
 *
 * @param containerId active menu ID
 * @param recoveryHidden whether to suppress the tabs on a market-only screen
 * @param marketCount count shown on the market tab
 * @param recoveryCount count shown on the recovery tab
 */
public record TraderTabStatePayload(int containerId, boolean recoveryHidden, int marketCount, int recoveryCount) implements LostItemsPacket {
}
