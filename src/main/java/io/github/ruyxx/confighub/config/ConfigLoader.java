package io.github.ruyxx.confighub.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Finds every .cfg file under the config folder, subfolders included, and parses the ones in Forge's format.
 */
public final class ConfigLoader {

    private ConfigLoader() {}

    /** The outcome of one scan: the files that parsed, and why each other .cfg file was skipped. */
    public static final class Result {

        private final List<ConfigFile> files;
        private final Map<String, String> skipped;

        Result(List<ConfigFile> files, Map<String, String> skipped) {
            this.files = Collections.unmodifiableList(files);
            this.skipped = Collections.unmodifiableMap(skipped);
        }

        /** Parsed files, sorted by relative path ignoring case. */
        public List<ConfigFile> getFiles() {
            return files;
        }

        /** Relative path of each skipped file mapped to the reason, sorted by path. */
        public Map<String, String> getSkipped() {
            return skipped;
        }
    }

    /**
     * Scans {@code configDir}. One unreadable or non-Forge file never stops the scan: it is listed in
     * {@link Result#getSkipped()} instead.
     *
     * @throws IOException only if {@code configDir} itself cannot be read
     */
    public static Result loadAll(Path configDir) throws IOException {
        List<ConfigFile> files = new ArrayList<>();
        Map<String, String> skipped = new TreeMap<>();

        Files.walkFileTree(configDir, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (!attributes.isRegularFile() || !file.getFileName()
                    .toString()
                    .toLowerCase(Locale.ROOT)
                    .endsWith(".cfg")) {
                    return FileVisitResult.CONTINUE;
                }
                String relativePath = relativize(configDir, file);
                try {
                    // Forge reads and writes configs as UTF-8.
                    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                    files.add(new ConfigFile(file, relativePath, ForgeConfigParser.parse(lines)));
                } catch (ConfigParseException e) {
                    skipped.put(relativePath, e.getMessage());
                } catch (IOException e) {
                    skipped.put(relativePath, "Cannot read file: " + e);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) throws IOException {
                if (file.equals(configDir)) {
                    throw e;
                }
                // A subfolder or file we may not open; skip it and keep scanning.
                skipped.put(relativize(configDir, file), "Cannot read: " + e);
                return FileVisitResult.CONTINUE;
            }
        });

        files.sort(
            (a, b) -> a.getRelativePath()
                .compareToIgnoreCase(b.getRelativePath()));
        return new Result(files, skipped);
    }

    private static String relativize(Path configDir, Path file) {
        return configDir.relativize(file)
            .toString()
            .replace('\\', '/');
    }
}
