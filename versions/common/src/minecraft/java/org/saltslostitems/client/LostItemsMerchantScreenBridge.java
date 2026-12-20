package org.saltslostitems.client;

import org.saltslostitems.TraderTabStatePayload;

/**
 * Client mixin bridge implemented by the vanilla merchant screen.
 */
public interface LostItemsMerchantScreenBridge {
    /**
     * @return menu/container ID currently displayed by the screen
     */
    int saltsLostItems$getContainerId();

    /**
     * Applies server-provided tab counts and selected-tab state.
     */
    void saltsLostItems$applyTabState(TraderTabStatePayload state);
}
