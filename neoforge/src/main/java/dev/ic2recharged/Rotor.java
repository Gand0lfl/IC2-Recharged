package dev.ic2recharged;

import java.util.Locale;
import net.minecraft.world.item.ItemStack;

enum Rotor {
    WOOD(5, 10800, 0.25F, 10, 60),
    BRONZE(7, 86400, 0.5F, 14, 75),
    IRON(7, 86400, 0.5F, 14, 75),
    STEEL(9, 172800, 0.75F, 17, 90),
    CARBON(11, 604800, 1, 20, 110);

    final int diameter, life, min, max;
    final float efficiency;

    Rotor(int diameter, int life, float efficiency, int min, int max) {
        this.diameter = diameter;
        this.life = life;
        this.efficiency = efficiency;
        this.min = min;
        this.max = max;
    }

    String id() { return name().toLowerCase(Locale.ROOT); }

    static Rotor of(ItemStack stack) {
        if (!stack.isEmpty())
            for (var rotor : values()) if (stack.is(Canning.item("rotor_" + rotor.id()))) return rotor;
        return null;
    }
}
