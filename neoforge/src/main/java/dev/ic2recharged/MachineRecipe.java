package dev.ic2recharged;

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
    final int count;

    MachineRecipe(Machine machine, Serializer serializer, int mode, Ingredient input, int count, ItemStack result) {
        super(machine.recipes(mode), serializer, "", input, result);
        this.count = count;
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
                    ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result)
            ).apply(instance, (input, count, result) -> new MachineRecipe(machine, this, mode, input, count, result)));
            stream = StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, r -> r.ingredient,
                    ByteBufCodecs.VAR_INT, r -> r.count,
                    ItemStack.STREAM_CODEC, r -> r.result,
                    (input, count, result) -> new MachineRecipe(machine, this, mode, input, count, result));
        }

        public MapCodec<MachineRecipe> codec() { return codec; }
        public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() { return stream; }
    }
}
