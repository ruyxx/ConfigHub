package io.github.ruyxx.confighub.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Every setting of every mod in one flat list, so a search can scan all of them quickly.
 *
 * <p>
 * Each entry keeps a lower-case "search text" (setting name, comment, category, file and mod name) built once, so a
 * search over the ~66,000 settings of a GTNH pack is a plain {@code contains} loop with no allocation per entry.
 */
public final class SettingIndex {

    /** One setting with where it lives. */
    public static final class Entry {

        private final ConfigGroup group;
        private final ConfigFile file;
        private final String categoryPath;
        private final ConfigProperty property;
        private final String searchText;

        Entry(ConfigGroup group, ConfigFile file, String categoryPath, ConfigProperty property) {
            this.group = group;
            this.file = file;
            this.categoryPath = categoryPath;
            this.property = property;
            this.searchText = String
                .join(
                    "\n",
                    property.getName(),
                    property.getComment(),
                    categoryPath,
                    file.getRelativePath(),
                    group.getDisplayName())
                .toLowerCase(Locale.ROOT);
        }

        public ConfigGroup getGroup() {
            return group;
        }

        public ConfigFile getFile() {
            return file;
        }

        /** Category names from the outermost one in, e.g. "general > client". */
        public String getCategoryPath() {
            return categoryPath;
        }

        public ConfigProperty getProperty() {
            return property;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    /** Entries come out in the order of {@code groups}, then files, then categories depth first. */
    public SettingIndex(List<ConfigGroup> groups) {
        for (ConfigGroup group : groups) {
            for (ConfigFile file : group.getFiles()) {
                for (ConfigCategory category : file.getCategories()) {
                    addCategory(group, file, category, category.getName());
                }
            }
        }
    }

    private void addCategory(ConfigGroup group, ConfigFile file, ConfigCategory category, String path) {
        for (ConfigProperty property : category.getProperties()) {
            entries.add(new Entry(group, file, path, property));
        }
        for (ConfigCategory child : category.getChildren()) {
            addCategory(group, file, child, path + " > " + child.getName());
        }
    }

    public int size() {
        return entries.size();
    }

    /** All settings of one mod, in file order. */
    public List<Entry> entriesOf(ConfigGroup group) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.group == group) {
                result.add(entry);
            }
        }
        return result;
    }

    /**
     * Finds settings that contain every word of {@code query}, ignoring case, anywhere in their name, comment,
     * category, file path or mod name. "pollution smog" finds settings mentioning both words.
     *
     * @return matches in index order; empty for a blank query
     */
    public List<Entry> search(String query) {
        String[] words = query.trim()
            .toLowerCase(Locale.ROOT)
            .split("\\s+");
        if (words[0].isEmpty()) {
            return Collections.emptyList();
        }
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (containsAll(entry.searchText, words)) {
                result.add(entry);
            }
        }
        return result;
    }

    private static boolean containsAll(String text, String[] words) {
        for (String word : words) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }
}
