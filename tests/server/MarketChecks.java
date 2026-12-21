package org.saltslostitems;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.UUID;

/** Server-side regression checks. Use only with the fixture's disposable world and synthetic players. */
public final class MarketChecks {
    private MarketChecks() {}

    public static void run(MinecraftServer server, ServerPlayer player, ServerPlayer second) {
        LostItemsStorage storage = LostItemsStorageManager.get(server);
        check(storage.getUnclaimedItems().isEmpty(), "expected a clean public market");
        check(LostItemsConfig.isIdleDroppedItemsLootTableEnabled(), "expected the public market to be enabled");
        reset(player);
        reset(second);
        sharedStock(storage, player, second, false);
        sharedStock(storage, player, second, true);
        partialCapacity(storage, player);
        limitedLots(storage, player, second);
        premiumPayment(storage, player);
        tabsAndVanillaOffers(storage, player, second);
        changeWithFullInventory(storage, player);
        check(storage.getUnclaimedItems().isEmpty(), "all and only purchased stock should be gone");
    }

    private static void sharedStock(LostItemsStorage storage, ServerPlayer first, ServerPlayer second, boolean reverse) {
        storage.addUnclaimed(new ItemStack(Items.GOLD_INGOT));
        LostTraderSession a = spawn(first);
        LostTraderSession b = spawn(second);
        MerchantMenu firstMenu = open(first, a);
        MerchantMenu secondMenu = open(second, b);
        check(a.saltsLostItems$getMarketSelectionIds().equals(b.saltsLostItems$getMarketSelectionIds()),
                "traders should point to the same final unit");
        int price = firstMenu.getOffers().get(0).getCostA().getCount();
        for (ServerPlayer customer : List.of(first, second)) {
            MerchantMenu menu = (MerchantMenu) customer.containerMenu;
            customer.getInventory().setItem(0, new ItemStack(Items.EMERALD, price + 3));
            menu.tryMoveItems(0);
            check(menu.getSlot(0).getItem().getCount() == price && customer.getInventory().countItem(Items.EMERALD) == 3,
                    "market autofill should reserve the exact cost");
            TestInput.click(menu, 2, 1, "SWAP", customer);
            check(customer.getInventory().countItem(Items.GOLD_INGOT) == 0, "swapping a result preview must be denied");
        }

        ServerPlayer winner = reverse ? second : first;
        ServerPlayer loser = reverse ? first : second;
        MerchantMenu winningMenu = reverse ? secondMenu : firstMenu;
        MerchantMenu staleMenu = reverse ? firstMenu : secondMenu;
        TestInput.click(winningMenu, 2, 0, "PICKUP", winner);
        TestInput.click(staleMenu, 2, 0, "PICKUP", loser);
        check(winningMenu.getCarried().is(Items.GOLD_INGOT) && winningMenu.getCarried().getCount() == 1,
                "first buyer should receive one ingot");
        check(winningMenu.getSlot(0).getItem().isEmpty() && winningMenu.getOffers().isEmpty(), "sale did not settle");
        check(staleMenu.getCarried().isEmpty() && staleMenu.getSlot(0).getItem().getCount() == price,
                "stale buyer should retain payment and receive nothing");
        check(storage.getUnclaimedItems().isEmpty(), "one unit sold should consume one entry");
        reset(first);
        reset(second);
        a.saltsLostItems$entity().discard();
        b.saltsLostItems$entity().discard();
    }

