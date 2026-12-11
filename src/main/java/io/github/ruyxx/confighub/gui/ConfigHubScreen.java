package io.github.ruyxx.confighub.gui;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import io.github.ruyxx.confighub.ClientProxy;

/**
 * The main ConfigHub window. For now it only draws a title; the mod list and settings panel come later.
 */
public class ConfigHubScreen extends GuiScreen {

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Dims the world behind the screen, like the vanilla pause menu.
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, I18n.format("confighub.gui.title"), width / 2, 20, 0xFFFFFF);
        drawCenteredString(fontRendererObj, I18n.format("confighub.gui.close_hint"), width / 2, 34, 0xA0A0A0);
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
