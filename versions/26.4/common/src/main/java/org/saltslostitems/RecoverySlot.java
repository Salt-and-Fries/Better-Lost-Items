package org.saltslostitems;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;

/** 26.4 uses slot sections to navigate the menu. */
class RecoverySlot extends Slot {
    enum Group { CONTAINER, INPUT, RESULT, INVENTORY, HOTBAR }

    RecoverySlot(Container container, int index, int x, int y, Group group) {
        super(container, index, x, y, switch (group) {
            case CONTAINER -> Section.CONTAINER;
            case INPUT -> Section.INPUT;
            case RESULT -> Section.RESULT;
            case INVENTORY -> Section.INVENTORY;
            case HOTBAR -> Section.HOTBAR;
        });
    }
}
