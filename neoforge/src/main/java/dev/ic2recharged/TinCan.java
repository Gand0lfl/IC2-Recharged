package dev.ic2recharged;

import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

final class TinCan extends Item {
    TinCan() { super(new Properties()); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        return eat(level, player, stack);
    }

    static InteractionResultHolder<ItemStack> eat(Level level, Player player, ItemStack stack) {
        var food = player.getFoodData();
        int amount = Math.min(stack.getCount(), 20 - food.getFoodLevel());
        if (level.isClientSide || amount <= 0) return InteractionResultHolder.pass(stack);
        var empty = new ItemStack(Canning.item("tin_can"), amount);
        int room = 0;
        for (var slot : player.getInventory().items) {
            if (slot.isEmpty()) room += empty.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(slot, empty)) room += slot.getMaxStackSize() - slot.getCount();
        }
        if (room < amount) return InteractionResultHolder.pass(stack);
        food.eat(amount, amount);
        stack.shrink(amount);
        player.getInventory().add(empty);
        level.playSound(null, player.blockPosition(), Materials.EAT.get(), SoundSource.PLAYERS, 1, 1);
        return InteractionResultHolder.success(stack);
    }
}
