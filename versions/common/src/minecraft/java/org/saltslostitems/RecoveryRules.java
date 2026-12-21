package org.saltslostitems;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import com.google.common.base.Suppliers;

import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Immutable, menu-scoped gameplay rules. A remote server never changes the local config. */
public final class RecoveryRules {
    private final LostItemsConfig.ConfigData config;

    private final Supplier<Item> payment;
    private final Supplier<Supply> journey;
    private final Supplier<Supply> burned;
    private final Supplier<Supply> fallen;

    // Resolve registry entries lazily after mod initialization. Rendering must not repeat
    // lookups or log the same bad identifier every frame. Keep ghost stacks private.
    private record Supply(ItemStack ghost, Predicate<ItemStack> accepts) {}

    RecoveryRules(LostItemsConfig.ConfigData source) {
        config = source.copy();
        payment = Suppliers.memoize(() -> ConfigItems.resolveItem(config.deathLootPaymentItem, Items.EMERALD));
        journey = supply(config.journeyCustomItem, Items.COOKED_BEEF, config.journeyCustomPotion, false);
        burned = supply(config.burnedFetchItem, Items.POTION, config.burnedFetchPotion, true);
        fallen = supply(config.voidFetchItem, Items.ENDER_PEARL, config.voidFetchPotion, false);
    }

    private static Supplier<Supply> supply(String id, Item fallback, String potionId, boolean fireResistance) {
        return Suppliers.memoize(() -> {
            Item item = ConfigItems.resolveItem(id, fallback);
            var potion = ConfigItems.resolvePotion(potionId, fireResistance ? Potions.FIRE_RESISTANCE : Potions.WATER);
            return new Supply(ConfigItems.ghostStack(item, potion),
                    stack -> ConfigItems.matchesConfiguredItem(stack, item, potion));
        });
    }

    // The recovery input container caps even larger modded stacks at 64 on 1.20.1 and 99 later.
    private static final int INPUT_LIMIT = Math.min(99, new SimpleContainer(1).getMaxStackSize());
    private static final int HIDDEN_SLOT_X = -1000;

    private static final Set<Item> DISALLOWED_JOURNEY_FOODS = Set.of(
            Items.BEEF,
            Items.PORKCHOP,
            Items.CHICKEN,
            Items.MUTTON,
            Items.RABBIT,
            Items.COD,
            Items.SALMON,
            Items.TROPICAL_FISH,
            Items.PUFFERFISH
    );

    /**
     * @return configured flat cost for moving all lost death loot into retrieved loot
     */
    public int deathLootPaymentAmount() {
        return Math.max(1, Math.min(config.deathLootPaymentAmount, paymentLimit()));
    }

    int paymentLimit() {
        return Math.min(INPUT_LIMIT, deathLootPaymentStack().getMaxStackSize());
    }

    /**
     * @return item required in the payment slot for death-loot recovery
     */
    public Item deathLootPaymentItem() {
        return payment.get();
    }

    /**
     * @return one-item ghost stack rendered in the recovery payment slot
     */
    public ItemStack deathLootPaymentStack() {
        return new ItemStack(deathLootPaymentItem());
    }

    public boolean dynamicRecoveryCost() {
        return config.dynamicRecoveryCost;
    }

    public int minimumRecoveryCost() {
        return Math.max(1, Math.min(config.minimumRecoveryCost, maximumRecoveryCost()));
    }

    public int maximumRecoveryCost() {
        // The payment has to fit in one input slot, including after a manual JSON edit.
        return Math.max(1, Math.min(config.maximumRecoveryCost, paymentLimit()));
    }

    public double recoveryCostMultiplier() {
        double multiplier = config.recoveryCostMultiplier;
        return Double.isFinite(multiplier) && multiplier > 0 ? multiplier : 1.0;
    }

    public boolean includeContainerContents() {
        return config.includeContainerContents;
    }

    public boolean accountForDurability() {
        return config.accountForDurability;
    }

    public boolean accountForEnchantments() {
        return config.accountForEnchantments;
    }

    public boolean isRecoveryEnabled() {
        return config.recoveryEnabled;
    }

    /**
     * @return whether the wandering trader's public market is enabled
     */
    public boolean isIdleDroppedItemsLootTableEnabled() {
        return config.idleDroppedItemsLootTableEnabled;
    }

    /**
     * @return whether the stack can be inserted into the death-loot payment slot
     */
    public boolean isDeathLootPaymentItem(ItemStack stack) {
        return !stack.isEmpty() && stack.is(deathLootPaymentItem());
    }

    /**
     * @return whether the wandering-trader fetch/journey system is enabled at all
     */
    public boolean isFetchEnabled() {
        return isRecoveryEnabled() && config.fetchEnabled;
    }

    /**
     * @return whether burned death loot can be recovered through fetch supplies
     */
    public boolean isBurnedFetchEnabled() {
        return isFetchEnabled() && config.burnedItemsRetrievable;
    }

    /**
     * @return whether void-deleted death loot can be recovered through fetch supplies
     */
    public boolean isVoidFetchEnabled() {
        return isFetchEnabled() && config.voidLostItemsRetrievable;
    }

    /**
     * @return {@code true} when the journey slot accepts broad food items instead of one item ID
     */
    public boolean useFoodForJourney() {
        return config.useFoodForJourney;
    }

    /**
     * @return required count for the journey supply slot
     */
    public int journeySupplyAmount() {
        return amount(useFoodForJourney() ? config.journeyFoodAmount : config.journeyCustomAmount, journeyGhostStack());
    }

