package org.saltslostitems;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;

/** 26.4 uses slot sections to navigate the menu. */
class RecoverySlot extends Slot {
    enum Group { CONTAINER, INPUT, RESULT, INVENTORY, HOTBAR }

    RecoverySlot(Container container, int index, int x, int y, Group group) {
        super(container, index, x, y);
    }
}
