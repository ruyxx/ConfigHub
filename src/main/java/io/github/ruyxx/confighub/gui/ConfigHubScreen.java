package io.github.ruyxx.confighub.gui;

import java.io.IOException;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import cpw.mods.fml.common.Loader;
import io.github.ruyxx.confighub.ClientProxy;
import io.github.ruyxx.confighub.ConfigHub;
import io.github.ruyxx.confighub.config.ConfigLoader;

/**
 * The main ConfigHub window. For now it shows how many config files were found; the mod list and settings panel
 * come later.
 */
public class ConfigHubScreen extends GuiScreen {

    /** Line shown under the title: the scan summary, or an error if the config folder could not be read. */
    private final String status;

    public ConfigHubScreen() {
        // Scanned in the constructor, not in initGui(), because initGui() runs again on every window resize.
        // shortcut: blocks the game for ~0.3 s on a full GTNH pack; move to a background thread if it grows.
        String text;
        try {
            ConfigLoader.Result result = ConfigLoader.loadAll(
                Loader.instance()
                    .getConfigDir()
                    .toPath());
            text = I18n.format(
                "confighub.gui.loaded",
                result.getFiles()
                    .size(),
                result.getSkipped()
                    .size());
            ConfigHub.LOG.info(
                "Loaded {} config files, skipped {} that are not in Forge's format.",
                result.getFiles()
                    .size(),
                result.getSkipped()
                    .size());
            result.getSkipped()
                .forEach((file, reason) -> ConfigHub.LOG.debug("Skipped {}: {}", file, reason));
        } catch (IOException e) {
            ConfigHub.LOG.error("Could not read the config folder", e);
            text = I18n.format("confighub.gui.load_failed", e.getMessage());
        }
        status = text;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Dims the world behind the screen, like the vanilla pause menu.
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, I18n.format("confighub.gui.title"), width / 2, 20, 0xFFFFFF);
        drawCenteredString(fontRendererObj, I18n.format("confighub.gui.close_hint"), width / 2, 34, 0xA0A0A0);
        drawCenteredString(fontRendererObj, status, width / 2, 60, 0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        // While a GUI is open, keys go here instead of to KeyInputEvent, so the open key must be handled again
        // to make it a toggle. ESC is already handled by super.keyTyped.
        if (keyCode == ClientProxy.OPEN_KEY.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
