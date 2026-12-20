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

    @Unique
    private LostItemsTabButton saltsLostItems$marketButton;

    @Unique
    private LostItemsTabButton saltsLostItems$recoveryButton;

    // MerchantScreen now inherits init() and manages its selected offer in tradesChanged().
    @Override
    protected void init() {
        super.init();
        this.saltsLostItems$marketButton = null;
        this.saltsLostItems$recoveryButton = null;
        TraderTabStatePayload state = LostItemsClientState.get(this.saltsLostItems$getContainerId());
        if (state != null) {
            this.saltsLostItems$ensureButtons();
            this.saltsLostItems$applyTabState(state);
        }

        LostItemsClientState.restorePendingMouse();
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void saltsLostItems$moveTabs(CallbackInfo ci) {
        if (saltsLostItems$marketButton != null) saltsLostItems$marketButton.setPosition(leftPos + 10, topPos - 28);
        if (saltsLostItems$recoveryButton != null) saltsLostItems$recoveryButton.setPosition(leftPos + 38, topPos - 28);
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

        this.saltsLostItems$ensureButtons();
        this.saltsLostItems$marketButton.setSelected(true);
        this.saltsLostItems$marketButton.setTooltipMessage(Component.literal("Market (" + state.marketCount() + ")"));
        this.saltsLostItems$marketButton.active = false;
        this.saltsLostItems$marketButton.setVisible(true);

        this.saltsLostItems$recoveryButton.setSelected(false);
        this.saltsLostItems$recoveryButton.setTooltipMessage(Component.literal("Recovery (" + state.recoveryCount() + ")"));
        this.saltsLostItems$recoveryButton.active = true;
        this.saltsLostItems$recoveryButton.setVisible(true);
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
