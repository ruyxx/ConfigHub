package io.github.ruyxx.confighub.config;

import java.util.ArrayList;
import java.util.List;

/**
 * A block such as {@code general { ... }} in a .cfg file. Categories can be nested.
 */
public final class ConfigCategory {

    private final String name;
    private final String comment;
    private final List<ConfigProperty> properties = new ArrayList<>();
    private final List<ConfigCategory> children = new ArrayList<>();

    public ConfigCategory(String name, String comment) {
        this.name = name;
        this.comment = comment;
    }

    public String getName() {
        return name;
    }

    /** The category's comment lines joined with '\n', or "" if there are none. */
    public String getComment() {
        return comment;
    }

    public List<ConfigProperty> getProperties() {
        return properties;
    }

    public List<ConfigCategory> getChildren() {
        return children;
    }
}
