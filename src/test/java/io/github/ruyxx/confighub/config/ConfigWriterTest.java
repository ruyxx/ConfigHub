package io.github.ruyxx.confighub.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigWriterTest {

    private static final List<String> LINES = Arrays.asList(
        "# Configuration file", // 0
        "", // 1
        "general {", // 2
        "    # Turns it on. [default: true]", // 3
        "    B:enabled=true", // 4
        "", // 5
        "    # Blocked dims. [default: [-1], [1]]", // 6
        "    I:dims <", // 7
        "        7", // 8
        "     >", // 9
        "", // 10
        "    # [range: 1 ~ 128, default: 64]", // 11
        "    I:\"stack = size\"=32", // 12
        "", // 13
        "    # Empty list. [default: [a]]", // 14
        "    S:names <", // 15
        "     >", // 16
        "}"); // 17

    @TempDir
    Path dir;

    @Test
    void changesOnlyTheValue() throws ConfigParseException {
        List<String> result = ConfigWriter
            .apply(LINES, Collections.singletonList(ConfigEdit.set(property(0), "false")));

        assertEquals("    B:enabled=false", result.get(4));
        // Every other line, comments included, is untouched.
        for (int i = 0; i < LINES.size(); i++) {
            if (i != 4) {
                assertEquals(LINES.get(i), result.get(i));
            }
        }
    }

    @Test
    void keepsQuotedNameContainingEquals() throws ConfigParseException {
        List<String> result = ConfigWriter.apply(LINES, Collections.singletonList(ConfigEdit.set(property(2), "100")));

        assertEquals("    I:\"stack = size\"=100", result.get(12));
    }

    @Test
    void growingListShiftsLinesBelowWithoutBreakingOtherEdits() throws ConfigParseException {
        List<String> result = ConfigWriter.apply(
            LINES,
            Arrays.asList(
                ConfigEdit.setList(property(1), Arrays.asList("-1", "1", "7")),
                ConfigEdit.set(property(2), "16"),
                ConfigEdit.set(property(0), "false")));

        assertEquals(LINES.size() + 2, result.size());
        assertEquals("    B:enabled=false", result.get(4));
        assertEquals(
            Arrays.asList("    I:dims <", "        -1", "        1", "        7", "     >"),
            result.subList(7, 12));
        assertEquals("    I:\"stack = size\"=16", result.get(14));
        // The result parses again, with the new values.
        assertEquals(Arrays.asList("-1", "1", "7"), parseProperty(result, 1).getListValues());
    }

    @Test
    void fillsEmptyListWithForgeIndentation() throws ConfigParseException {
        List<String> result = ConfigWriter
            .apply(LINES, Collections.singletonList(ConfigEdit.setList(property(3), Arrays.asList("a", "b"))));

        assertEquals(Arrays.asList("    S:names <", "        a", "        b", "     >"), result.subList(15, 19));
    }

    @Test
    void resetsToDefaults() throws ConfigParseException {
        assertEquals(
            "true",
            ConfigEdit.resetToDefault(property(0))
                .getValue());
        assertEquals(
            Arrays.asList("-1", "1"),
            ConfigEdit.resetToDefault(property(1))
                .getValues());
        assertEquals(
            "64",
            ConfigEdit.resetToDefault(property(2))
                .getValue());
        assertEquals(Collections.emptyList(), ConfigEdit.parseDefaultList(""));
        assertNull(ConfigEdit.parseDefaultList("not a list"));
    }

    @Test
    void refusesValuesThatWouldBreakTheFile() throws ConfigParseException {
        assertThrows(IllegalArgumentException.class, () -> ConfigEdit.set(property(0), "true\nB:injected=true"));
        assertThrows(IllegalArgumentException.class, () -> ConfigEdit.setList(property(1), Arrays.asList(" > ")));
        assertThrows(IllegalArgumentException.class, () -> ConfigEdit.set(property(1), "7"));
    }

    @Test
    void refusesTwoEditsOfOneProperty() throws ConfigParseException {
        ConfigProperty enabled = property(0);
        assertThrows(
            IllegalArgumentException.class,
            () -> ConfigWriter.apply(LINES, Arrays.asList(ConfigEdit.set(enabled, "a"), ConfigEdit.set(enabled, "b"))));
    }

    @Test
    void readAndRenderKeepFilesByteForByte() throws IOException, ConfigParseException {
        for (String content : Arrays.asList(
            "general {\r\n    B:a=true\r\n}\r\n",
            "general {\n    B:a=true\n}\n",
            "general {\n    B:a=true\n}",
            "\uFEFFgeneral {\r\n    B:a=true\r\n}\r\n")) {
            Path file = write("roundtrip.cfg", content);
            ConfigFile config = ConfigFile.read(file, "roundtrip.cfg");
            assertArrayEquals(content.getBytes(StandardCharsets.UTF_8), config.render(config.getLines()), content);
        }
    }

    @Test
    void savesWithBackupAndKeepsWindowsLineEndings() throws IOException, ConfigParseException {
        String original = String.join("\r\n", LINES) + "\r\n";
        Path file = write("Mod/settings.cfg", original);
        Path backups = dir.resolve("backups");

        ConfigFile config = ConfigFile.read(file, "Mod/settings.cfg");
        ConfigWriter.save(config, Collections.singletonList(ConfigEdit.set(property(config, 0), "false")), backups);

        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertEquals(original.replace("B:enabled=true", "B:enabled=false"), saved);
        assertEquals(original, read(backups.resolve("Mod/settings.cfg")));
        assertFalse(Files.exists(dir.resolve("Mod/settings.cfg.confighub-tmp")));

        // A second save keeps the first backup: it stays the file as it was before ConfigHub changed it.
        ConfigFile reloaded = ConfigFile.read(file, "Mod/settings.cfg");
        ConfigWriter.save(reloaded, Collections.singletonList(ConfigEdit.set(property(reloaded, 2), "8")), backups);
        assertEquals(original, read(backups.resolve("Mod/settings.cfg")));
        assertTrue(read(file).contains("=8"));
    }

    @Test
    void refusesToSaveWhenTheFileChangedOnDisk() throws IOException, ConfigParseException {
        Path file = write("settings.cfg", String.join("\n", LINES) + "\n");
        ConfigFile config = ConfigFile.read(file, "settings.cfg");
        String changedByMod = read(file).replace("=32", "=33");
        Files.write(file, changedByMod.getBytes(StandardCharsets.UTF_8));

        assertThrows(
            IOException.class,
            () -> ConfigWriter.save(
                config,
                Collections.singletonList(ConfigEdit.set(property(config, 0), "false")),
                dir.resolve("backups")));
        assertEquals(changedByMod, read(file));
        assertFalse(Files.exists(dir.resolve("backups")));
    }

    private static ConfigProperty property(int index) throws ConfigParseException {
        return parseProperty(LINES, index);
    }

    private static ConfigProperty property(ConfigFile file, int index) {
        return file.getCategories()
            .get(0)
            .getProperties()
            .get(index);
    }

    private static ConfigProperty parseProperty(List<String> lines, int index) throws ConfigParseException {
        return ForgeConfigParser.parse(lines)
            .get(0)
            .getProperties()
            .get(index);
    }

    private Path write(String relativePath, String content) throws IOException {
        Path file = dir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
