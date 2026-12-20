package org.saltslostitems.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import org.saltslostitems.LostItemsRecoveryMenu;

/** Rendering callbacks and widget APIs for 26.1 through 26.3. */
final class GuiApi {
    private GuiApi() {}

    static void blit(GuiGraphicsExtractor graphics, Identifier image, int x, int y, float u, float v,
                     int width, int height, int textureWidth, int textureHeight) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, image, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    static void blitSprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
    }

    static void visible(AbstractWidget widget, boolean visible) {
        widget.visible = visible;
    }

    abstract static class ButtonBase extends AbstractWidget {
        ButtonBase(int x, int y, int width, int height, Component label) {
            super(x, y, width, height, label);
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            drawButton(graphics, mouseX, mouseY);
        }

        protected abstract void drawButton(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
    }

    abstract static class ConfigBase extends Screen {
        ConfigBase(Component title) {
            super(title);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            drawPanel(graphics);
            super.extractRenderState(graphics, mouseX, mouseY, delta);
            drawOptions(graphics, mouseX, mouseY);
        }

        protected abstract void drawPanel(GuiGraphicsExtractor graphics);
        protected abstract void drawOptions(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
    }

    abstract static class RecoveryBase extends AbstractContainerScreen<LostItemsRecoveryMenu> {
        RecoveryBase(LostItemsRecoveryMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title, LostItemsRecoveryMenu.IMAGE_WIDTH, LostItemsRecoveryMenu.IMAGE_HEIGHT);
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            super.extractBackground(graphics, mouseX, mouseY, delta);
            drawPanel(graphics, mouseX, mouseY);
        }

        @Override
        protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
            super.extractLabels(graphics, mouseX, mouseY);
            drawLabels(graphics);
        }

        @Override
        public void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
            super.extractTooltip(graphics, mouseX, mouseY);
            drawTooltips(graphics, mouseX, mouseY);
        }

        protected abstract void drawPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
        protected abstract void drawLabels(GuiGraphicsExtractor graphics);
        protected abstract void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
    }
}
