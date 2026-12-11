package io.github.ruyxx.confighub;

import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Server-side proxy. ConfigHub has no server features, so this only logs that the mod is inactive.
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        ConfigHub.LOG.info("ConfigHub {} loaded on a dedicated server: nothing to do here.", Tags.VERSION);
    }
}
