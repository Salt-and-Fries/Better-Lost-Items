package org.saltslostitems.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class ClientScreens {
    private ClientScreens() {}

    static Screen current(Minecraft client) {
        return client.screen;
    }

    static void open(Minecraft client, Screen screen) {
        client.setScreen(screen);
    }
}
