package dev.ic2recharged;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

final class PipeEntity extends BlockEntity {
    private static final Direction[] DIRECTIONS = Direction.values();
    final FluidTank tank;
    private int connections;
    private final byte[] covers = new byte[6];
    private final IFluidHandler[] ports = new IFluidHandler[6];

    PipeEntity(BlockPos pos, BlockState state) {
        super(FluidPipe.TYPE.get(), pos, state);
        tank = new FluidTank(((FluidPipe) state.getBlock()).capacity) {
            @Override protected void onContentsChanged() { setChanged(); }
        };
        for (var dir : DIRECTIONS) ports[dir.ordinal()] = new Port(dir);
    }

    boolean connected(Direction side) { return (connections & (1 << side.ordinal())) != 0; }

    IFluidHandler port(Direction side) { return side != null && connected(side) ? ports[side.ordinal()] : null; }

    private final class Port implements IFluidHandler {
        private final Direction side;
        private Port(Direction side) { this.side = side; }
        public int getTanks() { return 1; }
        public int getTankCapacity(int index) { return tank.getCapacity(); }
        public FluidStack getFluidInTank(int index) { return tank.getFluid(); }
        public boolean isFluidValid(int index, FluidStack fluid) { return tank.isFluidValid(index, fluid); }
        public int fill(FluidStack fluid, FluidAction action) { return connected(side) ? tank.fill(fluid, action) : 0; }
        private boolean output() { return connected(side) && covers[side.ordinal()] == 0; }
        public FluidStack drain(int amount, FluidAction action) {
            return output() ? tank.drain(amount, action) : FluidStack.EMPTY;
        }
        public FluidStack drain(FluidStack fluid, FluidAction action) {
            return output() ? tank.drain(fluid, action) : FluidStack.EMPTY;
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("connectivity", connections);
        tag.putByteArray("covers", covers.clone());
        tag.put("tank", tank.writeToNBT(provider, new CompoundTag()));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        connections = tag.getInt("connectivity") & 63;
        var saved = tag.getByteArray("covers");
        for (int i = 0; i < 6; i++) covers[i] = i < saved.length ? saved[i] : 0;
        tank.readFromNBT(provider, tag.getCompound("tank"));
    }

    private void refresh(Direction dir) {
        // A closed port still renders its cover, but has no arm or cover collision.
        boolean covered = covers[dir.ordinal()] != 0;
        int state = connected(dir) ? (covered ? 2 : 1) : (covered ? 3 : 0);
        level.setBlockAndUpdate(worldPosition, FluidPipe.connection(getBlockState(), dir, state));
        level.invalidateCapabilities(worldPosition);
        setChanged();
    }

    private void setConnection(Direction dir, boolean open) {
        if (open) connections |= 1 << dir.ordinal();
        else connections &= ~(1 << dir.ordinal());
        refresh(dir);
    }

    void connect(Direction dir, boolean open) {
        setConnection(dir, open);
        var pos = worldPosition.relative(dir);
        if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof PipeEntity next)
            next.setConnection(dir.getOpposite(), open);
    }

    boolean attach(Direction side, int type) {
        if (covers[side.ordinal()] != 0) return false;
        covers[side.ordinal()] = (byte) type;
        refresh(side);
        return true;
    }

    private void drop(int type) {
        Block.popResource(level, worldPosition, new ItemStack(type == 1 ? FluidPipe.LV.get() : FluidPipe.MV.get()));
    }

    boolean detach(Direction side) {
        int type = covers[side.ordinal()];
        if (type == 0) return false;
        drop(type);
        covers[side.ordinal()] = 0;
        refresh(side);
        return true;
    }

    void broken(BlockState next) {
        for (byte type : covers) if (type != 0) drop(type);
        if (!next.isAir() || tank.getFluidAmount() <= 1000) return;
        var fluid = tank.getFluid().getFluid();
        if (fluid == Fluids.WATER && level.dimensionType().ultraWarm()) return;
        var block = fluid.defaultFluidState().createLegacyBlock();
        if (!block.isAir()) level.setBlockAndUpdate(worldPosition, block);
    }

    private IFluidHandler neighbor(Direction side) {
        var pos = worldPosition.relative(side);
        return level.hasChunkAt(pos) ? level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side.getOpposite()) : null;
    }

    private void singles(List<IFluidHandler> targets, int count) {
        for (int i = 0; i < count; i++)
            TransferUpgrade.transferFluid(tank, targets.remove(level.random.nextInt(targets.size())), 1);
    }

    void tick() {
        if (connections == 0) return;
        // Covers run in the component tick before TileEntityFluidPipe balances its tank.
        for (var side : DIRECTIONS) {
            byte pump = covers[side.ordinal()];
            if (pump == 0 || !connected(side)) continue;
            var target = neighbor(side);
            if (target != null) TransferUpgrade.transferFluid(target, tank, pump == 1 ? 32 : 128);
        }
        if (tank.isEmpty()) return;
        int available = tank.getFluidAmount();
        var pipes = new ArrayList<IFluidHandler>(6);
        var outputs = new ArrayList<IFluidHandler>(6);
        for (var side : DIRECTIONS) {
            if (!connected(side) || covers[side.ordinal()] != 0) continue;
            var target = neighbor(side);
            if (target == null) continue;
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof PipeEntity pipe) {
                int amount = pipe.tank.getFluidAmount();
                if (amount <= tank.getFluidAmount()) {
                    available += amount;
                    pipes.add(target);
                }
            } else if (target.fill(tank.getFluid().copy(), SIMULATE) > 0) outputs.add(target);
        }

        int average = available / (pipes.size() + 1);
        int remainder = available % (pipes.size() + 1);
        for (var pipe : pipes) TransferUpgrade.transferFluid(tank, pipe, average - pipe.getFluidInTank(0).getAmount());
        if (outputs.isEmpty()) {
            singles(pipes, remainder);
            return;
        }
        int limit = Math.min(average + remainder, tank.getCapacity() / 20);
        int share = limit / outputs.size();
        if (share == 0) singles(outputs, limit);
        else for (var output : outputs) TransferUpgrade.transferFluid(tank, output, share);
    }
}
