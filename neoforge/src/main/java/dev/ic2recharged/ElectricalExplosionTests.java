package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class ElectricalExplosionTests {
    @GameTest(template = "grove")
    public static void electricalBlastAbsorption(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4, 7, 4));
        level.setBlockAndUpdate(pos, Machine.ELECTRIC_FURNACE.block.get().defaultBlockState());
        var machine = (MachineEntity) level.getBlockEntity(pos);
        machine.setItem(MachineEntity.INPUT, new ItemStack(Items.RAW_IRON));
        level.setBlockAndUpdate(pos.east(), Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(pos.east(2), Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(pos.west(), Blocks.STONE.defaultBlockState());
        ElectricalExplosion.explode(level, pos);
        test.assertTrue(level.isEmptyBlock(pos), "Overloaded furnace survived");
        test.assertTrue(level.isEmptyBlock(pos.east()), "First glass layer should break at 2 EU blast power");
        test.assertTrue(level.getBlockState(pos.east(2)).is(Blocks.GLASS), "Second glass layer should survive");
        test.assertTrue(level.getBlockState(pos.west()).is(Blocks.STONE), "Stone should absorb the blast");
        test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty(),
                "Overloaded furnace dropped its block or inventory");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void electricalBlastEntityDamage(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4, 7, 4));
        level.setBlockAndUpdate(pos, Machine.ELECTRIC_FURNACE.block.get().defaultBlockState());
        var golem = EntityType.IRON_GOLEM.create(level);
        golem.setPos(pos.above(4).getCenter());
        level.addFreshEntity(golem);
        ElectricalExplosion.explode(level, pos);
        // Five azimuth samples at each of two elevations fall within five blocks of the target.
        test.assertTrue(golem.getHealth() == 80, "Ten rays should deal 20 damage, health is " + golem.getHealth());
        test.assertTrue(Math.abs(golem.getDeltaMovement().y - 0.4375) < 1e-6,
                "Expected vertical impulse of 10 * 0.0875 * 0.5");
        golem.discard();
        test.succeed();
    }
}
