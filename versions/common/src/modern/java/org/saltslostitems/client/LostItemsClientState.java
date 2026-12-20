package org.saltslostitems.client;

import net.minecraft.client.Minecraft;
import org.saltslostitems.TraderTabStatePayload;

/**
 * Small client-side state cache shared between trader screens and networking callbacks.
 *
 * <p>Minecraft recreates screens while opening/switching menus, so this class temporarily stores
 * tab state and mouse coordinates long enough for the new screen to initialize cleanly.</p>
 */
public final class LostItemsClientState {
    private static TraderTabStatePayload currentState;
    private static TabCursor pendingCursor;

    private LostItemsClientState() {
    }

    /**
     * Applies the latest tab counts to the open merchant screen if it matches.
     */
    public static void apply(TraderTabStatePayload state) {
        currentState = state;
        if (ClientScreens.current(Minecraft.getInstance()) instanceof LostItemsMerchantScreenBridge bridge) {
            bridge.saltsLostItems$applyTabState(state);
        }
    }

    /**
     * @return cached tab state for a container ID, or {@code null}
     */
    public static TraderTabStatePayload get(int containerId) {
        if (currentState != null && currentState.containerId() == containerId) {
            return currentState;
        }
        return null;
    }

    /**
     * Clears stale tab state once the matching screen is no longer open.
     */
    public static void tick(Minecraft client) {
        if (currentState == null) {
            return;
        }

        if (!(ClientScreens.current(client) instanceof LostItemsMerchantScreenBridge bridge)) {
            currentState = null;
            return;
        }

        if (bridge.saltsLostItems$getContainerId() != currentState.containerId()) {
            currentState = null;
        }
    }

    /**
     * Captures current cursor coordinates before a tab switch recreates the screen.
     */
    public static void capturePendingMouse() {
        Minecraft client = Minecraft.getInstance();
        pendingCursor = client.mouseHandler.isMouseGrabbed() ? null : TabCursor.capture(client);
    }

    public static void restorePendingMouse() {
        if (pendingCursor != null) {
            pendingCursor.restore(Minecraft.getInstance());
            pendingCursor = null;
        }
    }
}
