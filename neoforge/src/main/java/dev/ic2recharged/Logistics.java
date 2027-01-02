package dev.ic2recharged;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

final class Logistics {
    private final MachineEntity be;
    final int[] ports;
    final SimpleContainer filters;
    final List<Direction> priority = new ArrayList<>(5);
    Direction route = Direction.DOWN;
    private boolean left = true;
    final FluidTank tank;
    final FluidProcessor processor;
    final Generation generation;
    final CokeKiln kiln;
    final HeatCycle cycle;
    int output, clock;
    private static final int[] STEPS = {1000, 100, 10, 1, -1000, -100, -10, -1};

    Logistics(MachineEntity be) {
        this.be = be;
        ports = be.machine.box() ? IntStream.range(0, be.machine.slots()).toArray() : switch (be.machine) {
            case COKE_KILN, COKE_KILN_HATCH -> new int[]{0};
            case STEAM_REPRESSURIZER, COKE_KILN_GRATE -> new int[0];
            case RT_HEAT_GENERATOR -> IntStream.range(0, 6).toArray();
            case LIQUID_HEAT_EXCHANGER -> IntStream.range(0, 17).filter(i -> i < 4 || i >= 7).toArray();
            case STIRLING_KINETIC_GENERATOR -> new int[]{0, 1, 2, 3};
            case STEAM_GENERATOR, STIRLING_GENERATOR -> new int[0];
            case STEAM_KINETIC_GENERATOR -> new int[]{0};
            case CONDENSER -> new int[]{0, 2, 3, 4, 5, 6};
            case SOLAR_GENERATOR, WIND_GENERATOR, WATER_GENERATOR, WIND_KINETIC_GENERATOR, WATER_KINETIC_GENERATOR -> new int[]{0};
            case MANUAL_KINETIC_GENERATOR, KINETIC_GENERATOR -> new int[0];
            case RT_GENERATOR -> IntStream.range(0, 7).toArray();
            case ELECTRIC_KINETIC_GENERATOR -> IntStream.range(0, 11).filter(i -> i != MachineEntity.POWER).toArray();
            case GEO_GENERATOR, SEMIFLUID_GENERATOR -> new int[]{1, 0, 2};
            case FLUID_BOTTLER -> new int[]{0, 7, 2};
            case ELECTROLYZER -> new int[0];
            case SOLAR_DISTILLER -> new int[]{0, 2, 1, 3};
            case FERMENTER -> new int[]{0, 2, 1, 3, 4};
            case PUMP, FLUID_REGULATOR -> new int[]{0, 2};
            case TANK, BRONZE_TANK, IRON_TANK, STEEL_TANK, IRIDIUM_TANK -> new int[0];
            case ITEM_BUFFER -> IntStream.range(0, 48).toArray();
            case ITEM_BUFFER_2, WEIGHTED_ITEM_DISTRIBUTOR -> IntStream.range(0, 9).toArray();
            case SORTING_MACHINE -> new int[]{0, 2, 6, 7, 8, 9, 10, 11, 12, 13, 14};
            default -> new int[]{0, 1};
        };
        filters = be.machine == Machine.SORTING_MACHINE ? new SimpleContainer(42) : null;
        if (be.machine == Machine.FLUID_REGULATOR) clock = java.util.concurrent.ThreadLocalRandom.current().nextInt(20);
        kiln = be.machine == Machine.COKE_KILN ? new CokeKiln(be) : null;
        generation = be.machine.generator() && !be.machine.kinetic() ? new Generation(be) : null;
        cycle = be.machine.thermal() ? new HeatCycle(be) : null;
        processor = be.machine.fluidProcess() || cycle != null && be.machine.volume() > 0 ? new FluidProcessor(be) : null;
        tank = processor != null ? processor.input : be.machine.volume() > 0 ? new FluidTank(be.machine.volume(), fluid -> generation == null || Generation.valid(be.machine, fluid)) {
            @Override protected void onContentsChanged() { be.setChanged(); }
            @Override public int fill(FluidStack fluid, FluidAction action) {
                return be.machine == Machine.PUMP || be.machine == Machine.COKE_KILN_GRATE ? 0 : super.fill(fluid, action);
            }
            @Override public FluidStack drain(int amount, FluidAction action) {
                return be.machine.reservoir() || be.machine == Machine.PUMP || be.machine == Machine.COKE_KILN_GRATE ? super.drain(amount, action) : FluidStack.EMPTY;
            }
            @Override public FluidStack drain(FluidStack fluid, FluidAction action) {
                return be.machine.reservoir() || be.machine == Machine.PUMP || be.machine == Machine.COKE_KILN_GRATE ? super.drain(fluid, action) : FluidStack.EMPTY;
            }
        } : null;
    }

