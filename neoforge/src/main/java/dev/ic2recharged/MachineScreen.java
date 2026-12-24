package dev.ic2recharged;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final ResourceLocation PANEL = ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");
    private static final ResourceLocation FLAME = ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("container/furnace/burn_progress");

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Machine.MENU.get(), MachineScreen::new);
    }

    MachineScreen(MachineMenu menu, Inventory player, Component title) {
        super(menu, player, title);
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        var kind = menu.kind();
        g.blit(PANEL, x, y, 0, 0, imageWidth, imageHeight);
        if (kind == Machine.GENERATOR) {
            g.fill(x + 76, y + 28, x + 141, y + 58, 0xffc6c6c6);
            g.drawString(font, Component.translatable("gui.ic2recharged.charge"), x+78, y+21, 0x404040, false);
            g.drawString(font, Component.translatable("gui.ic2recharged.fuel"), x+78, y+57, 0x404040, false);
        } else {
            int width = menu.data.get(2) * 24 / kind.ticks;
            if (width > 0) g.blitSprite(ARROW, 24, 16, 0, 0, x+79, y+34, width, 16);
        }
        if (kind.electric()) {
            g.fill(x+55, y+35, x+73, y+51, 0xffc6c6c6);
            g.drawString(font, "EU", x+58, y+39, 0x23587a, false);
        } else {
            int h = menu.data.get(3) * 14 / 100;
            if (h > 0) g.blitSprite(FLAME, 14, 14, 0, 14-h, x+56, y+50-h, 14, h);
        }
        if (kind.capacity > 0) {
            int eu = menu.data.get(1);
            g.fill(x+23, y+17, x+35, y+69, 0xff383838);
            g.fill(x+24, y+68-50*eu/kind.capacity, x+34, y+68, 0xff41c8de);
            String text = eu + "/" + kind.capacity + " EU";
            g.drawString(font, text, x+168-font.width(text), y+73, 0x23587a, false);
        }
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
