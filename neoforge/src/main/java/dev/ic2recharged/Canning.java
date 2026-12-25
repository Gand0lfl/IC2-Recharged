package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;

final class Canning {
    static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, id));
    }

    private record Solid(Item fill, int count, Item container, int cans, Item result) {
        boolean matches(ItemStack input, ItemStack pack) {
            return (input.isEmpty() || input.is(fill) && input.getCount() >= count)
                    && (pack.isEmpty() || pack.is(container) && pack.getCount() >= cans);
        }
    }

    private static Solid food(Item food, int cans) {
        return new Solid(food, 1, item("tin_can"), cans, item("filled_tin_can"));
    }

    private record Enrichment(Fluid liquid, int amount, Item additive, int count, IndustrialFluids.Liquid product) {
        boolean matches(ItemStack stack) {
            return product == COOLANT ? stack.is(LAPIS) : stack.is(additive);
        }
    }

    // TileEntityCanner.init, Experimental. Legacy fish metadata 0 maps to cod.
    private static final List<Solid> SOLIDS = List.of(
            new Solid(item("nuclear_uranium"), 1, item("fuel_rod"), 1, item("uranium_fuel_rod")),
            new Solid(item("nuclear_mox"), 1, item("fuel_rod"), 1, item("mox_fuel_rod")),
            food(Items.POTATO, 1), food(Items.COOKIE, 2), food(Items.MELON_SLICE, 2), food(Items.COD, 2),
            food(Items.CHICKEN, 2), food(Items.PORKCHOP, 3), food(Items.BEEF, 3), food(Items.APPLE, 4),
            food(Items.CARROT, 4), food(Items.BREAD, 5), food(Items.COOKED_COD, 5), food(Items.COOKED_CHICKEN, 6),
            food(Items.BAKED_POTATO, 6), food(Items.MUSHROOM_STEW, 6), food(Items.PUMPKIN_PIE, 6),
            food(Items.COOKED_PORKCHOP, 8), food(Items.COOKED_BEEF, 8), food(Items.CAKE, 12),
            new Solid(Items.POISONOUS_POTATO, 2, item("tin_can"), 1, item("filled_tin_can")),
            new Solid(Items.ROTTEN_FLESH, 2, item("tin_can"), 1, item("filled_tin_can")));
    private static final net.minecraft.tags.TagKey<Item> LAPIS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "dusts/lapis"));
    private static final List<Enrichment> ENRICH = List.of(
            new Enrichment(Fluids.WATER, 1000, item("milk_dust"), 1, MILK),
            new Enrichment(Fluids.WATER, 1000, item("cf_powder"), 1, CONSTRUCTION_FOAM),
            new Enrichment(Fluids.WATER, 1000, item("lapis_dust"), 8, COOLANT),
            new Enrichment(DISTILLED_WATER.source.get(), 1000, item("lapis_dust"), 1, COOLANT),
            new Enrichment(Fluids.WATER, 1000, item("bio_chaff"), 1, BIOMASS),
            new Enrichment(Fluids.WATER, 6000, Items.STICK, 1, HOT_WATER));

    private static boolean additive(ItemStack stack) {
        return ENRICH.stream().anyMatch(r -> r.matches(stack));
    }

    static boolean accepts(int mode, int slot, ItemStack stack, ItemStack other) {
        if (stack.isEmpty()) return false;
        if (mode == 0) {
            if (slot == 0) stack = stack.copyWithCount(64);
            for (var recipe : SOLIDS)
                if (slot == 0 ? recipe.matches(stack, other) : recipe.matches(other, stack)) return true;
            return false;
        }
        if (slot == 0) return mode == 3 && additive(stack);
        var handler = stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (handler == null) return false;
        if (mode != 2 && !handler.drain(Integer.MAX_VALUE, SIMULATE).isEmpty()) return true;
        if (mode != 1) for (int i = 0; i < handler.getTanks(); i++)
            if (handler.getFluidInTank(i).getAmount() < handler.getTankCapacity(i)) return true;
        return false;
    }

    // Work on copies so an obstructed output cannot consume a container or a reagent.
    private static final class Batch {
        final ItemStack input;
        ItemStack pack, output;
        int drain;
        FluidStack produce = FluidStack.EMPTY;

        Batch(MachineEntity be) {
            input = be.getItem(0).copy();
            pack = be.getItem(7).copy();
            output = be.getItem(2).copy();
        }

        boolean add(ItemStack stack) {
            if (stack.isEmpty()) return true;
            if (output.isEmpty()) output = stack;
            else if (ItemStack.isSameItemSameComponents(output, stack)
                    && output.getCount() + stack.getCount() <= output.getMaxStackSize()) output.grow(stack.getCount());
            else return false;
            return true;
        }

        boolean container(ItemStack result, boolean complete) {
            if (!complete) {
                if (pack.getCount() > 1) return false;
                pack = result;
            } else {
                if (!add(result)) return false;
                pack.shrink(1);
            }
            return true;
        }

        int fill(FluidStack fluid) {
            if (pack.isEmpty() || fluid.isEmpty()) return 0;
            var handler = pack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
            if (handler == null) return 0;
            int amount = handler.fill(fluid.copy(), EXECUTE);
            if (amount <= 0) return 0;
            boolean full = handler.fill(fluid.copyWithAmount(Integer.MAX_VALUE), SIMULATE) == 0;
            return container(handler.getContainer(), full) ? amount : 0;
        }

        boolean prepare(MachineEntity be) {
            if (be.mode == 0) {
                if (input.isEmpty() || pack.isEmpty()) return false;
                for (var r : SOLIDS) if (r.matches(input, pack)) {
                    input.shrink(r.count);
                    pack.shrink(r.cans);
                    return add(new ItemStack(r.result, r.cans));
                }
                return false;
            }
            var fluid = be.canner.input.getFluid();
            if (be.mode == 2) {
                drain = fill(fluid);
                return drain > 0;
            }
            if (be.mode == 1) {
                if (pack.isEmpty()) return false;
                var handler = pack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
                if (handler == null) return false;
                produce = fluid.isEmpty() ? handler.drain(Integer.MAX_VALUE, EXECUTE)
                        : handler.drain(fluid.copyWithAmount(Integer.MAX_VALUE), EXECUTE);
                if (produce.isEmpty() || !container(handler.getContainer(), handler.drain(Integer.MAX_VALUE, SIMULATE).isEmpty()))
                    return false;
            } else {
                for (var r : ENRICH) {
                    if (!fluid.is(r.liquid) || fluid.getAmount() < r.amount || !r.matches(input)
                            || input.getCount() < r.count) continue;
                    input.shrink(r.count);
                    drain = r.amount;
                    produce = new FluidStack(r.product.source.get(), 1000);
                    int moved;
                    while ((moved = fill(produce)) > 0) produce.shrink(moved);
                    break;
                }
                if (drain == 0) return false;
            }
            return produce.isEmpty() || be.canner.output.fill(produce, SIMULATE) == produce.getAmount();
        }

        void commit(MachineEntity be) {
            be.setItem(0, input);
            be.setItem(7, pack);
            be.setItem(2, output);
            if (drain > 0) be.canner.input.drain(drain, EXECUTE);
            if (!produce.isEmpty()) be.canner.output.fill(produce, EXECUTE);
        }
    }

    static boolean tick(MachineEntity be) {
        var batch = new Batch(be);
        if (!batch.prepare(be)) {
            be.progress = 0;
            return false;
        }
        if (be.energy < be.rates.demand()) return false;
        be.energy -= be.rates.demand();
        if (++be.progress >= be.rates.ticks()) {
            be.progress = 0;
            batch.commit(be);
            for (int i = 1; i < be.rates.operations(); i++) {
                batch = new Batch(be);
                if (!batch.prepare(be)) break;
                batch.commit(be);
            }
        }
        return true;
    }
}
