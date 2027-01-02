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
        background = texture(switch (menu.kind) {
            case FLUID_BOTTLER -> "guibottler";
            case LIQUID_HEAT_EXCHANGER -> "guiheatsourcefluid";
            case SOLAR_DISTILLER -> "guisolardestiller";
            default -> "gui" + menu.kind.id.replace("_", "");
        });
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
        if (menu.kind == Machine.STEAM_GENERATOR && button == 0) {
            for (int id = 0; id < 14; id++) {
                int bx = id < 8 ? 92 + id % 4 * 10 : 23 + (id - 8) % 3 * 10;
                int by = id < 4 ? 162 : id < 8 ? 186 : id < 11 ? 25 : 49;
                if (isHovering(bx, by, 9, 9, x, y)) {
                    send(id);
                    return true;
                }
            }
        }
        if (menu.kind == Machine.FLUID_REGULATOR) {
            for (int i = 0; i < 10; i++) {
                int bx = i >= 8 ? 151 : 102 + i % 4 * 10;
                int by = i < 4 || i == 8 ? 44 : 68;
                if (isHovering(bx, by, i >= 8 ? 11 : 9, 9, x, y)) {
                    send(i);
                    return true;
                }
            }
        }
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
                new FluidStack(BuiltInRegistries.FLUID.byId(menu.value(7) & 65535), menu.value(6));
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        if (menu.kind.kiln() || menu.kind == Machine.SOLID_HEAT_GENERATOR || menu.kind.generator() || menu.kind.box() || menu.kind.tankDisplay() || menu.kind == Machine.PUMP || menu.kind == Machine.ITEM_BUFFER_2) {
            MachineScreen.panelBackground(g, leftPos, topPos, imageWidth, imageHeight);
            for (var slot : menu.slots) g.blit(COMMON, leftPos + slot.x - 1, topPos + slot.y - 1, 103, 7, 18, 18);
            if (menu.kind.tankDisplay() || menu.kind == Machine.PUMP) fluidPanel(g);
            if (menu.kind == Machine.COKE_KILN) {
                int h = menu.value(0);
                g.blit(COMMON, leftPos + 71, topPos + 36, 96, 80, 13, 13);
                g.blit(COMMON, leftPos + 71, topPos + 49 - h, 112, 93 - h, 13, h);
            }
            if (menu.kind == Machine.SOLID_HEAT_GENERATOR) {
                g.blit(background, leftPos + 48, topPos + 45, 47, 44, 81, 36);
                int fuel = menu.value(5);
                g.blit(COMMON, leftPos + 81, topPos + 29, 96, 80, 13, 13);
                g.blit(COMMON, leftPos + 81, topPos + 42 - fuel, 112, 93 - fuel, 13, fuel);
            }
            if (menu.kind.liquidGenerator()) {
                gauge(g, fluid(), menu.kind.volume(), 56, 16);
                g.blit(COMMON, leftPos + 106, topPos + 19, 128, 0, 32, 32);
                int filled = Math.round(24F * menu.value(1) / menu.kind.capacity);
                g.blit(COMMON, leftPos + 110, topPos + 30, 132, 43, filled, 9);
            }
            if (menu.kind == Machine.WATER_GENERATOR) {
                int h = Math.round(16F * menu.value(2) / 2000);
                g.blit(COMMON, leftPos + 82, topPos + 36, 96, 111, 14, 16);
                g.blit(COMMON, leftPos + 82, topPos + 52 - h, 110, 127 - h, 14, h);
            }
            if (menu.kind == Machine.WIND_GENERATOR) {
                int h = Math.clamp(menu.value(3), 0, 13);
                g.blit(COMMON, leftPos + 82, topPos + 45, 242, menu.value(4) == 1 ? 77 : 63, 13, 13);
                g.blit(COMMON, leftPos + 82, topPos + 58 - h, 242, 104 - h, 13, h);
            }
            if (menu.kind == Machine.RT_GENERATOR) {
                g.blit(COMMON, leftPos + 111, topPos + 28, 128, 0, 32, 32);
                g.blit(COMMON, leftPos + 115, topPos + 39, 132, 43, Math.round(24F * menu.value(1) / 20000), 9);
            }
            if (menu.kind == Machine.SOLAR_GENERATOR) {
                var sun = texture("overlay/solar_sun");
                g.blit(sun, leftPos + 81, topPos + 45, 0, 0, 14, 14, 28, 14);
                if (menu.value(0) != 0) g.blit(sun, leftPos + 81, topPos + 45, 14, 0, 14, 14, 28, 14);
            }
            return;
        }
        g.blit(background, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (menu.kind.thermal()) thermalPanel(g);
        if (menu.kind == Machine.FLUID_REGULATOR || menu.kind == Machine.FLUID_BOTTLER) fluidPanel(g);
        if (menu.kind == Machine.ELECTRIC_KINETIC_GENERATOR) {
            for (int i = 0; i < 10; i++)
                g.blit(COMMON, leftPos + 43 + i % 5 * 18, topPos + 26 + i / 5 * 18, 103, 7, 18, 18);
            int h = Math.clamp(Math.round(13F * menu.value(1) / 10000), 0, 13);
            g.blit(COMMON, leftPos + 8, topPos + 43, 96, 64, 16, 16);
            g.blit(COMMON, leftPos + 12, topPos + 57 - h, 116, 78 - h, 7, h);
        }
        if (menu.kind.turbine() && menu.value(0) == 5)
            for (int x : new int[]{44, 102}) g.blit(background, leftPos + x, topPos + 20, 176, 0, 30, 26);
        if (menu.kind.fluidProcess()) processPanel(g);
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
            boolean plain = menu.kind == Machine.FLUID_DISTRIBUTOR;
            drawLiquid(g, plain ? 29 : 33, plain ? 38 : 111, plain ? 55 : 110, plain ? 47 : 10);
        }
    }

    private FluidStack product() {
        return new FluidStack((menu.kind == Machine.FERMENTER ? IndustrialFluids.Liquid.BIOGAS
                : IndustrialFluids.Liquid.DISTILLED_WATER).source.get(), menu.value(0));
    }

    private FluidStack gas(boolean lower) {
        return new FluidStack((lower ? IndustrialFluids.Liquid.HYDROGEN : IndustrialFluids.Liquid.OXYGEN).source.get(), lower ? 26 : 13);
    }

    private void processPanel(GuiGraphics g) {
        switch (menu.kind) {
            case FLUID_BOTTLER -> {
                int w = Math.round(16F * menu.value(3) / Math.max(1, menu.value(4)));
                g.blit(background, leftPos + 61, topPos + 36, 198, 0, w, 13);
                g.blit(background, leftPos + 61, topPos + 73, 198, 0, w, 13);
                g.blit(background, leftPos + 99, topPos + 55, 198, 0, w, 13);
            }
            case SOLAR_DISTILLER -> {
                drawLiquid(g, 37, 43, 53, 18);
                liquid(g, product(), 10000, 115, 55, 17, 43);
                if (menu.value(5) != 0 && menu.value(6) > 0 && menu.value(0) < 10000)
                    g.blit(background, leftPos + 36, topPos + 26, 0, 184, 97, 29);
            }
            case FERMENTER -> {
                drawLiquid(g, 38, 49, 48, 30);
                gauge(g, product(), 2000, 125, 22);
                g.blit(background, leftPos + 42, topPos + 41, 177, 10, Math.round(menu.value(2) / 100F), 3);
                g.blit(background, leftPos + 38, topPos + 88, 177, 1, Math.round(40F * menu.value(3) / 500), 7);
            }
            case ELECTROLYZER -> {
                bolt(g, topPos + 44);
                g.blit(COMMON, leftPos + 78, topPos + 16, 8, 160, 18, 18);
                liquid(g, fluid(), 0, 79, 17, 16, 16);
                for (int i = 0; i < 5; i++) g.blit(COMMON, leftPos + 36 + i * 21, topPos + 61, 8, 160, 18, 18);
                if (menu.value(5) != 0) {
                    liquid(g, gas(true), 0, 58, 62, 16, 16);
                    liquid(g, gas(false), 0, 100, 62, 16, 16);
                    g.blit(COMMON, leftPos + 60, topPos + 36, 1, 232, 54, Math.round(23F * menu.value(3) / 200));
                }
            }
        }
    }

    private void bolt(GuiGraphics g, int bolt) {
        int h = menu.value(1);
        g.blit(COMMON, leftPos + 8, bolt - 1, 96, 64, 16, 16);
        g.blit(COMMON, leftPos + 12, bolt + 13 - h, 116, 78 - h, 7, h);
    }

    private void fluidPanel(GuiGraphics g) {
        if (menu.kind.tankDisplay()) {
            g.blit(COMMON, leftPos + 79, topPos + 35, 8, 160, 18, 18);
            drawLiquid(g, 80, 36, 16, 16);
            return;
        }
        boolean pump = menu.kind == Machine.PUMP;
        int x = pump ? 70 : 78, y = pump ? 16 : 34;
        bolt(g, topPos + (pump ? 28 : menu.kind == Machine.FLUID_BOTTLER ? 35 : 39));
        if (pump) {
            g.blit(texture("overlay/pump_arrow"), leftPos + 93, topPos + 36, 0, 0, 36, 13, 36, 13);
            g.blit(COMMON, leftPos + 31, topPos + 34, 160, 96, 32, 16);
            g.blit(COMMON, leftPos + 36, topPos + 34, 165, 112, 22 * menu.value(3) / Math.max(1, menu.value(4)), 15);
        }
        gauge(g, fluid(), menu.kind.volume(), x, y);
    }

    private void gauge(GuiGraphics g, FluidStack stack, int capacity, int x, int y) {
        g.blit(COMMON, leftPos + x, topPos + y, stack.isEmpty() ? 70 : 6, 100, 20, 55);
        if (!stack.isEmpty()) {
            liquid(g, stack, capacity, x + 4, y + 4, 12, 47);
            g.blit(COMMON, leftPos + x, topPos + y, 38, 100, 20, 55);
        }
    }

    private void drawLiquid(GuiGraphics g, int dx, int dy, int w, int h) {
        liquid(g, fluid(), menu.kind.tankDisplay() ? 0 : menu.kind.volume(), dx, dy, w, h);
    }

    private void liquid(GuiGraphics g, FluidStack stack, int capacity, int dx, int dy, int w, int h) {
        drawTank(g, stack, capacity, leftPos + dx, topPos + dy, w, h);
    }

    static void drawTank(GuiGraphics g, FluidStack stack, int capacity, int x, int y, int w, int h) {
        if (!stack.isEmpty()) {
            var ext = IClientFluidTypeExtensions.of(stack.getFluid());
            var sprite = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ext.getStillTexture(stack));
            int color = ext.getTintColor(stack);
            int pixels = capacity == 0 ? h : Math.max(1, h * stack.getAmount() / capacity);
            g.enableScissor(x, y + h - pixels, x + w, y + h);
            g.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
            for (int i = 0; i < w; i += 16) for (int j = 0; j < pixels; j += 16)
                g.blit(x + i, y + h - 16 - j, 0, 16, 16, sprite);
            g.setColor(1, 1, 1, 1);
            g.disableScissor();
        }
    }

    private FluidStack secondary() {
        return menu.value(0) == 0 ? FluidStack.EMPTY :
                new FluidStack(BuiltInRegistries.FLUID.byId(menu.value(11) & 65535), menu.value(0));
    }

    private void thermalPanel(GuiGraphics g) {
        switch (menu.kind) {
            case STEAM_REPRESSURIZER -> {
                liquid(g, fluid(), 10000, 15, 19, 38, 47);
                liquid(g, secondary(), 10000, 123, 19, 38, 47);
            }
            case FLUID_HEAT_GENERATOR -> gauge(g, fluid(), 10000, 70, 20);
            case STIRLING_KINETIC_GENERATOR, LIQUID_HEAT_EXCHANGER -> {
                liquid(g, fluid(), 2000, 19, 47, 12, 44);
                liquid(g, secondary(), 2000, 145, 47, 12, 44);
            }
            case STEAM_GENERATOR -> {
                liquid(g, fluid(), 10000, 10, 155, 75, 47);
                int heat = Math.clamp(Math.round(76F * menu.value(4) / 5000), 0, 76);
                int scale = Math.clamp(Math.round(58F * menu.value(5) / 100000), 0, 58);
                g.blit(background, leftPos + 13, topPos + 146 - heat, 177, 77 - heat, 7, heat);
                g.blit(background, leftPos + 155, topPos + 119 - scale, 187, 59 - scale, 7, scale);
            }
            case STEAM_KINETIC_GENERATOR -> {
                liquid(g, secondary(), 1000, 75, 21, 26, 26);
                if (menu.value(5) > 1) g.blit(background, leftPos + 40, topPos + 21, 176, 0, 30, 26);
            }
            case CONDENSER -> {
                bolt(g, topPos + 26);
                liquid(g, fluid(), 100000, 46, 27, 84, 33);
                liquid(g, secondary(), 1000, 46, 74, 84, 15);
                g.blit(background, leftPos + 47, topPos + 63, 1, 185, Math.min(82, menu.value(4) * 82 / 10000), 7);
            }
            default -> {}
        }
    }

    private String thermal(String key) {
        return Component.translatable("ic2recharged.thermal." + key).getString();
    }

    private void display(GuiGraphics g, String text, int x, int y, int width, int color) {
        int length = Math.max(1, font.width(text));
        float zoom = Math.min(1F, (float) width / length);
        g.pose().pushPose();
        g.pose().translate(x + width / 2F, y + 4, 0);
        g.pose().scale(zoom, zoom, 1);
        g.drawString(font, text, -length / 2, -4, color, false);
        g.pose().popPose();
    }

    private void thermalLabels(GuiGraphics g) {
        int blue = 5752026, green = 2157374;
        String heat = menu.value(3) + " / " + menu.value(2) + " hU/t";
        switch (menu.kind) {
            case STEAM_REPRESSURIZER -> {
                if (menu.value(15) == 0) {
                    display(g, thermal("noSteam"), 54, 19, 68, 0x404040);
                    display(g, thermal("found"), 54, 63, 68, 0x404040);
                }
            }
            case SOLID_HEAT_GENERATOR, RT_HEAT_GENERATOR -> display(g, heat, 49, 68, 78, blue);
            case FLUID_HEAT_GENERATOR -> {
                display(g, thermal("output") + " " + menu.value(3), 95, 33, 72, blue);
                display(g, "Max " + menu.value(2) + " hU/t", 95, 52, 72, blue);
            }
            case LIQUID_HEAT_EXCHANGER -> display(g, heat, 20, 30, 138, blue);
            case STEAM_GENERATOR -> {
                display(g, menu.value(2) + " " + thermal("bar"), 22, 37, 42, green);
                display(g, menu.value(13) + " mB/t", 66, 27, 81, green);
                String product = menu.value(13) == 0 ? "" : new FluidStack(
                        BuiltInRegistries.FLUID.byId(menu.value(14) & 65535), 1).getHoverName().getString();
                display(g, product, 66, 47, 100, green);
                display(g, menu.value(12) + " hU/t", 31, 135, 111, green);
                display(g, menu.value(3) + " mB/t", 91, 174, 59, green);
            }
            case STEAM_KINETIC_GENERATOR -> {
                String status = menu.getSlot(0).getItem().isEmpty() ? "missing" : switch (menu.value(5)) {
                    case 1 -> "flooded";
                    case 2 -> "venting";
                    case 3 -> "throttled";
                    default -> menu.value(4) > 0 ? "output" : "empty";
                };
                boolean error = status.equals("missing") || status.equals("flooded");
                display(g, thermal(status), 8, 53, 160, error ? 14946604 : green);
                if (!error) display(g, menu.value(4) + " KU/t", 8, 70, 160, green);
            }
            default -> {}
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        if (menu.kind.thermal()) thermalLabels(g);
        if (menu.kind.converter()) {
            var format = new java.text.DecimalFormat("#.#");
            g.drawString(font, Component.translatable("ic2recharged.kinetic.max", format.format(menu.value(2) / 10.0)), 41, 33, 0x404040, false);
            g.drawString(font, Component.translatable("ic2recharged.kinetic.eu", format.format(menu.value(3) / 10.0)), 41, 45, 0x404040, false);
        }
        if (menu.kind == Machine.ELECTRIC_KINETIC_GENERATOR)
            g.drawCenteredString(font, menu.value(4) + " / 1000 KU/t", 88, 68, 5752026);
        if (menu.kind.turbine()) {
            String key = switch (menu.value(0)) {
                case 1 -> "missing";
                case 2 -> "space";
                case 3 -> "weak";
                case 4 -> "biome";
                default -> "ku";
            };
            var status = Component.translatable("ic2recharged.kinetic." + key, menu.value(4));
            g.drawString(font, status, 88 - font.width(status) / 2, 52, 2157374, false);
            var stack = menu.getSlot(0).getItem();
            if (menu.value(0) == 3 || menu.value(0) == 4) {
                var hint = Component.translatable(menu.value(0) == 3 ? "ic2recharged.kinetic.height" : "ic2recharged.kinetic.biome_hint");
                g.drawString(font, hint, 88 - font.width(hint) / 2, 69, 2157374, false);
            } else if (menu.value(0) != 2 && stack.isDamageableItem()) {
                int percent = (int) (100 - (float) stack.getDamageValue() / stack.getMaxDamage() * 100);
                var health = Component.translatable("ic2recharged.kinetic.health", percent);
                g.drawString(font, health, 88 - font.width(health) / 2, 70, 2157374, false);
            }
        }
        int width = menu.kind == Machine.ITEM_BUFFER_2 || menu.kind == Machine.SOLAR_DISTILLER ? 140 : imageWidth - 12;
        float scale = Math.min(1F, (float) width / Math.max(1, font.width(title)));
        g.pose().pushPose();
        g.pose().translate(menu.kind == Machine.ITEM_BUFFER_2 || menu.kind == Machine.SOLAR_DISTILLER ? 78 : imageWidth / 2, 6, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, -font.width(title) / 2, 0, 0x404040, false);
        g.pose().popPose();
        if (menu.kind.kiln() || menu.kind.generator() || menu.kind.box() || menu.kind.tankDisplay() || menu.kind == Machine.PUMP || menu.kind == Machine.ITEM_BUFFER_2)
            g.drawString(font, playerInventoryTitle, menu.kind == Machine.IRIDIUM_STORAGE_BOX ? 89 : 8, imageHeight - 94, 0x404040, false);
        if (menu.kind == Machine.FLUID_REGULATOR) {
            g.drawString(font, menu.value(2) + " mB", 105, 57, 2157374, false);
            g.drawString(font, Component.translatable("ic2recharged.tank.mode" + menu.value(0)), 145, 57, 2157374, false);
        }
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
        if (menu.kind == Machine.STEAM_GENERATOR && isHovering(12, 69, 9, 78, x, y))
            g.renderTooltip(font, Component.literal(menu.value(4) / 10F + " °C"), x, y);
        if (menu.kind == Machine.STEAM_GENERATOR && isHovering(154, 60, 9, 60, x, y))
            g.renderTooltip(font, Component.literal(thermal("scale") + " " + menu.value(5) / 1000F + "%"), x, y);
        if (menu.kind.thermal() && menu.kind.volume() > 0) {
            boolean input = switch (menu.kind) {
                case STEAM_REPRESSURIZER -> isHovering(15, 19, 38, 47, x, y);
                case STEAM_GENERATOR -> isHovering(10, 155, 75, 47, x, y);
                case CONDENSER -> isHovering(46, 27, 84, 33, x, y);
                case FLUID_HEAT_GENERATOR -> isHovering(70, 20, 20, 55, x, y);
                case LIQUID_HEAT_EXCHANGER, STIRLING_KINETIC_GENERATOR -> isHovering(19, 47, 12, 44, x, y);
                default -> false;
            };
            boolean output = switch (menu.kind) {
                case STEAM_REPRESSURIZER -> isHovering(123, 19, 38, 47, x, y);
                case STEAM_KINETIC_GENERATOR -> isHovering(75, 21, 26, 26, x, y);
                case CONDENSER -> isHovering(46, 74, 84, 15, x, y);
                case LIQUID_HEAT_EXCHANGER, STIRLING_KINETIC_GENERATOR -> isHovering(145, 47, 12, 44, x, y);
                default -> false;
            };
            if (input || output) {
                var content = input ? fluid() : secondary();
                int capacity = input || menu.kind == Machine.STEAM_REPRESSURIZER ? menu.kind.volume() : menu.kind.volume() == 2000 ? 2000 : 1000;
                var name = content.isEmpty() ? Component.translatable("ic2recharged.tank.empty") : content.getHoverName();
                g.renderTooltip(font, java.util.List.of(name, Component.literal(content.getAmount() + " / " + capacity + " mB")),
                        java.util.Optional.empty(), x, y);
            }
        }
        if (menu.kind == Machine.SORTING_MACHINE) {
            for (int i = 0; i < 6; i++) if (isHovering(42, 18 + i * 20, 18, 18, x, y))
                g.renderTooltip(font, Component.translatable("ic2recharged.route." + (menu.value(0) == i ? "default" : "filter")), x, y);
            if (isHovering(174, 220, 13, 14, x, y))
                g.renderTooltip(font, Component.literal(menu.value(1) + " / 15000 EU"), x, y);
        }
        if (menu.kind == Machine.ELECTROLYZER && menu.value(5) != 0
                && (isHovering(57, 61, 18, 18, x, y) || isHovering(99, 61, 18, 18, x, y))) {
            boolean lower = isHovering(57, 61, 18, 18, x, y);
            var stack = gas(lower);
            g.renderTooltip(font, java.util.List.of(stack.getHoverName(), Component.literal(stack.getAmount() + " mB"),
                    Component.translatable("ic2recharged.side." + (lower ? "down" : "up"))), java.util.Optional.empty(), x, y);
        }
        if (menu.kind == Machine.SOLAR_DISTILLER && isHovering(115, 55, 17, 43, x, y)
                || menu.kind == Machine.FERMENTER && isHovering(125, 22, 20, 55, x, y)) {
            var stack = product();
            var name = stack.isEmpty() ? Component.translatable("ic2recharged.tank.empty") : stack.getHoverName();
            g.renderTooltip(font, java.util.List.of(name, Component.literal(menu.value(0) + " / "
                    + (menu.kind == Machine.FERMENTER ? 2000 : 10000) + " mB")), java.util.Optional.empty(), x, y);
        }
        if (menu.kind == Machine.FERMENTER && isHovering(41, 40, 42, 5, x, y))
            g.renderTooltip(font, Component.literal(menu.value(2) + " / 4000 hU"), x, y);
        if (menu.kind == Machine.FERMENTER && isHovering(37, 87, 42, 9, x, y))
            g.renderTooltip(font, Component.literal(menu.value(3) + " / 500 mB"), x, y);
        if (menu.kind.liquidGenerator() && isHovering(110, 30, 24, 9, x, y)
                || menu.kind == Machine.RT_GENERATOR && isHovering(115, 39, 24, 9, x, y)
                || menu.kind == Machine.ELECTRIC_KINETIC_GENERATOR && isHovering(12, 44, 7, 13, x, y))
            g.renderTooltip(font, Component.literal(menu.value(1) + " / " + menu.kind.capacity + " EU"), x, y);
        if (menu.kind.liquidGenerator() && isHovering(56, 16, 20, 55, x, y)
                || menu.kind == Machine.SOLAR_DISTILLER && isHovering(37, 43, 53, 18, x, y)
                || menu.kind == Machine.FERMENTER && isHovering(38, 49, 48, 30, x, y)
                || menu.kind == Machine.ELECTROLYZER && isHovering(78, 16, 18, 18, x, y)
                || menu.kind == Machine.FLUID_BOTTLER && isHovering(78, 34, 20, 55, x, y)
                || menu.kind.tankDisplay() && isHovering(79, 35, 18, 18, x, y)
                || menu.kind == Machine.PUMP && isHovering(70, 16, 20, 55, x, y)
                || menu.kind == Machine.FLUID_REGULATOR && isHovering(78, 34, 20, 55, x, y)) {
            var name = fluid().isEmpty() ? Component.translatable("ic2recharged.tank.empty") : fluid().getHoverName();
            g.renderTooltip(font, java.util.List.of(name, Component.literal(menu.value(6) + " / " + menu.kind.volume() + " mB")),
                    java.util.Optional.empty(), x, y);
        }
        if (menu.kind == Machine.WEIGHTED_FLUID_DISTRIBUTOR && isHovering(33, 111, 110, 10, x, y)
                || menu.kind == Machine.FLUID_DISTRIBUTOR && isHovering(29, 38, 55, 47, x, y))
            g.renderTooltip(font, Component.literal(menu.value(6) + " / 1000 mB"), x, y);
    }
}
