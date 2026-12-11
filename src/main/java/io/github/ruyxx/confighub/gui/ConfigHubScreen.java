package io.github.ruyxx.confighub.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.common.Loader;
import io.github.ruyxx.confighub.ClientProxy;
import io.github.ruyxx.confighub.ConfigHub;
import io.github.ruyxx.confighub.config.ConfigCategory;
import io.github.ruyxx.confighub.config.ConfigFile;
import io.github.ruyxx.confighub.config.ConfigLoader;
import io.github.ruyxx.confighub.config.ConfigProperty;

/**
 * The main ConfigHub window: config files with a search box on the left, the selected file's settings on the right,
 * grouped by category. Read-only for now.
 */
public class ConfigHubScreen extends GuiScreen {

    private static final int MARGIN = 8;
    private static final int ROW_HEIGHT = 12;
    private static final int TOOLTIP_WIDTH = 250;
    private static final int MAX_TOOLTIP_LIST_VALUES = 15;

    /** Every parsed file, or an empty list if the config folder could not be read. */
    private final List<ConfigFile> allFiles;
    /** Line shown at the bottom: the scan summary, or an error. */
    private final String status;

    /** {@link #allFiles} filtered by the search box. */
    private final List<ConfigFile> visibleFiles = new ArrayList<>();
    /** The selected file's categories and settings, flattened into the rows of the right-hand list. */
    private final List<SettingRow> settingRows = new ArrayList<>();
    private ConfigFile selectedFile;

    private GuiTextField searchField;
    private final ScrollList fileList = new ScrollList(ROW_HEIGHT) {

        @Override
        protected int getRowCount() {
            return visibleFiles.size();
        }

        @Override
        protected void drawRow(int index, int left, int top, int width, boolean hovered) {
            ConfigFile file = visibleFiles.get(index);
            if (file == selectedFile) {
                Gui.drawRect(left - 2, top, left + width, top + ROW_HEIGHT, 0x60FFFFFF);
            } else if (hovered) {
                Gui.drawRect(left - 2, top, left + width, top + ROW_HEIGHT, 0x30FFFFFF);
            }
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(file.getRelativePath(), width - 2),
                left,
                top + 2,
                0xE0E0E0);
        }

