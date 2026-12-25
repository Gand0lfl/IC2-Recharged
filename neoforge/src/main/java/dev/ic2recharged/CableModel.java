package dev.ic2recharged;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class CableModel {
    private record Face(AABB box, Direction normal, TextureAtlasSprite sprite) {}

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        Map<Face, BakedQuad> faces = new HashMap<>();
        var layer = new RenderTypeGroup(RenderType.cutout(), Sheets.cutoutBlockSheet());
        for (var cable : CableBlock.registeredBlocks()) {
            for (var state : cable.getStateDefinition().getPossibleStates()) {
                var id = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "block/wiring/cable/" + texture(state, cable));
                var sprite = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, id));
                var model = new SimpleBakedModel.Builder(true, true, true, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY).particle(sprite);
                int mask = CableBlock.connections(state);
                // CableModel.generateModel: expose one center face OR the five outer faces of an arm.
                for (Direction side : Direction.values()) {
                    if ((mask & (1 << side.ordinal())) == 0) {
                        model.addUnculledFace(faces.computeIfAbsent(new Face(cable.geometry.center, side, sprite), CableModel::quad));
                    } else {
                        for (Direction normal : Direction.values()) {
                            if (normal == side.getOpposite()) continue;
                            var quad = faces.computeIfAbsent(new Face(cable.geometry.arm(side), normal, sprite), CableModel::quad);
                            if (normal == side) model.addCulledFace(side, quad);
                            else model.addUnculledFace(quad);
                        }
                    }
                }
                event.getModels().put(BlockModelShaper.stateToModelLocation(state), model.build(layer));
            }
        }
    }

    private static String texture(BlockState state, CableBlock cable) {
        String name = BuiltInRegistries.BLOCK.getKey(cable).getPath();
        if (state.hasProperty(CableBlock.COLOR)) return name + "_" + CableBlock.color(state).getName();
        if (state.hasProperty(CableBlock.POWERED) && state.getValue(CableBlock.POWERED) != cable.family.equals("splitter"))
            return name + "_active";
        return name;
    }

    private static BakedQuad quad(Face face) {
        var box = face.box;
        var from = new Vector3f((float)box.minX, (float)box.minY, (float)box.minZ).mul(16);
        var to = new Vector3f((float)box.maxX, (float)box.maxY, (float)box.maxZ).mul(16);
        var element = new BlockElementFace(null, -1, "#metal", new BlockFaceUV(new float[]{0, 0, 16, 16}, 0));
        var quad = new FaceBakery().bakeQuad(from, to, element, face.sprite, face.normal, BlockModelRotation.X0_Y0, null, true);
        // VdUtil.addCuboid projects absolute block coordinates onto the atlas sprite.
        int[] data = quad.getVertices();
        for (int i = 0; i < data.length; i += data.length / 4) {
            float x = Float.intBitsToFloat(data[i]), y = Float.intBitsToFloat(data[i + 1]), z = Float.intBitsToFloat(data[i + 2]);
            data[i + 4] = Float.floatToRawIntBits(face.sprite.getU(face.normal.getAxis() == Direction.Axis.X ? z : x));
            data[i + 5] = Float.floatToRawIntBits(face.sprite.getV(face.normal.getAxis() == Direction.Axis.Y ? z : y));
        }
        return quad;
    }
}
