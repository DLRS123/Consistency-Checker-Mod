package dev.submergedparkour;

import dev.submergedparkour.client.SubmergedParkourClient;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

@Mod(
        modid = SubmergedParkour.MOD_ID,
        name = "ConsistencyChecker",
        version = SubmergedParkour.VERSION,
        acceptedMinecraftVersions = "[1.8.9]",
        clientSideOnly = true
)
public final class SubmergedParkour {
    public static final String MOD_ID = "submergedparkour";
    public static final String VERSION = "1.3.0";

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (event.getSide().isClient()) {
            SubmergedParkourClient.init();
        }
    }
}
