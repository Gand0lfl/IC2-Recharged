package dev.ic2recharged;

enum Ore {
    TIN("tin_ore", 25, 6, 40),
    LEAD("lead_ore", 8, 4, 64),
    URANIUM("uranium_ore", 20, 3, 64);

    final String id;
    final int count, size, maxY;

    Ore(String id, int count, int size, int maxY) {
        this.id = id;
        this.count = count;
        this.size = size;
        this.maxY = maxY;
    }

    int attempts(int baseHeight, double gaussian) {
        double mean = count * baseHeight / 64.0;
        return Math.max(0, (int) Math.round(mean + Math.sqrt(mean) * gaussian));
    }

    int ceiling(int baseHeight) {
        return Math.max(1, maxY * baseHeight / 64);
    }
}
