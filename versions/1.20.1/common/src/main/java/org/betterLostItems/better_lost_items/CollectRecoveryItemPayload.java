package org.betterLostItems.better_lost_items;

import java.util.UUID;

/**
 * Client-to-server request from the legacy recovery screen to collect one retrieved stack.
 *
 * <p>The current container-based UI no longer relies on this for normal item movement, but the
 * packet remains registered so older code paths and development tests fail safely.</p>
 *
 * @param traderEntityId trader entity the client believes it is interacting with
 * @param entryId retrieved-loot entry to collect
 */
public record CollectRecoveryItemPayload(int traderEntityId, UUID entryId) implements LostItemsPacket {
}
