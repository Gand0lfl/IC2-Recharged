package dev.ic2recharged;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class CondensatorRecipe extends CustomRecipe {
    CondensatorRecipe(CraftingBookCategory category) { super(category); }

    @Override public net.minecraft.core.NonNullList<Ingredient> getIngredients() {
        return net.minecraft.core.NonNullList.of(Ingredient.EMPTY,
                Ingredient.of(Canning.item("rsh_condensator"), Canning.item("lzh_condensator")),
                Ingredient.of(Items.REDSTONE, Items.LAPIS_LAZULI));
    }

    @Override public boolean canCraftInDimensions(int w, int h) { return w * h >= 2; }
    @Override public RecipeSerializer<?> getSerializer() { return Machine.RECHARGE.get(); }
    @Override public boolean matches(CraftingInput input, Level level) {
        return !assemble(input, level.registryAccess()).isEmpty();
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider provider) {
        ItemStack component = ItemStack.EMPTY;
        int redstone = 0, lapis = 0;
        for (var stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(Items.REDSTONE)) redstone++;
            else if (stack.is(Items.LAPIS_LAZULI)) lapis++;
            else if (component.isEmpty() && stack.getItem() instanceof ReactorPart p
                    && p.type == ReactorPart.Type.CONDENSATOR) component = stack;
            else return ItemStack.EMPTY;
        }
        if (component.isEmpty() || (redstone == 0) == (lapis == 0)) return ItemStack.EMPTY;
        boolean rsh = component.is(Canning.item("rsh_condensator"));
        if (rsh && lapis > 0) return ItemStack.EMPTY;
        var result = component.copyWithCount(1);
        int amount = redstone * (rsh ? 10000 : 5000) + lapis * 40000;
        ReactorPart.wear(result, Math.max(0, ReactorPart.wear(component) - amount));
        return result;
    }
}
