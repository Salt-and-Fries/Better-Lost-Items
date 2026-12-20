package org.saltslostitems.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.saltslostitems.LostItemsConfig;
import org.saltslostitems.WorldAccess;

/** Shared access checks for every loader's local configuration editor. */
abstract class AdminConfigScreen extends Screen {
    protected AdminConfigScreen(Component title) {
        super(title);
    }

    static boolean canEdit() {
        var player = Minecraft.getInstance().player;
        return player != null && WorldAccess.isAdmin(player);
    }

    static Screen create(Screen parent) {
        if (canEdit()) return new SaltsLostItemsConfigScreen(parent);
        return new AlertScreen(() -> ClientScreens.open(Minecraft.getInstance(), parent),
                Component.literal("Salt's Lost Items"),
                Component.literal("Join a world as an administrator to edit settings."));
    }

    @Override
    public final void tick() {
        if (!canEdit()) {
            onClose();
            return;
        }
        super.tick();
    }

    // Recheck at the point of use in case permissions changed between ticks.
    protected final boolean saveSettings(LostItemsConfig.ConfigData draft) {
        return canEdit() && LostItemsConfig.apply(draft);
    }
}
