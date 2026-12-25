package dev.ic2recharged;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.neoforge.common.ModConfigSpec;

final class EnergyNetSettings {
    private static final ResourceKey<DamageType> ELECTRICITY = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "electricity"));

    static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue roundEnetLoss;
    static final ModConfigSpec.BooleanValue enableEnetExplosions;
    static final ModConfigSpec.BooleanValue enableEnetCableMeltdown;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("misc");
        roundEnetLoss = builder.comment("Round the total loss along each energy path down to whole EU.")
                .define("roundEnetLoss", true);
        enableEnetExplosions = builder.comment("Allow overloaded machines to explode when cable effects are enabled.")
                .define("enableEnetExplosions", true);
        enableEnetCableMeltdown = builder.comment("Enable cable meltdown, electric shocks and machine overload effects.")
                .define("enableEnetCableMeltdown", true);
        builder.pop();
        SPEC = builder.build();
    }

    static DamageSource electricity(ServerLevel level) {
        return level.damageSources().source(ELECTRICITY);
    }
}
