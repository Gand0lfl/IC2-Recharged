package dev.ic2recharged;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static dev.ic2recharged.Machine.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

final class HeatCycle {
    private final MachineEntity be;
    private int reserve, clock, burnAmount;
    private boolean running;
    boolean flooded, venting, throttled;
    int pressure, flow, scale, received, produced;
    float temperature;
    Fluid product = Fluids.EMPTY;

    HeatCycle(MachineEntity be) {
        this.be = be;
        if (be.machine == STEAM_KINETIC_GENERATOR) clock = java.util.concurrent.ThreadLocalRandom.current().nextInt(20);
    }

    void save(CompoundTag tag) {
        tag.putInt("HeatBuffer", be.heat);
        if (be.machine == STIRLING_KINETIC_GENERATOR) tag.putInt("kUBuffer", (int) be.kinetics.ku);
        if (be.machine == STEAM_GENERATOR) {
            tag.putInt("inputmb", flow);
            tag.putInt("pressurevalve", pressure);
            tag.putFloat("systemheat", temperature);
            tag.putInt("calcification", scale);
        }
    }

    void load(CompoundTag tag) {
        be.heat = tag.getInt("HeatBuffer");
        // Experimental reads a different case than it writes.
        if (be.machine == STIRLING_KINETIC_GENERATOR) be.kinetics.ku = tag.getInt("kubuffer");
        flow = tag.getInt("inputmb");
        pressure = tag.getInt("pressurevalve");
        temperature = tag.getFloat("systemheat");
        scale = tag.getInt("calcification");
    }

    static IHeatSource source(MachineEntity be, Direction face) {
        var pos = be.getBlockPos().relative(face);
        var level = be.getLevel();
        return level.hasChunkAt(pos) ? level.getCapability(IHeatSource.CAPABILITY, pos, null) : null;
    }

    static int pull(MachineEntity be, Direction face, int amount) {
        var heater = source(be, face);
        if (heater == null) return 0;
        var side = face.getOpposite();
        int request = heater.drawHeat(side, amount, true);
        return request > 0 ? heater.drawHeat(side, request, false) : 0;
    }

    private int collect(int amount, Direction except) {
        int left = amount;
        for (var dir : Direction.values()) {
            if (dir != except) left -= pull(be, dir, left);
            if (left <= 0) break;
        }
        return amount - left;
    }

    private record Burn(int amount, int heat) {}
    private static Burn fuel(FluidStack fluid) {
        if (fluid.isEmpty()) return null;
        if (fluid.is(BIOGAS.source.get())) return new Burn(10, 32);
        var id = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        if (id.getNamespace().equals(IC2Port.MOD_ID)) return null;
        return switch (id.getPath()) {
            case "oil", "bio.ethanol" -> new Burn(10, 32);
            case "fuel" -> new Burn(5, 768);
            case "biomass" -> new Burn(20, 16);
            default -> null;
        };
    }

    static boolean valid(Machine kind, FluidStack f) {
        return switch (kind) {
            case FLUID_HEAT_GENERATOR -> Generation.valid(SEMIFLUID_GENERATOR, f);
            case LIQUID_HEAT_EXCHANGER -> f.is(Fluids.LAVA) || f.is(HOT_COOLANT.source.get());
            case STIRLING_KINETIC_GENERATOR -> f.is(Fluids.WATER);
            case STEAM_GENERATOR -> f.is(Fluids.WATER) || f.is(DISTILLED_WATER.source.get());
            case STEAM_REPRESSURIZER, CONDENSER, STEAM_KINETIC_GENERATOR -> f.is(STEAM.source.get()) || f.is(SUPERHEATED_STEAM.source.get());
            default -> false;
        };
    }

    static boolean accepts(Machine kind, int slot, ItemStack stack) {
        if (kind == SOLID_HEAT_GENERATOR)
            return slot == 0 && stack.getBurnTime(RecipeType.SMELTING) > 0
                    && FluidUtil.getFluidContained(stack.copyWithCount(1)).filter(fluid -> fluid.is(Fluids.LAVA)).isEmpty();
        if (kind == RT_HEAT_GENERATOR) return stack.is(Canning.item("nuclear_rtg_pellet"));
        if (kind == CONDENSER) {
            if (slot == 0) return Logistics.fillable(stack);
            if (slot == 1) return MachineRates.disposableEnergy(stack) > 0 || stack.getItem() instanceof ElectricItem cell
                    && cell.transfer(stack, 1, 3, false, true) > 0;
            if (slot == 2) return false;
            if (slot < 7) return stack.is(Canning.item("heat_vent"));
            if (stack.is(TRANSFORMER.get())) return true;
        } else if (kind == STEAM_KINETIC_GENERATOR) {
            if (slot == 0) return stack.is(Canning.item("steam_turbine"));
        } else {
            if (slot == 0) return FluidUtil.getFluidContained(stack.copyWithCount(1))
                    .filter(f -> kind == FLUID_HEAT_GENERATOR ? fuel(f) != null : valid(kind, f)).isPresent();
            if (slot == 2) return Logistics.fillable(stack);
            if (slot < 4) return false;
            if (slot >= 7) return stack.is(Canning.item("heat_conductor"));
        }
        return stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(kind);
    }

