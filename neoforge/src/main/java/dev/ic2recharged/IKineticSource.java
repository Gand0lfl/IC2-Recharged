package dev.ic2recharged;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.capabilities.BlockCapability;

/** Pull-based IC2 kinetic power. The side is relative to the source. */
public interface IKineticSource {
    BlockCapability<IKineticSource, Void> CAPABILITY = BlockCapability.createVoid(
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "kinetic_source"), IKineticSource.class);

    int getConnectionBandwidth(Direction side);

    /** Returns the KU supplied, leaving stored KU untouched on a simulated draw. */
    int drawKineticEnergy(Direction side, int request, boolean simulate);
}