    Direction facing() { return HeatPortBlock.port(be.getBlockState()); }

    IFluidHandler fluidPort(Direction side) {
        if (be.machine == Machine.COKE_KILN_GRATE) return side == facing() ? tank : null;
        if (generation != null) return tank;
        if (processor != null) return processor;
        if (be.machine.reservoir() || be.machine == Machine.PUMP) return tank;
        if (be.machine == Machine.FLUID_REGULATOR) return side != null && side != facing() ? tank : null;
        return tank != null && side != null && ((side == facing()) != (be.mode == 1)) ? tank : null;
    }

    void save(CompoundTag tag, HolderLookup.Provider registry) {
        if (kiln != null) tag.putInt("operationLength", kiln.length);
        if (cycle != null) cycle.save(tag);
        if (filters != null) {
            tag.putByte("defaultroute", (byte) route.ordinal());
            tag.put("filters", ContainerHelper.saveAllItems(new CompoundTag(), filters.getItems(), registry));
        }
        if (be.machine == Machine.FLUID_REGULATOR) tag.putInt("outputmb", output);
        if (processor != null && processor.output != null)
            tag.put("outputTank", processor.output.writeToNBT(registry, new CompoundTag()));
        if (tank != null) tag.put("fluidTank", tank.writeToNBT(registry, new CompoundTag()));
        if (!priority.isEmpty()) tag.putIntArray("priority", priority.stream().mapToInt(Direction::ordinal).toArray());
    }

    void load(CompoundTag tag, HolderLookup.Provider registry) {
        if (kiln != null) kiln.length = tag.getInt("operationLength");
        if (cycle != null) cycle.load(tag);
        if (filters != null) {
            route = Direction.from3DDataValue(tag.getByte("defaultroute"));
            filters.clearContent();
            ContainerHelper.loadAllItems(tag.getCompound("filters"), filters.getItems(), registry);
        }
        if (be.machine == Machine.FLUID_REGULATOR) output = Math.clamp(tag.getInt("outputmb"), 0, 1000);
        if (processor != null && processor.output != null)
            processor.output.readFromNBT(registry, tag.getCompound("outputTank"));
        if (tank != null) tank.readFromNBT(registry, tag.getCompound("fluidTank"));
        priority.clear();
        if (be.machine.weighted()) for (int id : tag.getIntArray("priority")) {
            var dir = Direction.from3DDataValue(id);
            if (dir != facing() && !priority.contains(dir)) priority.add(dir);
        }
    }

    boolean button(int id) {
        if (be.machine == Machine.STEAM_GENERATOR) return cycle.adjust(id);
        if (be.machine == Machine.FLUID_REGULATOR && id >= 0 && id < 10) {
            if (id < 8) output = Math.clamp(output + STEPS[id], 0, 1000);
            else be.mode = id == 8 ? 1 : 0;
        } else if (be.machine == Machine.FLUID_DISTRIBUTOR && id == 1) {
            be.mode ^= 1;
            be.getLevel().invalidateCapabilities(be.getBlockPos());
        } else if (filters != null && id >= 0 && id < 6) route = Direction.from3DDataValue(id);
        else if (be.machine.weighted() && id >= 0 && id < 30) {
            var dir = Direction.from3DDataValue(id % 6);
            if (dir == facing()) return false;
            int row = id / 6;
            int previous = priority.indexOf(dir);
            priority.remove(dir);
            if (previous != row) {
                if (row >= priority.size()) priority.add(dir);
                else priority.set(row, dir);
            }
        } else return false;
        be.setChanged();
        return true;
    }

