package org.saltslostitems.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/** SDL expects window pixels. Game UI positions are scaled. */
record TabCursor(double x, double y) {
    static TabCursor capture(Minecraft client) {
        var window = client.getWindow();
        var mouse = client.mouseHandler;
        return new TabCursor(
                mouse.getScaledXPos(window) * window.getScreenWidth() / window.getGuiScaledWidth(),
                mouse.getScaledYPos(window) * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    void restore(Minecraft client) {
        InputConstants.releaseMouse(client.getWindow(), x, y);
        client.mouseHandler.setIgnoreFirstMove();
    }
}
