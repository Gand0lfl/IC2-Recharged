package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

// The tin dust recipe uses Fluid:water, not a particular container.
final class HydrationRecipe extends ShapelessRecipe {
    private HydrationRecipe(ShapelessRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.getResultItem(null), recipe.getIngredients());
    }

    private static ItemStack remainder(ItemStack stack) {
        var item = FluidUtil.getFluidHandler(stack.copyWithCount(1)).orElse(null);
        if (item == null || item.drain(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE).getAmount() != 1000)
            return null;
        return item.getContainer();
    }

    @Override public boolean matches(CraftingInput input, Level level) {
        if (input.ingredientCount() != 2) return false;
        var slots = new java.util.ArrayList<>(input.items());
        for (int i = 0; i < slots.size(); i++) {
            if (remainder(slots.get(i)) == null) continue;
            slots.set(i, new ItemStack(Items.WATER_BUCKET));
            return super.matches(CraftingInput.of(input.width(), input.height(), slots), level);
        }
        return false;
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var rest = super.getRemainingItems(input);
        for (int i = 0; i < input.size(); i++) {
            var result = remainder(input.getItem(i));
            if (result != null) rest.set(i, result);
        }
        return rest;
    }

    @Override public RecipeSerializer<?> getSerializer() { return Machine.HYDRATION.get(); }

    static final class Serializer implements RecipeSerializer<HydrationRecipe> {
        @Override public MapCodec<HydrationRecipe> codec() {
            return new ShapelessRecipe.Serializer().codec().xmap(HydrationRecipe::new, recipe -> recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, HydrationRecipe> streamCodec() {
            return ShapelessRecipe.Serializer.STREAM_CODEC.map(HydrationRecipe::new, recipe -> recipe);
        }
    }
}
