package org.saltslostitems;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

final class ContainerChecks {
    static ItemStack bundle() { return new ItemStack(Items.BUNDLE); }

    static void run(MinecraftServer server, ServerPlayer player) {
        var level = server.overworld();
        var box = new ItemStack(Items.SHULKER_BOX);
        var list = NonNullList.withSize(27, ItemStack.EMPTY);
        list.set(0, new ItemStack(Items.DIAMOND, 7));
        ContainerHelper.saveAllItems(box.getOrCreateTagElement("BlockEntityTag"), list);
        var parent = new ItemEntity(level, 8, 78, 8, box);
        ((TrackedItemEntity) parent).saltsLostItems$setOwnerId(player.getUUID());
        level.addFreshEntity(parent);
        parent.hurt(level.damageSources().cactus(), 20);
        var children = level.getEntitiesOfClass(ItemEntity.class, new AABB(6, 76, 6, 10, 80, 10));
        var stored = LostItemsStorageManager.get(server).getPlayerLostItems(player.getUUID()).get(0).stack();
        ServerChecks.check(parent.isRemoved() && GameVersion.sameStack(stored, box)
                && children.stream().noneMatch(item -> item.getItem().is(Items.DIAMOND)), "intact shulker without spill");
    }
}
