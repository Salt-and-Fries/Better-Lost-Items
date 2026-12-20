package org.saltslostitems.client;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.saltslostitems.SaltsLostItems;

final class RecoveryScreenRegistration {
    private RecoveryScreenRegistration() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event) ->
                event.register(SaltsLostItems.recoveryMenu(), LostItemsRecoveryMenuScreen::new));
    }
}
