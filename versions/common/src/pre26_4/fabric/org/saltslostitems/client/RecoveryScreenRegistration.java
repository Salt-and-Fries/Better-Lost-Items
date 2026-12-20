package org.saltslostitems.client;

import net.minecraft.client.gui.screens.MenuScreens;
import org.saltslostitems.SaltsLostItems;

final class RecoveryScreenRegistration {
    private RecoveryScreenRegistration() {}

    static void register() {
        MenuScreens.register(SaltsLostItems.recoveryMenu(), LostItemsRecoveryMenuScreen::new);
    }
}