    private static void partialCapacity(LostItemsStorage storage, ServerPlayer player) {
        storage.addUnclaimed(new ItemStack(Items.IRON_INGOT, 16));
        LostTraderSession trader = spawn(player);
        MerchantMenu menu = open(player, trader);
        fillInventory(player);
        ItemStack cost = menu.getOffers().get(0).getCostA().copy();
        menu.getSlot(0).set(cost.copy());
        int amount = menu.getOffers().get(0).getResult().getCount();
        check(amount >= 3 && amount <= 6, "iron ingot lot out of bounds");
        for (int capacity : new int[]{0, 1, amount - 1}) {
            player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64 - capacity));
            TestInput.click(menu, 2, 0, "QUICK_MOVE", player);
            check(player.getInventory().countItem(Items.IRON_INGOT) == 64 - capacity, "partial sale moved goods");
            check(menu.getSlot(0).getItem().getCount() == cost.getCount(), "partial sale charged currency");
            check(storage.getUnclaimedItems().get(0).stack().getCount() == 16, "partial sale debited stock");
        }
        player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 63));
        player.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 65 - amount));
        TestInput.click(menu, 2, 0, "QUICK_MOVE", player);
        check(player.getInventory().countItem(Items.IRON_INGOT) == 128, "exact capacity across two stacks should succeed");
        var remaining = storage.getUnclaimedItems().get(0);
        check(menu.getSlot(0).getItem().isEmpty() && remaining.stack().getCount() == 16 - amount,
                "lot sale charged for or consumed the wrong quantity");
        check(storage.removeUnclaimed(remaining.id()), "cleanup iron stock");
        reset(player);
        trader.saltsLostItems$entity().discard();
    }

    private static void limitedLots(LostItemsStorage storage, ServerPlayer player, ServerPlayer other) {
        check(storage.addUnclaimed(new ItemStack(Items.BONE)), "seed small lot");
        LostTraderSession trader = spawn(player);
        MerchantMenu initial = open(player, trader);
        var offer = initial.getOffers().get(0);
        int price = offer.getCostA().getCount();
        check(offer.getResult().getCount() == 1, "offered more than stock");
        reset(player);

        // A stock merge cannot inflate the quantity or reroll the price for this trader.
        check(storage.addUnclaimed(new ItemStack(Items.BONE, 63)), "merge ordinary stock");
        reloadHistory(trader);
        MerchantMenu reopened = open(player, trader);
        var current = reopened.getOffers().get(0);
        check(current.getCostA().getCount() == price && current.getResult().getCount() == 1,
                "lot changed after reload and stock merge");
        reopened.getSlot(0).set(current.getCostA().copy());
        TestInput.click(reopened, 2, 0, "PICKUP", player);
        check(reopened.getCarried().getCount() == 1 && storage.getUnclaimedItems().get(0).stack().getCount() == 63,
                "single purchase should leave 63 bones in public stock");
        reset(player);

        // The same variant can acquire a new ID, including in priority stock.
        check(storage.addUnclaimed(new ItemStack(Items.BONE, 32), UUID.randomUUID(), true), "seed priority bones");
        reloadHistory(trader);
        check(LostItemsTradeController.getMarketCount(trader, player.level().getServer()) == 0,
                "sold variant reappeared under another ID");
        check(LostItemsTradeController.openPreferredScreen(trader, other)
                && other.containerMenu instanceof LostItemsRecoveryMenu, "another buyer could repeat a sold lot");
        reset(other);
        trader.saltsLostItems$entity().discard();

        LostTraderSession a = spawn(player);
        LostTraderSession b = spawn(other);
        int remaining = 32;
        for (ServerPlayer buyer : List.of(player, other)) {
            MerchantMenu menu = open(buyer, buyer == player ? a : b);
            var lot = menu.getOffers().get(0);
            int quantity = lot.getResult().getCount();
            check(menu.getOffers().size() == 1 && quantity >= 2 && quantity <= 4, "duplicated or oversized bone lot");
            check(lot.getCostA().getCount() == ItemEconomy.quote(lot.getResult()).emeralds(),
                    "price did not match displayed quantity");
            menu.getSlot(0).set(lot.getCostA().copy());
            remaining -= quantity;
        }
        for (ServerPlayer buyer : List.of(player, other)) {
            var menu = (MerchantMenu) buyer.containerMenu;
            TestInput.click(menu, 2, 0, "PICKUP", buyer);
            check(menu.getCarried().is(Items.BONE) && menu.getOffers().isEmpty(), "sale with shared stock remaining");
            reset(buyer);
        }
        for (LostItemEntry entry : storage.getUnclaimedItems()) {
            check(entry.stack().getCount() == (entry.deathDrop() ? remaining : 63), "wrong tier or lot debit");
            check(storage.removeUnclaimed(entry.id()), "cleanup bones");
        }
        a.saltsLostItems$entity().discard();
        b.saltsLostItems$entity().discard();
    }

    private static void reloadHistory(LostTraderSession trader) {
        var encoded = MarketHistory.CODEC.encodeStart(NbtOps.INSTANCE, trader.saltsLostItems$getMarketHistory())
                .result().orElseThrow();
        trader.saltsLostItems$setMarketHistory(MarketHistory.CODEC.parse(NbtOps.INSTANCE, encoded).result().orElseThrow());
    }

    private static void premiumPayment(LostItemsStorage storage, ServerPlayer player) {
        check(storage.addUnclaimed(new ItemStack(Items.NETHERITE_CHESTPLATE), UUID.randomUUID(), true),
                "add premium item");
        check(storage.addUnclaimed(new ItemStack(Items.APPLE)), "add cheaper alternative");
        LostTraderSession trader = spawn(player);
        MerchantMenu menu = open(player, trader);
        var offer = menu.getOffers().get(0);
        check(offer.getCostA().is(Items.EMERALD) && offer.getCostA().getCount() == 16
                && offer.getCostB().is(Items.DIAMOND) && offer.getCostB().getCount() == 1, "premium price");
        var inventory = player.getInventory();
        inventory.setItem(0, new ItemStack(Items.EMERALD, 18));
        menu.tryMoveItems(0);
        TestInput.click(menu, 2, 0, "PICKUP", player);
        check(menu.getCarried().isEmpty() && !menu.getSlot(2).hasItem() && !menu.getSlot(0).hasItem()
                && inventory.countItem(Items.EMERALD) == 18 && storage.getUnclaimedItems().size() == 2,
                "missing secondary payment charged or selected a different offer");
        inventory.setItem(1, new ItemStack(Items.DIAMOND, 3));
        menu.tryMoveItems(0);
        check(menu.getSlot(2).hasItem() && inventory.countItem(Items.EMERALD) == 2
                && inventory.countItem(Items.DIAMOND) == 2 && menu.getSlot(1).getItem().getCount() == 1,
                "premium autofill should reserve both exact costs");
        player.closeContainer();
        check(inventory.countItem(Items.EMERALD) == 18 && inventory.countItem(Items.DIAMOND) == 3,
                "closing should return both payments");

        inventory.clearContent();
        menu = open(player, trader);
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND, 3));
        menu.getSlot(1).set(new ItemStack(Items.EMERALD, 18));
        TestInput.click(menu, 2, 0, "QUICK_MOVE", player);
        check(inventory.countItem(Items.NETHERITE_CHESTPLATE) == 1 && storage.getUnclaimedItems().size() == 1
                && menu.getSlot(0).getItem().getCount() == 2 && menu.getSlot(1).getItem().getCount() == 2,
                "reversed premium payment or change");
        var apple = storage.getUnclaimedItems().get(0);
        check(apple.stack().is(Items.APPLE) && storage.removeUnclaimed(apple.id()), "cleanup cheaper alternative");
        reset(player);
        trader.saltsLostItems$entity().discard();
    }

    private static void tabsAndVanillaOffers(LostItemsStorage storage, ServerPlayer player, ServerPlayer other) {
        storage.addUnclaimed(new ItemStack(Items.DIAMOND));
        LostTraderSession trader = spawn(player);
        var vanilla = trader.getOffers();
        check(!vanilla.isEmpty(), "fixture trader should have vanilla offers");
        vanilla.get(0).increaseUses();
        int uses = vanilla.get(0).getUses();
        MerchantMenu market = open(player, trader);
        check(market.getOffers() != vanilla && vanilla == trader.getOffers(), "market replaced the entity's own offers");
        LostItemsTradeController.handleTabSwitch(player, true);
        check(player.containerMenu instanceof LostItemsRecoveryMenu, "recovery tab did not open");
        LostItemsRecoveryMenu recovery = (LostItemsRecoveryMenu) player.containerMenu;
        check(!LostItemsTradeController.openPreferredScreen(trader, other), "second customer took over a busy trader");
        LostItemsTradeController.handleOpenMarket(player, trader.saltsLostItems$entity().getId() + 1);
        check(player.containerMenu == recovery, "a different trader ID changed the session");
        check(recovery.clickMenuButton(player, LostItemsRecoveryMenu.MARKET_BUTTON_ID), "market button rejected");
        check(player.containerMenu instanceof MerchantMenu && player.containerMenu.stillValid(player)
                && trader.getTradingPlayer() == player, "market lost focus while switching tabs");
        check(!recovery.clickMenuButton(player, LostItemsRecoveryMenu.MARKET_BUTTON_ID), "closed menu accepted input");
        MerchantMenu current = (MerchantMenu) player.containerMenu;
        current.getSlot(0).set(current.getOffers().get(0).getCostA().copy());
        TestInput.click(current, 2, 0, "PICKUP", player);
        check(current.getCarried().is(Items.DIAMOND), "missing result after tab switch");
        reset(player);

        LostItemsTradeController.openPreferredScreen(trader, player);
        check(player.containerMenu instanceof LostItemsRecoveryMenu, "sold-out trader should start in recovery");
        player.containerMenu.clickMenuButton(player, LostItemsRecoveryMenu.MARKET_BUTTON_ID);
        check(player.containerMenu instanceof MerchantMenu regular && regular.getOffers() == vanilla
                && vanilla.get(0).getUses() == uses, "regular trades or uses changed after sellout");
        reset(player);

        // Old saves could carry custom trades in the entity's vanilla list.
        LostItemsTradeController.repairLegacyOffers(trader);
        check(trader.getOffers() == vanilla, "legacy cleanup changed regular offers");
        trader.saltsLostItems$setMarketSelectionIds(List.of(UUID.randomUUID()));
        vanilla.clear();
        ItemStack legacy = new ItemStack(Items.DIAMOND);
        vanilla.add(GameVersion.marketOffer(LostItemPrice.legacy(legacy), legacy));
        LostItemsTradeController.repairLegacyOffers(trader);
        check(trader.getOffers() != vanilla && !trader.getOffers().isEmpty(), "legacy stock survived as vanilla trades");
        trader.saltsLostItems$entity().discard();
    }

    private static void changeWithFullInventory(LostItemsStorage storage, ServerPlayer player) {
        storage.addUnclaimed(new ItemStack(Items.GOLD_INGOT));
        LostTraderSession trader = spawn(player);
        MerchantMenu menu = open(player, trader);
        fillInventory(player);
        int before = nearbyEmeralds(player);
        int price = menu.getOffers().get(0).getCostA().getCount();
        menu.getSlot(0).set(new ItemStack(Items.EMERALD, price + 5));
        TestInput.click(menu, 2, 0, "PICKUP", player);
        check(menu.getCarried().is(Items.GOLD_INGOT), "missing product on overpayment");
        check(menu.getSlot(0).getItem().getCount() == 5 && nearbyEmeralds(player) == before,
                "change should remain in the input until close");
        player.closeContainer();
        check(nearbyEmeralds(player) - before + player.getInventory().countItem(Items.EMERALD) == 5,
                "change must be returned exactly once");
        reset(player);
        trader.saltsLostItems$entity().discard();
    }

    private static int nearbyEmeralds(ServerPlayer player) {
        AABB area = player.getBoundingBox().inflate(8);
        return player.level().getEntitiesOfClass(ItemEntity.class, area).stream()
                .filter(item -> item.getItem().is(Items.EMERALD)).mapToInt(item -> item.getItem().getCount()).sum();
    }

    private static LostTraderSession spawn(ServerPlayer player) {
        var trader = WorldAccess.spawnTrader(player.level().getServer().overworld(), new BlockPos(4, 78, 4));
        check(trader != null && player.level().getEntity(trader.getId()) == trader, "expected a trader in a loaded chunk");
        return (LostTraderSession) trader;
    }

    private static MerchantMenu open(ServerPlayer player, LostTraderSession trader) {
        check(LostItemsTradeController.openPreferredScreen(trader, player), "customer rejected");
        check(player.containerMenu instanceof MerchantMenu && player.containerMenu.stillValid(player),
                "expected a valid merchant menu");
        return (MerchantMenu) player.containerMenu;
    }

    private static void fillInventory(ServerPlayer player) {
        for (int i = 0; i < 36; i++) {
            player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
    }

    private static void reset(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
        player.getInventory().clearContent();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
