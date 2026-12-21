package org.saltslostitems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Item stack and component access for this Minecraft API family. */
final class TraitComponents {
    private TraitComponents() {}

    static ItemAttributeModifiers modifiers(ItemStack stack) {
        var modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return modifiers.modifiers().isEmpty() ? stack.getItem().getDefaultAttributeModifiers() : modifiers;
    }

    static ItemStack copy(ItemStack stack) {
        return stack.copy();
    }
}
