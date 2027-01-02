package dev.ic2recharged;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// One server-side step per tick, with client-visible particles along the segment.
final class MiningLaser {
    private static final Map<ServerLevel, List<MiningLaser>> SHOTS = new WeakHashMap<>();
    private static final int[] COST = {1250, 100, 5000, 0, 2500, 10000, 5000, 7500};
    private final Player owner;
    private final Vec3 direction;
    private final int mode;
    private Vec3 position;
    private float power;
    private int age;

    MiningLaser(Player owner, Vec3 start, Vec3 direction, int mode) {
        this.owner = owner;
        this.direction = direction.normalize();
        this.position = start.add(this.direction.scale(.2));
        this.mode = mode;
        power = switch (mode) {
            case 2 -> 20;
            case 4 -> 8;
            case 5, 6 -> 12;
            default -> 5;
        };
    }

    private static void launch(Player owner, Vec3 start, Vec3 dir, int mode) {
        SHOTS.computeIfAbsent((ServerLevel)owner.level(), key -> new ArrayList<>())
                .add(new MiningLaser(owner, start, dir, mode));
    }

    static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) SHOTS.remove(level);
    }

    static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var shots = SHOTS.remove(level);
            if (shots == null) return;
            for (var shot : shots) if (shot.step(level))
                SHOTS.computeIfAbsent(level, key -> new ArrayList<>()).add(shot);
        }
    }

    static boolean fire(Player player, ItemStack stack) {
        int mode = Equipment.mode(stack) & 7;
        if (!ElectricItem.use(stack, COST[mode])) return false;
        if (mode == 3 || mode == 7) return true;
        var start = player.getEyePosition();
        var look = player.getLookAngle();
        if (mode == 5) {
            Vec3 right = look.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() < 1e-4) {
                double angle = Math.toRadians(player.getYRot()) - Math.PI / 2;
                right = new Vec3(Math.sin(angle), 0, -Math.cos(angle));
            } else right = right.normalize();
            Vec3 up = right.cross(look);
            for (int r = -2; r <= 2; r++) for (int u = -2; u <= 2; u++)
                launch(player, start, look.scale(8).add(right.scale(r)).add(up.scale(u)), mode);
        } else launch(player, start, look, mode);
        Equipment.sound(player, "mining_laser.mining_laser" + switch (mode) {
            case 1 -> "_low_focus";
            case 2 -> "_long_range";
            case 5 -> "_scatter";
            case 6 -> "_explosive";
            default -> "";
        });
        return true;
    }

    static InteractionResult aligned(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        int mode = Equipment.mode(ctx.getItemInHand());
        var dir = player.getLookAngle();
        boolean vertical = Math.abs(dir.y) >= 1 / Math.sqrt(2);
        if (vertical && mode == 3) return InteractionResult.FAIL;
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!ElectricItem.use(ctx.getItemInHand(), 3000)) return InteractionResult.FAIL;
        var center = ctx.getClickedPos().getCenter();
        var eye = player.getEyePosition();
        var start = vertical ? new Vec3(center.x, eye.y, center.z) : new Vec3(eye.x, center.y, eye.z);
        var aim = vertical ? new Vec3(0, dir.y, 0) : new Vec3(dir.x, 0, dir.z);
        int radius = mode == 7 ? 1 : 0;
        for (int a = -radius; a <= radius; a++) for (int b = -radius; b <= radius; b++) {
            Vec3 origin = vertical ? start.add(a, 0, b) : Math.abs(dir.z) > Math.abs(dir.x)
                    ? start.add(a, b, 0) : start.add(0, b, a);
            launch(player, origin, aim, mode);
        }
        Equipment.sound(player, "mining_laser.mining_laser");
        return InteractionResult.CONSUME;
    }

    boolean step(ServerLevel level) {
        if (owner.isRemoved() || owner.level() != level || !level.hasChunkAt(BlockPos.containing(position))) return false;
        if (power <= 0 || mode == 1 && age >= 4) return finish(level);
        age++;
        Vec3 end = position.add(direction);
        var hit = level.clip(new ClipContext(position, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner) {
            @Override public VoxelShape getBlockShape(BlockState state, BlockGetter world, BlockPos pos) {
                // A step can start inside glass. Do not mask the next collision on this segment.
                if (mode != 6 && (state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(Equipment.GLASS.get())))
                    return Shapes.empty();
                return super.getBlockShape(state, world, pos);
            }
        });
        var target = ProjectileUtil.getEntityHitResult(level, owner, position, hit.getLocation(),
                new AABB(position, end).inflate(1), e -> e.isPickable() && !e.isSpectator());
        level.sendParticles(DustParticleOptions.REDSTONE, position.x, position.y, position.z, 3, 0, 0, 0, 0);
        if (target != null || hit.getType() == HitResult.Type.BLOCK) {
            if (mode == 6) return finish(level);
            if (target != null) {
                var entity = target.getEntity();
                if (entity instanceof Player other && !owner.canHarmPlayer(other)) return false;
                int damage = (int)power;
                if (damage > 0) {
                    entity.igniteForSeconds(damage * (mode == 4 ? 2 : 1));
                    entity.hurt(level.damageSources().thrown(owner, owner), damage);
                }
                return false;
            }
            if (!hitBlock(level, hit)) return false;
        } else power -= .5f;
        position = end;
        return !level.isWaterAt(BlockPos.containing(position));
    }

    private boolean finish(ServerLevel level) {
        if (mode == 6 && owner.mayBuild() && level.mayInteract(owner, BlockPos.containing(position)))
            ElectricalExplosion.laser(level, BlockPos.containing(position));
        return false;
    }

    private boolean hitBlock(ServerLevel level, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        if (!owner.mayBuild() || !level.mayInteract(owner, pos)
                || NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, owner)).isCanceled()) return false;
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0 || (power -= hardness / 1.5f) < 0) return false;
        if (state.is(Blocks.TNT)) {
            state.onCaughtFire(level, pos, hit.getDirection(), owner);
            level.removeBlock(pos, false);
        } else {
            var drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), owner, ItemStack.EMPTY);
            var smelted = new ArrayList<ItemStack>();
            boolean wood = state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS);
            if (mode == 4 && !wood) for (var drop : drops) {
                var input = new SingleRecipeInput(drop);
                level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level)
                        .ifPresent(recipe -> smelted.add(recipe.value().assemble(input, level.registryAccess())));
            }
            if (!level.removeBlock(pos, false)) return false;
            if (smelted.isEmpty()) {
                if (mode != 4 || !wood) for (var drop : drops)
                    if (level.random.nextFloat() <= .9f) Block.popResource(level, pos, drop);
            } else {
                for (var item : smelted) {
                    if (item.getItem() instanceof BlockItem block && level.isEmptyBlock(pos))
                        level.setBlockAndUpdate(pos, block.getBlock().defaultBlockState());
                    else Block.popResource(level, pos, item);
                }
                power = 0;
            }
            if (wood && level.random.nextInt(10) == 0) level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
        }
        return mode != 1;
    }
}
