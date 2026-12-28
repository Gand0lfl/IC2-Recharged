package dev.ic2recharged;

public record BatterySpec(int capacity, int rate, int tier) {
    public static final BatterySpec RE = new BatterySpec(10_000, 100, 1);
    public static final BatterySpec ADVANCED = new BatterySpec(100_000, 256, 2);
    public static final BatterySpec ENERGY = new BatterySpec(1_000_000, 2048, 3);
    public static final BatterySpec LAPOTRON = new BatterySpec(10_000_000, 8092, 4);

    public BatterySpec {
        if (capacity <= 0 || rate <= 0 || tier < 1) throw new IllegalArgumentException();
    }

    int legacyDamage(double stored) {
        // The original item maps EU to 26 durability steps before choosing a sprite.
        return 26 - (int) (Math.clamp(stored / capacity, 0.0, 1.0) * 26);
    }

    public int textureLevel(double stored) {
        int damage = legacyDamage(stored);
        return 4 - (damage * 4 + 13) / 26;
    }

    public double transfer(double stored, double requested, int machineTier, boolean charging) {
        if (!Double.isFinite(stored) || stored < 0 || stored > capacity
                || !(requested > 0) || machineTier < tier) return 0;
        return Math.min(Math.min(requested, rate), charging ? capacity - stored : stored);
    }
}
