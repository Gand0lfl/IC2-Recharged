package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

// IC2's @consuming flag suppresses the normal crafting remainders for tools and containers.
final class ConsumingRecipe extends ShapedRecipe {
    private ConsumingRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(null), recipe.showNotification());
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }

    @Override public RecipeSerializer<?> getSerializer() { return Machine.CONSUMING.get(); }

    static final class Serializer implements RecipeSerializer<ConsumingRecipe> {
        @Override public MapCodec<ConsumingRecipe> codec() {
            return ShapedRecipe.Serializer.CODEC.xmap(ConsumingRecipe::new, recipe -> recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ConsumingRecipe> streamCodec() {
            return ShapedRecipe.Serializer.STREAM_CODEC.map(ConsumingRecipe::new, recipe -> recipe);
        }
    }
}