    /**
     * @return configured custom journey item, used only when food mode is disabled
     */
    public Item journeyCustomItem() {
        return journey.get().ghost().getItem();
    }

    /**
     * @return configured item for recovering burned loot
     */
    public Item burnedFetchItem() {
        return burned.get().ghost().getItem();
    }

    /**
     * @return required count for the burned-loot fetch slot
     */
    public int burnedFetchAmount() {
        return amount(config.burnedFetchAmount, burnedGhostStack());
    }

    /**
     * @return configured item for recovering void/fallen loot
     */
    public Item voidFetchItem() {
        return fallen.get().ghost().getItem();
    }

    /**
     * @return required count for the void-loot fetch slot
     */
    public int voidFetchAmount() {
        return amount(config.voidFetchAmount, voidGhostStack());
    }

    /**
     * @return one-item ghost stack for the journey slot, including potion data when applicable
     */
    public ItemStack journeyGhostStack() {
        return useFoodForJourney() ? new ItemStack(Items.COOKED_BEEF) : journey.get().ghost().copy();
    }

    /**
     * @return one-item ghost stack for the burned-loot fetch slot
     */
    public ItemStack burnedGhostStack() {
        return burned.get().ghost().copy();
    }

    /**
     * @return one-item ghost stack for the void-loot fetch slot
     */
    public ItemStack voidGhostStack() {
        return fallen.get().ghost().copy();
    }

    /**
     * @return whether the stack is food allowed by the default journey-food rule
     */
    public boolean isJourneyFood(ItemStack stack) {
        return !stack.isEmpty()
                && ConfigItems.hasFood(stack)
                && !DISALLOWED_JOURNEY_FOODS.contains(stack.getItem());
    }

    /**
     * @return whether the stack satisfies the active journey supply rule
     */
    public boolean isJourneySupply(ItemStack stack) {
        if (!isFetchEnabled()) {
            return false;
        }

        if (useFoodForJourney()) {
            return isJourneyFood(stack);
        }

        return journey.get().accepts().test(stack);
    }

    /**
     * @return whether the stack satisfies the burned-loot fetch slot rule
     */
    public boolean isBurnedFetchSupply(ItemStack stack) {
        if (!isBurnedFetchEnabled() || stack.isEmpty()) {
            return false;
        }

        return burned.get().accepts().test(stack);
    }

    /**
     * @return whether the stack satisfies the void-loot fetch slot rule
     */
    public boolean isVoidFetchSupply(ItemStack stack) {
        return isVoidFetchEnabled()
                && !stack.isEmpty()
                && ConfigItems.matchesConfiguredItem(stack, voidFetchItem(), ConfigItems.resolvePotion(config.voidFetchPotion, Potions.WATER));
    }

    /**
     * Selects the recovery-menu background and slot layout that matches enabled fetch features.
     */
    public FetchLayout fetchLayout() {
        if (!isFetchEnabled()) {
            return FetchLayout.DISABLED;
        }

        int extraSlots = (isBurnedFetchEnabled() ? 1 : 0) + (isVoidFetchEnabled() ? 1 : 0);
        if (extraSlots == 0) {
            return FetchLayout.JOURNEY_ONLY;
        }

        return extraSlots == 1 ? FetchLayout.JOURNEY_PLUS_ONE : FetchLayout.FULL;
    }

    /**
     * @return X position for the journey slot in the active recovery texture
     */
    public int journeySlotX() {
        return switch (fetchLayout()) {
            case DISABLED -> HIDDEN_SLOT_X;
            case JOURNEY_ONLY -> 47;
            case JOURNEY_PLUS_ONE -> 34;
            case FULL -> 21;
        };
    }

    /**
     * @return X position for the burned-loot slot, or hidden coordinate when disabled
     */
    public int burnedSlotX() {
        if (!isBurnedFetchEnabled()) {
            return HIDDEN_SLOT_X;
        }

        return fetchLayout() == FetchLayout.FULL ? 47 : 60;
    }

    /**
     * @return X position for the void-loot slot, or hidden coordinate when disabled
     */
    public int voidSlotX() {
        if (!isVoidFetchEnabled()) {
            return HIDDEN_SLOT_X;
        }

        return fetchLayout() == FetchLayout.FULL ? 73 : 60;
    }

    /**
     * Clamps configured costs into the item-count range supported by this UI and codecs.
     */
    private static int amount(int amount, ItemStack slot) {
        return Math.max(1, Math.min(slot.getMaxStackSize(), amount));
    }

    /**
     * Recovery-menu feature layout variants.
     *
     * <p>Each variant maps to a different 276x166 cropped section inside a larger texture. Slot
     * X positions are tied to these variants so custom textures can hide disabled fetch slots
     * without leaving clickable ghosts behind.</p>
     */
    public enum FetchLayout {
        DISABLED("textures/gui/lost_items_recovery_fetch_0.png"),
        JOURNEY_ONLY("textures/gui/lost_items_recovery_fetch_1.png"),
        JOURNEY_PLUS_ONE("textures/gui/lost_items_recovery_fetch_2.png"),
        FULL("textures/gui/lost_items_recovery.png");

        private final String texturePath;

        FetchLayout(String texturePath) {
            this.texturePath = texturePath;
        }

        /**
         * @return resource path for the background texture used by this layout
         */
        public String texturePath() {
            return this.texturePath;
        }
    }
}
