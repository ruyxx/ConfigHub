package io.github.ruyxx.confighub.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class ConfigGrouperTest {

    private static final Map<String, String> MODS = new LinkedHashMap<>();

    static {
        MODS.put("gregtech", "GregTech");
        MODS.put("Thaumcraft", "Thaumcraft");
        MODS.put("IronChest", "Iron Chest");
        MODS.put("appliedenergistics2", "Applied Energistics 2");
    }

    @Test
    void groupsSubfolderFilesUnderOneMod() {
        List<ConfigGroup> groups = ConfigGrouper.group(files("GregTech/GregTech.cfg", "GregTech/Recipes.cfg"), MODS);

        assertEquals(1, groups.size());
        assertEquals(
            "GregTech",
            groups.get(0)
                .getDisplayName());
        assertEquals(
            2,
            groups.get(0)
                .getFiles()
                .size());
    }

    @Test
    void matchesIdsAndNamesIgnoringCaseAndPunctuation() {
        List<ConfigGroup> groups = ConfigGrouper
            .group(files("Applied Energistics 2.cfg", "IronChest-client.cfg", "thaumcraft.cfg"), MODS);

        assertEquals(Arrays.asList("Applied Energistics 2", "Iron Chest", "Thaumcraft"), names(groups));
    }

    @Test
    void unknownFilesKeepTheirOwnNameAndAreSorted() {
        List<ConfigGroup> groups = ConfigGrouper
            .group(files("zeta_mod.cfg", "Alpha/settings.cfg", "Thaumcraft.cfg"), MODS);

        assertEquals(Arrays.asList("Alpha", "Thaumcraft", "zeta_mod"), names(groups));
    }

    @Test
    void worksWithoutAnyLoadedMods() {
        List<ConfigGroup> groups = ConfigGrouper.group(files("a.cfg", "A/b.cfg"), Collections.emptyMap());

        // "a" and "A" differ only in case, so they form one group.
        assertEquals(1, groups.size());
        assertEquals(
            2,
            groups.get(0)
                .getFiles()
                .size());
    }

    private static List<ConfigFile> files(String... relativePaths) {
        return Arrays.stream(relativePaths)
            .map(
                path -> new ConfigFile(
                    Paths.get(path),
                    path,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    "\n",
                    true))
            .collect(Collectors.toList());
    }

    private static List<String> names(List<ConfigGroup> groups) {
        return groups.stream()
            .map(ConfigGroup::getDisplayName)
            .collect(Collectors.toList());
    }
}
