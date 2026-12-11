package io.github.ruyxx.confighub.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import io.github.ruyxx.confighub.config.ConfigProperty;
import io.github.ruyxx.confighub.config.ValueCheck;

/**
 * Edits the entries of a list setting: click an entry to change it, click its x to remove it, type in the box and
 * press Enter to add one. Done hands the new entries to the caller; Cancel and ESC drop them.
 */
public class ListEditorScreen extends GuiScreen {

    private static final int PADDING = 8;
    private static final int ROW_HEIGHT = 14;
    private static final int INPUT_HEIGHT = 16;
    private static final int BUTTON_WIDTH = 60;
    private static final int BUTTON_HEIGHT = 16;
    private static final int DELETE_WIDTH = 12;

    private final GuiScreen parent;
    private final ConfigProperty property;
    private final Consumer<List<String>> onDone;
    private final List<String> entries;
    /** The entry being changed through the input box, or -1 when the box adds a new entry. */
    private int editingIndex = -1;

    private GuiTextField input;
    private int windowLeft;
    private int windowTop;
    private int windowRight;
    private int windowBottom;
    private int inputTop;
    private int buttonTop;

    private final ScrollList list = new ScrollList(ROW_HEIGHT) {

        @Override
        protected int getRowCount() {
            return entries.size();
        }

        @Override
        protected void drawRow(int index, int left, int top, int width, boolean hovered) {
            if (index == editingIndex) {
                Theme.roundedRect(left, top, left + width, top + ROW_HEIGHT, Theme.SELECTED);
            } else if (hovered) {
                Theme.roundedRect(left, top, left + width, top + ROW_HEIGHT, Theme.HOVER);
            }
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(entries.get(index), width - DELETE_WIDTH - 8),
                left + 4,
                top + 3,
                Theme.STRING);
            fontRendererObj.drawString("x", left + width - DELETE_WIDTH + 3, top + 3, Theme.TEXT_MUTED);
        }

