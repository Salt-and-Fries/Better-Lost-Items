package org.saltslostitems.client;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.saltslostitems.GameVersion;
import org.saltslostitems.LostItemsRecoveryMenu;
import org.saltslostitems.SaltsLostItems;

final class RecoveryScreenRegistration {
    private RecoveryScreenRegistration() {}

    static void register(IEventBus bus) {
        var screens = DependentDeferredRegister.createMenuScreens(SaltsLostItems.MOD_ID);
        DeferredHolder<MenuType<?>, MenuType<LostItemsRecoveryMenu>> menu =
                DeferredHolder.create(Registries.MENU, GameVersion.id("lost_items_recovery"));
        screens.registerScreen(menu, LostItemsRecoveryMenuScreen::new);
        screens.register(bus);
    }
}
