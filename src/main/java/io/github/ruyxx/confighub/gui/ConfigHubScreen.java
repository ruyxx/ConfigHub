package io.github.ruyxx.confighub.gui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
import io.github.ruyxx.confighub.config.ConfigEdit;
import io.github.ruyxx.confighub.config.ConfigFile;
import io.github.ruyxx.confighub.config.ConfigGroup;
import io.github.ruyxx.confighub.config.ConfigGrouper;
import io.github.ruyxx.confighub.config.ConfigLoader;
import io.github.ruyxx.confighub.config.ConfigProperty;
import io.github.ruyxx.confighub.config.ConfigWriter;
import io.github.ruyxx.confighub.config.PropertyType;
import io.github.ruyxx.confighub.config.SettingIndex;
import io.github.ruyxx.confighub.config.ValueCheck;

/**
 * The main ConfigHub window: mods with a search box in the sidebar, settings on the right.
 *
 * <p>
 * Without a search the right side shows the selected mod's settings. While searching it shows every matching setting
 * of every mod; clicking a mod narrows the results to that mod, and clicking it again goes back.
 *
 * <p>
 * Changes are collected in {@link #pending} and only written to disk when the user clicks Save.
 */
public class ConfigHubScreen extends GuiScreen {

    private static final int HEADER_HEIGHT = 26;
    private static final int FOOTER_HEIGHT = 26;
    private static final int PADDING = 8;
    private static final int SEARCH_HEIGHT = 16;
    private static final int MOD_ROW_HEIGHT = 18;
    private static final int SETTING_ROW_HEIGHT = 16;
    private static final int TOOLTIP_WIDTH = 240;
    private static final int MAX_TOOLTIP_LIST_VALUES = 15;
    private static final int TOGGLE_WIDTH = 18;
    private static final int TOGGLE_HEIGHT = 10;
    private static final int BUTTON_WIDTH = 60;
    private static final int BUTTON_HEIGHT = 16;
    /** A one-letter search matches almost all 66,000 settings; showing the first ones is enough to keep typing. */
    private static final int MAX_SEARCH_RESULTS = 1000;

    /** Every mod with at least one parsed config file. Replaced after each save, which re-reads all files. */
    private List<ConfigGroup> allGroups;
    private SettingIndex index;
    /** Shown in the header: the scan summary, or an error. */
    private String status;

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

    /** Unsaved changes. ConfigProperty has no equals(), so the map compares by identity, which is what we want. */
    private final Map<ConfigProperty, Pending> pending = new LinkedHashMap<>();
    /** The setting whose value is being typed into {@link #valueField}, or null. */
    private SettingIndex.Entry editingEntry;
    private GuiTextField valueField;
    /** The result of the last save, shown in the footer until the next change. */
    private String message = "";
    private int messageColor;
    /** Set by the first ESC with unsaved changes; the second ESC then discards them and closes. */
    private boolean closeArmed;

