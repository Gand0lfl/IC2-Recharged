package dev.ic2recharged;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class ReactorScreen extends AbstractContainerScreen<ReactorMenu> {
    private static final ResourceLocation GUI = ResourceLocation.fromNamespaceAndPath(
            IC2Port.MOD_ID, "textures/gui/guinuclearreactor.png");

    ReactorScreen(ReactorMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = 212;
        imageHeight = 243;
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.blit(GUI, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        for (int y = 0; y < 6; y++) for (int x = menu.columns(); x < 9; x++)
            g.blit(GUI, leftPos + 26 + x * 18, topPos + 25 + y * 18, 213, 1, 16, 16);
        g.blit(GUI, leftPos + 7, topPos + 136, 0, 243, (int) (Math.min(1, menu.fraction()) * 100), 13);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 8, 0x404040, false);
        g.drawString(font, Component.translatable("gui.ic2recharged.reactor.output", menu.output()), 111, 138, 5752026, false);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        if (isHovering(7, 136, 100, 13, x, y))
            g.renderTooltip(font, Component.translatable("gui.ic2recharged.reactor.heat",
                    String.format(java.util.Locale.ROOT, "%.2f", menu.fraction() * 100)), x, y);
        if (isHovering(5, 160, 18, 18, x, y))
            g.renderTooltip(font, Component.translatable("gui.ic2recharged.reactor.electric"), x, y);
    }
}
