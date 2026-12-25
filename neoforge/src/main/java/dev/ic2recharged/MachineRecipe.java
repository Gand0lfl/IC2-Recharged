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
    final int count, requirement;
    final List<ItemStack> byproducts;

    MachineRecipe(Machine machine, Serializer serializer, int mode, Ingredient input, int count,
                  ItemStack result, List<ItemStack> byproducts, int requirement) {
        super(machine.recipes(mode), serializer, "", input, result);
        this.count = count;
        this.byproducts = byproducts;
        this.requirement = requirement;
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
                    ItemStack.STRICT_CODEC.listOf(0, machine.multiOutput() ? 2 : 0)
                            .optionalFieldOf("byproducts", List.of()).forGetter(r -> r.byproducts),
                    (machine.multiOutput() ? Codec.intRange(1, machine == Machine.CENTRIFUGE ? 5000 : 8000)
                            .fieldOf(machine == Machine.CENTRIFUGE ? "min_heat" : "water") : MapCodec.unit(0))
                            .forGetter(r -> r.requirement)
            ).apply(instance, (input, count, result, extras, required) ->
                    new MachineRecipe(machine, this, mode, input, count, result, extras, required)));
            stream = StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, r -> r.ingredient,
                    ByteBufCodecs.VAR_INT, r -> r.count,
                    ItemStack.STREAM_CODEC, r -> r.result,
                    ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(2)), r -> r.byproducts,
                    ByteBufCodecs.VAR_INT, r -> r.requirement,
                    (input, count, result, extras, required) ->
                    new MachineRecipe(machine, this, mode, input, count, result, extras, required));
        }

        public MapCodec<MachineRecipe> codec() { return codec; }
        public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() { return stream; }
    }
}
