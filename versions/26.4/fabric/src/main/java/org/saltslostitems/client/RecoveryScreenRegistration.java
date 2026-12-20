package org.saltslostitems.client;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.WritableRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import org.saltslostitems.SaltsLostItems;

final class RecoveryScreenRegistration {
    private RecoveryScreenRegistration() {}

    static void register() {
        MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN,
                SaltsLostItems.recoveryMenu(), LostItemsRecoveryMenuScreen::new);
    }
}
