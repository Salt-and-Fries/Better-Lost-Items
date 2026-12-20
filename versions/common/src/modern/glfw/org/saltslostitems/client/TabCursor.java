package org.saltslostitems.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

record TabCursor(double x, double y) {
    static TabCursor capture(Minecraft client) {
        return new TabCursor(client.mouseHandler.xpos(), client.mouseHandler.ypos());
    }

    void restore(Minecraft client) {
        GLFW.glfwSetCursorPos(client.getWindow().handle(), x, y);
        client.mouseHandler.setIgnoreFirstMove();
    }
}
