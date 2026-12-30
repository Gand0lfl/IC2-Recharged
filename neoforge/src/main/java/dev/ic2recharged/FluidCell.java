package dev.ic2recharged;

import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;

class FluidCell extends Item {
    FluidCell() { super(new Properties()); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var world = context.getLevel();
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var pos = context.getClickedPos();
        var side = context.getClickedFace();
        var target = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        if (target == null) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        var held = context.getItemInHand();
        int before = held.getCount();
        while (!held.isEmpty()) {
            var handler = FluidUtil.getFluidHandler(held.copyWithCount(1)).orElseThrow();
            if (FluidUtil.tryFluidTransfer(target, handler, Integer.MAX_VALUE, true).isEmpty()) break;
            if (before == 1) {
                player.setItemInHand(context.getHand(), handler.getContainer());
                return InteractionResult.CONSUME;
            }
            held.shrink(1);
            player.getInventory().placeItemBackInInventory(handler.getContainer());
        }
        return held.getCount() < before ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        var hit = getPlayerPOVHitResult(world, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(held);
        var pos = hit.getBlockPos();
        var face = hit.getDirection();
        if (!world.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, held)) return InteractionResultHolder.fail(held);
        if (world.isClientSide) return InteractionResultHolder.success(held);
        var single = held.copyWithCount(1);
        var result = FluidUtil.tryPickUpFluid(single, player, world, pos, face);
        if (!result.isSuccess()) {
            var fluid = FluidUtil.getFluidContained(single).orElse(null);
            if (fluid == null || fluid.getAmount() < 1000) return InteractionResultHolder.fail(held);
            result = FluidUtil.tryPlaceFluid(player, world, hand, pos, single, fluid);
            var next = pos.relative(face);
            if (!result.isSuccess() && world.mayInteract(player, next) && player.mayUseItemAt(next, face, held))
                result = FluidUtil.tryPlaceFluid(player, world, hand, next, single, fluid);
        }
        if (!result.isSuccess()) return InteractionResultHolder.fail(held);
        return InteractionResultHolder.consume(ItemUtils.createFilledResult(held, player, result.getResult()));
    }
}
