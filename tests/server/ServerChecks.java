package org.saltslostitems;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Server-thread integration checks against the real loader, mixins, item codecs and vanilla menus. */
public final class ServerChecks {
    private static int ticks;

    static void verifyLaunch() {
        if (!Files.isRegularFile(Path.of("sli-test-fixture"))
                || !Path.of("").toAbsolutePath().normalize().equals(Path.of(System.getProperty("sli.tests", "-")))) {
            throw new IllegalStateException("Refusing to run checks outside the temporary test directory");
        }
    }

    public static void tick(MinecraftServer server) {
        if (ticks++ == 0) {
            verifyLaunch();
            server.overworld().setChunkForced(0, 0, true);
        }
        if (ticks != 45) return;
        try {
            LostItemsNetworking.registerServer((player, packet) -> {});
            TraitChecks.run(server);
            EconomyChecks.run(server);
            MarketChecks.run(server, TestInput.player(server, "Buyer1"), TestInput.player(server, "Buyer2"));
            ModeChecks.run(server, TestInput.player(server, "Modes"));
            dynamicRecovery(server, TestInput.player(server, "Variable"));
            fixedRecovery(server, TestInput.player(server, "Recovery"));
            largeTraderIds(server, TestInput.player(server, "TabSwitch"));
            entities(server, TestInput.player(server, "Drops"));
            FetchChecks.run(server, TestInput.player(server, "Journey1"), TestInput.player(server, "Journey2"));
            StorageChecks.run(server);
            commandPermissions(server);
            settings();
            Files.createFile(Path.of("checks-passed"));
            SaltsLostItems.LOGGER.info("SLI SERVER CHECKS PASSED");
        } catch (Throwable failure) {
            SaltsLostItems.LOGGER.error("SLI SERVER CHECKS FAILED", failure);
        } finally {
            server.overworld().setChunkForced(0, 0, false);
            server.halt(false);
        }
    }

    private static void commandPermissions(MinecraftServer server) {
        var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>();
        DeathLootCacheCommand.register(dispatcher);
        var root = dispatcher.getRoot().getChild("deathlootcache");
        for (int level = 0; level <= 4; level++) {
            check(root.canUse(TestInput.commandSource(server, level)) == (level >= 3),
                    "unexpected cache command access at permission level " + level);
        }
    }

