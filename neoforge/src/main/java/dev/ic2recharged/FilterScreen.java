package dev.ic2recharged;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class FilterScreen extends AbstractContainerScreen<FilterMenu> {
    private static final ResourceLocation COMMON = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/gui/common.png");

    FilterScreen(FilterMenu menu, Inventory player, Component title) {
        super(menu, player, title);
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < 2; i++) {
            int id = i;
            String key = "ic2recharged.filter." + (i == 0 ? "meta" : "energy");
            addRenderableWidget(Button.builder(Component.translatable(key),
                    b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                    .tooltip(Tooltip.create(Component.translatable(key + ".tooltip")))
                    .bounds(leftPos + 10, topPos + 18 + i * 22, 50, 20).build());
        }
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        MachineScreen.panelBackground(g, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) g.blit(COMMON, leftPos + slot.x - 1, topPos + slot.y - 1, 103, 7, 18, 18);
        for (int i = 0; i < 3; i++) {
            g.blit(COMMON, leftPos + 65, topPos + 21 + i * 22, 192, 62, 14, 14);
            if (menu.enabled(i)) g.blit(COMMON, leftPos + 65, topPos + 21 + i * 22, 206, 62, 14, 14);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 7, 0x404040, false);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
    }
}
