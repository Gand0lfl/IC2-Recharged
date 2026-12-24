package dev.ic2recharged;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final ResourceLocation COMMON =
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/gui/common.png");
    private final ItemStack bottle = new ItemStack(Items.EXPERIENCE_BOTTLE);

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        for (var machine : Machine.values()) event.register(machine.menu.get(), MachineScreen::new);
    }

    MachineScreen(MachineMenu menu, Inventory player, Component title) {
        super(menu, player, title);
    }

    @Override protected void init() {
        super.init();
        titleLabelX = (imageWidth - font.width(title)) / 2;
        inventoryLabelY = 73;
        if (menu.furnace()) {
            addRenderableWidget(Button.builder(Component.empty(), button ->
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                    .bounds(leftPos + 6, topPos + 50, 20, 20)
                    .tooltip(Tooltip.create(Component.translatable("gui.ic2recharged.xp"))).build());
        }
    }

    private void part(GuiGraphics g, int x, int y, int u, int v, int width, int height) {
        if (width > 0 && height > 0) g.blit(COMMON, leftPos + x, topPos + y, u, v, width, height);
    }

    // GuiDefaultBackground uses the outer 32 px tiles for the rim and repeats the centre.
    private void panel(GuiGraphics g) {
        for (int y = -16; y < imageHeight; ) {
            int v = y < 0 ? 0 : y == imageHeight - 16 ? 64 : 32;
            int h = v == 32 ? Math.min(32, imageHeight - 16 - y) : 32;
            for (int x = -16; x < imageWidth; ) {
                int u = x < 0 ? 0 : x == imageWidth - 16 ? 64 : 32;
                int w = u == 32 ? Math.min(32, imageWidth - 16 - x) : 32;
                part(g, x, y, u, v, w, h);
                x += w;
            }
            y += h;
        }
        for (var slot : menu.slots) {
            if (!menu.kind().twoSlots() && slot.index == 2)
                part(g, slot.x - 5, slot.y - 5, 99, 35, 26, 26);
            else part(g, slot.x - 1, slot.y - 1, 103, 7, 18, 18);
        }
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        panel(g);
        var kind = menu.kind();
        double charge = Math.clamp((double) menu.energy() / Math.max(1, menu.capacity()), 0, 1);
        if (kind.gridDevice()) {
            part(g, 96, 28, 128, 0, 32, 32);
            part(g, 100, 39, 132, 43, (int) Math.round(24 * charge), 9);
            return;
        }
        if (kind.electric()) {
            part(g, 55, 36, 96, 64, 16, 16);
            int h = (int) Math.round(13 * charge);
            part(g, 59, 50-h, 116, 78-h, 7, h);
        } else {
            int x = kind == Machine.GENERATOR ? 57 : 56;
            part(g, x, 36, 96, 80, 16, 16);
            int h = Math.round(13 * menu.data.get(3) / 100F);
            part(g, x, 49-h, 112, 93-h, 13, h);
        }
        if (kind == Machine.GENERATOR) {
            part(g, 96, 28, 128, 0, 32, 32);
            part(g, 100, 39, 132, 43, (int) Math.round(24 * charge), 9);
        } else {
            int v = switch (kind) {
                case MACERATOR -> 32;
                case COMPRESSOR -> 64;
                case EXTRACTOR -> 96;
                default -> 0;
            };
            boolean crush = kind == Machine.MACERATOR;
            float fraction = Math.clamp((float) menu.data.get(2) / Math.max(1, menu.data.get(4)), 0, 1);
            part(g, 75, 35, 160, v, 32, 16);
            part(g, 80, crush ? 38 : 35, 165, v + (crush ? 20 : 16),
                    Math.round((crush ? 21 : 22) * fraction), crush ? 11 : 15);
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        if (menu.furnace()) g.renderItem(bottle, leftPos + 8, topPos + 52);
        renderTooltip(g, mouseX, mouseY);
        if ((menu.kind().electric() && isHovering(55, 36, 16, 16, mouseX, mouseY))
                || (menu.kind().twoSlots() && isHovering(96, 28, 32, 32, mouseX, mouseY)))
            g.renderTooltip(font, Component.literal(menu.energy() + " / " + menu.capacity() + " EU"), mouseX, mouseY);
    }
}
