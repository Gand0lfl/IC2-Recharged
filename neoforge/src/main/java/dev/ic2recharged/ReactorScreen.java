package dev.ic2recharged;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class ReactorScreen extends AbstractContainerScreen<ReactorMenu> {
    private static final ResourceLocation GUI = ResourceLocation.fromNamespaceAndPath(
            IC2Port.MOD_ID, "textures/gui/guinuclearreactor.png");

    private static final ResourceLocation FLUID = ResourceLocation.fromNamespaceAndPath(
            IC2Port.MOD_ID, "textures/gui/guinuclearreactorfluid.png");
    private static final ResourceLocation PORT = ResourceLocation.fromNamespaceAndPath(
            IC2Port.MOD_ID, "textures/gui/guireactorfluidport.png");

    ReactorScreen(ReactorMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = menu.port ? 176 : 212;
        imageHeight = menu.port ? 166 : 243;
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.blit(menu.port ? PORT : menu.fluid() ? FLUID : GUI, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (menu.port) return;
        if (menu.fluid()) {
            for (int i = 0; i < 2; i++) LogisticsScreen.drawTank(g, menu.tank(i), 10000,
                    leftPos + 10 + i * 180, topPos + 54, 12, 47);
            int heat = menu.stripes();
            for (int y = 23; y <= 131; y += 18)
                g.blit(FLUID, leftPos + 186 - heat, topPos + y, 0, 243, heat, 2);
        }
        for (int y = 0; y < 6; y++) for (int x = menu.columns(); x < 9; x++)
            g.blit(GUI, leftPos + 26 + x * 18, topPos + 25 + y * 18, 213, 1, 16, 16);
        g.blit(GUI, leftPos + 7, topPos + 136, 0, 243, (int) (Math.min(1, menu.fraction()) * 100), 13);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 8, 0x404040, false);
        if (menu.port) g.drawString(font, playerInventoryTitle, 8, 73, 0x404040, false);
        else g.drawString(font, Component.translatable(menu.fluid() ? "gui.ic2recharged.reactor.hu"
                : "gui.ic2recharged.reactor.output", menu.output()), 111, 138, 5752026, false);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        if (menu.port) {
            if (isHovering(79, 42, 18, 18, x, y) && !menu.getSlot(0).hasItem())
                g.renderTooltip(font, Component.translatable("gui.ic2recharged.reactor.port"), x, y);
            return;
        }
        if (menu.fluid()) for (int i = 0; i < 2; i++) {
            if (isHovering(10 + 180 * i, 54, 12, 47, x, y)) {
                var f = menu.tank(i);
                var label = f.isEmpty() ? Component.empty() : f.getHoverName().copy().append(" ");
                g.renderTooltip(font, label.append(f.getAmount() + "/10000 mB"), x, y);
            }
        }
        if (isHovering(7, 136, 100, 13, x, y))
            g.renderTooltip(font, Component.translatable("gui.ic2recharged.reactor.heat",
                    String.format(java.util.Locale.ROOT, "%.2f", menu.fraction() * 100)), x, y);
        if (isHovering(5, 160, 18, 18, x, y))
            g.renderTooltip(font, Component.translatable(menu.fluid() ? "gui.ic2recharged.reactor.fluid" : "gui.ic2recharged.reactor.electric"), x, y);
    }
}