    private static void dynamicRecovery(MinecraftServer server, ServerPlayer player) {
        var rules = LostItemsConfig.rules();
        check(rules.dynamicRecoveryCost() && rules.minimumRecoveryCost() == 5 && rules.maximumRecoveryCost() == 64
                && rules.recoveryCostMultiplier() == 1 && rules.includeContainerContents()
                && rules.accountForDurability() && rules.accountForEnchantments(), "dynamic defaults");
        var legacy = LostItemsConfig.decode("{\"death_loot_payment_amount\":13}");
        check(legacy.dynamicRecoveryCost() && legacy.deathLootPaymentAmount() == 13, "keep old fixed price available");
        UUID id = player.getUUID();
        var data = LostItemsStorageManager.get(server);
        var trader = WorldAccess.spawnTrader(server.overworld(), new BlockPos(4, 78, 4));
        check(trader != null, "dynamic recovery trader");
        for (int i = 0; i < LostItemsRecoveryMenu.GRID_SLOT_COUNT; i++) {
            check(data.addPlayerLostItem(id, new ItemStack(Items.COBBLESTONE)), "seed left page");
        }
        var menu = new LostItemsRecoveryMenu(1, player.getInventory(), player, trader.getId(), 0);
        player.containerMenu = menu;
        int initial = menu.getRecoveryPrice();
        int oldButton = menu.redeemButtonId();
        check(initial >= 5 && initial <= 8, "inexpensive recovery");
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 64));
        check(data.addPlayerLostItem(id, new ItemStack(Items.DIAMOND, 64)), "seed off-screen stack");
        check(!menu.clickMenuButton(player, oldButton) && menu.getPaymentInputStack().getCount() == 64, "stale price");
        int quote = menu.getRecoveryPrice();
        check(quote > initial && quote < 64, "off-screen stack included in quote");
        check(!menu.clickMenuButton(player, oldButton) && menu.getPaymentInputStack().getCount() == 64,
                "in-flight click at prior price");
        menu.setScrollRows(1, 0);
        check(menu.getRecoveryPrice() == quote, "price changed on scroll");
        LostItemsNetworking.receiveRules(new RecoveryRulesPayload(LostItemsConfig.encode()));
        var remote = new LostItemsRecoveryMenu(1, player.getInventory());
        remote.setData(20, quote); // First 16 bits of the synced price.
        check(remote.getRecoveryPrice() == quote && remote.redeemButtonId() == menu.redeemButtonId(), "remote quote");
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, quote - 1));
        check(!menu.clickMenuButton(player, remote.redeemButtonId()) && data.counts(id).purchased() == 0,
                "dynamic underpayment");
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, quote + 1));
        check(menu.clickMenuButton(player, remote.redeemButtonId()) && menu.getPaymentInputStack().getCount() == 1
                && data.counts(id).purchased() == LostItemsRecoveryMenu.GRID_SLOT_COUNT + 1, "dynamic exact debit");
        check(data.addPlayerLostItem(id, new ItemStack(Items.DIRT)), "seed new death");
        menu.refreshFromServer();
        check(menu.getRecoveryPrice() == 5, "previously purchased loot charged again");
        player.closeContainer();
        trader.discard();
    }

    private static void fixedRecovery(MinecraftServer server, ServerPlayer player) {
        var original = LostItemsConfig.copy();
        try {
            var settings = original.copy();
            settings.dynamicRecoveryCost = false;
            check(LostItemsConfig.apply(settings), "enable fixed price");
            recovery(server, player);
        } finally {
            check(LostItemsConfig.apply(original), "restore dynamic pricing");
        }
    }

    private static void recovery(MinecraftServer server, ServerPlayer player) {
        var inventory = player.getInventory();
        UUID id = player.getUUID();
        var data = LostItemsStorageManager.get(server);
        var trader = WorldAccess.spawnTrader(server.overworld(), new BlockPos(4, 78, 4));
        check(trader != null, "recovery trader");
        data.addPlayerLostItem(id, new ItemStack(Items.DIAMOND, 4));
        var menu = new LostItemsRecoveryMenu(1, inventory, player, trader.getId(), 0);
        player.containerMenu = menu;
        check(menu.stillValid(player) && menu.getRecoveryPrice() == 10 && menu.redeemButtonId() == 0,
                "valid fixed-price recovery session");
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 9));
        check(!menu.clickMenuButton(player, 0), "underpayment");
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 11));
        check(menu.clickMenuButton(player, 0) && menu.getPaymentInputStack().getCount() == 1, "exact debit");
        for (String action : new String[]{"THROW", "CLONE", "PICKUP_ALL", "QUICK_CRAFT"}) {
            TestInput.click(menu, 16, 0, action, player);
            check(menu.getCarried().isEmpty() && menu.getSlot(16).getItem().getCount() == 4
                    && data.counts(id).purchased() == 1, "blocked result action " + action);
        }
        TestInput.click(menu, 16, 0, "SWAP", player);
        menu.refreshFromServer();
        check(inventory.countItem(Items.DIAMOND) == 4 && !menu.getSlot(16).hasItem()
                && data.counts(id).purchased() == 0, "hotbar transfer debits once");
        data.addPlayerLostItem(id, new ItemStack(Items.APPLE, 5));
        menu.refreshFromServer();
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 10));
        data.clearPlayerRecoveryCache(id);
        check(!menu.clickMenuButton(player, 0) && menu.getPaymentInputStack().getCount() == 10, "stale redeem");
        data.addPlayerLostItem(id, new ItemStack(Items.APPLE, 5));
        menu.refreshFromServer();
        check(menu.clickMenuButton(player, 0), "redeem for split");
        TestInput.click(menu, 16, 1, "PICKUP", player);
        check(menu.getCarried().getCount() == 3 && menu.getSlot(16).getItem().getCount() == 2, "split stack");
        menu.setCarried(ItemStack.EMPTY);
        data.clearPlayerRecoveryCache(id);
        check(menu.quickMoveStack(player, 16).isEmpty() && inventory.countItem(Items.APPLE) == 0, "stale claim");
        data.addPlayerLostItem(id, ContainerChecks.bundle());
        menu.refreshFromServer();
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 10));
        check(menu.clickMenuButton(player, 0), "redeem bundle");
        TestInput.click(menu, 16, 1, "PICKUP", player);
        check(menu.getCarried().is(Items.BUNDLE) && data.counts(id).purchased() == 0, "take whole bundle");
        data.addPlayerLostItem(id, menu.getCarried());
        menu.refreshFromServer();
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 10));
        check(menu.clickMenuButton(player, 0), "redeem again");
        menu.setCarried(new ItemStack(Items.REDSTONE, 4));
        TestInput.click(menu, 16, 0, "PICKUP", player);
        TestInput.click(menu, 16, 1, "PICKUP", player);
        check(menu.getCarried().getCount() == 4 && menu.getSlot(16).hasItem(), "immutable displayed bundle");
        menu.setCarried(ItemStack.EMPTY);
        TestInput.click(menu, 16, 0, "QUICK_MOVE", player);
        check(inventory.countItem(Items.BUNDLE) == 1 && data.counts(id).purchased() == 0, "normal shift click");
        data.addPlayerLostItem(id, new ItemStack(Items.GOLD_INGOT, 3));
        menu.refreshFromServer();
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 10));
        check(menu.clickMenuButton(player, 0), "offhand payment");
        TestInput.click(menu, 16, 0, "SWAP", player);
        check(inventory.getItem(0).is(Items.DIAMOND) && data.counts(id).purchased() == 1, "occupied swap refused");
        TestInput.click(menu, 16, 40, "SWAP", player);
        check(inventory.getItem(40).getCount() == 3 && data.counts(id).purchased() == 0, "offhand delivery");

        LostItemsNetworking.receiveRules(new RecoveryRulesPayload(
                "{\"dynamic_recovery_cost\":false,\"death_loot_payment_amount\":5,\"fetch_enabled\":false}"));
        var remote = new LostItemsRecoveryMenu(42, inventory);
        check(remote.getRecoveryPrice() == 5 && !remote.rules().isFetchEnabled() && menu.getRecoveryPrice() == 10
                && LostItemsNetworking.consumeRules() == LostItemsConfig.rules(), "server rules scoped to one menu");
        menu.getSlot(12).set(new ItemStack(Items.EMERALD, 12));
        menu.getSlot(13).set(new ItemStack(Items.COOKED_BEEF, 8));
        menu.getSlot(14).set(menu.rules().burnedGhostStack());
        menu.getSlot(15).set(new ItemStack(Items.ENDER_PEARL, 2));
        LostItemsConfig.load();
        check(!menu.stillValid(player) && !menu.clickMenuButton(player, 0), "changed settings invalidate session");
        player.closeContainer();
        check(inventory.countItem(Items.EMERALD) == 12 && inventory.countItem(Items.COOKED_BEEF) == 8
                && inventory.countItem(Items.POTION) == 1 && inventory.countItem(Items.ENDER_PEARL) == 2,
                "all real inputs returned on close");
        trader.discard();
    }

    private static void largeTraderIds(MinecraftServer server, ServerPlayer player) {
        for (int id : new int[]{32767, 32768, 65536, 65537}) {
            var trader = TestInput.trader(server, id);
            var menu = new LostItemsRecoveryMenu(7, player.getInventory(), player, id, 0);
            player.containerMenu = menu;
            check(menu.clickMenuButton(player, LostItemsRecoveryMenu.MARKET_BUTTON_ID)
                    && player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu market
                    && LostItemsTradeController.getTrader(market) == trader && market.stillValid(player),
                    "market button with trader ID " + id);
            player.closeContainer();
            trader.discard();
        }
    }

    private static void entities(MinecraftServer server, ServerPlayer player) {
        var level = server.overworld();
        var data = LostItemsStorageManager.get(server);
        var id = player.getUUID();
        var item = new ItemEntity(level, 4, 78, 4, new ItemStack(Items.PAPER));
        ((TrackedItemEntity) item).saltsLostItems$setOwnerId(id);
        level.addFreshEntity(item);
        item.tick();
        check(data.counts(id).tracked() == 1, "death marker");
        item.setNoPickUpDelay();
        item.playerTouch(player);
        check(item.isRemoved() && data.counts(id).tracked() == 0, "remove final marker");
        var villager = TestInput.villager(server);
        villager.setPos(12, 78, 12);
        villager.setCanPickUpLoot(true);
        check(level.addFreshEntity(villager), "add villager");
        var owned = new ItemEntity(level, 12, 78, 12, new ItemStack(Items.BREAD));
        var plain = new ItemEntity(level, 12, 78, 12, new ItemStack(Items.BREAD));
        ((TrackedItemEntity) owned).saltsLostItems$setOwnerId(id);
        owned.setNoPickUpDelay();
        plain.setNoPickUpDelay();
        level.addFreshEntity(owned);
        level.addFreshEntity(plain);
        villager.aiStep();
        check(!owned.isRemoved() && plain.isRemoved() && villager.getInventory().countItem(Items.BREAD) == 1,
                "villager picks up ordinary bread only");
        owned.discard();
        villager.discard();
        int stock = data.getUnclaimedItems().size();
        var fake = new ItemEntity(level, 5, 78, 5, new ItemStack(Items.RABBIT_FOOT));
        fake.makeFakeItem();
        level.addFreshEntity(fake);
        fake.tick();
        check(fake.isRemoved() && data.getUnclaimedItems().size() == stock, "cosmetic item");
        var falling = new ItemEntity(level, 7, -155, 7, new ItemStack(Items.LAPIS_LAZULI));
        falling.makeFakeItem(); // Set age one tick before expiry on the target loader.
        var tracked = (TrackedItemEntity) falling;
        tracked.saltsLostItems$setOwnerId(id);
        tracked.saltsLostItems$restoreTracking(tracked.saltsLostItems$getOwnerSince(), false);
        level.addFreshEntity(falling);
        falling.tick();
        check(data.counts(id).lost() == 0 && data.counts(id).fallen() == 1, "void wins over expiry");
        ContainerChecks.run(server, player);
        int lost = data.counts(id).lost();
        var expired = new ItemEntity(level, 6, 78, 6, new ItemStack(Items.LAPIS_LAZULI));
        expired.makeFakeItem();
        ((TrackedItemEntity) expired).saltsLostItems$setOwnerId(id);
        ((TrackedItemEntity) expired).saltsLostItems$restoreTracking(level.getGameTime(), false);
        level.addFreshEntity(expired);
        expired.tick();
        check(expired.isRemoved() && data.counts(id).lost() == lost + 1 && data.wasCaptured(expired.getUUID()),
                "ordinary owned expiry");
    }

    private static void settings() throws Exception {
        var settings = LostItemsConfig.copy();
        settings.minimumRecoveryCost = 12;
        settings.maximumRecoveryCost = 9;
        check(!LostItemsConfig.apply(settings), "reversed price range");
        settings = LostItemsConfig.copy();
        settings.recoveryCostMultiplier = Double.NaN;
        check(!LostItemsConfig.apply(settings), "non-finite cost multiplier");
        settings.recoveryCostMultiplier = 0;
        check(!LostItemsConfig.apply(settings), "non-positive cost multiplier");
        settings = LostItemsConfig.copy();
        settings.deathLootPaymentItem = "minecraft:ender_pearl";
        check(!LostItemsConfig.apply(settings) && new RecoveryRules(settings).maximumRecoveryCost() == 16,
                "dynamic maximum exceeds payment stack");
        settings.minimumRecoveryCost = 2;
        settings.maximumRecoveryCost = 15;
        settings.recoveryCostMultiplier = 1.5;
        settings.includeContainerContents = false;
        settings.accountForDurability = false;
        settings.accountForEnchantments = false;
        var original = LostItemsConfig.copy();
        check(LostItemsConfig.apply(settings), "save alternate payment");
        LostItemsConfig.load();
        var rules = LostItemsConfig.rules();
        check(rules.minimumRecoveryCost() == 2 && rules.maximumRecoveryCost() == 15
                && rules.recoveryCostMultiplier() == 1.5 && !rules.includeContainerContents()
                && !rules.accountForDurability() && !rules.accountForEnchantments(), "pricing settings persisted");
        check(LostItemsConfig.apply(original), "restore default prices");
        settings = LostItemsConfig.copy();
        settings.dynamicRecoveryCost = false;
        settings.deathLootPaymentAmount = 65;
        check(!LostItemsConfig.apply(settings), "impossible price");
        settings = LostItemsConfig.copy();
        settings.deathLootPaymentItem = "minecraft:air";
        check(!LostItemsConfig.apply(settings), "unusable payment");
        settings = LostItemsConfig.copy();
        settings.burnedFetchAmount = 2;
        check(!LostItemsConfig.apply(settings), "unstackable supply");
        settings = LostItemsConfig.copy();
        settings.burnedFetchPotion = "minecraft:missing";
        check(!LostItemsConfig.apply(settings), "unknown potion");
        Path cfg = SaltsLostItems.configDirectory().resolve("salts_lost_items.json");
        check(cfg.toAbsolutePath().normalize().startsWith(Path.of(System.getProperty("sli.tests"))),
                "test config must stay under the disposable server directory");
        Files.writeString(cfg, "{\"fetch_enabled\":false,");
        LostItemsConfig.load();
        check(Files.readString(cfg).equals("{\"fetch_enabled\":false,"), "preserve damaged settings");
        Files.move(cfg, cfg.resolveSibling("damaged-test-config.json"));
        Files.createDirectory(cfg);
        settings = LostItemsConfig.copy();
        settings.fetchEnabled = false;
        check(!LostItemsConfig.apply(settings) && LostItemsConfig.isFetchEnabled(), "failed save keeps live settings");
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
