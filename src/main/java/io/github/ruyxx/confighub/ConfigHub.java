package io.github.ruyxx.confighub;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Entry point of the mod. Forge finds this class through the {@link Mod} annotation and calls the
 * {@link Mod.EventHandler} methods during game startup.
 */
@Mod(
    modid = ConfigHub.MODID,
    name = "ConfigHub",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    // ConfigHub only edits local files, so a client with it can join servers without it (and the other way round).
    acceptableRemoteVersions = "*")
public class ConfigHub {

    public static final String MODID = "confighub";
    public static final Logger LOG = LogManager.getLogger(MODID);

    // Forge injects ClientProxy on the client and CommonProxy on a dedicated server, so client-only classes
    // (GUI, key bindings) are never loaded on a server.
    @SidedProxy(
        clientSide = "io.github.ruyxx.confighub.ClientProxy",
        serverSide = "io.github.ruyxx.confighub.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }
}
