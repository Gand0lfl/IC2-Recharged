package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.gametest.*;
import static dev.ic2recharged.Equipment.*;
import static dev.ic2recharged.ElectricItem.eu;
import static dev.ic2recharged.TransportGameTests.recipe;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class GearGameTests {
    private static ItemStack full(String id) { return ((ElectricItem)Canning.item(id)).full(); }
    private static void wear(Player player, String family) {
        for (String part : List.of("helmet", "chestplate", "leggings", "boots")) {
            var stack = full(family + "_" + part);
            player.setItemSlot(((PowerArmor)stack.getItem()).getEquipmentSlot(), stack);
        }
    }

    @GameTest(template = "grove")
    public static void poweredCrafting(GameTestHelper test) {
        recipe(test, " A AAAABA", "drill", 1, "iron_plate", "power_unit");
        recipe(test, " AAAAABA ", "chainsaw", 1, "iron_plate", "power_unit");
        recipe(test, "ABAACAD D", "jetpack_electric", 1, "iron_casing", "advanced_circuit",
                "batbox", "minecraft:glowstone_dust");
        recipe(test, "ABACDCEFE", "quantum_helmet", 1, "reinforced_glass", "nano_helmet", "iridium",
                "lapotron_crystal", "advanced_circuit", "hazmat_helmet");
        var level = test.getLevel();
        var drill = full("drill");
        ElectricItem.use(drill, 50);
        var diamond = new ItemStack(Items.DIAMOND);
        var input = CraftingInput.of(3, 2, List.of(ItemStack.EMPTY, diamond, ItemStack.EMPTY, diamond, drill, diamond));
        var result = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value()
                .assemble(input, level.registryAccess());
        test.assertTrue(result.is(Canning.item("diamond_drill")) && eu(result) == 29950, "Upgrade keeps charge");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void chargeEquipment(GameTestHelper test) {
        var world = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4, 4, 4));
        var mfsu = TransportGameTests.machine(test, pos, Machine.MFSU);
        var helmet = new ItemStack(Canning.item("quantum_helmet"));
        var electric = (ElectricItem)helmet.getItem();
        test.assertTrue(electric.transfer(helmet, 25000, 3, true, false) == 0, "Tier four required");
        test.assertTrue(mfsu.canPlaceItem(0, helmet), "MFSU accepts helmet");
        mfsu.energy = 20000;
        mfsu.setItem(0, helmet);
        MachineEntity.tick(world, pos, mfsu.getBlockState(), mfsu);
        test.assertTrue(eu(mfsu.getItem(0)) == 12000 && mfsu.energy == 8000, "Helmet charge rate");
        test.assertTrue(!mfsu.canPlaceItem(1, mfsu.getItem(0)), "Cannot discharge equipment into MFSU");
        mfsu.setItem(0, new ItemStack(Canning.item("iridium_drill")));
        MachineEntity.tick(world, pos, mfsu.getBlockState(), mfsu);
        test.assertTrue(eu(mfsu.getItem(0)) == 1000 && mfsu.energy == 7000, "Iridium drill charge rate");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void chainsawShearing(GameTestHelper test) {
        var level = test.getLevel();
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        var saw = full("chainsaw");
        p.setItemInHand(InteractionHand.MAIN_HAND, saw);
        var sheep = new net.minecraft.world.entity.animal.Sheep(net.minecraft.world.entity.EntityType.SHEEP, level);
        sheep.setPos(test.absolutePos(new BlockPos(4, 3, 4)).getCenter());
        mode(saw, 1);
        saw.getItem().interactLivingEntity(saw, p, sheep, InteractionHand.MAIN_HAND);
        test.assertTrue(!sheep.isSheared() && eu(saw) == 30000, "Shearing disabled");
        mode(saw, 0);
        saw.getItem().interactLivingEntity(saw, p, sheep, InteractionHand.MAIN_HAND);
        test.assertTrue(sheep.isSheared() && eu(saw) == 29900, "Sheared for 100 EU");
        var pos = test.absolutePos(new BlockPos(2, 3, 2));
        var leaves = Blocks.OAK_LEAVES.defaultBlockState();
        net.minecraft.world.level.block.Block.dropResources(leaves, level, pos, null, p, saw);
        test.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new AABB(pos), drop -> drop.getItem().is(Items.OAK_LEAVES)).isEmpty(), "Sheared oak leaves");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void drillingAndSwitching(GameTestHelper test) {
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4, 4, 4));
        for (var kind : List.of(PowerTool.Kind.DRILL, PowerTool.Kind.DIAMOND_DRILL, PowerTool.Kind.IRIDIUM_DRILL, PowerTool.Kind.CHAINSAW)) {
            var tool = (PowerTool)Canning.item(kind.id());
            var stack = tool.full();
            var state = (kind.drill() ? Blocks.STONE : Blocks.OAK_LOG).defaultBlockState();
            test.assertTrue(stack.getDestroySpeed(state) == kind.speed, "Tool speed " + kind);
            tool.mineBlock(stack, level, state, pos, p);
            test.assertTrue(eu(stack) == kind.spec.capacity() - kind.cost, "Mining cost " + kind);
            test.assertTrue(tool.transfer(stack, 10, 4, false, false) == 0, "No external discharge");
        }
        var iridium = full("iridium_drill");
        p.setItemInHand(InteractionHand.MAIN_HAND, iridium);
        keys(p, MODE);
        iridium.use(level, p, InteractionHand.MAIN_HAND);
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        test.assertTrue(iridium.getEnchantmentLevel(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH)) == 1
                && iridium.getEnchantmentLevel(enchantments.getHolderOrThrow(Enchantments.FORTUNE)) == 3, "Iridium enchantments");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void poweredTapAndSaber(GameTestHelper test) {
        var level = test.getLevel();
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        var pos = test.absolutePos(new BlockPos(4, 4, 4));
        var tap = full("electric_treetap");
        p.setItemInHand(InteractionHand.MAIN_HAND, tap);
        level.setBlockAndUpdate(pos, Materials.LOG.get().defaultBlockState().setValue(RubberTree.SPOT, 1));
        for (var side : List.of(Direction.UP, Direction.SOUTH)) {
            tap.getItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter(), side, pos, false)));
            test.assertTrue(eu(tap) == (side == Direction.UP ? 10000 : 9950), "Successful extraction only");
        }
        var sword = full("nano_saber");
        p.setItemInHand(InteractionHand.MAIN_HAND, sword);
        sword.use(level, p, InteractionHand.MAIN_HAND);
        var target = new net.minecraft.world.entity.monster.Zombie(level);
        target.setItemSlot(EquipmentSlot.CHEST, full("nano_chestplate"));
        sword.getItem().hurtEnemy(sword, target, p);
        test.assertTrue(mode(sword) == 1 && eu(sword) == 157600 && eu(target.getItemBySlot(EquipmentSlot.CHEST)) == 952000, "Saber discharge");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void laserModesAndGlass(GameTestHelper test) {
        var level = test.getLevel();
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        var stack = full("mining_laser");
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        keys(p, MODE);
        for (int i = 1; i <= 8; i++) {
            stack.use(level, p, InteractionHand.MAIN_HAND);
            test.assertTrue(mode(stack) == i % 8 && eu(stack) == 300000, "Laser mode " + i);
        }
        var start = test.absolutePos(new BlockPos(2, 4, 3));
        level.setBlockAndUpdate(start.east(), GLASS.get().defaultBlockState());
        level.setBlockAndUpdate(start.east(2), Blocks.STONE.defaultBlockState());
        var shot = new MiningLaser(p, start.getCenter(), new Vec3(1, 0, 0), 1);
        test.assertTrue(p.mayBuild() && level.mayInteract(p, start.east()), "Laser requires build permission");
        test.assertTrue(shot.step(level), "Low focus crosses glass");
        test.assertTrue(level.getBlockState(start.east()).is(GLASS.get()), "Glass remains");
        test.assertTrue(!shot.step(level), "Low focus stops at stone");
        test.assertTrue(level.isEmptyBlock(start.east(2)), "Stone removed");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void jetpackThrustAndFuel(GameTestHelper test) {
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        p.setOnGround(false);
        var stack = full("jetpack_electric");
        p.setDeltaMovement(Vec3.ZERO);
        SuitControls.fly(p, stack, false, false);
        test.assertTrue(Math.abs(p.getDeltaMovement().y - .14) < 1e-6 && eu(stack) == 29992, "Electric thrust");
        p.setDeltaMovement(Vec3.ZERO);
        SuitControls.fly(p, stack, true, false);
        test.assertTrue(p.getDeltaMovement().y == 0 && eu(stack) == 29985, "Electric hover");
        var pack = PowerArmor.filledPack();
        SuitControls.fly(p, pack, false, false);
        var tank = FluidUtil.getFluidHandler(pack).orElseThrow();
        test.assertTrue(tank.getFluidInTank(0).getAmount() == 29998 && tank.fill(new FluidStack(Fluids.WATER, 1), EXECUTE) == 0,
                "Biogas consumption and filter");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void armorDamageAndFall(GameTestHelper test) {
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        wear(p, "nano");
        var boots = p.getItemBySlot(EquipmentSlot.FEET);
        p.causeFallDamage(10, 1, p.damageSources().fall());
        test.assertTrue(eu(boots) == 965000 && p.getHealth() == 20, "Nano fall cost");
        p.hurt(p.damageSources().mobAttack(new net.minecraft.world.entity.monster.Zombie(test.getLevel())), 10);
        test.assertTrue(Math.abs(p.getHealth() - 19) < .001, "Nano prevents nine damage, health " + p.getHealth());
        wear(p, "quantum");
        p.causeFallDamage(19, 1, p.damageSources().fall());
        test.assertTrue(eu(p.getItemBySlot(EquipmentSlot.FEET)) == 9820000, "Quantum fall cost");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void suitControls(GameTestHelper test) {
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        wear(p, "quantum");
        var controls = new SuitControls();
        var helmet = p.getItemBySlot(EquipmentSlot.HEAD);
        var chest = p.getItemBySlot(EquipmentSlot.CHEST);
        var boots = p.getItemBySlot(EquipmentSlot.FEET);
        p.setOnGround(true);
        p.setSprinting(true);
        keys(p, ALT | MODE | FORWARD);
        for (int i = 0; i < 10; i++) controls.update(p);
        test.assertTrue(mode(helmet) == 1 && eu(helmet) == 9999990, "Vision and toggle timer");
        test.assertTrue(eu(p.getItemBySlot(EquipmentSlot.LEGS)) == 9999000, "Sprint for ten ticks");
        p.setOnGround(false);
        p.setDeltaMovement(Vec3.ZERO);
        keys(p, JUMP | MODE | BOOST);
        controls.update(p);
        test.assertTrue(mode(chest) == 1 && eu(chest) == 9999993 && eu(boots) == 9996000, "Hover and boosted jump");
        test.assertTrue(Math.abs(p.getDeltaMovement().y - .1) < 1e-6, "Hover climb limit");
        p.setOnGround(true);
        keys(p, 0);
        controls.update(p);
        test.assertTrue(mode(chest) == 0 && eu(chest) == 9999993, "Landing clears hover");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void suitProtection(GameTestHelper test) {
        var p = test.makeMockPlayer(GameType.SURVIVAL);
        wear(p, "nano");
        test.assertTrue(Math.abs(PowerArmor.remaining(p, 10, false, false) - 1) < 1e-5
                && eu(p.getItemBySlot(EquipmentSlot.CHEST)) == 985000, "Nano absorption");
        test.assertTrue(PowerArmor.remaining(p, 10, false, true) == 10, "Bypassing nano armor");
        wear(p, "quantum");
        test.assertTrue(Hazmat.complete(p) && PowerArmor.remaining(p, 10, false, true) < 1e-5, "Quantum absorption");
        var head = p.getItemBySlot(EquipmentSlot.HEAD);
        double before = eu(head);
        p.setAirSupply(90);
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
        new SuitControls().update(p);
        test.assertTrue(!p.hasEffect(MobEffects.POISON) && p.getAirSupply() == 290 && eu(head) == before - 21000, "Quantum helmet");
        ElectricItem.drain(head, eu(head));
        test.assertTrue(!Hazmat.complete(p), "Discharged helmet");
        test.succeed();
    }
}
