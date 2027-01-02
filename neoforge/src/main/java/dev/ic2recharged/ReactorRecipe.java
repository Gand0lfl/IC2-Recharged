package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidUtil;

final class ReactorRecipe extends ShapedRecipe {
    private ReactorRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(null), recipe.showNotification());
    }

    @Override public boolean matches(CraftingInput input, Level level) {
        if (getResultItem(null).getItem() instanceof ReactorPart p && p.rod()) {
            for (var stack : input.items()) if (ReactorPart.wear(stack) != 0) return false;
            return super.matches(input, level);
        }
        if (input.width() != 3 || input.height() != 3) return false;
        var fluid = FluidUtil.getFluidContained(input.getItem(4).copyWithCount(1));
        if (fluid.isEmpty() || !fluid.get().is(IndustrialFluids.Liquid.COOLANT.source.get())
                || fluid.get().getAmount() < 1000) return false;
        var slots = new java.util.ArrayList<>(input.items());
        slots.set(4, new ItemStack(Materials.FILLED_CELL.get()));
        return super.matches(CraftingInput.of(3, 3, slots), level);
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var rest = super.getRemainingItems(input);
        if (input.size() == 9 && input.getItem(4).getItem() instanceof FluidCell) rest.set(4, new ItemStack(Materials.CELL.get()));
        return rest;
    }

    @Override public RecipeSerializer<?> getSerializer() { return Machine.REACTOR_RECIPE.get(); }

    static final class Serializer implements RecipeSerializer<ReactorRecipe> {
        @Override public MapCodec<ReactorRecipe> codec() {
            return ShapedRecipe.Serializer.CODEC.xmap(ReactorRecipe::new, recipe -> recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ReactorRecipe> streamCodec() {
            return ShapedRecipe.Serializer.STREAM_CODEC.map(ReactorRecipe::new, recipe -> recipe);
        }
    }
}
