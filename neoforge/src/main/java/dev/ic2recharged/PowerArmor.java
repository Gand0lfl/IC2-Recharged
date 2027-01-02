package dev.ic2recharged;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.*;

final class PowerArmor extends ArmorItem implements ElectricItem {
    static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    private static final DeferredRegister<ArmorMaterial> ARMOR = DeferredRegister.create(Registries.ARMOR_MATERIAL, IC2Port.MOD_ID);
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> BASE = ARMOR.register("electric", () -> material(false));
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> QUANTUM = ARMOR.register("quantum", () -> material(true));
    private final String family;
    private final BatterySpec battery;

    private static ArmorMaterial material(boolean overlay) {
        var name = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "electric");
        var layers = new ArrayList<ArmorMaterial.Layer>();
        layers.add(new ArmorMaterial.Layer(name));
        if (overlay) layers.add(new ArmorMaterial.Layer(name, "_overlay", false));
        return new ArmorMaterial(Map.of(), 0, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.EMPTY, layers, 0, 0);
    }

    private PowerArmor(String family, Type type, BatterySpec battery) {
        super(family.equals("quantum") ? QUANTUM : BASE, type, new Properties().stacksTo(1));
        this.family = family;
        this.battery = battery;
    }

    static void register(IEventBus bus, DeferredRegister.Items items) {
        ARMOR.register(bus);
        for (Type type : List.of(Type.HELMET, Type.CHESTPLATE, Type.LEGGINGS, Type.BOOTS)) {
            items.register("nano_" + type.getName(), () -> new PowerArmor("nano", type, new BatterySpec(1000000, 1600, 3)));
            items.register("quantum_" + type.getName(), () -> new PowerArmor("quantum", type, new BatterySpec(10000000, 12000, 4)));
        }
        items.register("nightvision_goggles", () -> new PowerArmor("nightvision", Type.HELMET, new BatterySpec(200000, 200, 1)));
        items.register("jetpack_electric", () -> new PowerArmor("jetpack", Type.CHESTPLATE, new BatterySpec(30000, 60, 1)));
        var pack = items.register("jetpack", FuelPack::new);
        bus.addListener((RegisterCapabilitiesEvent event) -> event.registerItem(Capabilities.FluidHandler.ITEM,
                (stack, ctx) -> fuel(stack), pack.get()));
        NeoForge.EVENT_BUS.addListener(PowerArmor::incoming);
        NeoForge.EVENT_BUS.addListener(PowerArmor::fall);
        NeoForge.EVENT_BUS.addListener(SuitControls::tick);
    }

    @Override public BatterySpec spec() { return battery; }
    boolean quantum() { return family.equals("quantum"); }
    boolean suit() { return quantum() || family.equals("nano"); }
    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarColor(ItemStack stack) { return 0x43c58b; }
    @Override public int getBarWidth(ItemStack stack) { return (int)Math.round(13 * stored(stack) / spec().capacity()); }
    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        tooltip(stack, lines);
    }

    private static ResourceLocation texture(String family, boolean inner, ArmorMaterial.Layer layer) {
        String suffix = layer.texture(inner).getPath().endsWith("_overlay.png") ? "_overlay" : "";
        return ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/armor/" + family + "_" + (inner ? 2 : 1) + suffix + ".png");
    }

    @Override public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                                       ArmorMaterial.Layer layer, boolean inner) {
        return texture(family, inner, layer);
    }

    static final class FuelPack extends ArmorItem {
        FuelPack() { super(BASE, Type.CHESTPLATE, new Properties().stacksTo(1)); }
        @Override public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                                           ArmorMaterial.Layer layer, boolean inner) {
            return texture("jetpack", inner, layer);
        }
        @Override public boolean isBarVisible(ItemStack stack) { return true; }
        @Override public int getBarColor(ItemStack stack) { return 0x43c58b; }
        @Override public int getBarWidth(ItemStack stack) { return Math.round(13f * fuel(stack).getFluid().getAmount() / 30000); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.literal(fuel(stack).getFluid().getAmount() + " / 30000 mB"));
        }
    }

    static FluidHandlerItemStack fuel(ItemStack stack) {
        return new FluidHandlerItemStack(IC2Port.FLUID, stack, 30000) {
            @Override public boolean canFillFluidType(FluidStack fluid) {
                return fluid.is(IndustrialFluids.Liquid.BIOGAS.source.get());
            }
        };
    }

    static ItemStack filledPack() {
        var pack = new ItemStack(Canning.item("jetpack"));
        fuel(pack).fill(new FluidStack(IndustrialFluids.Liquid.BIOGAS.source.get(), 30000), FluidAction.EXECUTE);
        return pack;
    }

    static boolean protects(ItemStack stack) {
        return stack.getItem() instanceof PowerArmor armor && armor.quantum() && ElectricItem.eu(stack) > 0;
    }

    private static void fall(LivingFallEvent event) {
        var boots = event.getEntity().getItemBySlot(EquipmentSlot.FEET);
        if (!(boots.getItem() instanceof PowerArmor armor) || event.getEntity().level().isClientSide) return;
        int damage = Math.max(0, (int)event.getDistance() - (armor.quantum() ? 10 : 3));
        if ((armor.quantum() || damage < 8) && ElectricItem.use(boots, damage * (armor.quantum() ? 20000.0 : 5000.0)))
            event.setCanceled(true);
    }

    int armorDisplay(ItemStack stack) {
        if (!suit() || stored(stack) < (quantum() ? 20000 : 5000)) return 0;
        return (int)Math.round(20 * ratio(getEquipmentSlot(), quantum()));
    }

    private static double ratio(EquipmentSlot slot, boolean quantum) {
        return switch (slot) {
            case CHEST -> quantum ? .48 : .36;
            case LEGS -> quantum ? .3 : .27;
            default -> quantum ? .15 : .135;
        };
    }

    private static void incoming(LivingIncomingDamageEvent event) {
        var entity = event.getEntity();
        boolean fall = event.getSource().is(DamageTypes.FALL);
        boolean bypass = event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR);
        if (SLOTS.stream().noneMatch(s -> entity.getItemBySlot(s).getItem() instanceof PowerArmor)) return;
        if (bypass) {
            float left = remaining(entity, event.getAmount(), fall, true);
            if (left <= 0) event.setCanceled(true);
            else event.setAmount(left);
        } else event.addReductionModifier(DamageContainer.Reduction.ARMOR, (damage, vanilla) -> {
            float amount = Math.max(0, damage.getNewDamage() - vanilla);
            return vanilla + amount - remaining(entity, amount, fall, false);
        });
    }

    // Forge 1.12 special armor processes higher priorities first, normalizing ratios within a priority.
    static float remaining(LivingEntity entity, float damage, boolean fall, boolean bypass) {
        for (int group : new int[]{10, 9, 8, 0}) {
            if (damage <= 0) return 0;
            double[] ratios = new double[4];
            double total = 0;
            for (var slot : SLOTS) {
                var stack = entity.getItemBySlot(slot);
                if (!(stack.getItem() instanceof PowerArmor armor) || !armor.suit() || ElectricItem.eu(stack) <= 0) continue;
                boolean q = armor.quantum();
                boolean boots = fall && slot == EquipmentSlot.FEET;
                boolean legs = fall && q && slot == EquipmentSlot.LEGS;
                if (bypass && !q && !boots || group != (boots ? 10 : legs ? 9 : q ? 8 : 0)) continue;
                double ratio = boots ? (q || damage < 8 ? 1 : .875) : legs ? .8 : ratio(slot, q);
                ratios[slot.getIndex()] = ratio;
                total += ratio;
            }
            double absorbed = 0;
            for (var slot : SLOTS) {
                double ratio = ratios[slot.getIndex()];
                if (ratio == 0) continue;
                var stack = entity.getItemBySlot(slot);
                int cost = ((PowerArmor)stack.getItem()).quantum() ? 20000 : 5000;
                double part = Math.min(damage * ratio / Math.max(1, total), Math.floor(25 * ElectricItem.eu(stack) / cost) / 25);
                if (part > 0) ElectricItem.drain(stack, Math.max(1, (int)part) * (double)cost);
                absorbed += part;
            }
            damage = (float)Math.max(0, damage - absorbed);
        }
        return damage;
    }
}
