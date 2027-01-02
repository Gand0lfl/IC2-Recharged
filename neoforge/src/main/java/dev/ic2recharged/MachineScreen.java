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
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final ResourceLocation COMMON =
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/gui/common.png");
    private static final ResourceLocation STORAGE = background("guielectricblock");
    private static final ResourceLocation PAD = background("guichargepadblock");
    private static final ResourceLocation HEATER = background("guielectricheatgenerator");
    private static final ResourceLocation IN = background("overlay/induction_furnace_input");
    private static final ResourceLocation OUT = background("overlay/induction_furnace_output");
    private static final ResourceLocation AIR = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "block/fluid/air_still");

    @SubscribeEvent
    public static void airTexture(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() { return AIR; }
            @Override public ResourceLocation getFlowingTexture() { return AIR; }
            @Override public int getTintColor() { return 0xffdcdcdc; }
        }, IndustrialFluids.TYPE.get());
        for (var liquid : IndustrialFluids.Liquid.values()) {
            var texture = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "block/fluid/" + liquid.id + "_still");
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return texture; }
                @Override public ResourceLocation getFlowingTexture() { return texture; }
                @Override public int getTintColor() { return liquid.color; }
            }, liquid.type.get());
        }
    }

    private static final ResourceLocation BATCH = background("guibatchcrafter");
    private static final ResourceLocation BENCH = background("guiindustrialworkbench");
    private static final ResourceLocation CUTTER = background("guiblockcutter");
    private static final ResourceLocation CANNER = background("guicanner");
    private static final ResourceLocation CAN_ARROW = background("overlay/canner_arrow");
    private static final ResourceLocation WASHER = background("guiorewashingplant");
    private static final ResourceLocation CENTRIFUGE = background("guitermalcentrifuge");
    private static final ResourceLocation FORMER = background("guimetalformer");
    private static ResourceLocation background(String id) {
        return ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/gui/" + id + ".png");
    }
    private final ItemStack redstone = new ItemStack(Items.REDSTONE);
    private final ItemStack[] formingIcons = {icon("copper_cable_0"), icon("forge_hammer"), icon("cutter")};
    private Button modeButton;
    private int shownMode = -1;

    private static ItemStack icon(String id) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, id)));
    }

    private final ItemStack bottle = new ItemStack(Items.EXPERIENCE_BOTTLE);

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Machine.PORT_MENU.get(), ReactorScreen::new);
        event.register(Machine.REACTOR_MENU.get(), ReactorScreen::new);
        event.register(Machine.FILTER_MENU.get(), FilterScreen::new);
        for (var machine : Machine.values()) {
            if (machine.nuclear() || machine.reactorWall()) continue;
            if (machine.logistics()) event.register(machine.logisticsMenu.get(), LogisticsScreen::new);
            else event.register(machine.menu.get(), MachineScreen::new);
        }
    }

    MachineScreen(MachineMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageHeight = menu.kind().screenHeight();
        if (menu.kind() == Machine.INDUSTRIAL_WORKBENCH) imageWidth = 194;
    }

    @Override protected void init() {
        super.init();
        titleLabelX = (imageWidth - font.width(title)) / 2;
        inventoryLabelY = imageHeight - 93;
        if (menu.kind().modes() > 1 && menu.kind() != Machine.CANNER) {
            boolean storage = menu.kind().storage();
            modeButton = addRenderableWidget(Button.builder(Component.empty(), button ->
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                    .bounds(leftPos + (storage ? 152 : 65), topPos + (storage ? 4 : 53), 20, 20).build());
            shownMode = -1;
        }
        if (menu.kind() == Machine.INDUSTRIAL_WORKBENCH) {
            addRenderableWidget(Button.builder(Component.empty(), button ->
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                    .bounds(leftPos + 93, topPos + 42, 16, 16)
                    .tooltip(Tooltip.create(Component.translatable("gui.ic2recharged.clear"))).build());
        }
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
    static void panelBackground(GuiGraphics g, int leftPos, int topPos, int imageWidth, int imageHeight) {
        for (int y = -16; y < imageHeight; ) {
            int v = y < 0 ? 0 : y == imageHeight - 16 ? 64 : 32;
            int h = v == 32 ? Math.min(32, imageHeight - 16 - y) : 32;
            for (int x = -16; x < imageWidth; ) {
                int u = x < 0 ? 0 : x == imageWidth - 16 ? 64 : 32;
                int w = u == 32 ? Math.min(32, imageWidth - 16 - x) : 32;
                g.blit(COMMON, leftPos + x, topPos + y, u, v, w, h);
                x += w;
            }
            y += h;
        }
    }

    private void panel(GuiGraphics g) {
        panelBackground(g, leftPos, topPos, imageWidth, imageHeight);
        if (menu.kind() == Machine.ORE_WASHING_PLANT)
            g.blit(WASHER, leftPos + 37, topPos + 16, 37, 16, 87, 63);
        if (menu.kind() == Machine.CENTRIFUGE)
            g.blit(CENTRIFUGE, leftPos + 40, topPos + 18, 40, 18, 80, 60);
        if (menu.kind() == Machine.INDUCTION_FURNACE) {
            g.blit(IN, leftPos + 42, topPos + 16, 0, 0, 34, 18, 34, 18);
            g.blit(OUT, leftPos + 110, topPos + 30, 0, 0, 38, 26, 38, 26);
        }
        for (var slot : menu.slots) {
            if (menu.kind() == Machine.BLOCK_CUTTER && slot.index == 7) continue;
            if (menu.kind() == Machine.INDUCTION_FURNACE && slot.index < 5 && slot.index != 1) continue;
            if (!menu.kind().canning() && !menu.kind().specialFurnace() && !menu.kind().multiOutput() && !menu.kind().twoSlots() && slot.index == 2)
                part(g, slot.x - 5, slot.y - 5, 99, 35, 26, 26);
            else part(g, slot.x - 1, slot.y - 1, 103, 7, 18, 18);
        }
    }

    private void oreGauges(GuiGraphics g, double charge) {
        part(g, 11, 37, 96, 64, 16, 16);
        int h = (int) Math.round(13 * charge);
        part(g, 15, 51 - h, 116, 78 - h, 7, h);
        float progress = Math.clamp((float) menu.data.get(2) / Math.max(1, menu.data.get(4)), 0, 1);
        float level = Math.clamp((float) menu.data.get(10) / Math.max(1, menu.data.get(11)), 0, 1);
        if (menu.kind() == Machine.CENTRIFUGE) {
            part(g, 83, 24, 246, 32, 5, 30);
            int height = Math.round(progress * 28);
            part(g, 84, 53 - height, 252, 61 - height, 3, height);
            part(g, 67, 66, 224, 47, 22, 6);
            part(g, 68, 67, 225, 54, Math.round(20 * level), 4);
            return;
        }
        g.blit(WASHER, leftPos + 102, topPos + 38, 102, 38, 20, 19);
        g.blit(WASHER, leftPos + 103, topPos + 39, 177, 118, Math.round(progress * 18), 18);
        if (level == 0) {
            part(g, 60, 20, 70, 100, 20, 55);
            return;
        }
        part(g, 60, 20, 6, 100, 20, 55);
        var water = minecraft.getTextureAtlas(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)
                .apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        int bottom = topPos + 71;
        g.enableScissor(leftPos + 64, bottom - Math.round(level * 47), leftPos + 76, bottom);
        g.setColor(0.247F, 0.463F, 0.894F, 1);
        for (int i = 1; i <= 3; i++) g.blit(leftPos + 64, bottom - 16 * i, 0, 16, 16, water);
        g.setColor(1, 1, 1, 1);
        g.disableScissor();
        part(g, 60, 20, 38, 100, 20, 55);
    }

    private net.neoforged.neoforge.fluids.FluidStack fluid(int index) {
        var type = net.minecraft.core.registries.BuiltInRegistries.FLUID.byId(menu.data.get(index + 1) & 65535);
        return new net.neoforged.neoforge.fluids.FluidStack(type, menu.data.get(index));
    }

    private void tank(GuiGraphics g, int x, int index) {
        var stack = fluid(index);
        part(g, x, 42, stack.isEmpty() ? 70 : 6, 100, 20, 55);
        if (stack.isEmpty()) return;
        var ext = IClientFluidTypeExtensions.of(stack.getFluid());
        var sprite = minecraft.getTextureAtlas(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)
                .apply(ext.getStillTexture(stack));
        int bottom = topPos + 93;
        int color = ext.getTintColor(stack);
        g.enableScissor(leftPos + x + 4, bottom - Math.round(47F * stack.getAmount() / 8000), leftPos + x + 16, bottom);
        g.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
        for (int i = 1; i <= 3; i++) g.blit(leftPos + x + 4, bottom - 16 * i, 0, 16, 16, sprite);
        g.setColor(1, 1, 1, 1);
        g.disableScissor();
        part(g, x, 42, 38, 100, 20, 55);
    }

    private void packaging(GuiGraphics g, double charge) {
        var kind = menu.kind();
        float progress = Math.clamp((float) menu.data.get(2) / Math.max(1, menu.data.get(4)), 0, 1);
        int h = (int) Math.round(13 * charge);
        if (kind == Machine.CANNER) {
            g.blit(CANNER, leftPos, topPos, 0, 0, 176, 184);
            int mode = menu.mode();
            if (mode == 0 || mode == 1) g.blit(CANNER, leftPos + 59, topPos + 53, 3, 4, 9, 18);
            if (mode == 0 || mode == 2) g.blit(CANNER, leftPos + 99, topPos + 53, 3, 4, 18, 23);
            if (mode == 1 || mode == 2) g.blit(CANNER, leftPos + 71, topPos + 43, 196, 0, 26, 18);
            g.blit(CANNER, leftPos + 74, topPos + 22, 233, 0, Math.round(23 * progress), 14);
            g.blit(CANNER, leftPos + 63, topPos + 81, 176, 18 + 14 * mode, 50, 14);
            part(g, 12, 75 - h, 116, 78 - h, 7, h);
            tank(g, 39, 16);
            tank(g, 117, 18);
            return;
        }
        panel(g);
        if (kind == Machine.BLOCK_CUTTER) {
            part(g, 25, 36, 96, 64, 16, 16);
            part(g, 29, 50 - h, 116, 78 - h, 7, h);
            g.blit(CUTTER, leftPos + 55, topPos + 33, 55, 33, 46, 17);
            g.blit(CUTTER, leftPos + 55, topPos + 33, 176, 15, Math.round(46 * progress), 17);
            if (menu.data.get(15) != 0) g.blit(CUTTER, leftPos + 63, topPos + 54, 176, 34, 30, 26);
        } else {
            part(g, 7, 45, 96, 64, 16, 16);
            part(g, 11, 59 - h, 116, 78 - h, 7, h);
            g.blit(CAN_ARROW, leftPos + 54, topPos + 35, 0, 0, 12, 18, 16, 32);
            part(g, 84, 36, 160, 0, 32, 16);
            part(g, 89, 36, 165, 16, Math.round(22 * progress), 15);
        }
    }

    @Override public void onClose() {
        if (menu.canReturn()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 20);
        else super.onClose();
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.kind() == Machine.INDUSTRIAL_WORKBENCH && isHovering(173, 3, 18, 108, x, y)) {
            int side = Math.clamp((int) (y - topPos - 3) / 18, 0, 5);
            if (!menu.adjacent(side).isEmpty()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, side + 1);
            return true;
        }
        if (menu.kind() == Machine.CANNER && (button == 0 || button == 1)) {
            int event = isHovering(63, 81, 50, 14, x, y) ? (menu.mode() + (button == 0 ? 1 : 3)) % 4
                    : isHovering(77, 64, 22, 13, x, y) ? 5 : -1;
            if (event >= 0) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, event);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        var kind = menu.kind();
        double charge = Math.clamp((double) menu.energy() / Math.max(1, menu.capacity()), 0, 1);
        if (kind == Machine.INDUSTRIAL_WORKBENCH) {
            g.blit(BENCH, leftPos, topPos, 0, 0, 194, 228);
            for (int i = 0; i < 6; i++) g.renderItem(menu.adjacent(i), leftPos + 174, topPos + 4 + i * 18);
            return;
        }
        if (kind.batch()) {
            g.blit(BATCH, leftPos, topPos, 0, 0, 176, 206);
            int h = (int) Math.round(13 * charge);
            part(g, 12, 58 - h, 116, 78 - h, 7, h);
            float progress = Math.clamp((float) menu.data.get(2) / Math.max(1, menu.data.get(4)), 0, 1);
            part(g, 85, 35, 160, 0, 32, 16);
            part(g, 90, 35, 165, 16, Math.round(22 * progress), 15);
            return;
        }
        if (kind.auxiliaryInput()) {
            packaging(g, charge);
            return;
        }
        if (kind.storage()) {
            g.blit(kind.pad ? PAD : STORAGE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
            part(g, 75, 27, 128, 0, 32, 32);
            part(g, 79, 38, 132, 43, (int) Math.round(24 * charge), 9);
            return;
        }
        if (kind == Machine.METAL_FORMER) {
            g.blit(FORMER, leftPos, topPos, 0, 0, imageWidth, imageHeight);
            part(g, 16, 36, 96, 64, 16, 16);
            int h = (int) Math.round(13 * charge);
            part(g, 20, 50 - h, 116, 78 - h, 7, h);
            part(g, 44, 36, 192, 0, 64, 16);
            float progress = Math.clamp((float) menu.data.get(2) / Math.max(1, menu.data.get(4)), 0, 1);
            part(g, 52, 39, 200, 19, Math.round(46 * progress), 9);
            return;
        }
        if (kind == Machine.ELECTRIC_HEAT_GENERATOR) {
            g.blit(HEATER, leftPos, topPos, 0, 0, imageWidth, imageHeight);
            int h = (int) Math.round(13 * charge);
            part(g, 12, 57 - h, 116, 78 - h, 7, h);
            return;
        }
        panel(g);
        if (kind.specialFurnace()) {
            boolean blast = kind == Machine.BLAST_FURNACE;
            int x = blast ? 80 : 81;
            float progress = Math.clamp((float) menu.data.get(2) / Math.max(1, menu.data.get(4)), 0, 1);
            part(g, x - 5, 35, 160, 0, 32, 16);
            part(g, x, 35, 165, 16, Math.round(22 * progress), 15);
            if (blast) {
                part(g, 14, 33, 224, 47, 22, 6);
                part(g, 15, 34, 225, 54, Math.min(20, Math.round((menu.data.get(12) & 65535) / 2500F)), 4);
                part(g, 55, 42, 8, 160, 18, 18);
                if (menu.data.get(10) > 0) {
                    var air = minecraft.getTextureAtlas(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS).apply(AIR);
                    g.blit(leftPos + 56, topPos + 43, 0, 16, 16, air);
                }
            } else {
                part(g, 51, 36, 96, 64, 16, 16);
                int h = (int) Math.round(13 * charge);
                part(g, 55, 50 - h, 116, 78 - h, 7, h);
            }
            return;
        }
        if (kind.multiOutput()) {
            oreGauges(g, charge);
            return;
        }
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

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        var kind = menu.kind();
        if (kind == Machine.INDUSTRIAL_WORKBENCH) {
            g.drawString(font, title, 88 - font.width(title) / 2, 6, 0x404040, false);
            return;
        }
        if (kind == Machine.ELECTRIC_HEAT_GENERATOR) {
            var output = Component.translatable("gui.ic2recharged.hUmax", menu.data.get(13), menu.data.get(14));
            g.drawString(font, output, 88 - font.width(output) / 2, 68, 5752026, false);
            g.drawString(font, title, titleLabelX, 6, 0x404040, false);
            return;
        }
        if (kind.specialFurnace()) {
            boolean blast = kind == Machine.BLAST_FURNACE;
            g.drawString(font, Component.translatable("gui.ic2recharged.heat"), blast ? 14 : 8, blast ? 23 : 36, 0x404040, false);
            if (!blast) g.drawString(font, menu.data.get(12) / 100 + "%", 10, 46, 0x404040, false);
        }
        if (kind.batch() || kind.auxiliaryInput() || kind.specialFurnace() || kind.multiOutput() || kind == Machine.METAL_FORMER) {
            float scale = Math.min(1F, 140F / Math.max(1, font.width(title)));
            g.pose().pushPose();
            g.pose().translate(78, 6, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, title, -font.width(title) / 2, 0, 0x404040, false);
            g.pose().popPose();
            if (!kind.batch() && kind != Machine.ORE_WASHING_PLANT && !kind.canning() && kind != Machine.BLOCK_CUTTER)
                g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
            return;
        }
        if (!kind.storage()) {
            super.renderLabels(g, mouseX, mouseY);
            return;
        }
        int ink = 0x404040;
        g.drawString(font, title, Math.min(titleLabelX, 149 - font.width(title)), titleLabelY, ink, false);
        g.drawString(font, Component.translatable("gui.ic2recharged.level"), 79, 25, ink, false);
        g.drawString(font, " " + Math.min(menu.energy(), menu.capacity()), 110, 35, ink, false);
        g.drawString(font, "/" + menu.capacity(), 110, 45, ink, false);
        if (!kind.pad) {
            var output = Component.translatable("gui.ic2recharged.output", Machine.voltage(kind.gridTier));
            g.drawString(font, output, Math.min(85, 171 - font.width(output)), 60, ink, false);
            g.drawString(font, Component.translatable("gui.ic2recharged.armor"), 8, 73, ink, false);
            g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, ink, false);
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (modeButton != null && shownMode != menu.mode()) {
            shownMode = menu.mode();
            var label = Component.translatable(menu.kind().modeKey(shownMode));
            modeButton.setTooltip(Tooltip.create(label));
        }
        super.render(g, mouseX, mouseY, delta);
        if (modeButton != null) {
            var icon = menu.kind().storage() ? redstone : formingIcons[shownMode];
            g.renderItem(icon, modeButton.getX() + 2, modeButton.getY() + 2);
        }
        if (menu.furnace()) g.renderItem(bottle, leftPos + 8, topPos + 52);
        if (menu.kind() == Machine.INDUSTRIAL_WORKBENCH) {
            part(g, 94, 43, 210, 47, 14, 14);
            if (isHovering(173, 3, 18, 108, mouseX, mouseY)) {
                int side = Math.clamp((mouseY - topPos - 3) / 18, 0, 5);
                var icon = menu.adjacent(side);
                var hint = icon.isEmpty() ? Component.translatable("gui.ic2recharged.adjacent")
                        : icon.getHoverName().copy().append(" · ").append(Component.translatable("gui.ic2recharged.side." + side));
                g.renderTooltip(font, hint, mouseX, mouseY);
            }
        }
        renderTooltip(g, mouseX, mouseY);
        boolean wash = menu.kind() == Machine.ORE_WASHING_PLANT;
        if ((wash && isHovering(60, 20, 20, 55, mouseX, mouseY))
                || (menu.kind() == Machine.CENTRIFUGE && isHovering(67, 66, 22, 6, mouseX, mouseY)))
            g.renderTooltip(font, Component.literal(menu.data.get(10) + " / " + menu.data.get(11)
                    + (wash ? " mB" : "")), mouseX, mouseY);
        if (menu.kind() == Machine.BLAST_FURNACE && isHovering(55, 42, 18, 18, mouseX, mouseY))
            g.renderTooltip(font, Component.translatable("fluid_type.ic2recharged.compressed_air")
                    .append(" " + menu.data.get(10) + " / 8000 mB"), mouseX, mouseY);
        if (menu.kind() == Machine.ELECTRIC_HEAT_GENERATOR) {
            if (isHovering(34, 66, 109, 13, mouseX, mouseY))
                g.renderTooltip(font, Component.translatable("gui.ic2recharged.tooltipheat"), mouseX, mouseY);
            if (isHovering(43, 26, 90, 36, mouseX, mouseY) && (hoveredSlot == null || !hoveredSlot.hasItem()))
                g.renderTooltip(font, Component.translatable("gui.ic2recharged.coils"), mouseX, mouseY);
        }
        if (menu.kind().auxiliaryInput()) {
            String hint = null;
            if (menu.kind() == Machine.CANNER) {
                if (isHovering(63, 81, 50, 14, mouseX, mouseY)) hint = menu.kind().modeKey(menu.mode());
                if (isHovering(77, 64, 22, 13, mouseX, mouseY)) hint = "gui.ic2recharged.swap";
                for (int i = 0; i < 2; i++) if (isHovering(39 + i * 78, 42, 20, 55, mouseX, mouseY)) {
                    var stack = fluid(16 + 2 * i);
                    var name = stack.isEmpty() ? Component.empty() : stack.getHoverName().copy().append(" ");
                    g.renderTooltip(font, name.append(stack.getAmount() + " / 8000 mB"), mouseX, mouseY);
                }
            } else if (menu.kind() == Machine.BLOCK_CUTTER) {
                if (menu.data.get(15) != 0 && isHovering(63, 54, 30, 26, mouseX, mouseY)) hint = "gui.ic2recharged.weak";
                if (isHovering(70, 34, 16, 16, mouseX, mouseY) && !menu.getSlot(7).hasItem()) hint = "gui.ic2recharged.blade";
            }
            if (hint != null) g.renderTooltip(font, Component.translatable(hint), mouseX, mouseY);
            int y = menu.kind() == Machine.CANNER ? 61 : menu.kind() == Machine.SOLID_CANNER ? 45 : 36;
            if (isHovering(menu.kind() == Machine.BLOCK_CUTTER ? 25 : 7, y, 16, 16, mouseX, mouseY))
                g.renderTooltip(font, Component.literal(menu.energy() + " / " + menu.capacity() + " EU"), mouseX, mouseY);
            return;
        }
        int boltX = switch (menu.kind()) {
            case INDUCTION_FURNACE -> 51;
            case ELECTRIC_HEAT_GENERATOR, BATCH_CRAFTER, UU_ASSEMBLY_BENCH -> 8;
            case METAL_FORMER -> 16;
            default -> menu.kind().multiOutput() ? 11 : 55;
        };
        if ((menu.kind().electric() && isHovering(boltX, menu.kind().batch() ? 44 : boltX == 8 ? 43 : menu.kind().multiOutput() ? 37 : 36, 16, 16, mouseX, mouseY))
                || (menu.kind().twoSlots() && isHovering(menu.kind().storage() ? 75 : 96, menu.kind().storage() ? 27 : 28, 32, 32, mouseX, mouseY)))
            g.renderTooltip(font, Component.literal(menu.energy() + " / " + menu.capacity() + " EU"), mouseX, mouseY);
    }
}
