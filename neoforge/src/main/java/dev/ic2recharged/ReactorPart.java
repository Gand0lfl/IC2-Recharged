package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

final class ReactorPart extends Item {
    enum Type {
        ROD, MOX, REFLECTOR, STORAGE, PLATING, VENT, SPREAD, EXCHANGER, CONDENSATOR
    }

    final Type type;
    final int limit, side, hull;
    final float modifier;
    final String depleted;

    private ReactorPart(String name, Type type, int limit, int side, int hull, float modifier) {
        super(new Properties().stacksTo(type == Type.ROD || type == Type.MOX ? 64 : 1));
        this.type = type;
        this.limit = limit;
        this.side = side;
        this.hull = hull;
        this.modifier = modifier;
        depleted = "nuclear_depleted_" + name.replace("_fuel_rod", "");
    }

    static void register(DeferredRegister.Items items) {
        for (int count : new int[]{1, 2, 4}) {
            String prefix = count == 1 ? "" : count == 2 ? "dual_" : "quad_";
            add(items, prefix + "uranium_fuel_rod", Type.ROD, 20000, count, 0);
            add(items, prefix + "mox_fuel_rod", Type.MOX, 10000, count, 0);
        }
        add(items, "neutron_reflector", Type.REFLECTOR, 30000, 0, 0);
        add(items, "thick_neutron_reflector", Type.REFLECTOR, 120000, 0, 0);
        add(items, "iridium_reflector", Type.REFLECTOR, 0, 0, 0);
        add(items, "heat_storage", Type.STORAGE, 10000, 0, 0);
        add(items, "tri_heat_storage", Type.STORAGE, 30000, 0, 0);
        add(items, "hex_heat_storage", Type.STORAGE, 60000, 0, 0);
        add(items, "heat_exchanger", Type.EXCHANGER, 2500, 12, 4);
        add(items, "reactor_heat_exchanger", Type.EXCHANGER, 5000, 0, 72);
        add(items, "component_heat_exchanger", Type.EXCHANGER, 5000, 36, 0);
        add(items, "advanced_heat_exchanger", Type.EXCHANGER, 10000, 24, 8);
        add(items, "heat_vent", Type.VENT, 1000, 6, 0);
        add(items, "reactor_heat_vent", Type.VENT, 1000, 5, 5);
        add(items, "overclocked_heat_vent", Type.VENT, 1000, 20, 36);
        add(items, "advanced_heat_vent", Type.VENT, 1000, 12, 0);
        add(items, "component_heat_vent", Type.SPREAD, 0, 4, 0);
        add(items, "rsh_condensator", Type.CONDENSATOR, 20000, 0, 0);
        add(items, "lzh_condensator", Type.CONDENSATOR, 100000, 0, 0);
        plating(items, "plating", 1000, .95f);
        plating(items, "heat_plating", 2000, .99f);
        plating(items, "containment_plating", 500, .9f);
    }

    private static void plating(DeferredRegister.Items items, String id, int capacity, float modifier) {
        items.register(id, () -> new ReactorPart(id, Type.PLATING, 0, 0, capacity, modifier));
    }

    private static void add(DeferredRegister.Items items, String id, Type type, int limit, int side, int hull) {
        items.register(id, () -> new ReactorPart(id, type, limit, side, hull, 1));
    }

    boolean rod() { return type == Type.ROD || type == Type.MOX; }

    static int wear(ItemStack stack) { return stack.getOrDefault(IC2Port.REACTOR_WEAR.get(), 0); }

    static void wear(ItemStack stack, int value) {
        if (value == 0) stack.remove(IC2Port.REACTOR_WEAR.get());
        else stack.set(IC2Port.REACTOR_WEAR.get(), value);
    }

    @Override public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level,
                                        net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (rod()) Radiation.expose(entity, 10, 100);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (limit > 0) lines.add(Component.translatable("item.ic2recharged.reactor.durability")
                .append(" " + (limit - wear(stack)) + "/" + limit));
        if (wear(stack) > 0 && (type == Type.STORAGE || type == Type.EXCHANGER || type == Type.VENT)) {
            lines.add(Component.translatable("item.ic2recharged.reactor.heatwarning.line1"));
            lines.add(Component.translatable("item.ic2recharged.reactor.heatwarning.line2"));
        }
    }

    @Override public boolean isBarVisible(ItemStack stack) { return limit > 0 && wear(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) {
        return limit == 0 ? 13 : Math.round(13f - 13f * wear(stack) / limit);
    }
    @Override public int getBarColor(ItemStack stack) {
        return net.minecraft.util.Mth.hsvToRgb(getBarWidth(stack) / 39f, 1, 1);
    }
}
