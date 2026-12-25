package dev.ic2recharged;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

// The UU grid is absolute. CraftingInput would trim the empty border and change the recipe.
record AssemblyRecipe(List<String> pattern, ItemStack result) implements Recipe<AssemblyRecipe.Grid> {
    record Grid(List<ItemStack> slots) implements RecipeInput {
        public int size() { return slots.size(); }
        public ItemStack getItem(int i) { return slots.get(i); }
    }

    @Override public boolean matches(Grid grid, Level level) {
        if (grid.size() != 9) return false;
        var matter = Canning.item("matter");
        for (int i = 0; i < 9; i++) {
            var stack = grid.getItem(i);
            if (pattern.get(i / 3).charAt(i % 3) == 'U' ? !stack.is(matter) : !stack.isEmpty()) return false;
        }
        return true;
    }

    @Override public ItemStack assemble(Grid grid, HolderLookup.Provider registry) { return result.copy(); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registry) { return result; }
    @Override public boolean canCraftInDimensions(int w, int h) { return w == 3 && h == 3; }
    @Override public RecipeSerializer<?> getSerializer() { return Machine.ASSEMBLY_SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return Machine.ASSEMBLY.get(); }
    @Override public boolean isSpecial() { return true; }
    @Override public NonNullList<Ingredient> getIngredients() {
        var ingredients = NonNullList.<Ingredient>create();
        for (String row : pattern) for (char c : row.toCharArray())
            if (c == 'U') ingredients.add(Ingredient.of(Canning.item("matter")));
        return ingredients;
    }

    static final class Serializer implements RecipeSerializer<AssemblyRecipe> {
        private static final Codec<List<String>> PATTERN = Codec.STRING.listOf(3, 3).validate(rows ->
                rows.stream().allMatch(row -> row.matches("[ U]{3}")) && rows.stream().anyMatch(row -> row.contains("U"))
                        ? DataResult.success(rows) : DataResult.error(() -> "Expected a non-empty 3x3 UU pattern"));
        private static final MapCodec<AssemblyRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                PATTERN.fieldOf("pattern").forGetter(AssemblyRecipe::pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(AssemblyRecipe::result)
        ).apply(instance, AssemblyRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, AssemblyRecipe> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(3)), AssemblyRecipe::pattern,
                ItemStack.STREAM_CODEC, AssemblyRecipe::result, AssemblyRecipe::new);

        public MapCodec<AssemblyRecipe> codec() { return CODEC; }
        public StreamCodec<RegistryFriendlyByteBuf, AssemblyRecipe> streamCodec() { return STREAM; }
    }
}