    static boolean accepts(Machine machine, int slot, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (machine.kiln()) return machine == Machine.COKE_KILN_HATCH;
        if (machine.thermal()) return HeatCycle.accepts(machine, slot, stack);
        if (machine.kinetic()) return Kinetics.accepts(machine, slot, stack);
        if (machine.generator()) return Generation.accepts(machine, slot, stack);
        if (machine.fluidProcess()) return FluidProcessor.accepts(machine, slot, stack);
        return switch (machine) {
            case TANK -> stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(machine);
            case PUMP, FLUID_REGULATOR -> switch (slot) {
                case 0 -> machine == Machine.PUMP ? fillable(stack) : FluidUtil.getFluidContained(stack.copyWithCount(1)).isPresent();
                case 1 -> MachineRates.disposableEnergy(stack) > 0 || stack.getItem() instanceof ElectricItem battery
                        && battery.transfer(stack, 1, machine == Machine.PUMP ? 1 : 4, false, true) > 0;
                case 2 -> false;
                default -> machine == Machine.PUMP && (MachineRates.upgrade(stack)
                        || stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(machine));
            };
            case ITEM_BUFFER, ITEM_BUFFER_2 -> slot < (machine == Machine.ITEM_BUFFER ? 48 : 9)
                    || stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(machine);
            case SORTING_MACHINE -> {
                if (slot == 1) yield !stack.is(Items.REDSTONE) && (MachineRates.disposableEnergy(stack) > 0
                        || stack.getItem() instanceof ElectricItem battery && battery.transfer(stack, 1, 2, false, true) > 0);
                yield slot < 3 || slot >= 6 || stack.is(Machine.TRANSFORMER.get());
            }
            case FLUID_DISTRIBUTOR, WEIGHTED_FLUID_DISTRIBUTOR -> slot == 0 && fillable(stack);
            default -> true;
        };
    }

    static boolean fillable(ItemStack stack) {
        var handler = FluidUtil.getFluidHandler(stack.copyWithCount(1)).orElse(null);
        if (handler == null) return false;
        for (int i = 0; i < handler.getTanks(); i++)
            if (handler.getFluidInTank(i).getAmount() < handler.getTankCapacity(i)) return true;
        return false;
    }

    boolean insert(int slot, ItemStack stack, Direction side) {
        if (be.machine == Machine.COKE_KILN_HATCH && side != facing()) return false;
        if (be.machine == Machine.ITEM_BUFFER && side.getAxis().isHorizontal() && slot >= 24) return false;
        for (int port : ports) if (slot == port) return be.canPlaceItem(slot, stack);
        return false;
    }

    boolean extract(int slot, Direction side) {
        if (be.machine.kiln()) return be.machine == Machine.COKE_KILN;
        if (be.machine == Machine.WEIGHTED_ITEM_DISTRIBUTOR) return false;
        if (cycle != null) return switch (be.machine) {
            case CONDENSER -> slot == 2;
            case LIQUID_HEAT_EXCHANGER, STIRLING_KINETIC_GENERATOR -> slot == 1 || slot == 3;
            case SOLID_HEAT_GENERATOR, FLUID_HEAT_GENERATOR -> slot == 1;
            default -> false;
        };
        if (be.machine == Machine.RT_GENERATOR) return slot == 6;
        if (be.machine == Machine.ELECTRIC_KINETIC_GENERATOR) return false;
        if (be.machine.turbine()) return true;
        if (generation != null) return be.machine.liquidGenerator() ? slot == 1 || slot == 2 : slot == 0;
        if (processor != null) return switch (be.machine) {
            case FLUID_BOTTLER -> slot == 2;
            case FERMENTER -> slot == 1 || slot == 3 || slot == 4;
            case SOLAR_DISTILLER -> slot == 1 || slot == 3;
            default -> false;
        };
        if (be.machine.fluidMachine()) return slot == 2;
        if (tank != null) return slot == 1;
        if (be.machine == Machine.ITEM_BUFFER && side.getAxis().isHorizontal() && slot >= 24)
            for (int i = 0; i < 24; i++) if (!be.getItem(i).isEmpty()) return false;
        for (int port : ports) if (slot == port) return true;
        return false;
    }

    int comparator() {
        if (be.machine == Machine.FLUID_BOTTLER) return be.progress * 15 / be.rates.ticks();
        if (be.machine == Machine.TANK) return tank.isEmpty() ? 0 : 1 + 14 * tank.getFluidAmount() / tank.getCapacity();
        int used = 0;
        for (int slot : ports) used += fullness(be.getItem(slot));
        if (filters != null) used += fullness(be.getItem(1));
        return used == 0 ? 0 : 1 + used * 14 / (64 * (ports.length + (filters == null ? 0 : 1)));
    }

    private static int fullness(ItemStack stack) {
        return stack.isEmpty() ? 0 : Math.min(64, stack.getCount() * 64 / stack.getMaxStackSize());
    }

