package dev.ic2recharged;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class MachineAudio extends AbstractTickableSoundInstance {
    private static final WeakHashMap<MachineEntity, MachineAudio> ACTIVE = new WeakHashMap<>();
    private final WeakReference<MachineEntity> source;

    private MachineAudio(MachineEntity machine) {
        super(sound(machine.machine), SoundSource.BLOCKS, RandomSource.create());
        source = new WeakReference<>(machine);
        var pos = machine.getBlockPos();
        x = pos.getX() + 0.5;
        y = pos.getY() + 0.5;
        z = pos.getZ() + 0.5;
        looping = true;
        volume = 0.45F;
    }

    private static SoundEvent sound(Machine machine) {
        String path = switch (machine) {
            case GENERATOR -> "generators.generator_loop";
            case ELECTRIC_FURNACE -> "machines.electro_furnace.electro_furnace_loop";
            default -> "machines." + machine.id + "_op";
        };
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, path));
    }

    private static boolean audible(MachineEntity machine) {
        var client = Minecraft.getInstance();
        return machine != null && !machine.isRemoved() && machine.getLevel() == client.level
                && machine.getBlockState().getValue(MachineBlock.LIT) && client.player != null
                && client.player.distanceToSqr(machine.getBlockPos().getCenter()) < 256;
    }

    static void update(MachineEntity machine) {
        if (!audible(machine)) return;
        var manager = Minecraft.getInstance().getSoundManager();
        var loop = ACTIVE.get(machine);
        if (loop != null && (machine.getLevel().getGameTime() % 20 != 0 || manager.isActive(loop))) return;
        loop = new MachineAudio(machine);
        ACTIVE.put(machine, loop);
        manager.play(loop);
    }

    @Override public void tick() {
        var machine = source.get();
        if (!audible(machine) || ACTIVE.get(machine) != this) {
            ACTIVE.remove(machine, this);
            stop();
        }
    }
}
