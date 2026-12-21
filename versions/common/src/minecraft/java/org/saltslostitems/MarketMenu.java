package org.saltslostitems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.saltslostitems.mixin.MerchantMenuAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server-only merchant menu for the public market. Vanilla gives the result to a player
 * before notifying the merchant. This menu prepares both sides, commits the stock debit
 * and only then moves items. Vanilla still owns the inputs, including change on close.
 */
abstract class MarketMenu extends MerchantMenu {
    private static final int PLAYER_SLOTS_START = 3;
    private static final int PLAYER_SLOTS_END = PLAYER_SLOTS_START + 36;

    private final MarketMerchant market;
    private final MerchantContainer inputs;
    private int selectedIndex;

    MarketMenu(int id, Inventory inventory, MarketMerchant market) {
        super(id, inventory, market);
        this.market = market;
        this.inputs = ((MerchantMenuAccessor) this).saltsLostItems$getTradeContainer();
    }

    LostTraderSession trader() {
        return market.trader;
    }

    int availableOffers() {
        return (int) market.getOffers().stream().filter(offer -> !offer.isOutOfStock()).count();
    }

    void sendOffers() {
        ServerPlayer player = market.customer;
        player.sendMerchantOffers(containerId, market.getOffers(), 1, market.getVillagerXp(), market.showProgressBar(), false);
        LostItemsTradeController.sendCurrentTabState(player, trader());
    }

    @Override
    public boolean stillValid(Player player) {
        return market.stillValid(player);
    }

    @Override
    public void setSelectionHint(int index) {
        selectedIndex = index;
        super.setSelectionHint(index);
    }

    /** Only public offers use exact autofill. Regular wandering-trader purchases are vanilla. */
    @Override
    public void tryMoveItems(int index) {
        if (index < 0 || index >= market.getOffers().size() || !stillValid(market.customer)) {
            return;
        }
        MerchantOffer offer = market.getOffers().get(index);
        if (!offer.isOutOfStock()) {
            setSelectionHint(index);
            autofill(offer);
        }
        // Vanilla predicts full payment stacks on the client. A failed or repeated
        // autofill can leave every server slot unchanged, so a delta would be empty.
        sendAllDataToRemote();
    }

    private void autofill(MerchantOffer offer) {
        for (int payment = 0; payment < RESULT_SLOT; payment++) {
            ItemStack previous = inputs.getItem(payment);
            if (!previous.isEmpty()) {
                moveItemStackTo(previous, PLAYER_SLOTS_START, PLAYER_SLOTS_END, true);
                inputs.setItem(payment, previous);
                if (!previous.isEmpty()) {
                    return;
                }
            }
        }
        ItemStack first = offer.getCostA();
        ItemStack second = offer.getCostB();
        // With hint zero vanilla tries every matching recipe. A partial deposit could
        // select an unrelated, cheaper offer if the buyer lacks the second currency.
        if (!canFill(first) || !canFill(second)) return;
        fillPayment(0, first);
        fillPayment(1, second);
    }

