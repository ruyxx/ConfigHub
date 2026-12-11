package io.github.ruyxx.confighub.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {

    @TempDir
    Path configDir;

    @Test
    void loadsCfgFilesFromSubfoldersAndSkipsTheRest() throws IOException {
        write("zeta.cfg", "general {", "    B:a=true", "}");
        write("GregTech/GregTech.cfg", "machines {", "    I:speed=2", "}");
        write("Alpha.CFG", "general {", "}");
        write("notForge.cfg", "enabled=true");
        write("settings.json", "{ \"not\": \"a cfg\" }");

        ConfigLoader.Result result = ConfigLoader.loadAll(configDir);

        List<String> loaded = result.getFiles()
            .stream()
            .map(ConfigFile::getRelativePath)
            .collect(Collectors.toList());
        // Sorted ignoring case, with '/' separators on every OS; the .json file is not a config file.
        assertEquals(Arrays.asList("Alpha.CFG", "GregTech/GregTech.cfg", "zeta.cfg"), loaded);
        assertEquals(
            "speed",
            result.getFiles()
                .get(1)
                .getCategories()
                .get(0)
                .getProperties()
                .get(0)
                .getName());

        assertEquals(
            1,
            result.getSkipped()
                .size());
        assertTrue(
            result.getSkipped()
                .get("notForge.cfg")
                .startsWith("Line 1:"));
    }

    @Test
    void missingConfigFolderFails() {
        assertThrows(IOException.class, () -> ConfigLoader.loadAll(configDir.resolve("missing")));
    }

    private void write(String relativePath, String... lines) throws IOException {
        Path file = configDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.write(file, Arrays.asList(lines), StandardCharsets.UTF_8);
    }
}
