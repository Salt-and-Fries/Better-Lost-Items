package org.saltslostitems;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Exercise the actual expiry and trader interaction mixins for all four combinations of settings. */
final class ModeChecks {
    private ModeChecks() {}

    static void run(MinecraftServer server, ServerPlayer player) {
        var original = LostItemsConfig.copy();
        var storage = LostItemsStorageManager.get(server);
        var entity = WorldAccess.spawnTrader(server.overworld(), new BlockPos(4, 78, 4));
        check(entity != null, "missing mode test trader");
        var trader = (LostTraderSession) entity;
        var vanilla = trader.getOffers();
        UUID id = player.getUUID();
        List<LostItemsPacket> packets = new ArrayList<>();
        LostItemsNetworking.registerServer((p, packet) -> packets.add(packet));
        try {
            check(LostItemsConfig.decode("{}").isRecoveryEnabled(), "old config should default to recovery on");
            check(LostItemsConfig.isRecoveryEnabled() && LostItemsConfig.isIdleDroppedItemsLootTableEnabled(), "defaults");
            expire(server, id, new ItemStack(Items.IRON_SWORD), true);
            check(storage.counts(id).lost() == 1 && !storage.hasUnclaimedItems(), "default private expiry");
            entity.mobInteract(player, InteractionHand.MAIN_HAND);
            check(player.containerMenu instanceof LostItemsRecoveryMenu, "empty market should offer recovery");

            configure(false, true);
            check(!player.containerMenu.stillValid(player), "old recovery session survived disabling");
            player.closeContainer();
            check(!LostItemsConfig.isFetchEnabled(), "fetch active without recovery");
            packets.clear();
            entity.mobInteract(player, InteractionHand.MAIN_HAND);
            check(player.containerMenu instanceof MerchantMenu empty && empty.getOffers() == vanilla
                    && packets.isEmpty(), "empty market needs ordinary trades without tabs");
            player.closeContainer();

            expire(server, null, new ItemStack(Items.EMERALD), false);
            expire(server, null, new ItemStack(Items.COAL), true);
            var idle = List.of(Items.BREAD, Items.APPLE, Items.GOLD_INGOT, Items.CARROT, Items.DIRT,
                    Items.COBBLESTONE, Items.IRON_INGOT, Items.PAPER, Items.STRING);
            for (var item : idle) check(storage.addUnclaimed(new ItemStack(item)), "add idle stock");
            var stocked = WorldAccess.spawnTrader(server.overworld(), new BlockPos(5, 78, 4));
            check(stocked != null, "missing stocked trader");
            stocked.mobInteract(player, InteractionHand.MAIN_HAND);
            check(player.containerMenu instanceof MarketMenu, "expected public menu");
            MerchantMenu before = (MerchantMenu) player.containerMenu;
            check(before.getOffers().size() == 8, "expected full selection");
            expire(server, id, new ItemStack(Items.DIAMOND_PICKAXE), true);
            check(before.getOffers().stream().noneMatch(o -> o.getResult().is(Items.DIAMOND_PICKAXE)),
                    "new stock changed a live trade");
            player.closeContainer();
            check(storage.counts(id).lost() == 1 && storage.counts(id).tracked() == 0, "private cache changed");
            check(!ItemTracking.isRecoverable(player.damageSources().cactus()), "destroyed gear still recoverable");
            for (var current : List.of(entity, stocked)) {
                packets.clear();
                current.mobInteract(player, InteractionHand.MAIN_HAND);
                check(player.containerMenu instanceof MerchantMenu market && market instanceof MarketMenu
                        && market.getOffers().get(0).getResult().is(Items.DIAMOND_PICKAXE), "late priority offer");
                check(packets.size() == 1 && packets.get(0) instanceof TraderTabStatePayload state
                        && state.recoveryHidden() && state.recoveryCount() == 0, "private tab or count exposed");
                var active = player.containerMenu;
                LostItemsNetworking.handle(player, new SwitchTraderTabPayload(active.containerId, true));
                check(player.containerMenu == active, "disabled tab switch changed the menu");
                player.closeContainer();
            }
            stocked.discard();

            configure(false, false);
            packets.clear();
            check(!LostItemsTradeController.openPreferredScreen(trader, player), "custom interaction while disabled");
            entity.mobInteract(player, InteractionHand.MAIN_HAND);
            check(player.containerMenu instanceof MerchantMenu regular && regular.getOffers() == vanilla
                    && !(regular instanceof MarketMenu) && packets.isEmpty(), "fully disabled trader not vanilla");
            player.closeContainer();
            int stock = storage.getUnclaimedItems().size();
            expire(server, id, new ItemStack(Items.GOLDEN_APPLE), false);
            expire(server, null, new ItemStack(Items.CLAY), false);
            check(storage.counts(id).lost() == 1 && storage.getUnclaimedItems().size() == stock, "captured while off");

            configure(true, false);
            expire(server, id, new ItemStack(Items.BOW), true);
            expire(server, null, new ItemStack(Items.CLAY), false);
            check(storage.counts(id).lost() == 2 && storage.getUnclaimedItems().size() == stock, "private-only expiry");
            entity.mobInteract(player, InteractionHand.MAIN_HAND);
            check(player.containerMenu instanceof MerchantMenu regular && regular.getOffers() == vanilla, "vanilla trades");
            LostItemsTradeController.handleTabSwitch(player, true);
            check(player.containerMenu instanceof LostItemsRecoveryMenu, "recovery-only tab failed");
            player.closeContainer();
            for (var entry : storage.getUnclaimedItems()) check(storage.removeUnclaimed(entry.id()), "stock cleanup");
        } finally {
            LostItemsNetworking.registerServer((p, packet) -> {});
            entity.discard();
            check(LostItemsConfig.apply(original), "restore test settings");
        }
    }

    private static void configure(boolean recovery, boolean market) {
        var settings = LostItemsConfig.copy();
        settings.recoveryEnabled = recovery;
        settings.idleDroppedItemsLootTableEnabled = market;
        check(LostItemsConfig.apply(settings), "save mode");
        LostItemsConfig.load();
        check(LostItemsConfig.isRecoveryEnabled() == recovery && LostItemsConfig.isIdleDroppedItemsLootTableEnabled() == market,
                "mode did not persist");
    }

    private static void expire(MinecraftServer server, UUID owner, ItemStack stack, boolean capture) {
        var level = server.overworld();
        var item = new ItemEntity(level, 6, 78, 6, stack);
        item.makeFakeItem(); // Advance to one tick before this loader's expiry point.
        var tracked = (TrackedItemEntity) item;
        tracked.saltsLostItems$setOwnerId(owner);
        tracked.saltsLostItems$restoreTracking(level.getGameTime(), false);
        level.addFreshEntity(item);
        item.tick();
        check(item.isRemoved() && LostItemsStorageManager.get(server).wasCaptured(item.getUUID()) == capture,
                "unexpected capture for " + stack);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
