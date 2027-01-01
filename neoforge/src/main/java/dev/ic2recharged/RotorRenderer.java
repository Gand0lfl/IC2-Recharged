package dev.ic2recharged;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class RotorRenderer implements BlockEntityRenderer<MachineEntity> {
    private final Map<Integer, ModelPart> models = new HashMap<>();

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Machine.ENTITY.get(), context -> new RotorRenderer());
    }

    private static ModelPart build(int diameter) {
        var mesh = new MeshDefinition();
        var blade = CubeListBuilder.create().texOffs(0, 0).addBox(0, 0, -4, 1, diameter * 8, 8);
        var root = mesh.getRoot();
        root.addOrReplaceChild("a", blade, PartPose.offsetAndRotation(-8, 0, 0, 0, -0.5F, 0));
        root.addOrReplaceChild("b", blade, PartPose.offsetAndRotation(-8, 0, 0, 3.1F, 0.5F, 0));
        root.addOrReplaceChild("c", blade, PartPose.offsetAndRotation(-8, 0, 0, 4.7F, 0, 0.5F));
        root.addOrReplaceChild("d", blade, PartPose.offsetAndRotation(-8, 0, 0, 1.5F, 0, -0.5F));
        return LayerDefinition.create(mesh, 32, 256).bakeRoot();
    }

    @Override public AABB getRenderBoundingBox(MachineEntity be) {
        return new AABB(be.getBlockPos()).inflate(be.diameter / 2.0);
    }

    @Override public void render(MachineEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        if (be.rotor == null || be.diameter <= 0) return;
        long now = Util.getMillis();
        if (be.lastFrame != 0) be.angle = (be.angle + (now - be.lastFrame) * be.angularSpeed) % 360;
        be.lastFrame = now;
        var texture = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID,
                "textures/models/rotors/" + be.rotor.id() + "_rotor_model.png");
        light = net.minecraft.client.renderer.LevelRenderer.getLightColor(be.getLevel(),
                be.getBlockPos().relative(be.getBlockState().getValue(MachineBlock.FACING)));
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(switch (be.getBlockState().getValue(MachineBlock.FACING)) {
            case NORTH -> -90;
            case EAST -> -180;
            case SOUTH -> -270;
            default -> 0;
        }));
        pose.mulPose(Axis.XP.rotationDegrees(be.angle));
        pose.translate(-0.2F, 0, 0);
        models.computeIfAbsent(be.diameter, RotorRenderer::build).render(pose,
                buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, overlay);
        pose.popPose();
    }
}
