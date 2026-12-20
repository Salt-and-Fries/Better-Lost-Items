package org.saltslostitems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class InventoryAccess {
    private InventoryAccess() {}

    static void refund(ServerPlayer player, ItemStack supply) {
        player.getInventory().placeItemBackInInventory(supply);
    }
}