    // Layout, recomputed in initGui() on every resize.
    private int windowLeft;
    private int windowTop;
    private int windowRight;
    private int windowBottom;
    private int sidebarRight;
    private int footerTop;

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
        protected void onRowClicked(int index, int mouseX, int rowLeft, int rowWidth) {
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
                    drawSettingRow(row.entry, left, top, width, hovered);
            }
        }

        @Override
        protected void onRowClicked(int index, int mouseX, int rowLeft, int rowWidth) {
            SettingRow row = settingRows.get(index);
            if (row.kind == RowKind.MOD) {
                selectGroup(row.group);
            } else if (row.kind == RowKind.SETTING) {
                settingClicked(row.entry, mouseX, rowLeft, rowWidth);
            }
        }
    };

    public ConfigHubScreen() {
        load();
        updateMatches();
        rebuildRows();
    }

    /**
     * Scans the config folder. Runs when the screen opens and after each save, because a save changes line numbers.
     * shortcut: blocks the game for ~0.3 s on a full GTNH pack; move to a background thread if it grows.
     */
    private void load() {
        List<ConfigGroup> groups;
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
            status = I18n.format(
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
            status = I18n.format("confighub.gui.load_failed", e.getMessage());
        }
        allGroups = groups;
        index = new SettingIndex(groups);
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
        footerTop = windowBottom - FOOTER_HEIGHT;

        String previousSearch = searchField == null ? "" : searchField.getText();
        int searchTop = contentTop + PADDING;
        // The boxes are drawn by this screen; the text fields only draw the text and the cursor.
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
        searchField.setFocused(editingEntry == null);

        int modListTop = searchTop + SEARCH_HEIGHT + PADDING;
        modList.setBounds(
            windowLeft + PADDING / 2,
            modListTop,
            sidebarWidth - PADDING,
            windowBottom - modListTop - PADDING / 2);

        // Leaves two text lines above the list for the title and summary, and the footer below it.
        int settingsTop = contentTop + PADDING + 26;
        settingList.setBounds(
            sidebarRight + PADDING,
            settingsTop,
            windowRight - sidebarRight - PADDING * 2 + 4,
            footerTop - settingsTop);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        // Makes the text cursors blink.
        searchField.updateCursorCounter();
        if (valueField != null) {
            valueField.updateCursorCounter();
        }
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
        drawFooter(mouseX, mouseY);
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
        Theme.rect(sidebarRight + 1, footerTop, windowRight - 1, footerTop + 1, Theme.BORDER);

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
                (windowTop + HEADER_HEIGHT + footerTop) / 2 - 4,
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

    /** Message on the left; Discard and Save on the right while there are unsaved changes. */
    private void drawFooter(int mouseX, int mouseY) {
        int buttonTop = footerTop + (FOOTER_HEIGHT - BUTTON_HEIGHT) / 2;
        int textRight = windowRight - PADDING;
        if (!pending.isEmpty()) {
            Theme.button(
                fontRendererObj,
                saveLeft(),
                buttonTop,
                saveLeft() + BUTTON_WIDTH,
                buttonTop + BUTTON_HEIGHT,
                I18n.format("confighub.button.save", pending.size()),
                Theme.inside(
                    mouseX,
                    mouseY,
                    saveLeft(),
                    buttonTop,
                    saveLeft() + BUTTON_WIDTH,
                    buttonTop + BUTTON_HEIGHT),
                true);
            Theme.button(
                fontRendererObj,
                discardLeft(),
                buttonTop,
                discardLeft() + BUTTON_WIDTH,
                buttonTop + BUTTON_HEIGHT,
                I18n.format("confighub.button.discard"),
                Theme.inside(
                    mouseX,
                    mouseY,
                    discardLeft(),
                    buttonTop,
                    discardLeft() + BUTTON_WIDTH,
                    buttonTop + BUTTON_HEIGHT),
                false);
            textRight = discardLeft() - PADDING;
        }

        String text;
        int color;
        String problem = editingEntry == null ? null
            : ValueCheck.problem(editingEntry.getProperty(), valueField.getText());
        if (problem != null) {
            text = problem;
            color = Theme.ERROR;
        } else if (!message.isEmpty()) {
            text = message;
            color = messageColor;
        } else if (!pending.isEmpty()) {
            text = I18n.format("confighub.gui.unsaved", pending.size());
            color = Theme.WARNING;
        } else {
            text = I18n.format("confighub.gui.footer_hint");
            color = Theme.TEXT_MUTED;
        }
        fontRendererObj.drawString(
            fontRendererObj.trimStringToWidth(text, textRight - sidebarRight - PADDING * 2),
            sidebarRight + PADDING + 1,
            footerTop + (FOOTER_HEIGHT - 8) / 2,
            color);
    }

    private int saveLeft() {
        return windowRight - PADDING - BUTTON_WIDTH;
    }

    private int discardLeft() {
        return saveLeft() - 6 - BUTTON_WIDTH;
    }

    // ---- Setting rows -------------------------------------------------------------------------------------------

    /**
     * Layout of a setting row, left to right: modified marker, name, "Reset" (when available), the value widget. The
     * value area is the right 40% of the row; {@link #settingClicked} hit-tests against the same numbers.
     */
    private void drawSettingRow(SettingIndex.Entry entry, int left, int top, int width, boolean hovered) {
        ConfigProperty property = entry.getProperty();
        int right = left + width;
        int textTop = top + (SETTING_ROW_HEIGHT - 8) / 2;
        if (hovered || entry == editingEntry) {
            Theme.roundedRect(left, top, right, top + SETTING_ROW_HEIGHT, Theme.HOVER);
        }
        if (pending.containsKey(property)) {
            Theme.rect(left, top + 3, left + 2, top + SETTING_ROW_HEIGHT - 3, Theme.WARNING);
        }
        int valueAreaLeft = valueAreaLeft(left, width);
        String name = fontRendererObj.trimStringToWidth(property.getName(), valueAreaLeft - left - 16);
        fontRendererObj.drawString(name, left + 6, textTop, Theme.TEXT);

        if (entry == editingEntry) {
            int boxLeft = valueAreaLeft + resetWidth();
            boolean valid = ValueCheck.problem(property, valueField.getText()) == null;
            Theme.roundedRect(boxLeft, top + 1, right - 4, top + SETTING_ROW_HEIGHT - 1, Theme.FIELD);
            Theme
                .outline(boxLeft, top + 1, right - 4, top + SETTING_ROW_HEIGHT - 1, valid ? Theme.ACCENT : Theme.ERROR);
            valueField.xPosition = boxLeft + 4;
            valueField.yPosition = textTop;
            valueField.width = right - 4 - boxLeft - 8;
            valueField.drawTextBox();
            return;
        }

        drawValue(property, right - 4, top, right - 4 - valueAreaLeft - resetWidth());
        if (hovered && canReset(property)) {
            // Drawn where settingClicked() looks for a reset click.
            fontRendererObj.drawString(I18n.format("confighub.button.reset"), valueAreaLeft, textTop, Theme.TEXT_MUTED);
        }
    }

    private int valueAreaLeft(int rowLeft, int rowWidth) {
        return rowLeft + rowWidth * 3 / 5;
    }

    /** Space kept free left of the value for the "Reset" label. */
    private int resetWidth() {
        return fontRendererObj.getStringWidth(I18n.format("confighub.button.reset")) + 8;
    }

    /**
     * Draws a setting's current (possibly unsaved) value right-aligned at {@code right}: a toggle for booleans, a box
     * otherwise.
     *
     * @return the left edge of what was drawn
     */
    private int drawValue(ConfigProperty property, int right, int rowTop, int maxWidth) {
        List<String> values = currentValues(property);
        if (isToggle(property)) {
            boolean on = "true".equalsIgnoreCase(
                values.get(0)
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
            return left;
        }

        String text;
        int color;
        if (property.isList()) {
            text = I18n.format("confighub.gui.list_size", values.size());
            color = Theme.TEXT_DIM;
        } else if (property.getType() == PropertyType.INTEGER || property.getType() == PropertyType.DOUBLE) {
            text = values.get(0);
            color = Theme.NUMBER;
        } else {
            text = values.get(0)
                .isEmpty() ? "\"\"" : values.get(0);
            color = Theme.STRING;
        }
        text = fontRendererObj.trimStringToWidth(text, maxWidth - 8);
        int boxLeft = right - fontRendererObj.getStringWidth(text) - 8;
        Theme.roundedRect(boxLeft, rowTop + 2, right, rowTop + SETTING_ROW_HEIGHT - 2, Theme.VALUE_BOX);
        fontRendererObj.drawString(text, boxLeft + 4, rowTop + (SETTING_ROW_HEIGHT - 8) / 2, color);
        return boxLeft;
    }

    private static boolean isToggle(ConfigProperty property) {
        return property.getType() == PropertyType.BOOLEAN && !property.isList();
    }

    /** Clicks in the value area edit the value; clicks on the "Reset" label in front of it reset it. */
    private void settingClicked(SettingIndex.Entry entry, int mouseX, int rowLeft, int rowWidth) {
        ConfigProperty property = entry.getProperty();
        int valueAreaLeft = valueAreaLeft(rowLeft, rowWidth);
        if (mouseX < valueAreaLeft) {
            return;
        }
        if (mouseX < valueAreaLeft + resetWidth()) {
            if (canReset(property)) {
                stage(entry, ConfigEdit.resetToDefault(property));
            }
            return;
        }
        if (isToggle(property)) {
            boolean on = "true".equalsIgnoreCase(
                currentValues(property).get(0)
                    .trim());
            stage(entry, ConfigEdit.set(property, on ? "false" : "true"));
        } else if (property.isList()) {
            mc.displayGuiScreen(
                new ListEditorScreen(
                    this,
                    property,
                    currentValues(property),
                    values -> stage(entry, ConfigEdit.setList(property, values))));
        } else {
            startEditing(entry);
        }
    }

    /** True if the comment names a default and the current value differs from it. */
    private boolean canReset(ConfigProperty property) {
        ConfigEdit reset = ConfigEdit.resetToDefault(property);
        return reset != null && !reset.getValues()
            .equals(currentValues(property));
    }

    // ---- Unsaved changes ----------------------------------------------------------------------------------------

    /** The value shown for a setting: the unsaved one if there is one, else the one in the file. */
    private List<String> currentValues(ConfigProperty property) {
        Pending change = pending.get(property);
        return change != null ? change.edit.getValues() : originalValues(property);
    }

    private static List<String> originalValues(ConfigProperty property) {
        return property.isList() ? property.getListValues() : Collections.singletonList(property.getValue());
    }

    /** Remembers a change; a change back to the value in the file is no change at all. */
    private void stage(SettingIndex.Entry entry, ConfigEdit edit) {
        ConfigProperty property = entry.getProperty();
        if (edit.getValues()
            .equals(originalValues(property))) {
            pending.remove(property);
        } else {
            pending.put(property, new Pending(entry, edit));
        }
        message = "";
        closeArmed = false;
    }

    private void startEditing(SettingIndex.Entry entry) {
        editingEntry = entry;
        valueField = new GuiTextField(fontRendererObj, 0, 0, 100, 8);
        valueField.setEnableBackgroundDrawing(false);
        valueField.setMaxStringLength(1000);
        valueField.setTextColor(Theme.TEXT);
        valueField.setText(currentValues(entry.getProperty()).get(0));
        valueField.setFocused(true);
        searchField.setFocused(false);
    }

    /** Ends inline editing, keeping the typed value only if Forge would accept it. */
    private void finishEditing(boolean keep) {
        if (editingEntry == null) {
            return;
        }
        ConfigProperty property = editingEntry.getProperty();
        String text = valueField.getText();
        if (keep && ValueCheck.problem(property, text) == null) {
            stage(editingEntry, ConfigEdit.set(property, text));
        }
        editingEntry = null;
        valueField = null;
    }

    /**
     * Writes all unsaved changes, one file at a time, then re-reads every file: line numbers change when a list grows
     * or shrinks, so the old {@link ConfigProperty} objects cannot be used for further edits.
     */
    private void save() {
        finishEditing(true);
        Map<ConfigFile, List<ConfigEdit>> editsByFile = new LinkedHashMap<>();
        for (Pending change : pending.values()) {
            editsByFile.computeIfAbsent(change.entry.getFile(), file -> new ArrayList<>())
                .add(change.edit);
        }

        Path backups = new File(mc.mcDataDir, "confighub-backups").toPath();
        List<ConfigFile> savedFiles = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (Map.Entry<ConfigFile, List<ConfigEdit>> fileEdits : editsByFile.entrySet()) {
            ConfigFile file = fileEdits.getKey();
            try {
                ConfigWriter.save(file, fileEdits.getValue(), backups);
                savedFiles.add(file);
                ConfigHub.LOG.info(
                    "Saved {} change(s) to {}",
                    fileEdits.getValue()
                        .size(),
                    file.getRelativePath());
            } catch (IOException | RuntimeException e) {
                // A failed file is left untouched by ConfigWriter; keep going with the others.
                ConfigHub.LOG.error("Could not save {}", file.getRelativePath(), e);
                failures.add(file.getRelativePath() + ": " + e.getMessage());
            }
        }

        // Before load(): a mod told about the change may save its config again, and the files must be read after that.
        Map<String, List<LiveApply.Change>> changesByMod = new LinkedHashMap<>();
        for (Pending change : pending.values()) {
            if (savedFiles.contains(change.entry.getFile())) {
                ConfigProperty property = change.entry.getProperty();
                changesByMod.computeIfAbsent(
                    change.entry.getGroup()
                        .getDisplayName(),
                    name -> new ArrayList<>())
                    .add(
                        new LiveApply.Change(
                            change.entry.getCategoryPath(),
                            property.getName(),
                            property.isList(),
                            originalValues(property),
                            change.edit.getValues()));
            }
        }
        List<String> appliedMods = new ArrayList<>();
        changesByMod.forEach((mod, changes) -> appliedMods.addAll(LiveApply.apply(mod, changes, this)));
        pending.clear();

        String selectedName = selectedGroup == null ? null : selectedGroup.getDisplayName();
        int modScroll = modList.getScroll();
        int settingScroll = settingList.getScroll();
        load();
        updateMatches();
        selectedGroup = null;
        for (ConfigGroup group : allGroups) {
            if (group.getDisplayName()
                .equals(selectedName)) {
                selectedGroup = group;
            }
        }
        rebuildRows();
        modList.setScroll(modScroll);
        settingList.setScroll(settingScroll);

        if (failures.isEmpty()) {
            message = appliedMods.isEmpty() ? I18n.format("confighub.gui.saved", savedFiles.size())
                : I18n.format("confighub.gui.saved_live", savedFiles.size(), String.join(", ", appliedMods));
            messageColor = Theme.SUCCESS;
        } else {
            message = I18n.format("confighub.gui.save_failed", failures.size(), failures.get(0));
            messageColor = Theme.ERROR;
        }
    }

    private void discard() {
        finishEditing(false);
        pending.clear();
        message = "";
        closeArmed = false;
    }

    // ---- Input --------------------------------------------------------------------------------------------------

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (editingEntry != null) {
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                finishEditing(true);
            } else if (keyCode == Keyboard.KEY_ESCAPE) {
                finishEditing(false);
            } else {
                valueField.textboxKeyTyped(typedChar, keyCode);
            }
            return;
        }
        if (searchField.textboxKeyTyped(typedChar, keyCode)) {
            applySearch();
            return;
        }
        // While a GUI is open, keys come here instead of to KeyInputEvent, so the open key is handled again to make it
        // a toggle. A letter bound as the open key still types into the focused search box, handled above.
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == ClientProxy.OPEN_KEY.getKeyCode()) {
            if (!pending.isEmpty() && !closeArmed) {
                closeArmed = true;
                message = I18n.format("confighub.gui.confirm_close");
                messageColor = Theme.WARNING;
                return;
            }
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (editingEntry != null) {
            // A click inside the box moves the cursor; anywhere else ends editing first.
            if (Theme.inside(
                mouseX,
                mouseY,
                valueField.xPosition - 4,
                valueField.yPosition - 4,
                valueField.xPosition + valueField.width + 4,
                valueField.yPosition + 12)) {
                valueField.mouseClicked(mouseX, mouseY, button);
                return;
            }
            finishEditing(true);
        }
        searchField.mouseClicked(mouseX, mouseY, button);
        if (button != 0) {
            return;
        }
        int buttonTop = footerTop + (FOOTER_HEIGHT - BUTTON_HEIGHT) / 2;
        if (!pending.isEmpty() && Theme
            .inside(mouseX, mouseY, saveLeft(), buttonTop, saveLeft() + BUTTON_WIDTH, buttonTop + BUTTON_HEIGHT)) {
            save();
            return;
        }
        if (!pending.isEmpty() && Theme.inside(
            mouseX,
            mouseY,
            discardLeft(),
            buttonTop,
            discardLeft() + BUTTON_WIDTH,
            buttonTop + BUTTON_HEIGHT)) {
            discard();
            return;
        }
        modList.mouseClicked(mouseX, mouseY);
        settingList.mouseClicked(mouseX, mouseY);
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

    // ---- Search and selection -----------------------------------------------------------------------------------

    /** Runs on every change of the search text. */
    private void applySearch() {
        query = searchField.getText()
            .trim();
        updateMatches();
        modList.scrollToTop();
        selectedGroup = null;
        rebuildRows();
    }

    /**
     * Finds the settings matching {@link #query}. Mods stay in the sidebar if their name or a file path matches, or if
     * any of their settings matches.
     */
    private void updateMatches() {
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
            settingRows.add(new SettingRow(RowKind.SETTING, null, entry, null));
            lastGroup = entry.getGroup();
            lastFile = entry.getFile();
            lastCategory = entry.getCategoryPath();
        }
    }

    private void drawTooltip(int mouseX, int mouseY) {
        int index = settingList.getRowAt(mouseX, mouseY);
        if (index < 0 || settingRows.get(index).kind != RowKind.SETTING || editingEntry != null) {
            return;
        }
        ConfigProperty property = settingRows.get(index).entry.getProperty();
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(EnumChatFormatting.BOLD + property.getName());
        colors.add(Theme.TEXT);
        if (property.isList()) {
            // Some lists have hundreds of entries; a taller tooltip would run off the screen.
            List<String> values = currentValues(property);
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
        if (pending.containsKey(property) && !property.isList()) {
            lines.add(I18n.format("confighub.gui.saved_value", property.getValue()));
            colors.add(Theme.WARNING);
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

    /** One row of the settings list. {@code entry} is set only for SETTING rows, {@code group} for MOD rows. */
    private static final class SettingRow {

        final RowKind kind;
        final String text;
        final SettingIndex.Entry entry;
        final ConfigGroup group;

        SettingRow(RowKind kind, String text, SettingIndex.Entry entry, ConfigGroup group) {
            this.kind = kind;
            this.text = text;
            this.entry = entry;
            this.group = group;
        }
    }

    /** An unsaved change and the setting it belongs to, which knows its file. */
    private static final class Pending {

        final SettingIndex.Entry entry;
        final ConfigEdit edit;

        Pending(SettingIndex.Entry entry, ConfigEdit edit) {
            this.entry = entry;
            this.edit = edit;
        }
    }
}
