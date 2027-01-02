package dev.ic2recharged;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import static dev.ic2recharged.Equipment.*;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class EquipmentClient {
    private static final KeyMapping SWITCH = key("mode", GLFW.GLFW_KEY_M);
    private static final KeyMapping EXTRA = key("alt", GLFW.GLFW_KEY_LEFT_ALT);
    private static final KeyMapping RUN = key("boost", GLFW.GLFW_KEY_LEFT_CONTROL);
    private static final KeyMapping DISPLAY = key("hud", GLFW.GLFW_KEY_X);
    private static int sent = -1;
    private static Player last;

    private static KeyMapping key(String id, int code) {
        return new KeyMapping("key.ic2recharged." + id, code, "key.categories.ic2recharged");
    }

    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) {
        for (var key : new KeyMapping[]{SWITCH, EXTRA, RUN, DISPLAY}) event.register(key);
    }

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(Canning.item("nano_saber"),
                ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "active"),
                (stack, level, entity, seed) -> mode(stack)));
    }

    private static boolean pressed(KeyMapping key) {
        var binding = key.getKey();
        if (key.isUnbound()) return false;
        return binding.getType() == InputConstants.Type.KEYSYM
                ? InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), binding.getValue()) : key.isDown();
    }

    @SubscribeEvent public static void input(ClientTickEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) { last = null; return; }
        var options = mc.options;
        int bits = mc.screen != null || !mc.isWindowActive() ? 0 :
                (pressed(SWITCH) ? MODE : 0) | (pressed(EXTRA) ? ALT : 0) | (pressed(RUN) ? BOOST : 0)
                | (pressed(DISPLAY) ? HUD : 0) | (options.keyJump.isDown() ? JUMP : 0)
                | (options.keyUp.isDown() ? FORWARD : 0) | (options.keyShift.isDown() ? DOWN : 0);
        if (last == mc.player && bits == sent) return;
        last = mc.player;
        sent = bits;
        keys(last, bits);
        PacketDistributor.sendToServer(new Keys(bits));
    }

    private static Loop handSound, packSound;

    private static SoundEvent soundEvent(String name) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "tools." + name));
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        final String name;

        Loop(String name) {
            super(soundEvent(name), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.name = name;
            looping = relative = true;
        }

        @Override public void tick() {
            if (Minecraft.getInstance().player == null) stop();
        }
    }

    private static Loop updateSound(Loop previous, String name) {
        var mc = Minecraft.getInstance();
        if (previous != null) {
            if (previous.name.equals(name) && !previous.isStopped() && mc.getSoundManager().isActive(previous)) return previous;
            mc.getSoundManager().stop(previous);
            if (mc.player != null && previous.name.equals("chainsaw.chainsaw_idle") && name == null)
                mc.player.playSound(soundEvent("chainsaw.chainsaw_stop"), 1, 1);
        }
        if (name == null) return null;
        var loop = new Loop(name);
        mc.getSoundManager().play(loop);
        return loop;
    }

    @SubscribeEvent public static void sounds(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        String hand = null, pack = null;
        if (p != null && !p.isSpectator()) {
            var held = p.getMainHandItem();
            if (held.getItem() instanceof PowerTool tool) {
                if (tool.kind == PowerTool.Kind.CHAINSAW) hand = "chainsaw.chainsaw_idle";
                if (tool.kind == PowerTool.Kind.NANO_SABER && mode(held) != 0) hand = "nanosabre.nanosabre_idle";
                if (tool.kind.drill() && mc.gameMode != null && mc.gameMode.isDestroying()
                        && ElectricItem.eu(held) >= tool.kind.cost) hand = "drill.drill_use_loop";
            }
            var chest = p.getItemBySlot(EquipmentSlot.CHEST);
            if ((down(p, JUMP) || mode(chest) != 0) && SuitControls.hasFuel(chest)) pack = "jetpack.jetpack_loop";
        }
        handSound = updateSound(handSound, hand);
        packSound = updateSound(packSound, pack);
    }

    @SubscribeEvent public static void armor(RenderGuiLayerEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (!event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.ARMOR_LEVEL)
                || !(mc.getCameraEntity() instanceof Player p) || mc.gameMode == null || !mc.gameMode.canHurtPlayer()
                || mc.options.hideGui) return;
        int points = 0;
        for (var slot : PowerArmor.SLOTS) {
            var stack = p.getItemBySlot(slot);
            if (stack.getItem() instanceof PowerArmor armor) points += armor.armorDisplay(stack);
        }
        if (points == 0) return;
        event.setCanceled(true);
        points += p.getArmorValue();
        var gui = event.getGuiGraphics();
        int y = gui.guiHeight() - mc.gui.leftHeight;
        for (int i = 0; i < 10; i++) {
            String state = points > i * 2 + 1 ? "full" : points == i * 2 + 1 ? "half" : "empty";
            gui.blitSprite(ResourceLocation.withDefaultNamespace("hud/armor_" + state),
                    gui.guiWidth() / 2 - 91 + i * 8, y, 9, 9);
        }
        mc.gui.leftHeight += 10;
    }

    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.options.hideGui) return;
        var helmet = p.getItemBySlot(EquipmentSlot.HEAD);
        int display = mode(helmet) >> 1;
        if (display == 0 || !(helmet.getItem() instanceof PowerArmor a) || !a.suit() || a.stored(helmet) <= 0) return;
        var gui = event.getGuiGraphics();
        int y = 6;
        for (var slot : PowerArmor.SLOTS.reversed()) {
            var stack = p.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ElectricItem item)) continue;
            gui.renderItem(stack, 5, y);
            String label = (int)(100 * item.stored(stack) / item.spec().capacity()) + "%";
            if (display >= 2) label += "  " + (int)item.stored(stack) + " EU";
            gui.drawString(mc.font, label, 25, y + 4, 0xffffff);
            y += 18;
        }
        var held = p.getMainHandItem();
        if (display == 3 && held.getItem() instanceof ElectricItem item) {
            gui.renderItem(held, 5, y);
            gui.drawString(mc.font, (int)item.stored(held) + " EU", 25, y + 4, 0xffffff);
        }
    }
}
