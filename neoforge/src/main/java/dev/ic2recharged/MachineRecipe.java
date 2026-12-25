package dev.ic2recharged;

import java.util.List;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class MachineRecipe extends SingleItemRecipe {
    final int count, requirement, duration;
    final List<ItemStack> byproducts;

    MachineRecipe(Machine machine, Serializer serializer, int mode, Ingredient input, int count,
                  ItemStack result, List<ItemStack> byproducts, int requirement, int duration) {
        super(machine.recipes(mode), serializer, "", input, result);
        this.count = count;
        this.byproducts = byproducts;
        this.requirement = requirement;
        this.duration = duration;
    }

    // These recipes are consumed by the machine, outside the vanilla crafting book.
    @Override public boolean isSpecial() { return true; }

    @Override public boolean matches(SingleRecipeInput input, Level level) {
        return input.item().getCount() >= count && ingredient.test(input.item());
    }

    static final class Serializer implements RecipeSerializer<MachineRecipe> {
        private final MapCodec<MachineRecipe> codec;
        private final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> stream;

        Serializer(Machine machine) { this(machine, 0); }

        Serializer(Machine machine, int mode) {
            codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(r -> r.ingredient),
                    Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(r -> r.count),
                    ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result),
                    ItemStack.STRICT_CODEC.listOf(0, machine.multiOutput() ? 2 : machine == Machine.BLAST_FURNACE ? 1 : 0)
                            .optionalFieldOf("byproducts", List.of()).forGetter(r -> r.byproducts),
                    (machine == Machine.BLOCK_CUTTER ? Codec.intRange(1, 9).fieldOf("hardness")
                            : machine == Machine.BLAST_FURNACE ? Codec.intRange(1, 8000).fieldOf("air_per_tick")
                            : machine.multiOutput() ? Codec.intRange(1, machine == Machine.CENTRIFUGE ? 5000 : 8000)
                            .fieldOf(machine == Machine.CENTRIFUGE ? "min_heat" : "water") : MapCodec.unit(0))
                            .forGetter(r -> r.requirement),
                    (machine == Machine.BLAST_FURNACE ? Codec.intRange(1, 32767).fieldOf("duration") : MapCodec.unit(0))
                            .forGetter(r -> r.duration)
            ).apply(instance, (input, count, result, extras, required, duration) ->
                    new MachineRecipe(machine, this, mode, input, count, result, extras, required, duration)));
            stream = StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, r -> r.ingredient,
                    ByteBufCodecs.VAR_INT, r -> r.count,
                    ItemStack.STREAM_CODEC, r -> r.result,
                    ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(2)), r -> r.byproducts,
                    ByteBufCodecs.VAR_INT, r -> r.requirement,
                    ByteBufCodecs.VAR_INT, r -> r.duration,
                    (input, count, result, extras, required, duration) ->
                    new MachineRecipe(machine, this, mode, input, count, result, extras, required, duration));
        }

        public MapCodec<MachineRecipe> codec() { return codec; }
        public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() { return stream; }
    }
}
