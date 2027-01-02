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
    private static final WeakHashMap<MachineEntity, MachineAudio> GEIGER = new WeakHashMap<>();
    private final String phase;
    private final WeakReference<MachineEntity> source;

    private final boolean intro;

    private MachineAudio(MachineEntity machine, String phase) {
        super(sound(machine.machine, phase), SoundSource.BLOCKS, RandomSource.create());
        this.phase = phase;
        source = new WeakReference<>(machine);
        var pos = machine.getBlockPos();
        x = pos.getX() + 0.5;
        y = pos.getY() + 0.5;
        z = pos.getZ() + 0.5;
        intro = phase.equals("start");
        looping = phase.equals("loop") || phase.startsWith("geiger_");
        volume = 0.45F;
    }

    private static SoundEvent sound(Machine machine, String phase) {
        String path = switch (machine) {
            case INDUCTION_FURNACE -> "machines.induction_furnace.induction_" + phase;
            case GEO_GENERATOR, SEMIFLUID_GENERATOR -> "generators.geothermal_loop";
            case WATER_GENERATOR -> "generators.watermill_loop";
            case WIND_GENERATOR -> "generators.wind_gen_loop";
            case NUCLEAR_REACTOR -> "generators.nuclear_reactor." +
                    (phase.equals("loop") ? "nuclear_reactor_loop" : phase);
            case GENERATOR -> "generators.generator_loop";
            case ELECTRIC_FURNACE -> "machines.electro_furnace.electro_furnace_loop";
            default -> "machines." + machine.id + "_op";
        };
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, path));
    }

    private static boolean audible(MachineEntity machine) {
        var client = Minecraft.getInstance();
        return machine != null && !machine.isRemoved() && machine.getLevel() == client.level
                && (machine.reactor == null || machine.reactor.output > 0)
                && (machine.machine == Machine.INDUCTION_FURNACE ? machine.inductionSound
                    : machine.getBlockState().getValue(MachineBlock.LIT)) && client.player != null
                && client.player.distanceToSqr(machine.getBlockPos().getCenter()) < 256;
    }

    static void update(MachineEntity machine) {
        if (!audible(machine)) return;
        var manager = Minecraft.getInstance().getSoundManager();
        if (machine.reactor != null) {
            float output = machine.reactor.output;
            String band = output < 40 ? "geiger_low_eu" : output < 80 ? "geiger_med_eu" : "geiger_high_eu";
            var counter = GEIGER.get(machine);
            if (counter == null || !band.equals(counter.phase)
                    || machine.getLevel().getGameTime() % 20 == 0 && !manager.isActive(counter)) {
                counter = new MachineAudio(machine, band);
                GEIGER.put(machine, counter);
                manager.play(counter);
            }
        }
        var loop = ACTIVE.get(machine);
        if (loop != null && ((!loop.intro && machine.getLevel().getGameTime() % 20 != 0) || manager.isActive(loop))) return;
        loop = new MachineAudio(machine, loop == null && machine.machine == Machine.INDUCTION_FURNACE ? "start" : "loop");
        ACTIVE.put(machine, loop);
        manager.play(loop);
    }

    @Override public void tick() {
        var machine = source.get();
        if (!intro && !looping) return;
        var sounds = phase.startsWith("geiger_") ? GEIGER : ACTIVE;
        if (!audible(machine) || sounds.get(machine) != this) {
            if (machine != null && !machine.isRemoved() && machine.machine == Machine.INDUCTION_FURNACE
                    && !machine.inductionSound && machine.getLevel() == Minecraft.getInstance().level)
                Minecraft.getInstance().getSoundManager().playDelayed(new MachineAudio(machine, "stop"), 1);
            sounds.remove(machine, this);
            stop();
        }
    }
}