    private int count(int first, int end) {
        int n = 0;
        for (int i = first; i < end; i++) if (!be.getItem(i).isEmpty()) n++;
        return n;
    }

    int limit() {
        return switch (be.machine) {
            case SOLID_HEAT_GENERATOR -> 20;
            case RT_HEAT_GENERATOR -> {
                int n = count(0, 6);
                yield n == 0 ? 0 : 1 << n;
            }
            case LIQUID_HEAT_EXCHANGER -> count(7, 17) * 10;
            case FLUID_HEAT_GENERATOR -> {
                var property = fuel(be.logistics.tank.getFluid());
                yield property == null ? 0 : property.heat;
            }
            default -> 0;
        };
    }

    boolean tick() {
        var p = be.logistics.processor;
        boolean active = switch (be.machine) {
            case SOLID_HEAT_GENERATOR -> solid();
            case FLUID_HEAT_GENERATOR -> liquid(p);
            case RT_HEAT_GENERATOR -> {
                be.heat = Math.max(be.heat, limit());
                yield be.heat > 0;
            }
            case LIQUID_HEAT_EXCHANGER -> exchange(p);
            case STIRLING_GENERATOR -> be.kinetics.tick();
            case STIRLING_KINETIC_GENERATOR -> stirling(p);
            case STEAM_REPRESSURIZER -> {
                repressurize(p, ExternalSteam.FLUID);
                yield false;
            }
            case STEAM_GENERATOR -> boiler(p);
            case STEAM_KINETIC_GENERATOR -> turbine(p);
            case CONDENSER -> condense(p);
            default -> throw new IllegalStateException();
        };
        switch (be.machine) {
            case STIRLING_KINETIC_GENERATOR, LIQUID_HEAT_EXCHANGER -> TransferUpgrade.tickSlots(be, 4, 7);
            case CONDENSER -> TransferUpgrade.tickSlots(be, 7, 8);
            case STEAM_KINETIC_GENERATOR -> TransferUpgrade.tickSlots(be, 1, 2);
            default -> {}
        }
        return active;
    }

    private boolean solid() {
        int transfer = Math.min(20 - be.heat, reserve);
        be.heat += transfer;
        reserve -= transfer;
        var ash = Canning.item("ashes");
        var out = be.getItem(1);
        var stack = be.getItem(0);
        if (be.fuel <= 0 && be.heat == 0 && (out.isEmpty() || out.is(ash) && out.getCount() < out.getMaxStackSize())
                && !stack.isEmpty() && accepts(be.machine, 0, stack)) {
            var rest = stack.getCraftingRemainingItem();
            if (!rest.isEmpty() && stack.getCount() > 1) return false;
            be.fuel = be.totalFuel = stack.getBurnTime(RecipeType.SMELTING) / 4;
            stack.shrink(1);
            if (stack.isEmpty()) be.setItem(0, rest);
        }
        if (be.fuel <= 0) return false;
        reserve += 20;
        if (--be.fuel == 0 && be.getLevel().random.nextBoolean()) {
            if (out.isEmpty()) be.setItem(1, new ItemStack(ash));
            else out.grow(1);
        }
        return true;
    }

    private boolean liquid(FluidProcessor p) {
        var prop = fuel(p.input.getFluid());
        if (prop != null && prop.heat > be.heat) {
            if (++clock == 20) {
                p.input.drain(burnAmount, EXECUTE);
                clock = 0;
            }
            be.heat += prop.heat;
            running = true;
        }
        if (prop != null) burnAmount = prop.amount;
        p.empty(1, true);
        return running;
    }

