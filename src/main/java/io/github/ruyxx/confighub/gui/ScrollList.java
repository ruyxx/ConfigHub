package io.github.ruyxx.confighub.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;

import org.lwjgl.opengl.GL11;

/**
 * A vertical list of equally tall rows inside a rectangle, scrolled with the mouse wheel. Rows outside the rectangle
 * are cut off with an OpenGL scissor test. Subclasses only say how many rows there are and how to draw one.
 *
 * <p>
 * Written for ConfigHub instead of using FML's GuiScrollingList: that class reads the mouse wheel by draining
 * Mouse.next() inside its draw method, so two lists on one screen would steal each other's events, and it paints its
 * background across the whole screen width. Here the screen passes wheel events to the list under the mouse.
 */
public abstract class ScrollList {

    private static final int SCROLLBAR_WIDTH = 3;
    private static final int ROWS_PER_WHEEL_STEP = 3;

    private final int rowHeight;
    private int left;
    private int top;
    private int width;
    private int height;
    /** How many pixels the content is scrolled down. */
    private int scroll;

    protected ScrollList(int rowHeight) {
        this.rowHeight = rowHeight;
    }

    protected abstract int getRowCount();

    /** Draws one row. {@code width} already leaves room for the scrollbar. */
    protected abstract void drawRow(int index, int left, int top, int width, boolean hovered);

    protected void onRowClicked(int index) {}

    /** Called from GuiScreen.initGui(), which runs again whenever the window is resized. */
    public void setBounds(int left, int top, int width, int height) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        clampScroll();
    }

    public void scrollToTop() {
        scroll = 0;
    }

    public void draw(int mouseX, int mouseY) {
        clampScroll();
        Gui.drawRect(left, top, left + width, top + height, 0x80000000);

        int hovered = getRowAt(mouseX, mouseY);
        int rowWidth = width - SCROLLBAR_WIDTH - 2;
        int first = scroll / rowHeight;
        int last = Math.min(getRowCount() - 1, (scroll + height) / rowHeight);

        enableScissor();
        for (int i = first; i <= last; i++) {
            drawRow(i, left + 2, top + i * rowHeight - scroll, rowWidth, i == hovered);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        int contentHeight = getRowCount() * rowHeight;
        if (contentHeight > height) {
            int barHeight = Math.max(10, height * height / contentHeight);
            int barTop = top + scroll * (height - barHeight) / (contentHeight - height);
            int barLeft = left + width - SCROLLBAR_WIDTH;
            Gui.drawRect(barLeft, barTop, barLeft + SCROLLBAR_WIDTH, barTop + barHeight, 0xFF909090);
        }
    }

    /** Returns true if the click was inside the list. */
    public boolean mouseClicked(int mouseX, int mouseY) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        int index = getRowAt(mouseX, mouseY);
        if (index >= 0) {
            onRowClicked(index);
        }
        return true;
    }

    /** @param wheel LWJGL wheel delta: positive when the wheel turns away from the user */
    public void mouseWheel(int mouseX, int mouseY, int wheel) {
        if (wheel != 0 && contains(mouseX, mouseY)) {
            scroll -= Integer.signum(wheel) * rowHeight * ROWS_PER_WHEEL_STEP;
            clampScroll();
        }
    }

    /** The row under the mouse, or -1. */
    public int getRowAt(int mouseX, int mouseY) {
        if (!contains(mouseX, mouseY)) {
            return -1;
        }
        int index = (mouseY - top + scroll) / rowHeight;
        return index < getRowCount() ? index : -1;
    }

    private boolean contains(int mouseX, int mouseY) {
        return mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + height;
    }

    private void clampScroll() {
        int maxScroll = Math.max(0, getRowCount() * rowHeight - height);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
    }

    /**
     * glScissor works in real window pixels with the origin at the bottom left, while GUI code uses scaled pixels
     * with the origin at the top left, so the rectangle has to be converted.
     */
    private void enableScissor() {
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left * scale, mc.displayHeight - (top + height) * scale, width * scale, height * scale);
    }
}