        @Override
        protected void onRowClicked(int index, int mouseX, int rowLeft, int rowWidth) {
            if (mouseX >= rowLeft + rowWidth - DELETE_WIDTH) {
                entries.remove(index);
                if (editingIndex == index) {
                    editingIndex = -1;
                    input.setText("");
                } else if (editingIndex > index) {
                    editingIndex--;
                }
                return;
            }
            editingIndex = index;
            input.setText(entries.get(index));
            input.setFocused(true);
        }
    };

    public ListEditorScreen(GuiScreen parent, ConfigProperty property, List<String> entries,
        Consumer<List<String>> onDone) {
        this.parent = parent;
        this.property = property;
        this.entries = new ArrayList<>(entries);
        this.onDone = onDone;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int windowWidth = Math.min(340, width - 32);
        int windowHeight = Math.min(260, height - 32);
        windowLeft = (width - windowWidth) / 2;
        windowTop = (height - windowHeight) / 2;
        windowRight = windowLeft + windowWidth;
        windowBottom = windowTop + windowHeight;

        buttonTop = windowBottom - PADDING - BUTTON_HEIGHT;
        inputTop = buttonTop - 14 - INPUT_HEIGHT;
        String previous = input == null ? "" : input.getText();
        // The box is drawn by drawScreen(); the text field only draws the text and the cursor.
        input = new GuiTextField(
            fontRendererObj,
            windowLeft + PADDING + 5,
            inputTop + (INPUT_HEIGHT - 8) / 2,
            windowWidth - PADDING * 2 - 10,
            8);
        input.setEnableBackgroundDrawing(false);
        input.setMaxStringLength(1000);
        input.setTextColor(Theme.TEXT);
        input.setText(previous);
        input.setFocused(true);

        int listTop = windowTop + 34;
        list.setBounds(windowLeft + PADDING, listTop, windowWidth - PADDING * 2, inputTop - 6 - listTop);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        input.updateCursorCounter();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Theme.roundedRect(windowLeft, windowTop, windowRight, windowBottom, Theme.WINDOW);
        Theme.outline(windowLeft, windowTop, windowRight, windowBottom, Theme.BORDER);

        int textLeft = windowLeft + PADDING;
        fontRendererObj.drawString(
            fontRendererObj.trimStringToWidth(
                EnumChatFormatting.BOLD + property.getName(),
                windowRight - windowLeft - PADDING * 2),
            textLeft,
            windowTop + 8,
            Theme.TEXT);
        fontRendererObj.drawString(
            I18n.format("confighub.list.summary", entries.size()),
            textLeft,
            windowTop + 20,
            Theme.TEXT_MUTED);
        list.draw(mouseX, mouseY);

        String problem = currentProblem();
        Theme.roundedRect(textLeft, inputTop, windowRight - PADDING, inputTop + INPUT_HEIGHT, Theme.FIELD);
        Theme.outline(
            textLeft,
            inputTop,
            windowRight - PADDING,
            inputTop + INPUT_HEIGHT,
            problem != null ? Theme.ERROR : Theme.ACCENT);
        if (input.getText()
            .isEmpty()) {
            fontRendererObj.drawString(
                I18n.format(editingIndex >= 0 ? "confighub.list.hint_edit" : "confighub.list.hint_add"),
                input.xPosition,
                input.yPosition,
                Theme.TEXT_MUTED);
        }
        input.drawTextBox();
        if (problem != null) {
            fontRendererObj.drawString(problem, textLeft, inputTop + INPUT_HEIGHT + 3, Theme.ERROR);
        }

        Theme.button(
            fontRendererObj,
            cancelLeft(),
            buttonTop,
            cancelLeft() + BUTTON_WIDTH,
            buttonTop + BUTTON_HEIGHT,
            I18n.format("confighub.button.cancel"),
            Theme.inside(
                mouseX,
                mouseY,
                cancelLeft(),
                buttonTop,
                cancelLeft() + BUTTON_WIDTH,
                buttonTop + BUTTON_HEIGHT),
            false);
        Theme.button(
            fontRendererObj,
            doneLeft(),
            buttonTop,
            doneLeft() + BUTTON_WIDTH,
            buttonTop + BUTTON_HEIGHT,
            I18n.format("confighub.button.done"),
            Theme.inside(mouseX, mouseY, doneLeft(), buttonTop, doneLeft() + BUTTON_WIDTH, buttonTop + BUTTON_HEIGHT),
            true);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int doneLeft() {
        return windowRight - PADDING - BUTTON_WIDTH;
    }

    private int cancelLeft() {
        return doneLeft() - 6 - BUTTON_WIDTH;
    }

    /** Why the text in the input box cannot be added, or null. Empty text is not a problem; Enter just ignores it. */
    private String currentProblem() {
        String text = input.getText();
        if (text.isEmpty()) {
            return null;
        }
        if (text.trim()
            .equals(">")) {
            return I18n.format("confighub.list.no_closing_bracket");
        }
        return ValueCheck.problem(property, text);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close(false);
        } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            submitInput();
        } else {
            input.textboxKeyTyped(typedChar, keyCode);
        }
    }

    private void submitInput() {
        String text = input.getText();
        if (text.isEmpty() || currentProblem() != null) {
            return;
        }
        if (editingIndex >= 0) {
            entries.set(editingIndex, text);
        } else {
            entries.add(text);
        }
        editingIndex = -1;
        input.setText("");
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (button != 0) {
            return;
        }
        if (Theme.inside(mouseX, mouseY, doneLeft(), buttonTop, doneLeft() + BUTTON_WIDTH, buttonTop + BUTTON_HEIGHT)) {
            close(true);
        } else if (Theme
            .inside(mouseX, mouseY, cancelLeft(), buttonTop, cancelLeft() + BUTTON_WIDTH, buttonTop + BUTTON_HEIGHT)) {
                close(false);
            } else {
                list.mouseClicked(mouseX, mouseY);
            }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceClick) {
        list.mouseDragged(mouseY);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button == 0) {
            list.mouseReleased();
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            list.mouseWheel(mouseX, mouseY, wheel);
        }
    }

    private void close(boolean apply) {
        if (apply) {
            onDone.accept(new ArrayList<>(entries));
        }
        mc.displayGuiScreen(parent);
    }
}
