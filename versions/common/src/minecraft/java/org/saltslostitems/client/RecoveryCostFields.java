package org.saltslostitems.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import org.saltslostitems.LostItemsConfig.ConfigData;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.saltslostitems.client.SaltsLostItemsConfigScreen.ROW_HEIGHT;

/** Shared payment controls for the version-specific administrator screens. */
final class RecoveryCostFields {
    private final SaltsLostItemsConfigScreen screen;
    private final ConfigData draft;
    private Button dynamic;
    private Button containers;
    private Button durability;
    private Button enchantments;
    private EditBox fixed;
    private EditBox minimum;
    private EditBox maximum;
    private EditBox multiplier;

    RecoveryCostFields(SaltsLostItemsConfigScreen screen, ConfigData draft) {
        this.screen = screen;
        this.draft = draft;
    }

    int addRows(int y) {
        dynamic = toggle(y, "Dynamic recovery cost", () -> draft.dynamicRecoveryCost, () -> draft.recoveryEnabled,
                "Base the price on all items currently in Lost Loot.", value -> draft.dynamicRecoveryCost = value);
        y += ROW_HEIGHT;
        fixed = screen.addTextField(y, "Fixed cost", Integer.toString(draft.deathLootPaymentAmount),
                () -> draft.recoveryEnabled && !draft.dynamicRecoveryCost, "The price when dynamic pricing is off.");
        y += ROW_HEIGHT;
        minimum = screen.addTextField(y, "Minimum cost", Integer.toString(draft.minimumRecoveryCost),
                this::dynamicEnabled, "Lowest payment for a recovery.");
        y += ROW_HEIGHT;
        maximum = screen.addTextField(y, "Maximum cost", Integer.toString(draft.maximumRecoveryCost),
                this::dynamicEnabled, "Highest payment for a recovery. Must fit one stack.");
        y += ROW_HEIGHT;
        multiplier = screen.addTextField(y, "Cost multiplier", Double.toString(draft.recoveryCostMultiplier),
                this::dynamicEnabled, "Scale recovery costs before applying the limits. Default is 1.0.");
        y += ROW_HEIGHT;
        containers = toggle(y, "Container contents", () -> draft.includeContainerContents, this::dynamicEnabled,
                "Include items inside supported containers.", value -> draft.includeContainerContents = value);
        y += ROW_HEIGHT;
        durability = toggle(y, "Durability", () -> draft.accountForDurability, this::dynamicEnabled,
                "Reduce the cost of recovering worn gear.", value -> draft.accountForDurability = value);
        y += ROW_HEIGHT;
        enchantments = toggle(y, "Enchantments", () -> draft.accountForEnchantments, this::dynamicEnabled,
                "Increase the cost of recovering enchanted gear.", value -> draft.accountForEnchantments = value);
        return y + ROW_HEIGHT;
    }

    private boolean dynamicEnabled() {
        return draft.recoveryEnabled && draft.dynamicRecoveryCost;
    }

    private Button toggle(int y, String label, BooleanSupplier value, BooleanSupplier enabled,
                          String tooltip, Consumer<Boolean> set) {
        return screen.addToggle(y, label, value.getAsBoolean(), enabled, tooltip, button -> {
            set.accept(!value.getAsBoolean());
            screen.updateWidgetStates();
            screen.refreshValidation();
        });
    }

    void updateButtons() {
        dynamic.setMessage(screen.enabledText(draft.dynamicRecoveryCost));
        containers.setMessage(screen.enabledText(draft.includeContainerContents));
        durability.setMessage(screen.enabledText(draft.accountForDurability));
        enchantments.setMessage(screen.enabledText(draft.accountForEnchantments));
    }

    void resetFields() {
        fixed.setValue(Integer.toString(draft.deathLootPaymentAmount));
        minimum.setValue(Integer.toString(draft.minimumRecoveryCost));
        maximum.setValue(Integer.toString(draft.maximumRecoveryCost));
        multiplier.setValue(Double.toString(draft.recoveryCostMultiplier));
    }

    void validate(List<String> errors) {
        screen.requireAmount(errors, "Fixed cost", fixed);
        screen.requireAmount(errors, "Minimum cost", minimum);
        screen.requireAmount(errors, "Maximum cost", maximum);
        try {
            Double.parseDouble(multiplier.getValue().trim());
        } catch (NumberFormatException e) {
            errors.add("Cost multiplier must be a positive number.");
        }
    }

    void readInto(ConfigData settings) {
        settings.deathLootPaymentAmount = Integer.parseInt(fixed.getValue().trim());
        settings.minimumRecoveryCost = Integer.parseInt(minimum.getValue().trim());
        settings.maximumRecoveryCost = Integer.parseInt(maximum.getValue().trim());
        settings.recoveryCostMultiplier = Double.parseDouble(multiplier.getValue().trim());
    }
}