    private boolean exchange(FluidProcessor p) {
        int room = limit() - be.heat;
        if (room >= 20 && !p.input.isEmpty() && p.output.getSpace() > 0) {
            var cold = p.input.getFluid().is(Fluids.LAVA) ? PAHOEHOE_LAVA : COOLANT;
            if (p.output.isEmpty() || p.output.getFluid().is(cold.source.get())) {
                int amount = room / 20;
                // Experimental's output-limited branch multiplies the free volume by 20.
                if (p.output.getSpace() < p.input.getFluidAmount() && amount > p.output.getSpace())
                    amount = p.output.getSpace() * 20;
                int used = p.input.drain(amount, EXECUTE).getAmount();
                p.output.fill(new FluidStack(cold.source.get(), used), EXECUTE);
                be.heat += used * 20;
            }
        }
        p.empty(1, true);
        p.pack(2, 3, true);
        return be.heat > 0;
    }

    private boolean stirling(FluidProcessor p) {
        p.empty(1, true);
        p.pack(2, 3, true);
        int before = be.heat;
        if (before < 1000) be.heat += collect(1000 - before, HeatPortBlock.port(be.getBlockState()));
        if (before != be.heat) be.setChanged();
        int batches = Math.min(be.heat / 4, Math.min(p.input.getFluidAmount(), p.output.getSpace()));
        // The original checks room in groups of three but credits twelve KU per batch.
        batches = Math.min(batches, (2000 - (int) be.kinetics.ku) / 3);
        if (batches <= 0) return false;
        be.heat -= batches * 4;
        be.kinetics.ku += batches * 12;
        p.input.drain(batches, EXECUTE);
        p.output.fill(new FluidStack(HOT_WATER.source.get(), batches), EXECUTE);
        return true;
    }

    // Forge 1.12 used the unqualified name "steam". Never feed our own IC2 steam back into the cycle.
    static final class ExternalSteam {
        static final Fluid FLUID = BuiltInRegistries.FLUID.keySet().stream()
                .filter(id -> id.getPath().equals("steam") && !id.getNamespace().equals(IC2Port.MOD_ID))
                .sorted().map(BuiltInRegistries.FLUID::get)
                .filter(fluid -> fluid.defaultFluidState().isSource()).findFirst().orElse(Fluids.EMPTY);
    }

    void repressurize(FluidProcessor p, Fluid steam) {
        if (steam == Fluids.EMPTY || p.input.getFluidAmount() < 10) return;
        int target = p.input.getFluidAmount() / 10;
        int before = be.heat;
        if (be.heat < target) be.heat += collect(target, null);
        int amount = p.input.getFluid().is(STEAM.source.get()) ? 16 : 32;
        var portion = new FluidStack(steam, amount);
        while (be.heat > 0 && p.input.getFluidAmount() >= 10
                && p.output.fill(portion, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) == amount) {
            be.heat--;
            p.input.drain(10, EXECUTE);
            p.output.fill(portion, EXECUTE);
        }
        if (before != be.heat) be.setChanged();
    }

    private boolean condense(FluidProcessor p) {
        p.pack(0, 2, true);
        boolean active = !p.input.isEmpty();
        if (p.output.getSpace() >= 100) {
            if (be.progress >= 10000) {
                p.output.fill(new FluidStack(DISTILLED_WATER.source.get(), 100), EXECUTE);
                be.progress -= 10000;
            }
            int vents = count(3, 7);
            if (active && be.energy >= 2 * vents) {
                be.energy -= 2 * vents;
                be.progress += p.input.drain(100 + vents * 100, EXECUTE).getAmount();
            }
        }
        return active;
    }

    private void blast(boolean rupture) {
        ElectricalExplosion.thermal((ServerLevel) be.getLevel(), be.getBlockPos(), rupture);
    }

