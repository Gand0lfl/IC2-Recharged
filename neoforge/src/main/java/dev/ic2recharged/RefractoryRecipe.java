package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidUtil;

// The recipe book displays a bucket. Experimental's Fluid:water also accepts other full containers.
final class RefractoryRecipe extends ShapedRecipe {
    private RefractoryRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(null), recipe.showNotification());
    }

    @Override public boolean matches(CraftingInput input, Level level) {
        if (input.width() != 3 || input.height() != 3) return false;
        var water = FluidUtil.getFluidContained(input.getItem(4).copyWithCount(1));
        if (water.isEmpty() || !water.get().is(Fluids.WATER) || water.get().getAmount() < 1000) return false;
        var slots = new java.util.ArrayList<>(input.items());
        slots.set(4, new ItemStack(Items.WATER_BUCKET));
        return super.matches(CraftingInput.of(3, 3, slots), level);
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var rest = super.getRemainingItems(input);
        if (input.getItem(4).getItem() instanceof FluidCell) rest.set(4, new ItemStack(Materials.CELL.get()));
        return rest;
    }

    @Override public RecipeSerializer<?> getSerializer() { return Machine.REFRACTORY_RECIPE.get(); }

    static final class Serializer implements RecipeSerializer<RefractoryRecipe> {
        @Override public MapCodec<RefractoryRecipe> codec() {
            return ShapedRecipe.Serializer.CODEC.xmap(RefractoryRecipe::new, recipe -> recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, RefractoryRecipe> streamCodec() {
            return ShapedRecipe.Serializer.STREAM_CODEC.map(RefractoryRecipe::new, recipe -> recipe);
        }
    }
}
