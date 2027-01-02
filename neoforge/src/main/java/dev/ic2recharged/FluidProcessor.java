package dev.ic2recharged;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

final class FluidProcessor implements IFluidHandler {
    private final MachineEntity be;
    final FluidTank input, output;
    int period, clock;
    boolean hasRecipe, sunny;

    FluidProcessor(MachineEntity be) {
        this.be = be;
        input = tank(be.machine.volume(), true);
        output = switch (be.machine) {
            case STEAM_REPRESSURIZER, SOLAR_DISTILLER -> tank(10000, false);
            case FERMENTER, LIQUID_HEAT_EXCHANGER, STIRLING_KINETIC_GENERATOR -> tank(2000, false);
            case STEAM_KINETIC_GENERATOR, CONDENSER -> tank(1000, false);
            default -> null;
        };
    }

    private FluidTank tank(int capacity, boolean inlet) {
        return new FluidTank(capacity, fluid -> !inlet || validInput(be.machine, fluid)) {
            @Override protected void onContentsChanged() { be.setChanged(); }
        };
    }

    static boolean validInput(Machine kind, FluidStack fluid) {
        if (kind.thermal()) return HeatCycle.valid(kind, fluid);
        return switch (kind) {
            case FLUID_BOTTLER -> true;
            case FERMENTER -> fluid.is(BIOMASS.source.get());
            default -> fluid.is(Fluids.WATER);
        };
    }

    public int getTanks() { return output == null ? 1 : 2; }
    public int getTankCapacity(int index) { return (index == 0 ? input : output).getCapacity(); }
    public FluidStack getFluidInTank(int index) { return (index == 0 ? input : output).getFluid(); }
    public boolean isFluidValid(int index, FluidStack fluid) { return index == 0 ? input.isFluidValid(fluid) : waterInlet(fluid); }
    private boolean waterInlet(FluidStack fluid) {
        return be.machine == Machine.STEAM_KINETIC_GENERATOR
                && (fluid.is(Fluids.WATER) || fluid.is(DISTILLED_WATER.source.get()));
    }
    public int fill(FluidStack fluid, FluidAction action) {
        return (waterInlet(fluid) ? output : input).fill(fluid, action);
    }
    private FluidTank outlet() { return be.machine == Machine.FLUID_BOTTLER ? input : output; }
    public FluidStack drain(int amount, FluidAction action) {
        return outlet() == null ? FluidStack.EMPTY : outlet().drain(amount, action);
    }
    public FluidStack drain(FluidStack fluid, FluidAction action) {
        return outlet() == null ? FluidStack.EMPTY : outlet().drain(fluid, action);
    }

    static boolean accepts(Machine kind, int slot, ItemStack stack) {
        if (kind.electric() && slot == MachineEntity.POWER)
            return MachineRates.disposableEnergy(stack) > 0 || stack.getItem() instanceof ElectricItem battery
                    && battery.transfer(stack, 1, kind == Machine.ELECTROLYZER ? 2 : 1, false, true) > 0;
        if (kind != Machine.ELECTROLYZER) {
            if (slot == 0) return FluidUtil.getFluidContained(stack.copyWithCount(1))
                    .filter(fluid -> validInput(kind, fluid)).isPresent();
            if (slot == (kind == Machine.FLUID_BOTTLER ? 7 : 2)) return Logistics.fillable(stack);
            if (slot < (kind == Machine.FLUID_BOTTLER ? 3 : kind == Machine.FERMENTER ? 5 : 4)) return false;
        }
        return kind == Machine.FLUID_BOTTLER && MachineRates.upgrade(stack)
                || stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(kind);
    }

    boolean tick() {
        boolean active;
        int first, end = 7;
        switch (be.machine) {
            case FLUID_BOTTLER -> {
                active = bottle();
                first = 3;
            }
            case ELECTROLYZER -> {
                active = electrolyze();
                first = 0;
                end = 5;
            }
            case SOLAR_DISTILLER -> {
                empty(1, true);
                distill();
                pack(2, 3, true);
                active = false;
                first = 4;
            }
            case FERMENTER -> {
                empty(1, true);
                pack(2, 3, true);
                active = ferment();
                first = 5;
            }
            default -> throw new IllegalStateException();
        }
        TransferUpgrade.tickSlots(be, first, end);
        return active;
    }

    // EmptyFullToOutput keeps an incomplete container in a single input slot.
    private boolean replace(int from, int to, ItemStack result, boolean complete, boolean execute) {
        var stack = be.getItem(from);
        if (!complete) {
            if (stack.getCount() != 1) return false;
            if (execute) be.setItem(from, result);
            return true;
        }
        var dest = be.getItem(to);
        if (!result.isEmpty() && !dest.isEmpty() && (!ItemStack.isSameItemSameComponents(result, dest)
                || dest.getCount() + result.getCount() > dest.getMaxStackSize())) return false;
        if (execute) {
            stack.shrink(1);
            if (dest.isEmpty()) be.setItem(to, result);
            else dest.grow(result.getCount());
        }
        return true;
    }

