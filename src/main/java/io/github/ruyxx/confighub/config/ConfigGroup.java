package io.github.ruyxx.confighub.config;

import java.util.ArrayList;
import java.util.List;

/**
 * The config files that belong to one mod, e.g. every file in config/GregTech/ under "GregTech".
 */
public final class ConfigGroup {

    private final String displayName;
    private final List<ConfigFile> files = new ArrayList<>();

    public ConfigGroup(String displayName) {
        this.displayName = displayName;
    }

    /** The mod's name if a loaded mod matched the files, otherwise the folder or file name. */
    public String getDisplayName() {
        return displayName;
    }

    public List<ConfigFile> getFiles() {
        return files;
    }
}
