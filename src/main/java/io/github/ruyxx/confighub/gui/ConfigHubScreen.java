package io.github.ruyxx.confighub.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import io.github.ruyxx.confighub.ClientProxy;
import io.github.ruyxx.confighub.ConfigHub;
import io.github.ruyxx.confighub.config.ConfigCategory;
import io.github.ruyxx.confighub.config.ConfigFile;
import io.github.ruyxx.confighub.config.ConfigGroup;
import io.github.ruyxx.confighub.config.ConfigGrouper;
import io.github.ruyxx.confighub.config.ConfigLoader;
import io.github.ruyxx.confighub.config.ConfigProperty;
import io.github.ruyxx.confighub.config.PropertyType;

/**
 * The main ConfigHub window: mods with a search box in the sidebar, the selected mod's settings on the right,
 * grouped by file and category. Read-only for now.
 */
public class ConfigHubScreen extends GuiScreen {

    private static final int HEADER_HEIGHT = 26;
    private static final int PADDING = 8;
    private static final int SEARCH_HEIGHT = 16;
    private static final int MOD_ROW_HEIGHT = 18;
    private static final int SETTING_ROW_HEIGHT = 16;
    private static final int TOOLTIP_WIDTH = 240;
    private static final int MAX_TOOLTIP_LIST_VALUES = 15;
    private static final int TOGGLE_WIDTH = 18;
    private static final int TOGGLE_HEIGHT = 10;

    /** Every mod with at least one parsed config file, or an empty list if the config folder could not be read. */
    private final List<ConfigGroup> allGroups;
    /** Shown in the header: the scan summary, or an error. */
    private final String status;

    /** {@link #allGroups} filtered by the search box. */
    private final List<ConfigGroup> visibleGroups = new ArrayList<>();
    /** The selected mod's files, categories and settings, flattened into the rows of the right-hand list. */
    private final List<SettingRow> settingRows = new ArrayList<>();
    private ConfigGroup selectedGroup;
    private int selectedSettingCount;

    // Layout, recomputed in initGui() on every resize.
    private int windowLeft;
    private int windowTop;
    private int windowRight;
    private int windowBottom;
    private int sidebarRight;

    private GuiTextField searchField;
    private final ScrollList modList = new ScrollList(MOD_ROW_HEIGHT) {

        @Override
        protected int getRowCount() {
            return visibleGroups.size();
        }

        @Override
        protected void drawRow(int index, int left, int top, int width, boolean hovered) {
            ConfigGroup group = visibleGroups.get(index);
            int right = left + width;
            if (group == selectedGroup) {
                Theme.roundedRect(left, top + 1, right, top + MOD_ROW_HEIGHT - 1, Theme.SELECTED);
                Theme.rect(left, top + 4, left + 2, top + MOD_ROW_HEIGHT - 4, Theme.ACCENT);
            } else if (hovered) {
                Theme.roundedRect(left, top + 1, right, top + MOD_ROW_HEIGHT - 1, Theme.HOVER);
            }

            int textTop = top + (MOD_ROW_HEIGHT - 8) / 2;
            int nameRight = right - 6;
            int fileCount = group.getFiles()
                .size();
            if (fileCount > 1) {
                String count = String.valueOf(fileCount);
                int countWidth = fontRendererObj.getStringWidth(count);
                fontRendererObj.drawString(count, right - 6 - countWidth, textTop, Theme.TEXT_MUTED);
                nameRight -= countWidth + 6;
            }
            String name = fontRendererObj.trimStringToWidth(group.getDisplayName(), nameRight - left - 8);
            fontRendererObj.drawString(name, left + 8, textTop, group == selectedGroup ? Theme.TEXT : Theme.TEXT_DIM);
        }

        @Override
        protected void onRowClicked(int index) {
            selectGroup(visibleGroups.get(index));
        }
    };
    private final ScrollList settingList = new ScrollList(SETTING_ROW_HEIGHT) {

        @Override
        protected int getRowCount() {
            return settingRows.size();
        }

        @Override
        protected void drawRow(int index, int left, int top, int width, boolean hovered) {
            SettingRow row = settingRows.get(index);
            int right = left + width;
            int textTop = top + (SETTING_ROW_HEIGHT - 8) / 2;

            if (row.kind == RowKind.FILE) {
                fontRendererObj.drawString(
                    fontRendererObj.trimStringToWidth(row.text, width),
                    left,
                    textTop + 2,
                    Theme.TEXT_MUTED);
                return;
            }
            if (row.kind == RowKind.CATEGORY) {
                fontRendererObj.drawString(
                    fontRendererObj.trimStringToWidth(EnumChatFormatting.BOLD + row.text, width),
                    left,
                    textTop,
                    Theme.CATEGORY);
                Theme.rect(left, top + SETTING_ROW_HEIGHT - 2, right, top + SETTING_ROW_HEIGHT - 1, Theme.BORDER);
                return;
            }

            if (hovered) {
                Theme.roundedRect(left, top, right, top + SETTING_ROW_HEIGHT, Theme.HOVER);
            }
            // Name on the left, value on the right; the name may use up to 60% of the row.
            int nameWidth = width * 3 / 5;
            String name = fontRendererObj.trimStringToWidth(row.property.getName(), nameWidth - 10);
            fontRendererObj.drawString(name, left + 6, textTop, Theme.TEXT);
            drawValue(row.property, right - 4, top, width - nameWidth - 8);
        }
    };