    boolean empty(int to, boolean execute) {
        if (be.getItem(0).isEmpty() || input.getSpace() == 0) return false;
        var item = FluidUtil.getFluidHandler(be.getItem(0).copyWithCount(1)).orElse(null);
        if (item == null) return false;
        int limit = be.machine == Machine.FLUID_BOTTLER ? Integer.MAX_VALUE : input.getSpace();
        var fluid = item.drain(limit, EXECUTE);
        if (fluid.isEmpty() || input.fill(fluid, SIMULATE) != fluid.getAmount()) return false;
        if (!replace(0, to, item.getContainer(), item.drain(Integer.MAX_VALUE, SIMULATE).isEmpty(), execute)) return false;
        if (execute) input.fill(fluid, EXECUTE);
        return true;
    }

    boolean pack(int from, int to, boolean execute) {
        var source = outlet();
        if (be.getItem(from).isEmpty() || source.isEmpty()) return false;
        var item = FluidUtil.getFluidHandler(be.getItem(from).copyWithCount(1)).orElse(null);
        if (item == null) return false;
        int amount = item.fill(source.getFluid().copy(), EXECUTE);
        if (amount <= 0) return false;
        boolean complete = item.fill(source.getFluid().copyWithAmount(Integer.MAX_VALUE), SIMULATE) == 0;
        if (!replace(from, to, item.getContainer(), complete, execute)) return false;
        if (execute) source.drain(amount, EXECUTE);
        return true;
    }

    private boolean bottle() {
        if (!empty(2, false) && !pack(7, 2, false)) {
            be.progress = 0;
            return false;
        }
        if (be.energy < be.rates.demand()) return false;
        be.energy -= be.rates.demand();
        if (++be.progress >= be.rates.ticks()) {
            be.progress = 0;
            for (int i = 0; i < be.rates.operations(); i++)
                if (!empty(2, true) && !pack(7, 2, true)) break;
        }
        return true;
    }

    static int period(boolean hot, boolean cold) { return hot ? 36 : cold ? 144 : 72; }

    static float sunlight(float angle, float rain, float thunder, boolean sandy, int light) {
        float sun = Math.clamp((float) Math.cos(angle) * 2F + 0.2F, 0F, 1F);
        if (!sandy) {
            sun *= 1F - rain * 5F / 16F;
            sun *= 1F - thunder * 5F / 16F;
        }
        return light / 15F * sun;
    }

    static float skyLight(MachineEntity be) {
        var world = be.getLevel();
        var above = be.getBlockPos().above();
        return !world.dimensionType().hasSkyLight() ? 0 : sunlight(world.getSunAngle(1), world.getRainLevel(1),
                world.getThunderLevel(1), world.getBiome(above).is(Tags.Biomes.IS_SANDY), world.getBrightness(LightLayer.SKY, above));
    }

    private void distill() {
        var world = be.getLevel();
        if (period == 0) {
            var biome = world.getBiome(be.getBlockPos());
            period = period(biome.is(Tags.Biomes.IS_HOT), biome.is(Tags.Biomes.IS_COLD));
            clock = ThreadLocalRandom.current().nextInt(period);
        }
        if (++clock < period) return;
        clock = 0;
        sunny = skyLight(be) > 0.5F;
        if (sunny && !input.isEmpty() && output.getSpace() > 0) {
            input.drain(1, EXECUTE);
            output.fill(new FluidStack(DISTILLED_WATER.source.get(), 1), EXECUTE);
        }
    }

    private FluidTank adjacentTank(Direction side) {
        var world = be.getLevel();
        var pos = be.getBlockPos().relative(side);
        // Experimental checks machine.tileentity.TileEntityTank, not storage.tank.TileEntityTank.
        return world.hasChunkAt(pos) && world.getBlockEntity(pos) instanceof MachineEntity target
                && target.machine == Machine.TANK ? target.logistics.tank : null;
    }

    private boolean electrolyze() {
        if (!input.isEmpty()) hasRecipe = true;
        var lower = adjacentTank(Direction.DOWN);
        var upper = adjacentTank(Direction.UP);
        var hydrogen = new FluidStack(HYDROGEN.source.get(), 26);
        var oxygen = new FluidStack(OXYGEN.source.get(), 13);
        if (input.getFluidAmount() < 40 || be.energy < 32 || lower == null || upper == null
                || lower.fill(hydrogen, SIMULATE) != 26 || upper.fill(oxygen, SIMULATE) != 13) {
            be.progress = 0;
            return false;
        }
        be.energy -= 32;
        if (++be.progress >= 200) {
            input.drain(40, EXECUTE);
            lower.fill(hydrogen, EXECUTE);
            upper.fill(oxygen, EXECUTE);
            be.progress = 0;
        }
        return true;
    }

    private boolean ferment() {
        if (be.progress >= 500) {
            var fertilizer = be.getItem(4);
            if (fertilizer.isEmpty()) be.setItem(4, new ItemStack(Materials.FERTILIZER.get()));
            else if (fertilizer.is(Materials.FERTILIZER.get()) && fertilizer.getCount() < fertilizer.getMaxStackSize())
                fertilizer.grow(1);
            be.progress = 0;
        }
        if (input.getFluidAmount() < 20 || output.getSpace() < 400) return false;
        var face = be.logistics.facing();
        var source = HeatCycle.source(be, face);
        if (source == null) return false;
        be.heat += source.drawHeat(face.getOpposite(), 100, false);
        if (be.heat >= 4000) {
            be.heat -= 4000;
            input.drain(20, EXECUTE);
            output.fill(new FluidStack(BIOGAS.source.get(), 400), EXECUTE);
            be.progress += 20;
        }
        return true;
    }
}
