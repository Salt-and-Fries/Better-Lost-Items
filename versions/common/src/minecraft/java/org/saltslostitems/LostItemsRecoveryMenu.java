package org.saltslostitems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-authoritative container menu for the death-loot recovery tab.
 *
 * <p>The left grid is a read-only preview of items that are still lost. The center area accepts
 * payment/fetch supplies. The right grid behaves like an output inventory for already purchased
 * retrieved loot, including normal pickup and shift-click behavior.</p>
 *
 * <p>The menu uses {@link ContainerData} for small synced counters and scroll rows. Actual
 * item-stack contents are mirrored into small visible containers from the larger persistent lists,
 * which keeps the UI finite while the underlying storage can be effectively unbounded.</p>
 */
public class LostItemsRecoveryMenu extends RecoveryMenuBase {
    public static final int GRID_COLUMNS = 4;
    public static final int GRID_ROWS = 3;
    public static final int GRID_SLOT_COUNT = GRID_COLUMNS * GRID_ROWS;
    public static final int IMAGE_WIDTH = 276;
    public static final int IMAGE_HEIGHT = 166;
    public static final int LEFT_GRID_X = 108;
    public static final int RIGHT_GRID_X = 190;
    public static final int GRID_Y = 16;
    public static final int PAYMENT_SLOT_X = 21;
    public static final int PAYMENT_SLOT_Y = 34;
    public static final int FETCH_SUPPLY_SLOT_Y = 102;
    public static final int PLAYER_INV_X = 108;
    public static final int PLAYER_INV_Y = 84;
    public static final int REDEEM_BUTTON_ID = 0;
    public static final int FETCH_BUTTON_ID = 1;

    public static final int MARKET_BUTTON_ID = 2;
    private static final int DATA_MARKET_COUNT = 0;
    private static final int DATA_LOST_COUNT = 1;
    private static final int DATA_PURCHASED_COUNT = 2;
    private static final int DATA_LEFT_SCROLL = 3;
    private static final int DATA_RIGHT_SCROLL = 4;
    private static final int DATA_TRACKED_CHUNK_COUNT = 5;
    private static final int DATA_FETCH_ACTIVE = 6;
    private static final int DATA_BURNED_COUNT = 7;
    private static final int DATA_FALLEN_COUNT = 8;
    private static final int DATA_PENDING_FETCH_COUNT = 9;
    private static final int DATA_RECOVERY_PRICE = 10;
    private static final int DATA_COUNT = 11;

    private static final int LEFT_SLOT_START = 0;
    private static final int LEFT_SLOT_END = LEFT_SLOT_START + GRID_SLOT_COUNT;
    private static final int PAYMENT_SLOT_INDEX = LEFT_SLOT_END;
    private static final int FETCH_FOOD_SLOT_INDEX = PAYMENT_SLOT_INDEX + 1;
    private static final int FETCH_FIRE_SLOT_INDEX = FETCH_FOOD_SLOT_INDEX + 1;
    private static final int FETCH_FALLEN_SLOT_INDEX = FETCH_FIRE_SLOT_INDEX + 1;
    private static final int FETCH_SLOT_START = FETCH_FOOD_SLOT_INDEX;
    private static final int FETCH_SLOT_END = FETCH_FALLEN_SLOT_INDEX + 1;
    private static final int CLAIM_SLOT_START = FETCH_SLOT_END;
    private static final int CLAIM_SLOT_END = CLAIM_SLOT_START + GRID_SLOT_COUNT;
    private static final int PLAYER_SLOT_START = CLAIM_SLOT_END;
    private static final int PLAYER_SLOT_END = PLAYER_SLOT_START + 27;
    private static final int HOTBAR_SLOT_START = PLAYER_SLOT_END;
    private static final int HOTBAR_SLOT_END = HOTBAR_SLOT_START + 9;

    private final int traderEntityId;
    private final RecoveryRules rules;
    private long revision = -1;

    private final SimpleContainer lostPreviewContainer = new SimpleContainer(GRID_SLOT_COUNT);
    private final SimpleContainer purchasedContainer = new SimpleContainer(GRID_SLOT_COUNT);
    private final SimpleContainer paymentContainer = new SimpleContainer(1);
    private final SimpleContainer fetchSupplyContainer = new SimpleContainer(3);
    private final ContainerData menuData = new SimpleContainerData(DATA_COUNT);
    private final ServerPlayer serverPlayer;

