package org.saltslostitems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;

import java.util.List;

/** Bridge for the version-specific inventory click type. */
final class LostMarketMenu extends MarketMenu {
    LostMarketMenu(int id, Inventory inventory, ServerPlayer customer, LostTraderSession trader, List<LostItemEntry> stock) {
        super(id, inventory, new MarketMerchant(customer, trader, stock));
    }

    @Override
    public void clicked(int slot, int button, ContainerInput action, Player player) {
        if (slot != RESULT_SLOT) {
            super.clicked(slot, button, action, player);
            return;
        }
        // The result is only a preview. Swaps, bundle edits and drag gestures must never move it directly.
        if ((button == 0 || button == 1) && (action == ContainerInput.PICKUP || action == ContainerInput.QUICK_MOVE)) {
            purchase(player, action == ContainerInput.QUICK_MOVE);
        }
    }
}
