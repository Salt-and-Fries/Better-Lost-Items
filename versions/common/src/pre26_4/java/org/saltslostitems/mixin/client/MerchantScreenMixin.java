package org.saltslostitems.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.saltslostitems.LostItemsNetworking;
import org.saltslostitems.SwitchTraderTabPayload;
import org.saltslostitems.TraderTabStatePayload;
import org.saltslostitems.client.LostItemsClientState;
import org.saltslostitems.client.LostItemsMerchantScreenBridge;
import org.saltslostitems.client.LostItemsTabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds Salt's Lost Items tabs to the vanilla merchant screen.
 *
 * <p>This mixin only runs on the client and uses server-provided
 * {@link TraderTabStatePayload} data to avoid guessing whether a merchant is a custom trader.</p>
 */
@Mixin(MerchantScreen.class)
public abstract class MerchantScreenMixin extends AbstractContainerScreen<MerchantMenu> implements LostItemsMerchantScreenBridge {
    protected MerchantScreenMixin(MerchantMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Shadow
    private int shopItem;

    @Shadow
    private int scrollOff;

    @Unique
    private LostItemsTabButton saltsLostItems$marketButton;

    @Unique
    private LostItemsTabButton saltsLostItems$recoveryButton;

    /**
     * Creates tab widgets after vanilla initializes the merchant screen.
     */
    @Inject(method = "init", at = @At("TAIL"))
    private void saltsLostItems$initTabs(CallbackInfo ci) {
        this.saltsLostItems$marketButton = null;
        this.saltsLostItems$recoveryButton = null;
        TraderTabStatePayload state = LostItemsClientState.get(this.saltsLostItems$getContainerId());
        if (state != null) {
            this.saltsLostItems$applyTabState(state);
        }

        LostItemsClientState.restorePendingMouse();
    }

    /**
     * @return container ID used to match tab state packets to this screen
     */
    @Override
    public int saltsLostItems$getContainerId() {
        return this.getMenu().containerId;
    }

    /**
     * Applies counts and selected/inactive states for the market and recovery tabs.
     */
    @Override
    public void saltsLostItems$applyTabState(TraderTabStatePayload state) {
        if (state.containerId() != this.saltsLostItems$getContainerId()) {
            return;
        }

        // An update to another player's stock or to a recovery badge shouldn't
        // move the current customer's selection onto a different recipe.
        int size = this.getMenu().getOffers().size();
        // The eighth offer is the only scrollable row. Clear its offset even when
        // a purchase in the middle of the list leaves the selected index valid.
        if (size <= 7) this.scrollOff = 0;
        if (this.shopItem >= size) {
            this.shopItem = 0;
            this.scrollOff = 0;
            this.getMenu().setSelectionHint(0);
        }

        if (state.recoveryHidden()) return;
        this.saltsLostItems$ensureButtons();
        this.saltsLostItems$marketButton.setSelected(true);
        this.saltsLostItems$marketButton.setTooltipMessage(Component.literal("Market (" + state.marketCount() + ")"));
        this.saltsLostItems$marketButton.active = false;
        this.saltsLostItems$marketButton.visible = true;

        this.saltsLostItems$recoveryButton.setSelected(false);
        this.saltsLostItems$recoveryButton.setTooltipMessage(Component.literal("Recovery (" + state.recoveryCount() + ")"));
        this.saltsLostItems$recoveryButton.active = true;
        this.saltsLostItems$recoveryButton.visible = true;
    }

    /**
     * Lazily creates the tab buttons so packets arriving after init can still render them.
     */
    @Unique
    private void saltsLostItems$ensureButtons() {
        if (this.saltsLostItems$marketButton == null) {
            this.saltsLostItems$marketButton = this.addRenderableWidget(new LostItemsTabButton(
                    leftPos + 10,
                    topPos - 28,
                    true,
                    new ItemStack(Items.EMERALD),
                    Component.literal("Market"),
                    Component.literal("Market"),
                    true,
                    button -> {
                    }
            ));
        }

        if (this.saltsLostItems$recoveryButton == null) {
            this.saltsLostItems$recoveryButton = this.addRenderableWidget(new LostItemsTabButton(
                    leftPos + 38,
                    topPos - 28,
                    false,
                    new ItemStack(Items.CHEST),
                    Component.literal("Recovery"),
                    Component.literal("Recovery"),
                    false,
                    button -> LostItemsNetworking.sendToServer(new SwitchTraderTabPayload(this.getMenu().containerId, true))
            ));
        }
    }
}
