package dev.ic2recharged;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.capabilities.BlockCapability;

/** IC2 heat is pulled by the consumer. Directions are relative to the source. */
public interface IHeatSource {
    BlockCapability<IHeatSource, Void> CAPABILITY = BlockCapability.createVoid(
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "heat_source"), IHeatSource.class);

    int getConnectionBandwidth(Direction side);
    int drawHeat(Direction side, int request, boolean simulate);
}
