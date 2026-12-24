package dev.ic2port;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;

@Mod(IC2Port.MOD_ID)
public final class IC2Port {
    public static final String MOD_ID = "ic2port";

    public IC2Port() {
        LogUtils.getLogger().info("IC2 Port initialized");
    }
}
