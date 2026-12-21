package org.saltslostitems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Item stack and component access for this Minecraft API family. */
final class TraitComponents {
    private TraitComponents() {}

    static ItemAttributeModifiers modifiers(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
    }

    static ItemStack copy(ItemStackTemplate stack) {
        return stack.create();
    }
}
