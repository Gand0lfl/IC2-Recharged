package dev.ic2recharged;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

final class LogisticsScreen extends AbstractContainerScreen<LogisticsMenu> {
    private static final ResourceLocation COMMON = texture("common");
    private final ResourceLocation background;
    private final Button[] buttons = new Button[30];

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/gui/" + name + ".png");
    }

    LogisticsScreen(LogisticsMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = menu.kind == Machine.IRIDIUM_STORAGE_BOX ? 338 : menu.kind == Machine.SORTING_MACHINE ? 212 : 176;
        imageHeight = menu.height;
        background = texture("gui" + menu.kind.id.replace("_", ""));
    }

    @Override protected void init() {
        super.init();
        if (!menu.kind.weighted()) return;
        for (int row = 0; row < 5; row++) for (int col = 0; col < 6; col++) {
            int side = (col + 1) % 6;
            int id = row * 6 + side;
            String name = Direction.from3DDataValue(side).getName();
            buttons[id] = addRenderableWidget(Button.builder(Component.literal("DUNSWE".substring(side, side + 1)),
                    b -> send(id)).tooltip(Tooltip.create(Component.translatable("ic2recharged.side." + name)))
                    .bounds(leftPos + 63 + col * 18, topPos + 17 + row * 18, 16, 16).build());
        }
    }

    private void send(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.kind == Machine.FLUID_DISTRIBUTOR && button == 0 && isHovering(117, 58, 19, 9, x, y)) {
            send(1);
            return true;
        }
        if (menu.kind == Machine.SORTING_MACHINE && button == 0) {
            for (int i = 0; i < 6; i++) if (isHovering(42, 18 + i * 20, 18, 18, x, y)) {
                send(i);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    private FluidStack fluid() {
        return menu.value(6) <= 0 ? FluidStack.EMPTY :
                new FluidStack(BuiltInRegistries.FLUID.byId(menu.value(7)), menu.value(6));
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        if (menu.kind.box() || menu.kind == Machine.ITEM_BUFFER_2) {
            MachineScreen.panelBackground(g, leftPos, topPos, imageWidth, imageHeight);
            for (var slot : menu.slots) g.blit(COMMON, leftPos + slot.x - 1, topPos + slot.y - 1, 103, 7, 18, 18);
            return;
        }
        g.blit(background, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (menu.kind == Machine.SORTING_MACHINE) {
            for (int i = 0; i < 6; i++) {
                int y = topPos + 18 + i * 20;
                g.blit(background, leftPos + 42, y, 230, menu.value(0) == i ? 33 : 15, 18, 18);
                g.blit(background, leftPos + 60, y, 212, (menu.value(2) & (1 << i)) != 0 ? 15 : 33, 18, 18);
            }
            int h = Math.clamp(Math.round(13F * menu.value(1) / 15000), 0, 13);
            g.blit(COMMON, leftPos + 174, topPos + 233 - h, 116, 78 - h, 7, h);
        }
        if (menu.kind.liquidRouter() && menu.value(6) > 0) {
            var stack = fluid();
            var ext = IClientFluidTypeExtensions.of(stack.getFluid());
            var sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ext.getStillTexture(stack));
            int color = ext.getTintColor(stack);
            boolean plain = menu.kind == Machine.FLUID_DISTRIBUTOR;
            int x = leftPos + (plain ? 29 : 33), y = topPos + (plain ? 38 : 111);
            int w = plain ? 55 : 110, h = plain ? 47 : 10;
            int pixels = Math.max(1, h * menu.value(6) / 1000);
            g.enableScissor(x, y + h - pixels, x + w, y + h);
            g.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
            for (int i = 0; i < w; i += 16) for (int j = 0; j < pixels; j += 16)
                g.blit(x + i, y + h - 16 - j, 0, 16, 16, sprite);
            g.setColor(1, 1, 1, 1);
            g.disableScissor();
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        int width = menu.kind == Machine.ITEM_BUFFER_2 ? 140 : imageWidth - 12;
        float scale = Math.min(1F, (float) width / Math.max(1, font.width(title)));
        g.pose().pushPose();
        g.pose().translate(menu.kind == Machine.ITEM_BUFFER_2 ? 78 : imageWidth / 2, 6, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, -font.width(title) / 2, 0, 0x404040, false);
        g.pose().popPose();
        if (menu.kind.box() || menu.kind == Machine.ITEM_BUFFER_2)
            g.drawString(font, playerInventoryTitle, menu.kind == Machine.IRIDIUM_STORAGE_BOX ? 89 : 8, imageHeight - 94, 0x404040, false);
        if (menu.kind == Machine.FLUID_DISTRIBUTOR) {
            g.drawString(font, Component.translatable("ic2recharged.router.info"), 112, 47, 0x57c60a, false);
            var label = Component.translatable("ic2recharged.router.mode" + menu.value(0));
            float zoom = Math.min(1F, 63F / Math.max(1, font.width(label)));
            g.pose().pushPose();
            g.pose().translate(126, 71, 0);
            g.pose().scale(zoom, zoom, 1);
            g.drawString(font, label, -font.width(label) / 2, 0, 0x57c60a, false);
            g.pose().popPose();
        }
        if (menu.kind.weighted()) {
            for (int i = 0; i < 5; i++) {
                var text = i % 2 == 1 ? Component.literal(i == 1 ? "↑" : "↓")
                        : Component.translatable("ic2recharged.priority." + i);
                g.drawString(font, text, 8, 21 + i * 18, 0x404040, false);
            }
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        if (menu.kind.weighted()) for (int i = 0; i < buttons.length; i++) {
            var b = buttons[i];
            b.active = i % 6 != menu.value(0);
            b.setFGColor(menu.value(1 + i / 6) == i % 6 ? 0x80ff55 : b.active ? 0xffffff : 0x888888);
        }
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        if (menu.kind == Machine.SORTING_MACHINE) {
            for (int i = 0; i < 6; i++) if (isHovering(42, 18 + i * 20, 18, 18, x, y))
                g.renderTooltip(font, Component.translatable("ic2recharged.route." + (menu.value(0) == i ? "default" : "filter")), x, y);
            if (isHovering(174, 220, 13, 14, x, y))
                g.renderTooltip(font, Component.literal(menu.value(1) + " / 15000 EU"), x, y);
        }
        if (menu.kind == Machine.WEIGHTED_FLUID_DISTRIBUTOR && isHovering(33, 111, 110, 10, x, y)
                || menu.kind == Machine.FLUID_DISTRIBUTOR && isHovering(29, 38, 55, 47, x, y))
            g.renderTooltip(font, Component.literal(menu.value(6) + " / 1000 mB"), x, y);
    }
}