    public ConfigHubScreen() {
        // Scanned in the constructor, not in initGui(), because initGui() runs again on every window resize.
        // shortcut: blocks the game for ~0.3 s on a full GTNH pack; move to a background thread if it grows.
        List<ConfigGroup> groups;
        String text;
        try {
            ConfigLoader.Result result = ConfigLoader.loadAll(
                Loader.instance()
                    .getConfigDir()
                    .toPath());
            Map<String, String> modsById = new HashMap<>();
            for (ModContainer mod : Loader.instance()
                .getModList()) {
                modsById.put(mod.getModId(), mod.getName());
            }
            groups = ConfigGrouper.group(result.getFiles(), modsById);
            text = I18n.format(
                "confighub.gui.loaded",
                groups.size(),
                result.getFiles()
                    .size());
            ConfigHub.LOG.info(
                "Loaded {} config files in {} groups, skipped {} that are not in Forge's format.",
                result.getFiles()
                    .size(),
                groups.size(),
                result.getSkipped()
                    .size());
            result.getSkipped()
                .forEach((file, reason) -> ConfigHub.LOG.debug("Skipped {}: {}", file, reason));
        } catch (IOException e) {
            ConfigHub.LOG.error("Could not read the config folder", e);
            groups = Collections.emptyList();
            text = I18n.format("confighub.gui.load_failed", e.getMessage());
        }
        allGroups = groups;
        status = text;
        visibleGroups.addAll(allGroups);
    }