        @Override
        protected void onRowClicked(int index) {
            selectFile(visibleFiles.get(index));
        }
    };
    private final ScrollList settingList = new ScrollList(ROW_HEIGHT) {

        @Override
        protected int getRowCount() {
            return settingRows.size();
        }

        @Override
        protected void drawRow(int index, int left, int top, int width, boolean hovered) {
            SettingRow row = settingRows.get(index);
            if (row.property == null) {
                fontRendererObj
                    .drawString(fontRendererObj.trimStringToWidth(row.categoryPath, width), left, top + 2, 0xFFAA00);
                return;
            }
            if (hovered) {
                Gui.drawRect(left - 2, top, left + width, top + ROW_HEIGHT, 0x30FFFFFF);
            }
            // Name on the left, value right-aligned; the name may use up to 60% of the row.
            int nameWidth = width * 3 / 5;
            String name = fontRendererObj.trimStringToWidth(row.property.getName(), nameWidth - 6);
            fontRendererObj.drawString(name, left + 6, top + 2, 0xE0E0E0);
            String value = fontRendererObj.trimStringToWidth(displayValue(row.property), width - nameWidth - 4);
            fontRendererObj
                .drawString(value, left + width - 2 - fontRendererObj.getStringWidth(value), top + 2, 0xFFFF55);
        }
    };

    public ConfigHubScreen() {
        // Scanned in the constructor, not in initGui(), because initGui() runs again on every window resize.
        // shortcut: blocks the game for ~0.3 s on a full GTNH pack; move to a background thread if it grows.
        List<ConfigFile> files;
        String text;
        try {
            ConfigLoader.Result result = ConfigLoader.loadAll(
                Loader.instance()
                    .getConfigDir()
                    .toPath());
            files = result.getFiles();
            text = I18n.format(
                "confighub.gui.loaded",
                files.size(),
                result.getSkipped()
                    .size());
            ConfigHub.LOG.info(
                "Loaded {} config files, skipped {} that are not in Forge's format.",
                files.size(),
                result.getSkipped()
                    .size());
            result.getSkipped()
                .forEach((file, reason) -> ConfigHub.LOG.debug("Skipped {}: {}", file, reason));
        } catch (IOException e) {
            ConfigHub.LOG.error("Could not read the config folder", e);
            files = Collections.emptyList();
            text = I18n.format("confighub.gui.load_failed", e.getMessage());
        }
        allFiles = files;
        status = text;
        visibleFiles.addAll(allFiles);
    }

    @Override
    public void initGui() {
        // Lets a held key (e.g. Backspace in the search box) repeat.
        Keyboard.enableRepeatEvents(true);

        int listWidth = Math.max(120, Math.min(220, width / 3));
        int top = MARGIN + 14;
        int bottom = height - MARGIN - 12;

        String previousSearch = searchField == null ? "" : searchField.getText();
        searchField = new GuiTextField(fontRendererObj, MARGIN, top, listWidth, 14);
        searchField.setMaxStringLength(100);
        searchField.setText(previousSearch);
        searchField.setFocused(true);

        fileList.setBounds(MARGIN, top + 18, listWidth, bottom - top - 18);
        int settingsLeft = MARGIN * 2 + listWidth;
        settingList.setBounds(settingsLeft, top, width - settingsLeft - MARGIN, bottom - top);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        // Makes the text cursor blink.
        searchField.updateCursorCounter();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Dims the world behind the screen, like the vanilla pause menu.
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, I18n.format("confighub.gui.title"), width / 2, MARGIN, 0xFFFFFF);

        searchField.drawTextBox();
        if (searchField.getText()
            .isEmpty()) {
            fontRendererObj.drawString(I18n.format("confighub.gui.search_hint"), MARGIN + 4, MARGIN + 17, 0x808080);
        }
        fileList.draw(mouseX, mouseY);
        settingList.draw(mouseX, mouseY);

        if (selectedFile == null) {
            drawCenteredString(
                fontRendererObj,
                I18n.format("confighub.gui.select_file"),
                MARGIN * 2 + searchField.width + (width - MARGIN * 3 - searchField.width) / 2,
                height / 2,
                0x808080);
        }
        drawCenteredString(fontRendererObj, status, width / 2, height - MARGIN - 8, 0xA0A0A0);

        super.drawScreen(mouseX, mouseY, partialTicks);
        // Drawn last so it is on top of everything else.
        drawTooltip(mouseX, mouseY);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (searchField.textboxKeyTyped(typedChar, keyCode)) {
            applySearch();
            return;
        }
        // While a GUI is open, keys come here instead of to KeyInputEvent, so the open key is handled again to make it
        // a toggle. A letter bound as the open key still types into the focused search box, handled above.
        if (keyCode == ClientProxy.OPEN_KEY.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        // Closes the screen on ESC.
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        searchField.mouseClicked(mouseX, mouseY, button);
        if (button == 0) {
            fileList.mouseClicked(mouseX, mouseY);
            settingList.mouseClicked(mouseX, mouseY);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            // Mouse events use real window pixels with the origin at the bottom left; convert to GUI coordinates.
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            fileList.mouseWheel(mouseX, mouseY, wheel);
            settingList.mouseWheel(mouseX, mouseY, wheel);
        }
    }

    private void applySearch() {
        String query = searchField.getText()
            .trim()
            .toLowerCase(Locale.ROOT);
        visibleFiles.clear();
        for (ConfigFile file : allFiles) {
            if (file.getRelativePath()
                .toLowerCase(Locale.ROOT)
                .contains(query)) {
                visibleFiles.add(file);
            }
        }
        fileList.scrollToTop();
    }

    private void selectFile(ConfigFile file) {
        selectedFile = file;
        settingRows.clear();
        for (ConfigCategory category : file.getCategories()) {
            addRows(category, category.getName());
        }
        settingList.scrollToTop();
    }

    /** Adds a header row for the category, a row per setting, then the same for each subcategory. */
    private void addRows(ConfigCategory category, String path) {
        settingRows.add(new SettingRow(path, null));
        for (ConfigProperty property : category.getProperties()) {
            settingRows.add(new SettingRow(path, property));
        }
        for (ConfigCategory child : category.getChildren()) {
            addRows(child, path + " > " + child.getName());
        }
    }

    private void drawTooltip(int mouseX, int mouseY) {
        int index = settingList.getRowAt(mouseX, mouseY);
        if (index < 0 || settingRows.get(index).property == null) {
            return;
        }
        ConfigProperty property = settingRows.get(index).property;
        List<String> lines = new ArrayList<>();
        lines.add(EnumChatFormatting.YELLOW + property.getName());
        if (property.isList()) {
            // Some lists have hundreds of entries; a taller tooltip would run off the screen.
            List<String> values = property.getListValues();
            for (String value : values.subList(0, Math.min(values.size(), MAX_TOOLTIP_LIST_VALUES))) {
                lines.add(EnumChatFormatting.WHITE + "- " + value);
            }
            if (values.size() > MAX_TOOLTIP_LIST_VALUES) {
                lines.add(
                    EnumChatFormatting.WHITE
                        + I18n.format("confighub.gui.list_more", values.size() - MAX_TOOLTIP_LIST_VALUES));
            }
        }
        if (!property.getComment()
            .isEmpty()) {
            for (String line : fontRendererObj.listFormattedStringToWidth(property.getComment(), TOOLTIP_WIDTH)) {
                lines.add(EnumChatFormatting.GRAY + line);
            }
        }
        drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
    }

    private static String displayValue(ConfigProperty property) {
        if (property.isList()) {
            return I18n.format(
                "confighub.gui.list_size",
                property.getListValues()
                    .size());
        }
        return property.getValue()
            .isEmpty() ? "\"\"" : property.getValue();
    }

    /** One row of the settings list: a category header when {@code property} is null, otherwise a setting. */
    private static final class SettingRow {

        final String categoryPath;
        final ConfigProperty property;

        SettingRow(String categoryPath, ConfigProperty property) {
            this.categoryPath = categoryPath;
            this.property = property;
        }
    }
}
