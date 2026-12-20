package org.saltslostitems.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import org.saltslostitems.LostItemsRecoveryMenu;

import java.util.Optional;

/** Rendering callbacks and widget APIs for 26.4. */
final class GuiApi {
    private GuiApi() {}

    static void blit(GuiGraphicsExtractor graphics, Identifier image, int x, int y, float u, float v,
                     int width, int height, int textureWidth, int textureHeight) {
        graphics.blit(GuiPipeline.TEXTURED, image, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    static void blitSprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height);
    }

    static void visible(AbstractWidget widget, boolean visible) {
        widget.setVisible(visible);
    }

    abstract static class ButtonBase extends AbstractWidget {
        ButtonBase(int x, int y, int width, int height, Component label) {
            super(x, y, width, height, label);
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            drawButton(graphics, graphics.mouseX(), graphics.mouseY());
        }

        protected abstract void drawButton(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
    }

    abstract static class ConfigBase extends AdminConfigScreen {
        ConfigBase(Component title) {
            super(title);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics) {
            drawPanel(graphics);
            super.extractRenderState(graphics);
            drawOptions(graphics, graphics.mouseX(), graphics.mouseY());
        }

        protected abstract void drawPanel(GuiGraphicsExtractor graphics);
        protected abstract void drawOptions(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
    }

    abstract static class RecoveryBase extends AbstractContainerScreen<LostItemsRecoveryMenu> {
        RecoveryBase(LostItemsRecoveryMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title, LostItemsRecoveryMenu.IMAGE_WIDTH, LostItemsRecoveryMenu.IMAGE_HEIGHT);
        }

        // The input slot group spans the payment and supply rows. Its bounding box
        // includes the Redeem button, so hit-test our controls before the slot groups.
        @Override
        public Optional<GuiEventListener> getChildAt(double x, double y) {
            for (GuiEventListener child : children()) {
                if ((child instanceof ButtonBase || child instanceof Button) && child.isMouseOver(x, y)) {
                    return Optional.of(child);
                }
            }
            return super.getChildAt(x, y);
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics) {
            super.extractBackground(graphics);
            drawPanel(graphics, graphics.mouseX(), graphics.mouseY());
        }

        @Override
        protected void extractLabels(GuiGraphicsExtractor graphics) {
            super.extractLabels(graphics);
            drawLabels(graphics);
        }

        @Override
        public void extractContents(GuiGraphicsExtractor graphics) {
            super.extractContents(graphics);
            drawTooltips(graphics, graphics.mouseX(), graphics.mouseY());
        }

        protected abstract void drawPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
        protected abstract void drawLabels(GuiGraphicsExtractor graphics);
        protected abstract void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
    }
}
