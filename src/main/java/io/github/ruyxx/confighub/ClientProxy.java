package io.github.ruyxx.confighub;

import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Client-side proxy. Everything that touches rendering, input or GUIs is set up here.
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        ConfigHub.LOG.info("ConfigHub {} loaded on the client.", Tags.VERSION);
    }
}
