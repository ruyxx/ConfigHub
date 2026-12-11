package io.github.ruyxx.confighub.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingIndexTest {

    private ConfigGroup gregtech;
    private ConfigGroup thaumcraft;
    private SettingIndex index;

    @BeforeEach
    void setUp() throws ConfigParseException {
        gregtech = group(
            "GregTech",
            "GregTech/Pollution.cfg",
            "pollution {",
            "    # Turns machine pollution on or off.",
            "    B:enablePollution=true",
            "    smog {",
            "        I:smogLimit=500000",
            "    }",
            "}");
        thaumcraft = group(
            "Thaumcraft",
            "Thaumcraft.cfg",
            "general {",
            "    # How fast flux spreads. Higher means more pollution.",
            "    D:fluxRate=0.5",
            "    B:showHud=true",
            "}");
        index = new SettingIndex(Arrays.asList(gregtech, thaumcraft));
    }

    @Test
    void indexesEverySettingIncludingSubcategories() {
        assertEquals(4, index.size());
        SettingIndex.Entry smog = index.entriesOf(gregtech)
            .get(1);
        assertEquals(
            "smogLimit",
            smog.getProperty()
                .getName());
        assertEquals("pollution > smog", smog.getCategoryPath());
    }

    @Test
    void searchesNamesAndCommentsAcrossMods() {
        // "pollution" is in a GregTech name and in a Thaumcraft comment; matching ignores case.
        assertEquals(Arrays.asList("enablePollution", "smogLimit", "fluxRate"), names(index.search("POLLUTION")));
    }

    @Test
    void everyWordMustMatch() {
        assertEquals(Arrays.asList("fluxRate"), names(index.search("pollution  flux")));
    }

    @Test
    void searchesCategoryAndModName() {
        assertEquals(Arrays.asList("smogLimit"), names(index.search("smog limit")));
        assertEquals(Arrays.asList("fluxRate", "showHud"), names(index.search("thaumcraft")));
    }

    @Test
    void blankQueryFindsNothing() {
        assertTrue(
            index.search("   ")
                .isEmpty());
    }

    private static ConfigGroup group(String name, String path, String... lines) throws ConfigParseException {
        ConfigGroup group = new ConfigGroup(name);
        group.getFiles()
            .add(
                new ConfigFile(
                    Paths.get(path),
                    path,
                    ForgeConfigParser.parse(Arrays.asList(lines)),
                    Arrays.asList(lines),
                    "\n",
                    true));
        return group;
    }

    private static List<String> names(List<SettingIndex.Entry> entries) {
        return entries.stream()
            .map(
                entry -> entry.getProperty()
                    .getName())
            .collect(Collectors.toList());
    }
}