    void tick() {
        if (be.machine.weighted() && priority.remove(facing())) be.setChanged();
        switch (be.machine) {
            case TANK -> TransferUpgrade.tickSlots(be, 0, 4);
            case ITEM_BUFFER -> {
                boolean a = !be.getItem(48).isEmpty(), b = !be.getItem(49).isEmpty();
                if (!a && !b) return;
                if (!a || !b) left = a;
                int index = left ? 48 : 49;
                TransferUpgrade.tickSlots(be, index, index + 1);
                if (a && b) left = !left;
            }
            case ITEM_BUFFER_2 -> TransferUpgrade.tickSlots(be, 9, 13);
            case SORTING_MACHINE -> sort();
            case WEIGHTED_ITEM_DISTRIBUTOR -> distribute();
            case FLUID_DISTRIBUTOR, WEIGHTED_FLUID_DISTRIBUTOR -> moveFluid();
            default -> throw new IllegalStateException();
        }
    }

    private IItemHandler neighbor(Direction dir, Direction side) {
        var pos = be.getBlockPos().relative(dir);
        var level = be.getLevel();
        return level.hasChunkAt(pos) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) : null;
    }

    int neighbors() {
        int mask = 0;
        for (var dir : TransferUpgrade.ORDER) if (neighbor(dir, dir) != null) mask |= 1 << dir.ordinal();
        return mask;
    }

    // StackUtil.checkItemEquality ignores charge and wear, but checks other item data.
    static boolean matches(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty() || !a.is(b.getItem())) return false;
        if (ItemStack.isSameItemSameComponents(a, b)) return true;
        var x = a.copy();
        var y = b.copy();
        x.remove(IC2Port.EU.get());
        y.remove(IC2Port.EU.get());
        x.remove(DataComponents.DAMAGE);
        y.remove(DataComponents.DAMAGE);
        return ItemStack.isSameItemSameComponents(x, y);
    }

    private boolean listed(ItemStack stack) {
        for (var sample : filters.getItems()) if (matches(sample, stack)) return true;
        return false;
    }

    private static int offer(IItemHandler target, ItemStack stack, int count, boolean simulate) {
        return count - ItemHandlerHelper.insertItem(target, stack.copyWithCount(count), simulate).getCount();
    }

    private void sort() {
        for (int slot : ports) {
            if (be.energy < 20) return;
            var stack = be.getItem(slot);
            if (stack.isEmpty()) continue;
            for (var dir : TransferUpgrade.ORDER) {
                // TileEntitySortingMachine passes inv.dir itself, unlike the weighted distributor.
                var target = neighbor(dir, dir);
                if (target == null) continue;
                if (dir == route) {
                    if (listed(stack)) continue;
                    if (offer(target, stack, 1, false) > 0) {
                        stack.shrink(1);
                        be.energy -= 20;
                    }
                    break;
                }
                for (int i = 0; i < 7; i++) {
                    var sample = filters.getItem(dir.ordinal() * 7 + i);
                    int n = sample.getCount();
                    if (n > stack.getCount() || !matches(sample, stack) || be.energy < n * 20) continue;
                    if (offer(target, stack, n, true) == n) {
                        int sent = offer(target, stack, n, false);
                        stack.shrink(sent);
                        be.energy -= 20 * sent;
                    }
                    break;
                }
                if (stack.isEmpty()) break;
            }
        }
    }

    private void distribute() {
        boolean changed = false;
        for (var dir : priority) {
            var target = neighbor(dir, dir.getOpposite());
            if (target == null) continue;
            boolean empty = true;
            for (int slot : ports) {
                var stack = be.getItem(slot);
                if (stack.isEmpty() || offer(target, stack, stack.getCount(), true) <= 0) continue;
                stack.shrink(offer(target, stack, stack.getCount(), false));
                empty &= stack.isEmpty();
                changed = true;
            }
            // Experimental only updates empty for slots accepted by this receiver.
            if (changed && empty) break;
        }
        if (changed) be.setChanged();
    }

    void consume(int amount) {
        tank.setFluid(tank.getFluid().copyWithAmount(tank.getFluidAmount() - amount));
        be.setChanged();
    }

    // EmptyFullToOutput keeps an incomplete single container in the input.
    private void fillContainer() {
        int destination = be.machine == Machine.PUMP ? 2 : 1;
        var input = be.getItem(0);
        if (input.isEmpty()) return;
        var handler = FluidUtil.getFluidHandler(input.copyWithCount(1)).orElse(null);
        if (handler == null) return;
        int filled = handler.fill(tank.getFluid().copy(), EXECUTE);
        if (filled <= 0) return;
        var result = handler.getContainer();
        if (handler.fill(tank.getFluid().copyWithAmount(Integer.MAX_VALUE), IFluidHandler.FluidAction.SIMULATE) > 0) {
            if (input.getCount() > 1) return;
            be.setItem(0, result);
        } else {
            var output = be.getItem(destination);
            if (!output.isEmpty() && (!ItemStack.isSameItemSameComponents(output, result)
                    || output.getCount() + result.getCount() > output.getMaxStackSize())) return;
            input.shrink(1);
            if (output.isEmpty()) be.setItem(destination, result);
            else output.grow(result.getCount());
        }
        consume(filled);
    }

    boolean runMachine() {
        if (be.machine == Machine.PUMP) {
            boolean active = Pump.tick(be, tank, facing());
            if (!tank.isEmpty()) fillContainer();
            TransferUpgrade.tickSlots(be, 3, 7);
            return active;
        }
        drainContainer();
        if (clock++ % 20 != 0 && be.mode == 0) return be.getBlockState().getValue(MachineBlock.LIT);
        if (output == 0 || be.energy < 10 || tank.isEmpty()) return false;
        var pos = be.getBlockPos().relative(facing());
        var world = be.getLevel();
        if (!world.hasChunkAt(pos)) return false;
        var target = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, facing().getOpposite());
        int amount = Math.min(output, tank.getFluidAmount());
        if (target == null || target.fill(tank.getFluid().copyWithAmount(amount), EXECUTE) <= 0) return false;
        // Experimental charges for and removes the entire dose even on partial acceptance.
        consume(amount);
        be.energy -= 10;
        return true;
    }

    void drainContainer() {
        var input = be.getItem(0);
        if (input.isEmpty() || tank.getSpace() == 0) return;
        var item = FluidUtil.getFluidHandler(input.copyWithCount(1)).orElse(null);
        if (item == null) return;
        var fluid = item.drain(tank.getSpace(), IFluidHandler.FluidAction.SIMULATE);
        int amount = tank.fill(fluid, IFluidHandler.FluidAction.SIMULATE);
        if (amount == 0) return;
        var drained = item.drain(amount, EXECUTE);
        var result = item.getContainer();
        if (!item.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE).isEmpty()) {
            if (input.getCount() > 1) return;
            be.setItem(0, result);
        } else {
            var out = be.getItem(2);
            if (!out.isEmpty() && (!ItemStack.isSameItemSameComponents(out, result)
                    || out.getCount() + result.getCount() > out.getMaxStackSize())) return;
            input.shrink(1);
            if (out.isEmpty()) be.setItem(2, result);
            else out.grow(result.getCount());
        }
        tank.fill(drained, EXECUTE);
    }

    private void moveFluid() {
        if (tank.isEmpty()) return;
        fillContainer();
        if (tank.isEmpty()) return;
        if (be.machine == Machine.FLUID_DISTRIBUTOR) {
            splitFluid();
            return;
        }
        for (var dir : priority) {
            if (tank.isEmpty()) break;
            var pos = be.getBlockPos().relative(dir);
            if (!be.getLevel().hasChunkAt(pos)) continue;
            var target = be.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, dir.getOpposite());
            if (target != null) {
                int amount = target.fill(tank.getFluid().copy(), EXECUTE);
                if (amount > 0) consume(amount);
            }
        }
    }

    private void splitFluid() {
        var receivers = new java.util.EnumMap<Direction, IFluidHandler>(Direction.class);
        int accepted = 0;
        var level = be.getLevel();
        for (var dir : Direction.values()) {
            if ((dir == facing()) != (be.mode == 1)) continue;
            var pos = be.getBlockPos().relative(dir);
            if (!level.hasChunkAt(pos)) continue;
            var target = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, dir.getOpposite());
            if (target == null) continue;
            if (be.mode == 1) {
                consume(target.fill(tank.getFluid().copy(), EXECUTE));
                return;
            }
            int amount = target.fill(tank.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE);
            if (amount > 0) {
                receivers.put(dir, target);
                accepted += amount;
            }
        }
        while (!receivers.isEmpty() && accepted > 0 && !tank.isEmpty()) {
            int share = Math.min(accepted, tank.getFluidAmount()) / receivers.size();
            var it = receivers.values().iterator();
            while (it.hasNext() && !tank.isEmpty() && accepted > 0) {
                int offered = Math.min(share == 0 ? accepted : share, tank.getFluidAmount());
                int sent = it.next().fill(tank.getFluid().copyWithAmount(offered), EXECUTE);
                if (sent > 0) consume(sent);
                accepted -= sent;
                if (sent < offered) it.remove();
            }
            if (share == 0) break;
        }
    }
}