    // Boilers distribute to any inlet. Turbines only exhaust into a condenser or a second stage.
    private int distribute(Fluid fluid, int amount, boolean turbine, boolean hot) {
        var world = be.getLevel();
        int remaining = amount;
        for (var dir : Direction.values()) {
            var pos = be.getBlockPos().relative(dir);
            if (!world.hasChunkAt(pos)) continue;
            if (turbine && (!(world.getBlockEntity(pos) instanceof MachineEntity target)
                    || target.machine != CONDENSER && !(hot && target.machine == STEAM_KINETIC_GENERATOR))) continue;
            var inlet = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, dir.getOpposite());
            if (inlet != null) remaining -= inlet.fill(new FluidStack(fluid, remaining), EXECUTE);
            if (remaining <= 0) break;
        }
        return remaining;
    }

    private boolean turbine(FluidProcessor p) {
        if (p.output.getSpace() > 0) flooded = false;
        int amount = p.input.getFluidAmount();
        if (amount == 0 || flooded || be.getItem(0).isEmpty()) {
            be.kinetics.ku = 0;
            return false;
        }
        boolean hot = p.input.getFluid().is(SUPERHEATED_STEAM.source.get());
        p.input.drain(amount, EXECUTE);
        int condensation = hot ? 0 : amount / 10;
        be.progress += condensation;
        venting = distribute(STEAM.source.get(), amount - condensation, true, hot) > 0;
        if (venting && be.getLevel().random.nextInt(10) == 0) blast(false);
        throttled = !p.output.isEmpty();
        float throttle = 1 - p.output.getFluidAmount() / 1000F;
        be.kinetics.ku = (int) (amount * (hot ? 4 : 2) * throttle);
        if (be.progress >= 100) {
            if (p.output.fill(new FluidStack(DISTILLED_WATER.source.get(), 1), EXECUTE) == 1) be.progress -= 100;
            else flooded = true;
        }
        if (clock++ >= 20) {
            clock = 0;
            // InvSlotConsumable.damage skips non-damageable items, including the stock crafting turbine.
            var rotor = be.getItem(0);
            if (be.kinetics.ku > 0 && rotor.isDamageableItem()) {
                int wear = rotor.getDamageValue() + (hot ? 1 : 2);
                if (wear >= rotor.getMaxDamage()) be.setItem(0, ItemStack.EMPTY);
                else rotor.setDamageValue(wear);
            }
        }
        return true;
    }

    private static final int[] STEPS = {1000, 100, 10, 1, -1000, -100, -10, -1, 100, 10, 1, -100, -10, -1};

    boolean adjust(int id) {
        if (id < 0 || id >= STEPS.length) return false;
        if (id < 8) flow = Math.clamp(flow + STEPS[id], 0, 1000);
        else pressure = Math.clamp(pressure + STEPS[id], 0, 300);
        be.setChanged();
        return true;
    }

    private static final float DEGREES_PER_HU = 0.0005F;
    private void warm(float hu) {
        temperature += hu * DEGREES_PER_HU;
        if (temperature > 500) blast(true);
    }

    private boolean boiler(FluidProcessor p) {
        var biome = be.getLevel().getBiome(be.getBlockPos());
        float ambient = biome.is(Tags.Biomes.IS_HOT) ? 45 : biome.is(Tags.Biomes.IS_COLD) ? 0 : 25;
        float previous = temperature;
        temperature = Math.max(ambient, temperature);
        if (scale >= 100000 || (received = collect(1200, null)) <= 0) {
            temperature = Math.max(ambient, temperature - 0.01F);
            if (temperature != previous) be.setChanged();
            return false;
        }
        produced = 0;
        product = Fluids.EMPTY;
        int max = Math.min(flow, p.input.getFluidAmount());
        if (max == 0) {
            warm(received);
            return true;
        }
        var water = p.input.getFluid().getFluid();
        float cost = 100 + pressure / 220F * 100;
        float target = 100 + pressure / 220F * 100 * 2.74F;
        float gap = target - temperature;
        float remaining = received;
        if (gap > 0.0001F) {
            int required = (int) Math.ceil(gap / DEGREES_PER_HU);
            if (received <= required) {
                warm(received);
                if (pressure == 0 && temperature < 99.9999F) {
                    product = water;
                    produced = max;
                    p.input.drain(max - distribute(water, max, false, false), EXECUTE);
                }
                return true;
            }
            warm(required);
            remaining -= required;
            gap = target - temperature;
        }
        float stored = Math.min(-gap / DEGREES_PER_HU, 1200 - received);
        int boiled = Math.min(max, (int) ((remaining + stored) / cost));
        int used = boiled;
        remaining -= boiled * cost;
        if (remaining < 0) {
            temperature = Math.max(ambient, temperature + remaining * DEGREES_PER_HU);
            gap = target - temperature;
        }
        if (gap <= -0.1001F) {
            int cooling = Math.min(20, Math.min(max, (int) (-gap / 0.1F)));
            temperature = Math.max(ambient, temperature - cooling * 0.1F);
            used = Math.max(boiled, cooling);
        }
        if (remaining > 0) warm(remaining);
        if (used <= 0) return true;
        if (water != DISTILLED_WATER.source.get()) scale += used;
        p.input.drain(used, EXECUTE);
        if (boiled <= 0) return true;
        product = (temperature >= 373.9999F ? SUPERHEATED_STEAM : STEAM).source.get();
        produced = boiled * 100;
        int lost = distribute(product, produced, false, false);
        if (lost > 0) {
            if (be.getLevel().random.nextInt(10) == 0) blast(false);
            else if (lost >= 100) p.input.fill(new FluidStack(water, lost / 100), EXECUTE);
        }
        return true;
    }
}
