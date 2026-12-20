package org.saltslostitems;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ContainerInput;

/** Minecraft renamed the click enum in 26.1. Only explicitly supported actions can touch a mirror. */
abstract class RecoveryMenuBase extends AbstractContainerMenu {
    protected enum Action { PICKUP, QUICK_MOVE, SWAP, OTHER }

    protected RecoveryMenuBase(MenuType<?> type, int id) {
        super(type, id);
    }

    @Override
    public void clicked(int slot, int button, ContainerInput type, Player player) {
        Action action = switch (type) {
            case PICKUP -> Action.PICKUP;
            case QUICK_MOVE -> Action.QUICK_MOVE;
            case SWAP -> Action.SWAP;
            default -> Action.OTHER;
        };
        if (!handleMirror(slot, button, action, player)) super.clicked(slot, button, type, player);
    }

    protected abstract boolean handleMirror(int slot, int button, Action action, Player player);
}