    @Override
    public void initGui() {
        // Lets a held key (e.g. Backspace in the search box) repeat.
        Keyboard.enableRepeatEvents(true);

        int margin = Math.max(8, Math.min(width, height) / 16);
        windowLeft = margin;
        windowTop = margin;
        windowRight = width - margin;
        windowBottom = height - margin;
        int sidebarWidth = Math.max(130, Math.min(200, (windowRight - windowLeft) / 4));
        sidebarRight = windowLeft + sidebarWidth;
        int contentTop = windowTop + HEADER_HEIGHT;

        String previousSearch = searchField == null ? "" : searchField.getText();
        int searchTop = contentTop + PADDING;
        // The box is drawn by drawSearchBox(); the text field only draws the text and the cursor.
        searchField = new GuiTextField(
            fontRendererObj,
            windowLeft + PADDING + 6,
            searchTop + (SEARCH_HEIGHT - 8) / 2,
            sidebarWidth - PADDING * 2 - 12,
            8);
        searchField.setEnableBackgroundDrawing(false);
        searchField.setMaxStringLength(100);
        searchField.setTextColor(Theme.TEXT);
        searchField.setText(previousSearch);
        searchField.setFocused(true);

        int modListTop = searchTop + SEARCH_HEIGHT + PADDING;
        modList.setBounds(
            windowLeft + PADDING / 2,
            modListTop,
            sidebarWidth - PADDING,
            windowBottom - modListTop - PADDING / 2);

        // Leaves two text lines above the list for the selected mod's name and summary.
        int settingsTop = contentTop + PADDING + 26;
        settingList.setBounds(
            sidebarRight + PADDING,
            settingsTop,
            windowRight - sidebarRight - PADDING * 2 + 4,
            windowBottom - settingsTop - PADDING / 2);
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
        // Dims the world behind the window, like the vanilla pause menu.
        drawDefaultBackground();
        drawWindow();
        drawSearchBox();
        modList.draw(mouseX, mouseY);
        drawContentHeader();
        settingList.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partialTicks);
        // Drawn last so it is on top of everything else.
        drawTooltip(mouseX, mouseY);
    }

    private void drawWindow() {
        Theme.roundedRect(windowLeft, windowTop, windowRight, windowBottom, Theme.WINDOW);
        Theme.outline(windowLeft, windowTop, windowRight, windowBottom, Theme.BORDER);
        int contentTop = windowTop + HEADER_HEIGHT;
        Theme.rect(windowLeft + 1, contentTop, sidebarRight, windowBottom - 1, Theme.SIDEBAR);
        Theme.rect(windowLeft + 1, contentTop, windowRight - 1, contentTop + 1, Theme.BORDER);
        Theme.rect(sidebarRight, contentTop, sidebarRight + 1, windowBottom - 1, Theme.BORDER);

        int titleTop = windowTop + (HEADER_HEIGHT - 8) / 2;
        fontRendererObj.drawString(
            EnumChatFormatting.BOLD + I18n.format("confighub.gui.title"),
            windowLeft + PADDING + 2,
            titleTop,
            Theme.ACCENT);
        fontRendererObj.drawString(
            status,
            windowRight - PADDING - fontRendererObj.getStringWidth(status),
            titleTop,
            Theme.TEXT_MUTED);
    }

    private void drawSearchBox() {
        int left = windowLeft + PADDING;
        int top = windowTop + HEADER_HEIGHT + PADDING;
        int right = sidebarRight - PADDING;
        Theme.roundedRect(left, top, right, top + SEARCH_HEIGHT, Theme.FIELD);
        Theme.outline(left, top, right, top + SEARCH_HEIGHT, searchField.isFocused() ? Theme.ACCENT : Theme.BORDER);
        if (searchField.getText()
            .isEmpty()) {
            fontRendererObj.drawString(
                I18n.format("confighub.gui.search_hint"),
                searchField.xPosition,
                searchField.yPosition,
                Theme.TEXT_MUTED);
        }
        searchField.drawTextBox();

        if (visibleGroups.isEmpty() && !allGroups.isEmpty()) {
            String noMatch = I18n.format("confighub.gui.no_mods");
            fontRendererObj.drawString(
                noMatch,
                windowLeft + (sidebarRight - windowLeft - fontRendererObj.getStringWidth(noMatch)) / 2,
                top + SEARCH_HEIGHT + PADDING * 2,
                Theme.TEXT_MUTED);
        }
    }

    private void drawContentHeader() {
        int left = sidebarRight + PADDING;
        int top = windowTop + HEADER_HEIGHT + PADDING;
        if (selectedGroup == null) {
            String hint = I18n.format("confighub.gui.select_mod");
            fontRendererObj.drawString(
                hint,
                sidebarRight + (windowRight - sidebarRight - fontRendererObj.getStringWidth(hint)) / 2,
                (windowTop + HEADER_HEIGHT + windowBottom) / 2 - 4,
                Theme.TEXT_MUTED);
            return;
        }
        fontRendererObj.drawString(
            fontRendererObj.trimStringToWidth(
                EnumChatFormatting.BOLD + selectedGroup.getDisplayName(),
                windowRight - left - PADDING),
            left,
            top + 2,
            Theme.TEXT);
        fontRendererObj.drawString(
            I18n.format(
                "confighub.gui.mod_summary",
                selectedSettingCount,
                selectedGroup.getFiles()
                    .size()),
            left,
            top + 14,
            Theme.TEXT_MUTED);
    }

    /** Draws a setting's value right-aligned at {@code right}: a toggle for booleans, a value box otherwise. */
    private void drawValue(ConfigProperty property, int right, int rowTop, int maxWidth) {
        if (property.getType() == PropertyType.BOOLEAN && !property.isList()) {
            boolean on = "true".equalsIgnoreCase(
                property.getValue()
                    .trim());
            int top = rowTop + (SETTING_ROW_HEIGHT - TOGGLE_HEIGHT) / 2;
            int left = right - TOGGLE_WIDTH;
            Theme.roundedRect(left, top, right, top + TOGGLE_HEIGHT, on ? Theme.TOGGLE_ON : Theme.TOGGLE_OFF);
            int knobLeft = on ? right - TOGGLE_HEIGHT + 1 : left + 1;
            Theme.roundedRect(
                knobLeft,
                top + 1,
                knobLeft + TOGGLE_HEIGHT - 2,
                top + TOGGLE_HEIGHT - 1,
                Theme.TOGGLE_KNOB);
            return;
        }

        String text;
        int color;
        if (property.isList()) {
            text = I18n.format(
                "confighub.gui.list_size",
                property.getListValues()
                    .size());
            color = Theme.TEXT_DIM;
        } else if (property.getType() == PropertyType.INTEGER || property.getType() == PropertyType.DOUBLE) {
            text = property.getValue();
            color = Theme.NUMBER;
        } else {
            text = property.getValue()
                .isEmpty() ? "\"\"" : property.getValue();
            color = Theme.STRING;
        }
        text = fontRendererObj.trimStringToWidth(text, maxWidth - 8);
        int boxLeft = right - fontRendererObj.getStringWidth(text) - 8;
        Theme.roundedRect(boxLeft, rowTop + 2, right, rowTop + SETTING_ROW_HEIGHT - 2, Theme.VALUE_BOX);
        fontRendererObj.drawString(text, boxLeft + 4, rowTop + (SETTING_ROW_HEIGHT - 8) / 2, color);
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
            modList.mouseClicked(mouseX, mouseY);
            settingList.mouseClicked(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceClick) {
        modList.mouseDragged(mouseY);
        settingList.mouseDragged(mouseY);
    }

    /** Called on mouse moves with button -1, and with the button number when a button is released. */
    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button == 0) {
            modList.mouseReleased();
            settingList.mouseReleased();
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
            modList.mouseWheel(mouseX, mouseY, wheel);
            settingList.mouseWheel(mouseX, mouseY, wheel);
        }
    }

    /** Keeps mods whose name or any of whose file paths contain the search text, ignoring case. */
    private void applySearch() {
        String query = searchField.getText()
            .trim()
            .toLowerCase(Locale.ROOT);
        visibleGroups.clear();
        for (ConfigGroup group : allGroups) {
            if (matches(group, query)) {
                visibleGroups.add(group);
            }
        }
        modList.scrollToTop();
    }

    private static boolean matches(ConfigGroup group, String query) {
        if (group.getDisplayName()
            .toLowerCase(Locale.ROOT)
            .contains(query)) {
            return true;
        }
        for (ConfigFile file : group.getFiles()) {
            if (file.getRelativePath()
                .toLowerCase(Locale.ROOT)
                .contains(query)) {
                return true;
            }
        }
        return false;
    }

    private void selectGroup(ConfigGroup group) {
        selectedGroup = group;
        selectedSettingCount = 0;
        settingRows.clear();
        for (ConfigFile file : group.getFiles()) {
            settingRows.add(new SettingRow(RowKind.FILE, file.getRelativePath(), null));
            for (ConfigCategory category : file.getCategories()) {
                addRows(category, category.getName());
            }
        }
        settingList.scrollToTop();
    }

    /** Adds a header row for the category, a row per setting, then the same for each subcategory. */
    private void addRows(ConfigCategory category, String path) {
        settingRows.add(new SettingRow(RowKind.CATEGORY, path, null));
        for (ConfigProperty property : category.getProperties()) {
            settingRows.add(new SettingRow(RowKind.SETTING, path, property));
            selectedSettingCount++;
        }
        for (ConfigCategory child : category.getChildren()) {
            addRows(child, path + " > " + child.getName());
        }
    }

    private void drawTooltip(int mouseX, int mouseY) {
        int index = settingList.getRowAt(mouseX, mouseY);
        if (index < 0 || settingRows.get(index).kind != RowKind.SETTING) {
            return;
        }
        ConfigProperty property = settingRows.get(index).property;
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(EnumChatFormatting.BOLD + property.getName());
        colors.add(Theme.TEXT);
        if (property.isList()) {
            // Some lists have hundreds of entries; a taller tooltip would run off the screen.
            List<String> values = property.getListValues();
            for (String value : values.subList(0, Math.min(values.size(), MAX_TOOLTIP_LIST_VALUES))) {
                lines.add("- " + value);
                colors.add(Theme.STRING);
            }
            if (values.size() > MAX_TOOLTIP_LIST_VALUES) {
                lines.add(I18n.format("confighub.gui.list_more", values.size() - MAX_TOOLTIP_LIST_VALUES));
                colors.add(Theme.TEXT_MUTED);
            }
        }
        if (!property.getComment()
            .isEmpty()) {
            for (String line : fontRendererObj.listFormattedStringToWidth(property.getComment(), TOOLTIP_WIDTH)) {
                lines.add(line);
                colors.add(Theme.TEXT_DIM);
            }
        }

        int tooltipWidth = 0;
        for (String line : lines) {
            tooltipWidth = Math.max(tooltipWidth, fontRendererObj.getStringWidth(line));
        }
        int tooltipHeight = lines.size() * 10 - 2;
        // Below and to the right of the mouse, moved back inside the screen if it would stick out.
        int left = Math.min(mouseX + 12, width - tooltipWidth - 10);
        int top = Math.min(mouseY + 12, height - tooltipHeight - 10);
        Theme.roundedRect(left - 5, top - 5, left + tooltipWidth + 5, top + tooltipHeight + 5, 0xF80D0E12);
        Theme.outline(left - 5, top - 5, left + tooltipWidth + 5, top + tooltipHeight + 5, Theme.BORDER);
        for (int i = 0; i < lines.size(); i++) {
            fontRendererObj.drawString(lines.get(i), left, top + i * 10, colors.get(i));
        }
    }

    private enum RowKind {
        FILE,
        CATEGORY,
        SETTING
    }

    /** One row of the settings list. {@code property} is set only for {@link RowKind#SETTING}. */
    private static final class SettingRow {

        final RowKind kind;
        final String text;
        final ConfigProperty property;

        SettingRow(RowKind kind, String text, ConfigProperty property) {
            this.kind = kind;
            this.text = text;
            this.property = property;
        }
    }
}
