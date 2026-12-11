package io.github.ruyxx.confighub.gui;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

/**
 * Colors (ARGB) and drawing helpers shared by the ConfigHub screens, so the look is defined in one place.
 */
final class Theme {

    static final int WINDOW = 0xF2121318;
    static final int SIDEBAR = 0xFF17191F;
    static final int FIELD = 0xFF22252D;
    static final int BORDER = 0xFF2C2F39;
    static final int ACCENT = 0xFF4F8EF7;
    static final int SELECTED = 0x334F8EF7;
    static final int HOVER = 0x14FFFFFF;

    static final int TEXT = 0xFFE6E8EE;
    static final int TEXT_DIM = 0xFF9CA1B0;
    static final int TEXT_MUTED = 0xFF5F6575;
    static final int CATEGORY = 0xFFB9C6E4;

    static final int VALUE_BOX = 0xFF262932;
    static final int NUMBER = 0xFFF5C26B;
    static final int STRING = 0xFF9FD3A8;
    static final int TOGGLE_ON = 0xFF3FB97A;
    static final int TOGGLE_OFF = 0xFF4A4E5A;
    static final int TOGGLE_KNOB = 0xFFF2F3F5;

    static final int SCROLLBAR = 0x40FFFFFF;
    static final int SCROLLBAR_ACTIVE = 0x90FFFFFF;

    static final int ERROR = 0xFFF26B6B;
    static final int WARNING = 0xFFF5C26B;
    static final int SUCCESS = 0xFF3FB97A;
    static final int BUTTON = 0xFF2C2F39;
    static final int BUTTON_HOVER = 0xFF383C48;
    static final int PRIMARY_HOVER = 0xFF6AA1F9;

    private Theme() {}

    static boolean inside(int x, int y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    /** A flat button; {@code primary} ones use the accent color. Clicks are hit-tested by the screen. */
    static void button(FontRenderer font, int left, int top, int right, int bottom, String label, boolean hovered,
        boolean primary) {
        int color = primary ? (hovered ? PRIMARY_HOVER : ACCENT) : (hovered ? BUTTON_HOVER : BUTTON);
        roundedRect(left, top, right, bottom, color);
        font.drawString(
            label,
            (left + right - font.getStringWidth(label)) / 2,
            (top + bottom - 8) / 2,
            primary ? 0xFFFFFFFF : TEXT);
    }

    static void rect(int left, int top, int right, int bottom, int color) {
        Gui.drawRect(left, top, right, bottom, color);
    }

    /** A rectangle with its four corner pixels left out, which reads as slightly rounded at GUI scale. */
    static void roundedRect(int left, int top, int right, int bottom, int color) {
        Gui.drawRect(left + 1, top, right - 1, bottom, color);
        Gui.drawRect(left, top + 1, left + 1, bottom - 1, color);
        Gui.drawRect(right - 1, top + 1, right, bottom - 1, color);
    }

    /** A 1 pixel outline drawn inside the given bounds. */
    static void outline(int left, int top, int right, int bottom, int color) {
        Gui.drawRect(left + 1, top, right - 1, top + 1, color);
        Gui.drawRect(left + 1, bottom - 1, right - 1, bottom, color);
        Gui.drawRect(left, top + 1, left + 1, bottom - 1, color);
        Gui.drawRect(right - 1, top + 1, right, bottom - 1, color);
    }
}
