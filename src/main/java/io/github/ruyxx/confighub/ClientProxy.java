package io.github.ruyxx.confighub;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import io.github.ruyxx.confighub.gui.ConfigHubScreen;

/**
 * Client-side proxy. Everything that touches rendering, input or GUIs is set up here.
 */
public class ClientProxy extends CommonProxy {

    /** Opens the ConfigHub screen. Players can rebind it in Options > Controls; Minecraft saves it in options.txt. */
    public static final KeyBinding OPEN_KEY = new KeyBinding(
        "key.confighub.open",
        Keyboard.KEY_RSHIFT,
        "key.categories.confighub");

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        ClientRegistry.registerKeyBinding(OPEN_KEY);
        // Key input events are posted on FML's own event bus, not on MinecraftForge.EVENT_BUS.
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ConfigHub.LOG.info("ConfigHub {} loaded on the client.", Tags.VERSION);
    }

    /** Fires for key presses while no GUI is open, i.e. while the player is in a world. */
    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (OPEN_KEY.isPressed()) {
            Minecraft.getMinecraft()
                .displayGuiScreen(new ConfigHubScreen());
        }
    }
}
