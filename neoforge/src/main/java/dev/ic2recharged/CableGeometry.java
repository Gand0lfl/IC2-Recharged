package dev.ic2recharged;

import java.util.EnumMap;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** TileEntityCable.getAabbs and CableModel.generateModel use the same seven boxes. */
final class CableGeometry {
    final AABB center;
    private final EnumMap<Direction, AABB> arms = new EnumMap<>(Direction.class);
    private final VoxelShape[] shapes = new VoxelShape[64];

    CableGeometry(String family, int insulation) {
        int bareWidth = switch (family) {
            case "copper", "tin", "glass" -> 4;
            case "gold" -> 3;
            case "iron" -> 6;
            case "detector", "splitter" -> 8;
            default -> throw new IllegalArgumentException(family);
        };
        double thickness = (bareWidth + 2 * insulation) / 16.0;
        double lo = (1 - thickness) / 2;
        double hi = lo + thickness;
        center = new AABB(lo, lo, lo, hi, hi, hi);
        arms.put(Direction.DOWN,  new AABB(lo, 0, lo, hi, lo, hi));
        arms.put(Direction.UP,    new AABB(lo, hi, lo, hi, 1, hi));
        arms.put(Direction.NORTH, new AABB(lo, lo, 0, hi, hi, lo));
        arms.put(Direction.SOUTH, new AABB(lo, lo, hi, hi, hi, 1));
        arms.put(Direction.WEST,  new AABB(0, lo, lo, lo, hi, hi));
        arms.put(Direction.EAST,  new AABB(hi, lo, lo, 1, hi, hi));

        shapes[0] = Shapes.create(center);
        for (Direction side : Direction.values()) {
            int bit = 1 << side.ordinal();
            var arm = Shapes.create(arms.get(side));
            for (int mask = 0; mask < bit; mask++) shapes[mask | bit] = Shapes.or(shapes[mask], arm);
        }
    }

    AABB arm(Direction side) { return arms.get(side); }

    VoxelShape shape(int connections) { return shapes[connections]; }
}