    public RecoveryRules rules() { return rules; }

    // Vanilla only transmits the low 16 bits of each data value on some loaders.
    private record SplitData(ContainerData values) implements ContainerData {
        @Override public int getCount() { return values.getCount() * 2; }
        @Override public int get(int index) {
            return (values.get(index / 2) >>> (16 * (index % 2))) & 0xffff;
        }
        @Override public void set(int index, int value) {
            int shift = 16 * (index % 2);
            int retained = values.get(index / 2) & ~(0xffff << shift);
            values.set(index / 2, retained | ((value & 0xffff) << shift));
        }
    }

    private List<LostItemEntry> purchasedEntries = List.of();

    /**
     * Client-side constructor used by the synced menu type.
     */
    public LostItemsRecoveryMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, null, 0, 0);
    }

    /**
     * Server-side constructor used when opening the recovery tab from a wandering trader.
     */
    public LostItemsRecoveryMenu(int containerId, Inventory playerInventory, ServerPlayer serverPlayer, int traderEntityId, int marketCount) {
        super(SaltsLostItems.recoveryMenu(), containerId);
        this.serverPlayer = serverPlayer;

        this.traderEntityId = traderEntityId;
        this.rules = serverPlayer == null ? LostItemsNetworking.consumeRules() : LostItemsConfig.rules();
        this.menuData.set(DATA_MARKET_COUNT, marketCount);
        if (!rules.dynamicRecoveryCost()) menuData.set(DATA_RECOVERY_PRICE, rules.deathLootPaymentAmount());

        this.addRecoverySlots();
        this.addPlayerInventorySlots(playerInventory, PLAYER_INV_X, PLAYER_INV_Y);
        this.addDataSlots(new SplitData(this.menuData));

        if (this.serverPlayer != null) {
            this.setTraderTradingPlayer(this.serverPlayer);
            this.refreshServerState();
        }
    }

    /**
     * @return entity ID of the trader this menu belongs to
     */
    public int getTraderEntityId() {
        return this.traderEntityId;
    }

    /**
     * @return number of public market offers available on the other tab
     */
    public int getMarketCount() {
        return this.menuData.get(DATA_MARKET_COUNT);
    }

    /**
     * @return total hidden-list size behind the left preview grid
     */
    public int getLostCount() {
        return this.menuData.get(DATA_LOST_COUNT);
    }

    /**
     * @return total hidden-list size behind the right retrieved grid
     */
    public int getPurchasedCount() {
        return this.menuData.get(DATA_PURCHASED_COUNT);
    }

    /**
     * @return visible recovery item count, excluding fetch-only hidden buckets
     */
    public int getRecoveryCount() {
        return this.getLostCount() + this.getPurchasedCount();
    }

    /**
     * @return count displayed on the recovery tab, including hidden/fetchable state
     */
    public int getRecoveryTabCount() {
        return this.getRecoveryCount() + this.getBurnedCount() + this.getFallenCount() + this.getTrackedChunkCount() + this.getPendingFetchCount();
    }

    /** Only the server has the entire lost-loot cache, including off-screen items. */
    public int getRecoveryPrice() {
        return menuData.get(DATA_RECOVERY_PRICE);
    }

    /**
     * Bind a dynamic Redeem click to the price the customer actually saw. A fetch can
     * finish and raise the server's quote while that click is in transit. IDs 3 through 101
     * fit even on versions using a signed byte for vanilla button packets.
     */
    public int redeemButtonId() {
        return rules.dynamicRecoveryCost() ? MARKET_BUTTON_ID + getRecoveryPrice() : REDEEM_BUTTON_ID;
    }

    /**
     * @return number of chunks that may contain unloaded death drops
     */
    public int getTrackedChunkCount() {
        return this.menuData.get(DATA_TRACKED_CHUNK_COUNT);
    }

    /**
     * @return whether a fetch scan or delayed return is active
     */
    public boolean isFetchActive() {
        return this.menuData.get(DATA_FETCH_ACTIVE) != 0;
    }

    /**
     * @return hidden burned-loot entry count
     */
    public int getBurnedCount() {
        return this.menuData.get(DATA_BURNED_COUNT);
    }

    /**
     * @return hidden void/fallen-loot entry count
     */
    public int getFallenCount() {
        return this.menuData.get(DATA_FALLEN_COUNT);
    }

    /**
     * @return delayed fetched-loot count waiting for the trader's return
     */
    public int getPendingFetchCount() {
        return this.menuData.get(DATA_PENDING_FETCH_COUNT);
    }

    /**
     * @return whether the fetch button should be enabled
     */
    public boolean canFetch() {
        return rules.isFetchEnabled()
                && !this.isFetchActive()
                && this.getPendingFetchCount() <= 0
                && this.hasJourneySupply()
                && (this.getTrackedChunkCount() > 0 || this.willFetchBurned() || this.willFetchFallen());
    }

    /**
     * @return current row offset for the left lost-loot grid
     */
    public int getLeftScrollRow() {
        return this.menuData.get(DATA_LEFT_SCROLL);
    }

    /**
     * @return current row offset for the right retrieved-loot grid
     */
    public int getRightScrollRow() {
        return this.menuData.get(DATA_RIGHT_SCROLL);
    }

    /**
     * @return maximum legal row offset for the left grid
     */
    public int getMaxLeftScrollRow() {
        return maxScrollRow(this.getLostCount());
    }

    /**
     * @return maximum legal row offset for the right grid
     */
    public int getMaxRightScrollRow() {
        return maxScrollRow(this.getPurchasedCount());
    }

    /**
     * @return whether the payment slot contains enough configured payment items
     */
    public boolean canRedeem() {
        ItemStack payment = this.paymentContainer.getItem(0);
        int price = getRecoveryPrice();
        return price > 0 && this.getLostCount() > 0 && rules.isDeathLootPaymentItem(payment) && payment.getCount() >= price;
    }

    /**
     * @return current stack in the payment slot
     */
    public ItemStack getPaymentInputStack() {
        return this.paymentContainer.getItem(0);
    }

    /**
     * @return current stack in the journey supply slot
     */
    public ItemStack getJourneyInputStack() {
        return this.fetchSupplyContainer.getItem(0);
    }

    /**
     * @return current stack in the burned-loot supply slot
     */
    public ItemStack getBurnedInputStack() {
        return this.fetchSupplyContainer.getItem(1);
    }

    /**
     * @return current stack in the void/fallen-loot supply slot
     */
    public ItemStack getFallenInputStack() {
        return this.fetchSupplyContainer.getItem(2);
    }

    /**
     * Updates grid scroll positions received from the client.
     */
    public void setScrollRows(int leftScrollRow, int rightScrollRow) {
        if (this.serverPlayer == null) {
            return;
        }

        this.menuData.set(DATA_LEFT_SCROLL, leftScrollRow);
        this.menuData.set(DATA_RIGHT_SCROLL, rightScrollRow);
        this.refreshServerState();
    }

    /**
     * Handles custom GUI buttons sent through vanilla inventory button packets.
     */
    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (!ownsSession(player)) {
            return false;
        }

        if (buttonId == MARKET_BUTTON_ID) {
            LostItemsTradeController.handleOpenMarket(serverPlayer, traderEntityId);
            return true;
        }

        LostItemsStorage storage = storage();
        if (revision != storage.revision(player.getUUID())) {
            refreshServerState();
            return false;
        }
        if (buttonId == redeemButtonId()) {
            if (!this.canRedeem()) {
                return false;
            }

            if (!storage.redeem(player.getUUID(), revision)) {
                refreshServerState();
                return false;
            }
            this.paymentContainer.removeItem(0, this.getRecoveryPrice());
            this.refreshServerState();
            return true;
        }

        if (buttonId == FETCH_BUTTON_ID) {
            if (!this.canFetch()) {
                return false;
            }

            boolean fetchBurned = this.willFetchBurned();
            boolean fetchFallen = this.willFetchFallen();
            List<ItemStack> supplies = new ArrayList<>(3);
            supplies.add(getJourneyInputStack().copyWithCount(rules.journeySupplyAmount()));
            if (fetchBurned) supplies.add(getBurnedInputStack().copyWithCount(rules.burnedFetchAmount()));
            if (fetchFallen) supplies.add(getFallenInputStack().copyWithCount(rules.voidFetchAmount()));
            boolean started = LostItemsTraderJourneyManager.startFetchJourney(serverPlayer, traderEntityId, fetchBurned, fetchFallen, supplies);
            if (!started) {
                this.refreshServerState();
                return false;
            }

            this.fetchSupplyContainer.removeItem(FETCH_FOOD_SLOT_INDEX - FETCH_SLOT_START, rules.journeySupplyAmount());
            if (fetchBurned) {
                this.fetchSupplyContainer.removeItem(FETCH_FIRE_SLOT_INDEX - FETCH_SLOT_START, rules.burnedFetchAmount());
            }
            if (fetchFallen) {
                this.fetchSupplyContainer.removeItem(FETCH_FALLEN_SLOT_INDEX - FETCH_SLOT_START, rules.voidFetchAmount());
            }

            this.refreshServerState();
            return true;
        }

        return false;
    }

    /**
     * Implements shift-click transfers for payment, fetch supplies, player inventory, and output.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= slots.size() || (serverPlayer != null && !ownsSession(player))) return ItemStack.EMPTY;
        Slot slot = this.slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack slotStack = slot.getItem();
        ItemStack original = slotStack.copy();

        if (slotIndex >= LEFT_SLOT_START && slotIndex < LEFT_SLOT_END) {
            return ItemStack.EMPTY;
        }

        if (slotIndex == PAYMENT_SLOT_INDEX || (slotIndex >= FETCH_SLOT_START && slotIndex < FETCH_SLOT_END)) {
            if (!this.moveItemStackTo(slotStack, PLAYER_SLOT_START, HOTBAR_SLOT_END, true)) {
                return ItemStack.EMPTY;
            }
            this.finishQuickMove(slot, slotStack, original, player);
            return original;
        }

        if (slotIndex >= CLAIM_SLOT_START && slotIndex < CLAIM_SLOT_END) {
            if (!this.quickMovePurchasedStackToInventory(slotIndex - CLAIM_SLOT_START)) {
                return ItemStack.EMPTY;
            }
            return original;
        }

        if (slotIndex >= PLAYER_SLOT_START && slotIndex < HOTBAR_SLOT_END) {
            if (rules.isDeathLootPaymentItem(slotStack) && this.moveItemStackTo(slotStack, PAYMENT_SLOT_INDEX, PAYMENT_SLOT_INDEX + 1, false)) {
                this.finishQuickMove(slot, slotStack, original, player);
                return original;
            }

            if (rules.isJourneySupply(slotStack) && this.moveItemStackTo(slotStack, FETCH_FOOD_SLOT_INDEX, FETCH_FOOD_SLOT_INDEX + 1, false)) {
                this.finishQuickMove(slot, slotStack, original, player);
                return original;
            }

            if (rules.isBurnedFetchSupply(slotStack) && this.moveItemStackTo(slotStack, FETCH_FIRE_SLOT_INDEX, FETCH_FIRE_SLOT_INDEX + 1, false)) {
                this.finishQuickMove(slot, slotStack, original, player);
                return original;
            }

            if (rules.isVoidFetchSupply(slotStack) && this.moveItemStackTo(slotStack, FETCH_FALLEN_SLOT_INDEX, FETCH_FALLEN_SLOT_INDEX + 1, false)) {
                this.finishQuickMove(slot, slotStack, original, player);
                return original;
            }

            if (slotIndex < PLAYER_SLOT_END) {
                if (!this.moveItemStackTo(slotStack, HOTBAR_SLOT_START, HOTBAR_SLOT_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(slotStack, PLAYER_SLOT_START, PLAYER_SLOT_END, false)) {
                return ItemStack.EMPTY;
            }

            this.finishQuickMove(slot, slotStack, original, player);
            return original;
        }

        return ItemStack.EMPTY;
    }

    /**
     * Returns payment/fetch input stacks when the menu closes and releases the trader focus.
     */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player.level().isClientSide()) {
            return;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            this.clearTraderTradingPlayer(serverPlayer);
        }

        this.clearContainer(player, paymentContainer);
        this.clearContainer(player, fetchSupplyContainer);
    }

    private boolean ownsSession(Player player) {
        return serverPlayer != null && serverPlayer == player && player.containerMenu == this && stillValid(player);
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) return true;
        return player == serverPlayer && rules.isRecoveryEnabled() && rules == LostItemsConfig.rules()
                && player.level().getEntity(traderEntityId) instanceof LostTraderSession trader
                && LostItemsTradeController.isCustomer(serverPlayer, trader);
    }

    /**
     * Adds all custom slots before the normal player inventory slots.
     */
    private void addRecoverySlots() {
        for (int slot = 0; slot < GRID_SLOT_COUNT; slot++) {
            int x = LEFT_GRID_X + (slot % GRID_COLUMNS) * 18;
            int y = GRID_Y + (slot / GRID_COLUMNS) * 18;
            this.addSlot(new PreviewSlot(this.lostPreviewContainer, slot, x, y));
        }

        this.addSlot(new PaymentSlot(this.paymentContainer, 0, PAYMENT_SLOT_X, PAYMENT_SLOT_Y));
        this.addSlot(new JourneySupplySlot(this.fetchSupplyContainer, 0, rules.journeySlotX(), FETCH_SUPPLY_SLOT_Y));
        this.addSlot(new BurnedFetchSlot(this.fetchSupplyContainer, 1, rules.burnedSlotX(), FETCH_SUPPLY_SLOT_Y));
        this.addSlot(new VoidFetchSlot(this.fetchSupplyContainer, 2, rules.voidSlotX(), FETCH_SUPPLY_SLOT_Y));

        for (int slot = 0; slot < GRID_SLOT_COUNT; slot++) {
            int x = RIGHT_GRID_X + (slot % GRID_COLUMNS) * 18;
            int y = GRID_Y + (slot / GRID_COLUMNS) * 18;
            this.addSlot(new PurchasedSlot(this.purchasedContainer, slot, x, y));
        }
    }

    /**
     * Adds the standard 3-row inventory plus hotbar layout used by vanilla menus in 1.21.1.
     */
    private void addPlayerInventorySlots(Inventory inventory, int x, int y) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new RecoverySlot(inventory, column + row * 9 + 9, x + column * 18, y + row * 18, RecoverySlot.Group.INVENTORY));
            }
        }

        for (int column = 0; column < 9; column++) {
            this.addSlot(new RecoverySlot(inventory, column, x + column * 18, y + 58, RecoverySlot.Group.HOTBAR));
        }
    }

    /**
     * Shared cleanup after moving a stack through {@link #quickMoveStack(Player, int)}.
     */
    private void finishQuickMove(Slot slot, ItemStack slotStack, ItemStack original, Player player) {
        if (slotStack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }

        if (slotStack.getCount() != original.getCount()) {
            slot.onTake(player, slotStack);
        }
    }

    private LostItemsStorage storage() {
        return LostItemsStorageManager.get(serverPlayer.level().getServer());
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != purchasedContainer && slot.container != lostPreviewContainer
                && super.canTakeItemForPickAll(stack, slot);
    }

    // The two grids are copies. Never let vanilla mutate them in-place (including bundle actions).
    @Override
    protected boolean handleMirror(int slot, int button, Action action, Player player) {
        if (slot >= LEFT_SLOT_START && slot < LEFT_SLOT_END) return true;
        if (slot < CLAIM_SLOT_START || slot >= CLAIM_SLOT_END) return false;
        int index = slot - CLAIM_SLOT_START;
        if (!ownsSession(player) || index >= purchasedEntries.size()) return true;
        ItemStack stack = purchasedEntries.get(index).stack();
        if (action == Action.QUICK_MOVE) {
            quickMovePurchasedStackToInventory(index);
        } else if (action == Action.SWAP && ((button >= 0 && button < 9) || button == 40)) {
            if (player.getInventory().getItem(button).isEmpty() && claim(index, stack.getCount())) {
                player.getInventory().setItem(button, stack.copy());
                refreshServerState();
            }
        } else if (action == Action.PICKUP && (button == 0 || button == 1)) {
            ItemStack cursor = getCarried();
            if (!cursor.isEmpty() && !GameVersion.sameStack(stack, cursor)) return true;
            int count = cursor.isEmpty() && button == 1 ? (stack.getCount() + 1) / 2 : stack.getCount();
            count = Math.min(count, stack.getMaxStackSize() - cursor.getCount());
            if (claim(index, count)) {
                setCarried(stack.copyWithCount(cursor.getCount() + count));
                refreshServerState();
            }
        }
        return true;
    }

    private boolean claim(int index, int count) {
        if (count <= 0 || !ownsSession(serverPlayer) || index >= purchasedEntries.size()) return false;
        LostItemsStorage data = storage();
        if (data.revision(serverPlayer.getUUID()) != revision
                || !data.claimPurchased(serverPlayer.getUUID(), purchasedEntries.get(index), count)) {
            refreshServerState();
            return false;
        }
        return true;
    }

    /** Stage a partial transfer to real inventory slots and apply it only after a durable debit. */
    private boolean quickMovePurchasedStackToInventory(int index) {
        if (serverPlayer == null || index >= purchasedEntries.size()) return false;
        ItemStack source = purchasedEntries.get(index).stack();
        int remaining = source.getCount();
        List<Placement> moves = new ArrayList<>();
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int i = HOTBAR_SLOT_END - 1; i >= PLAYER_SLOT_START && remaining > 0; i--) {
                Slot target = slots.get(i);
                ItemStack current = target.getItem();
                if (current.isEmpty() != (pass == 1) || !target.mayPlace(source)) continue;
                if (!current.isEmpty() && !GameVersion.sameStack(current, source)) continue;
                int moved = Math.min(remaining, target.getMaxStackSize(source) - current.getCount());
                if (moved <= 0) continue;
                moves.add(new Placement(target, source.copyWithCount(current.getCount() + moved)));
                remaining -= moved;
            }
        }
        if (!claim(index, source.getCount() - remaining)) return false;
        for (Placement move : moves) move.slot().setByPlayer(move.stack());
        refreshServerState();
        return true;
    }

    private record Placement(Slot slot, ItemStack stack) {}

    /**
     * Pulls fresh storage state into the visible containers and synced data slots.
     */
    private void refreshServerState() {
        if (this.serverPlayer == null) {
            return;
        }

        LostItemsStorage storage = storage();
        var id = serverPlayer.getUUID();
        var counts = storage.counts(id);
        // Scrolling only changes the visible page. Reprice the full cache once per revision.
        long current = storage.revision(id);
        if (current != revision && rules.dynamicRecoveryCost()) {
            menuData.set(DATA_RECOVERY_PRICE, storage.recoveryCost(id, rules));
        }
        revision = current;
        int left = Math.max(0, Math.min(getLeftScrollRow(), maxScrollRow(counts.lost())));
        int right = Math.max(0, Math.min(getRightScrollRow(), maxScrollRow(counts.purchased())));
        menuData.set(DATA_LEFT_SCROLL, left);
        menuData.set(DATA_RIGHT_SCROLL, right);
        menuData.set(DATA_LOST_COUNT, counts.lost());
        menuData.set(DATA_PURCHASED_COUNT, counts.purchased());
        this.menuData.set(DATA_MARKET_COUNT, this.resolveMarketCount());
        this.menuData.set(DATA_TRACKED_CHUNK_COUNT, rules.isFetchEnabled() ? counts.tracked() : 0);
        this.menuData.set(DATA_FETCH_ACTIVE, rules.isFetchEnabled() && LostItemsTraderJourneyManager.isFetchJourneyActive(this.serverPlayer.level().getServer(), this.serverPlayer.getUUID()) ? 1 : 0);
        this.menuData.set(DATA_BURNED_COUNT, rules.isBurnedFetchEnabled() ? counts.burned() : 0);
        this.menuData.set(DATA_FALLEN_COUNT, rules.isVoidFetchEnabled() ? counts.fallen() : 0);
        this.menuData.set(DATA_PENDING_FETCH_COUNT, rules.isFetchEnabled() ? counts.pending() : 0);

        purchasedEntries = storage.getPlayerPurchasedItems(id, right * GRID_COLUMNS, GRID_SLOT_COUNT);
        populateVisibleContainer(lostPreviewContainer, storage.getPlayerLostItems(id, left * GRID_COLUMNS, GRID_SLOT_COUNT));
        populateVisibleContainer(purchasedContainer, purchasedEntries);
        this.broadcastChanges();
    }

    /**
     * Recomputes public market count from the backing trader entity.
     */
    private int resolveMarketCount() {
        Entity entity = this.serverPlayer.level().getEntity(this.getTraderEntityId());
        if (entity instanceof LostTraderSession trader && trader.saltsLostItems$entity().isAlive()) {
            return LostItemsTradeController.getMarketCount(trader, this.serverPlayer.level().getServer());
        }

        return 0;
    }

    /**
     * External refresh hook used by background fetch jobs.
     */
    public void refreshFromServer() {
        this.refreshServerState();
    }

    /**
     * Marks the trader as interacting with this player while the custom tab is open.
     */
    private void setTraderTradingPlayer(ServerPlayer player) {
        Entity entity = player.level().getEntity(this.getTraderEntityId());
        if (entity instanceof LostTraderSession trader) {
            trader.setTradingPlayer(player);
        }
    }

    private void clearTraderTradingPlayer(ServerPlayer player) {
        if (player.level().getEntity(traderEntityId) instanceof LostTraderSession trader && trader.getTradingPlayer() == player) {
            trader.setTradingPlayer(null);
        }
    }

    private void populateVisibleContainer(SimpleContainer container, List<LostItemEntry> page) {
        for (int i = 0; i < GRID_SLOT_COUNT; i++) {
            container.setItem(i, i < page.size() ? page.get(i).stack().copy() : ItemStack.EMPTY);
        }
    }

    /**
     * @return maximum scroll row for an entry count and fixed 4x3 grid
     */
    private static int maxScrollRow(int entryCount) {
        return Math.max(0, Mth.ceil(entryCount / (float) GRID_COLUMNS) - GRID_ROWS);
    }

    /**
     * @return whether the journey slot has enough configured supplies
     */
    private boolean hasJourneySupply() {
        ItemStack food = this.fetchSupplyContainer.getItem(0);
        return rules.isJourneySupply(food) && food.getCount() >= rules.journeySupplyAmount();
    }

    /**
     * @return whether the current fetch should include hidden burned loot
     */
    private boolean willFetchBurned() {
        ItemStack burnedSupply = this.fetchSupplyContainer.getItem(1);
        return this.getBurnedCount() > 0
                && rules.isBurnedFetchSupply(burnedSupply)
                && burnedSupply.getCount() >= rules.burnedFetchAmount();
    }

    /**
     * @return whether the current fetch should include hidden void/fallen loot
     */
    private boolean willFetchFallen() {
        ItemStack pearls = this.fetchSupplyContainer.getItem(2);
        return this.getFallenCount() > 0
                && rules.isVoidFetchSupply(pearls)
                && pearls.getCount() >= rules.voidFetchAmount();
    }

    /**
     * Read-only slot used for the left lost-loot preview grid.
     */
    private static class PreviewSlot extends RecoverySlot {
        private PreviewSlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y, Group.CONTAINER);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    /**
     * Output slot backed by persistent retrieved-loot storage instead of a normal inventory.
     */
    private class PurchasedSlot extends RecoverySlot {
        private PurchasedSlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y, Group.RESULT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return this.hasItem();
        }

        @Override
        public boolean allowModification(Player player) { return false; }

        @Override
        public ItemStack remove(int amount) { return ItemStack.EMPTY; }
    }

    /**
     * Input slot for the configured death-loot payment item.
     */
    private class PaymentSlot extends RecoverySlot {
        private PaymentSlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y, Group.INPUT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return rules.isDeathLootPaymentItem(stack);
        }
    }

    /**
     * Input slot for the fetch journey supply.
     */
    private class JourneySupplySlot extends RecoverySlot {
        private JourneySupplySlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y, Group.INPUT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return rules.isJourneySupply(stack);
        }

        @Override
        public boolean isActive() {
            return rules.isFetchEnabled();
        }
    }

    /**
     * Input slot for optional burned-loot fetch supplies.
     */
    private class BurnedFetchSlot extends RecoverySlot {
        private BurnedFetchSlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y, Group.INPUT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return rules.isBurnedFetchSupply(stack);
        }

        @Override
        public boolean isActive() {
            return rules.isBurnedFetchEnabled();
        }
    }

    /**
     * Input slot for optional void/fallen-loot fetch supplies.
     */
    private class VoidFetchSlot extends RecoverySlot {
        private VoidFetchSlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y, Group.INPUT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return rules.isVoidFetchSupply(stack);
        }

        @Override
        public boolean isActive() {
            return rules.isVoidFetchEnabled();
        }
    }
}
