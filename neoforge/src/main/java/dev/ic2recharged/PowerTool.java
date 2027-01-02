package dev.ic2recharged;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.*;
import static dev.ic2recharged.Equipment.*;
import static dev.ic2recharged.PowerTool.Kind.*;

final class PowerTool extends Item implements ElectricItem {
    enum Kind {
        DRILL(30000, 100, 1, 50, 8), DIAMOND_DRILL(30000, 100, 1, 80, 16),
        IRIDIUM_DRILL(300000, 1000, 3, 800, 24), CHAINSAW(30000, 100, 1, 100, 12),
        ELECTRIC_TREETAP(10000, 100, 1, 50, 1), MINING_LASER(300000, 512, 3, 100, 1),
        NANO_SABER(160000, 500, 3, 10, 4);

        final BatterySpec spec;
        final int cost, speed;

        Kind(int capacity, int rate, int tier, int cost, int speed) {
            spec = new BatterySpec(capacity, rate, tier);
            this.cost = cost;
            this.speed = speed;
        }
        String id() { return name().toLowerCase(Locale.ROOT); }
        boolean drill() { return this == DRILL || this == DIAMOND_DRILL || this == IRIDIUM_DRILL; }
    }

    final Kind kind;
    PowerTool(Kind kind) {
        super(new Properties().stacksTo(1));
        this.kind = kind;
    }
    @Override public BatterySpec spec() { return kind.spec; }
    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return (int)Math.round(13 * stored(stack) / spec().capacity()); }
    @Override public int getBarColor(ItemStack stack) { return 0x43c58b; }
    @Override public boolean isFoil(ItemStack stack) { return kind == IRIDIUM_DRILL || super.isFoil(stack); }

    private boolean effective(BlockState state) {
        if (kind.drill()) return state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL);
        if (kind == CHAINSAW) return state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.WOOL) || state.is(Blocks.COBWEB) || state.is(Blocks.VINE);
        return kind == NANO_SABER && state.is(Blocks.COBWEB);
    }

    @Override public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return effective(state) && !state.is(kind == DRILL || kind == CHAINSAW ?
                BlockTags.INCORRECT_FOR_IRON_TOOL : BlockTags.INCORRECT_FOR_DIAMOND_TOOL);
    }

    @Override public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (kind == NANO_SABER) return mode(stack) == 0 ? 1 : state.is(Blocks.COBWEB) ? 50 : 4;
        return stored(stack) >= kind.cost && effective(state) ? kind.speed : 1;
    }

    @Override public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return kind == CHAINSAW && mode(stack) == 0 && stored(stack) >= kind.cost && ability == ItemAbilities.SHEARS_DIG
                || (kind == CHAINSAW || kind == NANO_SABER) && ability == ItemAbilities.SWORD_DIG;
    }

    @Override public int getEnchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        if (kind == IRIDIUM_DRILL) {
            if (enchantment.is(Enchantments.FORTUNE)) return 3;
            if (enchantment.is(Enchantments.SILK_TOUCH)) return mode(stack) & 1;
        }
        return super.getEnchantmentLevel(stack, enchantment);
    }

    @Override public ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        var existing = super.getAllEnchantments(stack, lookup);
        if (kind != IRIDIUM_DRILL) return existing;
        var result = new ItemEnchantments.Mutable(existing);
        result.set(lookup.getOrThrow(Enchantments.FORTUNE), 3);
        result.set(lookup.getOrThrow(Enchantments.SILK_TOUCH), mode(stack) & 1);
        return result.toImmutable();
    }

    @Override public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity user) {
        if (!level.isClientSide) {
            float hardness = state.getDestroySpeed(level, pos);
            if (kind == NANO_SABER && mode(stack) != 0) saberUse(stack, 80);
            if (hardness != 0) ElectricItem.use(stack, kind.cost);
            if (kind.drill()) sound(user, hardness >= 0 && hardness <= 1 ? "drill.drill_soft" : "drill.drill_hard");
            if (kind == CHAINSAW) sound(user, "chainsaw.chainsaw_use_one");
        }
        return true;
    }

    @Override public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        if (kind == CHAINSAW && stored(stack) < 100) return ItemAttributeModifiers.EMPTY;
        int damage = kind == CHAINSAW ? 9 : kind == NANO_SABER ? mode(stack) != 0 && stored(stack) >= 400 ? 20 : 4 : 2;
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, damage, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -3, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build();
    }

    @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        var world = player.level();
        if (kind != CHAINSAW || mode(stack) != 0 || stored(stack) < 100 || !(target instanceof IShearable shear)
                || !shear.isShearable(player, stack, world, target.blockPosition())) return InteractionResult.PASS;
        if (!world.isClientSide && ElectricItem.use(stack, 100)) {
            for (var drop : shear.onSheared(player, stack, world, target.blockPosition()))
                shear.spawnShearedDrop(world, target.blockPosition(), drop);
            sound(player, "chainsaw.chainsaw_use_two");
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    // NeoForge copies the tool before mineBlock. Vanilla leaf loot still checks the exact shears item.
    static void shearDrops(net.neoforged.neoforge.event.level.BlockDropsEvent event) {
        var tool = event.getTool();
        if (!(tool.getItem() instanceof PowerTool saw) || saw.kind != CHAINSAW
                || !saw.canPerformAction(tool, ItemAbilities.SHEARS_DIG)
                || !(event.getState().getBlock() instanceof IShearable target)
                || !(event.getBreaker() instanceof Player player)) return;
        var level = event.getLevel();
        var pos = event.getPos();
        if (!target.isShearable(player, tool, level, pos)) return;
        var drops = target.onSheared(player, tool, level, pos);
        if (drops.isEmpty()) drops = net.minecraft.world.level.block.Block.getDrops(event.getState(), level, pos,
                event.getBlockEntity(), player, new ItemStack(Items.SHEARS));
        event.getDrops().clear();
        for (var stack : drops) event.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(
                level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, stack));
    }

    private static void saberUse(ItemStack stack, double amount) {
        if (!ElectricItem.use(stack, amount)) mode(stack, 0);
    }

    @Override public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity user) {
        if (user.level().isClientSide) return true;
        if (kind == CHAINSAW) ElectricItem.use(stack, 100);
        if (kind == NANO_SABER && mode(stack) != 0) {
            saberUse(stack, 400);
            sound(user, "nanosabre.nanosabre_swing" + (1 + user.getRandom().nextInt(3)));
            if (user instanceof Player p && target instanceof Player other && !p.canHarmPlayer(other)) return true;
            for (var slot : PowerArmor.SLOTS) {
                if (stored(stack) < 2000) break;
                var piece = target.getItemBySlot(slot);
                if (piece.getItem() instanceof PowerArmor armor && armor.suit()) {
                    // ElectricItemManager rejects discharge above the saber's own tier.
                    if (armor.spec().tier() <= spec().tier()) ElectricItem.drain(piece, armor.quantum() ? 300000 : 48000);
                    if (ElectricItem.eu(piece) < 1) target.setItemSlot(slot, ItemStack.EMPTY);
                    saberUse(stack, 2000);
                }
            }
        }
        return true;
    }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && kind == NANO_SABER && mode(stack) != 0 && entity instanceof Player
                && level.getGameTime() % 16 == 0) {
            if (slot < 9) saberUse(stack, 64);
            else if (level.getGameTime() % 64 == 0) saberUse(stack, 16);
        }
    }

    private Component description(ItemStack stack) {
        return Component.translatable("gear.ic2recharged." + kind.id() + "." + mode(stack));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        tooltip(stack, lines);
        if (kind == IRIDIUM_DRILL || kind == CHAINSAW || kind == MINING_LASER || kind == NANO_SABER)
            lines.add(description(stack));
    }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        var stack = ctx.getItemInHand();
        if (kind != ELECTRIC_TREETAP || stored(stack) < kind.cost) return InteractionResult.PASS;
        var result = RubberTree.Tap.extract(ctx);
        if (result == InteractionResult.CONSUME) ElectricItem.use(stack, kind.cost);
        return result;
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        if (ctx.getPlayer() == null) return InteractionResult.PASS;
        if (down(ctx.getPlayer(), MODE) && (kind == MINING_LASER || kind == IRIDIUM_DRILL || kind == CHAINSAW))
            return use(ctx.getLevel(), ctx.getPlayer(), ctx.getHand()).getResult();
        if (kind == MINING_LASER && (mode(stack) == 3 || mode(stack) == 7))
            return MiningLaser.aligned(ctx);
        return InteractionResult.PASS;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (down(player, MODE) && (kind == MINING_LASER || kind == IRIDIUM_DRILL || kind == CHAINSAW)) {
            if (!level.isClientSide) {
                mode(stack, (mode(stack) + 1) % (kind == MINING_LASER ? 8 : 2));
                player.displayClientMessage(description(stack), true);
            }
        } else if (kind == NANO_SABER) {
            if (mode(stack) == 0 && stored(stack) < 16) return InteractionResultHolder.fail(stack);
            if (!level.isClientSide) {
                mode(stack, mode(stack) == 0 ? 1 : 0);
                if (mode(stack) != 0) sound(player, "nanosabre.nanosabre_powerup");
            }
        } else if (kind == MINING_LASER) {
            if (!level.isClientSide && !MiningLaser.fire(player, stack)) return InteractionResultHolder.fail(stack);
        } else return InteractionResultHolder.pass(stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
