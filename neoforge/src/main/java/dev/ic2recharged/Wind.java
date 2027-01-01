package dev.ic2recharged;

import java.util.WeakHashMap;
import net.minecraft.world.level.Level;
import net.minecraft.util.RandomSource;

final class Wind {
    private static final WeakHashMap<Level, Wind> WORLDS = new WeakHashMap<>();
    private final RandomSource random = RandomSource.create();
    private int strength = 5 + random.nextInt(20), direction = random.nextInt(360), ticker;

    private static Wind of(Level level) {
        return WORLDS.computeIfAbsent(level, key -> new Wind());
    }

    static void tick(Level level) {
        Wind wind = of(level);
        if (wind.ticker++ % 128 == 0) wind.update();
    }

    private void update() {
        int up = 10 - Math.max(0, strength - 20);
        int down = 10 - Math.max(0, 10 - strength);
        if (random.nextInt(100) < up) strength++;
        else if (random.nextInt(100) < down) strength--;
        int turn = random.nextInt(3) - 1;
        if (turn == 0) return;
        direction += turn * 18;
        if (direction < 0) direction = 359 - direction;
        else if (direction > 359) direction -= 359;
    }

    // Factored solution of WindSim's cubic with a stationary maximum at sh.
    static double profile(int height, int sea, double y) {
        sea = Math.max(0, sea);
        double sh = (height + (sea < height ? sea : height * 0.5)) / 2;
        double fh = height * 1.125, scale = sh * (fh - sh);
        return Math.max(0, y * (fh - y) / scale * (1 + (y - sh) * (2 * sh - fh) / scale));
    }

    static double at(MachineEntity be) {
        var level = be.getLevel();
        return of(level).strength * profile(level.getMaxBuildHeight(), level.getSeaLevel(), be.getBlockPos().getY())
                * (level.isThundering() ? 1.5 : level.isRaining() ? 1.25 : 1) * 2.4;
    }
}
