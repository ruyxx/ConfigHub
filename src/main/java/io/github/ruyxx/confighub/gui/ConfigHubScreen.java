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
import io.github.ruyxx.confighub.config.ConfigFile;
import io.github.ruyxx.confighub.config.ConfigGroup;
import io.github.ruyxx.confighub.config.ConfigGrouper;
import io.github.ruyxx.confighub.config.ConfigLoader;
import io.github.ruyxx.confighub.config.ConfigProperty;
import io.github.ruyxx.confighub.config.PropertyType;
import io.github.ruyxx.confighub.config.SettingIndex;

/**
 * The main ConfigHub window: mods with a search box in the sidebar, settings on the right.
 *
 * <p>
 * Without a search the right side shows the selected mod's settings. While searching it shows every matching setting
 * of every mod; clicking a mod narrows the results to that mod, and clicking it again goes back. Read-only for now.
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
    /** A one-letter search matches almost all 66,000 settings; showing the first ones is enough to keep typing. */
    private static final int MAX_SEARCH_RESULTS = 1000;

    /** Every mod with at least one parsed config file, or an empty list if the config folder could not be read. */
    private final List<ConfigGroup> allGroups;
    private final SettingIndex index;
    /** Shown in the header: the scan summary, or an error. */
    private final String status;

    /** The trimmed search text; empty when not searching. */
    private String query = "";
    /** Settings matching {@link #query}, in index order. */
    private List<SettingIndex.Entry> matches = Collections.emptyList();
    private final Map<ConfigGroup, Integer> matchCountByGroup = new HashMap<>();

    /** {@link #allGroups} filtered by the search box. */
    private final List<ConfigGroup> visibleGroups = new ArrayList<>();
    private ConfigGroup selectedGroup;
    /** What the right-hand list currently shows, flattened into rows. Rebuilt by {@link #rebuildRows()}. */
    private final List<SettingRow> settingRows = new ArrayList<>();
    private String contentTitle = "";
    private String contentSummary = "";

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

            // While searching the badge counts matching settings; otherwise it counts files when there are several.
            int textTop = top + (MOD_ROW_HEIGHT - 8) / 2;
            int nameRight = right - 6;
            String badge = null;
            int badgeColor = Theme.TEXT_MUTED;
            if (!query.isEmpty()) {
                Integer count = matchCountByGroup.get(group);
                if (count != null) {
                    badge = String.valueOf(count);
                    badgeColor = Theme.ACCENT;
                }
            } else if (group.getFiles()
                .size() > 1) {
                    badge = String.valueOf(
                        group.getFiles()
                            .size());
                }
            if (badge != null) {
                int badgeWidth = fontRendererObj.getStringWidth(badge);
                fontRendererObj.drawString(badge, right - 6 - badgeWidth, textTop, badgeColor);
                nameRight -= badgeWidth + 6;
            }
            String name = fontRendererObj.trimStringToWidth(group.getDisplayName(), nameRight - left - 8);
            fontRendererObj.drawString(name, left + 8, textTop, group == selectedGroup ? Theme.TEXT : Theme.TEXT_DIM);
        }

        @Override
        protected void onRowClicked(int index) {
            ConfigGroup group = visibleGroups.get(index);
            // While searching, clicking the selected mod again goes back to the results of all mods.
            selectGroup(group == selectedGroup && !query.isEmpty() ? null : group);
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

            switch (row.kind) {
                case MOD:
                    if (hovered) {
                        Theme.roundedRect(left, top, right, top + SETTING_ROW_HEIGHT, Theme.HOVER);
                    }
                    fontRendererObj.drawString(
                        fontRendererObj.trimStringToWidth(EnumChatFormatting.BOLD + row.text, width - 4),
                        left + 2,
                        textTop,
                        Theme.ACCENT);
                    return;
                case FILE:
                    fontRendererObj.drawString(
                        fontRendererObj.trimStringToWidth(row.text, width),
                        left,
                        textTop + 2,
                        Theme.TEXT_MUTED);
                    return;
                case CATEGORY:
                    fontRendererObj.drawString(
                        fontRendererObj.trimStringToWidth(EnumChatFormatting.BOLD + row.text, width),
                        left,
                        textTop,
                        Theme.CATEGORY);
                    Theme.rect(left, top + SETTING_ROW_HEIGHT - 2, right, top + SETTING_ROW_HEIGHT - 1, Theme.BORDER);
                    return;
                case NOTE:
                    fontRendererObj.drawString(
                        fontRendererObj.trimStringToWidth(row.text, width),
                        left,
                        textTop,
                        Theme.TEXT_MUTED);
                    return;
                default:
                    if (hovered) {
                        Theme.roundedRect(left, top, right, top + SETTING_ROW_HEIGHT, Theme.HOVER);
                    }
                    // Name on the left, value on the right; the name may use up to 60% of the row.
                    int nameWidth = width * 3 / 5;
                    String name = fontRendererObj.trimStringToWidth(row.property.getName(), nameWidth - 10);
                    fontRendererObj.drawString(name, left + 6, textTop, Theme.TEXT);
                    drawValue(row.property, right - 4, top, width - nameWidth - 8);
            }
        }

        @Override
        protected void onRowClicked(int index) {
            SettingRow row = settingRows.get(index);
            if (row.kind == RowKind.MOD) {
                selectGroup(row.group);
            }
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
        index = new SettingIndex(groups);
        status = text;
        visibleGroups.addAll(allGroups);
        rebuildRows();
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

        // Leaves two text lines above the list for the title and summary.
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
                fontRendererObj.trimStringToWidth(I18n.format("confighub.gui.search_hint"), searchField.width),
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
        if (contentTitle.isEmpty()) {
            String hint = I18n.format("confighub.gui.select_mod");
            fontRendererObj.drawString(
                hint,
                sidebarRight + (windowRight - sidebarRight - fontRendererObj.getStringWidth(hint)) / 2,
                (windowTop + HEADER_HEIGHT + windowBottom) / 2 - 4,
                Theme.TEXT_MUTED);
            return;
        }
        int maxWidth = windowRight - left - PADDING;
        fontRendererObj.drawString(
            fontRendererObj.trimStringToWidth(EnumChatFormatting.BOLD + contentTitle, maxWidth),
            left,
            top + 2,
            Theme.TEXT);
        fontRendererObj
            .drawString(fontRendererObj.trimStringToWidth(contentSummary, maxWidth), left, top + 14, Theme.TEXT_MUTED);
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

    /**
     * Runs on every change of the search text. Mods stay in the sidebar if their name or a file path matches, or if
     * any of their settings matches.
     */
    private void applySearch() {
        query = searchField.getText()
            .trim();
        matches = index.search(query);
        matchCountByGroup.clear();
        for (SettingIndex.Entry entry : matches) {
            matchCountByGroup.merge(entry.getGroup(), 1, Integer::sum);
        }

        String lowerQuery = query.toLowerCase(Locale.ROOT);
        visibleGroups.clear();
        for (ConfigGroup group : allGroups) {
            if (matchCountByGroup.containsKey(group) || nameOrPathMatches(group, lowerQuery)) {
                visibleGroups.add(group);
            }
        }
        modList.scrollToTop();
        selectedGroup = null;
        rebuildRows();
    }

    private static boolean nameOrPathMatches(ConfigGroup group, String lowerQuery) {
        if (group.getDisplayName()
            .toLowerCase(Locale.ROOT)
            .contains(lowerQuery)) {
            return true;
        }
        for (ConfigFile file : group.getFiles()) {
            if (file.getRelativePath()
                .toLowerCase(Locale.ROOT)
                .contains(lowerQuery)) {
                return true;
            }
        }
        return false;
    }

    private void selectGroup(ConfigGroup group) {
        selectedGroup = group;
        rebuildRows();
    }

    /** Fills the right-hand list and its header from the search text and the selected mod. */
    private void rebuildRows() {
        settingRows.clear();
        settingList.scrollToTop();

        if (selectedGroup != null) {
            List<SettingIndex.Entry> all = index.entriesOf(selectedGroup);
            List<SettingIndex.Entry> shown = all;
            contentTitle = selectedGroup.getDisplayName();
            contentSummary = I18n.format(
                "confighub.gui.mod_summary",
                all.size(),
                selectedGroup.getFiles()
                    .size());
            if (!query.isEmpty()) {
                List<SettingIndex.Entry> inMod = new ArrayList<>();
                for (SettingIndex.Entry entry : matches) {
                    if (entry.getGroup() == selectedGroup) {
                        inMod.add(entry);
                    }
                }
                // A mod that matched only by its name shows all of its settings.
                if (!inMod.isEmpty()) {
                    shown = inMod;
                    contentSummary = I18n.format("confighub.gui.mod_matches", inMod.size());
                }
            }
            addRows(shown, false);
        } else if (!query.isEmpty()) {
            contentTitle = I18n.format("confighub.gui.results_title");
            contentSummary = matches.isEmpty() ? I18n.format("confighub.gui.results_none", query)
                : I18n.format("confighub.gui.results_summary", matches.size(), matchCountByGroup.size());
            addRows(matches.subList(0, Math.min(matches.size(), MAX_SEARCH_RESULTS)), true);
            if (matches.size() > MAX_SEARCH_RESULTS) {
                settingRows.add(
                    new SettingRow(
                        RowKind.NOTE,
                        I18n.format("confighub.gui.results_limit", MAX_SEARCH_RESULTS, matches.size()),
                        null,
                        null));
            }
        } else {
            contentTitle = "";
            contentSummary = "";
        }
    }

    /**
     * Turns settings into rows, adding a header row whenever the mod (if {@code withModHeaders}), file or category
     * changes from the previous setting.
     */
    private void addRows(List<SettingIndex.Entry> entries, boolean withModHeaders) {
        ConfigGroup lastGroup = null;
        ConfigFile lastFile = null;
        String lastCategory = null;
        for (SettingIndex.Entry entry : entries) {
            if (withModHeaders && entry.getGroup() != lastGroup) {
                settingRows.add(
                    new SettingRow(
                        RowKind.MOD,
                        entry.getGroup()
                            .getDisplayName(),
                        null,
                        entry.getGroup()));
                lastFile = null;
            }
            if (entry.getFile() != lastFile) {
                settingRows.add(
                    new SettingRow(
                        RowKind.FILE,
                        entry.getFile()
                            .getRelativePath(),
                        null,
                        null));
                lastCategory = null;
            }
            if (!entry.getCategoryPath()
                .equals(lastCategory)) {
                settingRows.add(new SettingRow(RowKind.CATEGORY, entry.getCategoryPath(), null, null));
            }
            settingRows.add(new SettingRow(RowKind.SETTING, null, entry.getProperty(), null));
            lastGroup = entry.getGroup();
            lastFile = entry.getFile();
            lastCategory = entry.getCategoryPath();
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
        /** A mod's name above its search results; clicking it shows only that mod. */
        MOD,
        FILE,
        CATEGORY,
        SETTING,
        /** A plain message, e.g. that only the first results are shown. */
        NOTE
    }

    /** One row of the settings list. {@code property} is set only for SETTING rows, {@code group} for MOD rows. */
    private static final class SettingRow {

        final RowKind kind;
        final String text;
        final ConfigProperty property;
        final ConfigGroup group;

        SettingRow(RowKind kind, String text, ConfigProperty property, ConfigGroup group) {
            this.kind = kind;
            this.text = text;
            this.property = property;
            this.group = group;
        }
    }
}
