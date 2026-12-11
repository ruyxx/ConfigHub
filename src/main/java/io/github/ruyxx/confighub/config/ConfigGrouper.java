package io.github.ruyxx.confighub.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Groups config files by the mod they belong to.
 *
 * <p>
 * Forge does not record which mod wrote which file, so this guesses from the name: a file in a subfolder belongs to
 * the folder ("GregTech/Recipes.cfg"), a file in the root to its own name ("Thaumcraft.cfg"). The guess is matched
 * against the loaded mods' ids and names, ignoring case, spaces and punctuation.
 */
public final class ConfigGrouper {

    private ConfigGrouper() {}

    /**
     * @param files    files sorted by relative path; each group keeps them in this order
     * @param modsById the loaded mods: mod id mapped to display name
     * @return groups sorted by display name, ignoring case
     */
    public static List<ConfigGroup> group(List<ConfigFile> files, Map<String, String> modsById) {
        Map<String, String> modNameByKey = new LinkedHashMap<>();
        for (Map.Entry<String, String> mod : modsById.entrySet()) {
            modNameByKey.put(normalize(mod.getKey()), mod.getValue());
        }
        for (Map.Entry<String, String> mod : modsById.entrySet()) {
            // Ids win over names when both normalize to the same key.
            modNameByKey.putIfAbsent(normalize(mod.getValue()), mod.getValue());
        }

        Map<String, ConfigGroup> groupsByKey = new LinkedHashMap<>();
        for (ConfigFile file : files) {
            String displayName = guessDisplayName(file.getRelativePath(), modNameByKey);
            groupsByKey.computeIfAbsent(displayName.toLowerCase(Locale.ROOT), key -> new ConfigGroup(displayName))
                .getFiles()
                .add(file);
        }

        List<ConfigGroup> groups = new ArrayList<>(groupsByKey.values());
        groups.sort(
            (a, b) -> a.getDisplayName()
                .compareToIgnoreCase(b.getDisplayName()));
        return groups;
    }

    private static String guessDisplayName(String relativePath, Map<String, String> modNameByKey) {
        int slash = relativePath.indexOf('/');
        String candidate = slash >= 0 ? relativePath.substring(0, slash) : stripExtension(relativePath);

        String modName = modNameByKey.get(normalize(candidate));
        if (modName == null) {
            // "IronChest-client.cfg" or "modid_common.cfg": try the part before the first separator.
            String prefix = candidate.split("[-_.]", 2)[0];
            modName = modNameByKey.get(normalize(prefix));
        }
        return modName != null ? modName : candidate;
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    /** "Applied Energistics 2" and "appliedenergistics2" both become "appliedenergistics2". */
    static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]", "");
    }
}
