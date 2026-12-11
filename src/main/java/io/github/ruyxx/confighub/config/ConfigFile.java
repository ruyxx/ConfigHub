package io.github.ruyxx.confighub.config;

import java.nio.file.Path;
import java.util.List;

/**
 * One parsed .cfg file from the config folder.
 */
public final class ConfigFile {

    private final Path path;
    private final String relativePath;
    private final List<ConfigCategory> categories;

    public ConfigFile(Path path, String relativePath, List<ConfigCategory> categories) {
        this.path = path;
        this.relativePath = relativePath;
        this.categories = categories;
    }

    /** Absolute location on disk. */
    public Path getPath() {
        return path;
    }

    /** Path inside the config folder with '/' separators, e.g. "GregTech/GregTech.cfg". */
    public String getRelativePath() {
        return relativePath;
    }

    public List<ConfigCategory> getCategories() {
        return categories;
    }
}
