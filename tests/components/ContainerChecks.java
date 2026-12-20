package org.saltslostitems;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BundleContents;

final class ContainerChecks {
    static ItemStack bundle() {
        var bundle = new ItemStack(Items.BUNDLE);
        var contents = new BundleContents.Mutable(BundleContents.EMPTY);
        contents.tryInsert(new ItemStack(Items.REDSTONE, 4));
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents.toImmutable());
        return bundle;
    }

    static void run(MinecraftServer server, ServerPlayer player) {
        var storage = LostItemsStorageManager.get(server);
        var original = bundle();
        ServerChecks.check(storage.addPlayerLostItem(player.getUUID(), original), "store filled bundle");
        var stored = storage.getPlayerLostItems(player.getUUID()).get(0).stack();
        ServerChecks.check(GameVersion.sameStack(stored, original), "bundle contents preserved");
    }
}