    private boolean canFill(ItemStack cost) {
        int missing = cost.getCount();
        for (int i = PLAYER_SLOTS_START; i < PLAYER_SLOTS_END && missing > 0; i++) {
            Slot slot = getSlot(i);
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && slot.mayPickup(market.customer) && GameVersion.sameStack(stack, cost)) {
                missing -= stack.getCount();
            }
        }
        return missing <= 0;
    }

    private void fillPayment(int index, ItemStack cost) {
        int paid = 0;
        for (int i = PLAYER_SLOTS_START; i < PLAYER_SLOTS_END && paid < cost.getCount(); i++) {
            Slot slot = getSlot(i);
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && slot.mayPickup(market.customer) && GameVersion.sameStack(stack, cost)) {
                int amount = Math.min(cost.getCount() - paid, stack.getCount());
                paid += slot.remove(amount).getCount();
            }
        }
        if (paid > 0) {
            inputs.setItem(index, cost.copyWithCount(paid));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return slot == RESULT_SLOT ? purchase(player, true) : super.quickMoveStack(player, slot);
    }

    final ItemStack purchase(Player player, boolean quickMove) {
        MerchantOffer offer = inputs.getActiveOffer();
        UUID id = market.entryId(offer);
        if (player.containerMenu != this || !stillValid(player) || offer == null || id == null || offer.isOutOfStock()) {
            return ItemStack.EMPTY;
        }

        ItemStack result = offer.getResult().copy();
        ItemStack displayed = inputs.getItem(RESULT_SLOT);
        if (result.isEmpty() || !GameVersion.sameStack(result, displayed) || displayed.getCount() != result.getCount()) {
            return ItemStack.EMPTY;
        }

        // Validate against copies. A rejected purchase leaves both real payments untouched.
        ItemStack first = inputs.getItem(0).copy();
        ItemStack second = inputs.getItem(1).copy();
        if (!offer.take(first, second) && !offer.take(second, first)) {
            return ItemStack.EMPTY;
        }
        List<InventoryChange> changes = new ArrayList<>();
        if (quickMove ? !planPlacement(result, changes) : !fitsCursor(result)) {
            return ItemStack.EMPTY;
        }

        LostItemsStorage storage = LostItemsStorageManager.get(player.level().getServer());
        LostItemEntry live = storage.getUnclaimedItem(id).orElse(null);
        if (live == null || !GameVersion.sameStack(live.stack(), result) || live.stack().getCount() < result.getCount()) {
            invalidate(id, 0);
            return ItemStack.EMPTY;
        }
        MarketHistory updated = trader().saltsLostItems$getMarketHistory().sell(id, result, player.level().registryAccess());
        if (updated == null || !ItemEconomy.marketable(result)) {
            invalidate(id, 0);
            return ItemStack.EMPTY;
        }
        if (!storage.removeUnclaimedAmount(id, result.getCount())) {
            return ItemStack.EMPTY;
        }

        market.completeSale(id, updated);
        inputs.setItem(RESULT_SLOT, ItemStack.EMPTY);
        // MerchantScreen retains its selected row after a sale unless that row disappeared.
        if (selectedIndex >= market.getOffers().size()) setSelectionHint(0);
        inputs.setItem(0, first);
        inputs.setItem(1, second);
        if (quickMove) {
            for (InventoryChange change : changes) {
                change.slot().setByPlayer(change.replacement());
            }
        } else {
            setCarried(result.copyWithCount(getCarried().getCount() + result.getCount()));
        }

        market.notifyTrade(offer);
        player.awardStat(Stats.TRADED_WITH_VILLAGER);
        sendOffers();
        broadcastChanges();
        // Other traders' lots can stay live while there is enough of this shared stack.
        int remaining = live.stack().getCount() - result.getCount();
        for (ServerPlayer other : player.level().getServer().getPlayerList().getPlayers()) {
            if (other.containerMenu instanceof MarketMenu menu && menu != this) {
                menu.invalidate(id, remaining);
            }
        }
        return result;
    }

    /** Keep the other shopper's selection stable. A pending click must never buy the next offer. */
    private void invalidate(UUID id, int remaining) {
        for (MerchantOffer offer : market.getOffers()) {
            if (id.equals(market.entryId(offer)) && !offer.isOutOfStock() && offer.getResult().getCount() > remaining) {
                offer.setToOutOfStock();
                if (inputs.getActiveOffer() == offer) {
                    inputs.setItem(RESULT_SLOT, ItemStack.EMPTY);
                }
                sendOffers();
                broadcastChanges();
                return;
            }
        }
    }

    private boolean fitsCursor(ItemStack result) {
        ItemStack cursor = getCarried();
        return (cursor.isEmpty() || GameVersion.sameStack(cursor, result))
                && cursor.getCount() + result.getCount() <= result.getMaxStackSize();
    }

    /** Plan the same merge-then-fill order as vanilla without modifying a single slot. */
    private boolean planPlacement(ItemStack result, List<InventoryChange> changes) {
        int remaining = result.getCount();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = PLAYER_SLOTS_END - 1; i >= PLAYER_SLOTS_START; i--) {
                Slot slot = getSlot(i);
                ItemStack existing = slot.getItem();
                if (existing.isEmpty() != (pass == 1) || !slot.mayPlace(result)
                        || !existing.isEmpty() && !GameVersion.sameStack(existing, result)) {
                    continue;
                }
                int capacity = Math.min(result.getMaxStackSize(), slot.getMaxStackSize(result)) - existing.getCount();
                if (capacity <= 0) {
                    continue;
                }
                int moved = Math.min(capacity, remaining);
                changes.add(new InventoryChange(slot, result.copyWithCount(existing.getCount() + moved)));
                remaining -= moved;
                if (remaining == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private record InventoryChange(Slot slot, ItemStack replacement) {}
}
