package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

// AdvRecipe transfers the charge of one item per occupied crafting slot.
final class GearRecipe extends ShapedRecipe {
    private GearRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(null), recipe.showNotification());
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider lookup) {
        var result = super.assemble(input, lookup);
        double total = input.items().stream().mapToDouble(ElectricItem::eu).sum();
        if (result.getItem() instanceof ElectricItem item) item.chargeFromPad(result, total, Integer.MAX_VALUE);
        return result;
    }

    @Override public RecipeSerializer<?> getSerializer() { return Machine.GEAR_RECIPE.get(); }

    static final class Serializer implements RecipeSerializer<GearRecipe> {
        @Override public MapCodec<GearRecipe> codec() {
            return ShapedRecipe.Serializer.CODEC.xmap(GearRecipe::new, recipe -> recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, GearRecipe> streamCodec() {
            return ShapedRecipe.Serializer.STREAM_CODEC.map(GearRecipe::new, recipe -> recipe);
        }
    }
}
