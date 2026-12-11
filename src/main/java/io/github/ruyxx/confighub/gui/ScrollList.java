package io.github.ruyxx.confighub.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

import org.lwjgl.opengl.GL11;

/**
 * A vertical list of equally tall rows inside a rectangle. It scrolls with the mouse wheel or by dragging the
 * scrollbar, and rows outside the rectangle are cut off with an OpenGL scissor test. Subclasses only say how many
 * rows there are and how to draw one.
 *
 * <p>
 * Written for ConfigHub instead of using FML's GuiScrollingList: that class reads the mouse wheel by draining
 * Mouse.next() inside its draw method, so two lists on one screen would steal each other's events, and it paints its
 * background across the whole screen width. Here the screen passes mouse events to the list.
 */
public abstract class ScrollList {

    private static final int SCROLLBAR_WIDTH = 3;
    /** Clicks this close to the right edge hit the scrollbar; wider than the bar so it is easy to grab. */
    private static final int SCROLLBAR_HIT_WIDTH = 8;
    private static final int MIN_THUMB_HEIGHT = 16;
    private static final int ROWS_PER_WHEEL_STEP = 3;

    private final int rowHeight;
    private int left;
    private int top;
    private int width;
    private int height;
    /** How many pixels the content is scrolled down. */
    private int scroll;

    private boolean dragging;
    /** While dragging: distance from the top of the thumb to the point where it was grabbed. */
    private int dragOffset;

    protected ScrollList(int rowHeight) {
        this.rowHeight = rowHeight;
    }

    protected abstract int getRowCount();

    /** Draws one row. {@code width} already leaves room for the scrollbar. */
    protected abstract void drawRow(int index, int left, int top, int width, boolean hovered);

    /**
     * {@code rowLeft} and {@code rowWidth} are the ones {@link #drawRow} got, for finding what inside the row was hit.
     */
    protected void onRowClicked(int index, int mouseX, int rowLeft, int rowWidth) {}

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

    public int getScroll() {
        return scroll;
    }

    /** Restores a position from {@link #getScroll()}, e.g. after the rows were rebuilt; clamped when drawn. */
    public void setScroll(int scroll) {
        this.scroll = scroll;
    }

    public void draw(int mouseX, int mouseY) {
        clampScroll();
        int hovered = dragging ? -1 : getRowAt(mouseX, mouseY);
        int rowWidth = width - SCROLLBAR_HIT_WIDTH;
        int first = scroll / rowHeight;
        int last = Math.min(getRowCount() - 1, (scroll + height) / rowHeight);

        enableScissor();
        for (int i = first; i <= last; i++) {
            drawRow(i, left, top + i * rowHeight - scroll, rowWidth, i == hovered);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        if (hasScrollbar()) {
            boolean active = dragging || isOnScrollbar(mouseX, mouseY);
            int barLeft = left + width - SCROLLBAR_WIDTH - 2;
            int thumbTop = getThumbTop();
            Theme.roundedRect(
                barLeft,
                thumbTop,
                barLeft + SCROLLBAR_WIDTH,
                thumbTop + getThumbHeight(),
                active ? Theme.SCROLLBAR_ACTIVE : Theme.SCROLLBAR);
        }
    }

    /** Returns true if the click was inside the list. */
    public boolean mouseClicked(int mouseX, int mouseY) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        if (isOnScrollbar(mouseX, mouseY)) {
            int thumbTop = getThumbTop();
            if (mouseY >= thumbTop && mouseY < thumbTop + getThumbHeight()) {
                dragOffset = mouseY - thumbTop;
            } else {
                // A click on the track jumps there, with the thumb centred under the mouse, and keeps dragging.
                dragOffset = getThumbHeight() / 2;
                scrollThumbTo(mouseY - dragOffset);
            }
            dragging = true;
            return true;
        }
        int index = getRowAt(mouseX, mouseY);
        if (index >= 0) {
            onRowClicked(index, mouseX, left, width - SCROLLBAR_HIT_WIDTH);
        }
        return true;
    }

    /** Called while a mouse button is held and the mouse moves. */
    public void mouseDragged(int mouseY) {
        if (dragging) {
            scrollThumbTo(mouseY - dragOffset);
        }
    }

    public void mouseReleased() {
        dragging = false;
    }

    /** @param wheel LWJGL wheel delta: positive when the wheel turns away from the user */
    public void mouseWheel(int mouseX, int mouseY, int wheel) {
        if (wheel != 0 && contains(mouseX, mouseY)) {
            scroll -= Integer.signum(wheel) * rowHeight * ROWS_PER_WHEEL_STEP;
            clampScroll();
        }
    }

    /** The row under the mouse, or -1. The scrollbar strip does not count as a row. */
    public int getRowAt(int mouseX, int mouseY) {
        if (!contains(mouseX, mouseY) || isOnScrollbar(mouseX, mouseY)) {
            return -1;
        }
        int index = (mouseY - top + scroll) / rowHeight;
        return index < getRowCount() ? index : -1;
    }

    private boolean contains(int mouseX, int mouseY) {
        return mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + height;
    }

    private boolean hasScrollbar() {
        return getContentHeight() > height;
    }

    private boolean isOnScrollbar(int mouseX, int mouseY) {
        return hasScrollbar() && contains(mouseX, mouseY) && mouseX >= left + width - SCROLLBAR_HIT_WIDTH;
    }

    private int getContentHeight() {
        return getRowCount() * rowHeight;
    }

    /** The thumb is as much shorter than the track as the visible area is shorter than the content. */
    private int getThumbHeight() {
        return Math.max(MIN_THUMB_HEIGHT, height * height / getContentHeight());
    }

    private int getThumbTop() {
        return top + scroll * (height - getThumbHeight()) / getMaxScroll();
    }

    /** Converts a thumb position back into a scroll position; the inverse of {@link #getThumbTop()}. */
    private void scrollThumbTo(int thumbTop) {
        int track = height - getThumbHeight();
        scroll = track <= 0 ? 0 : (thumbTop - top) * getMaxScroll() / track;
        clampScroll();
    }

    private int getMaxScroll() {
        return Math.max(0, getContentHeight() - height);
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, getMaxScroll()));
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
