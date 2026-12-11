package io.github.ruyxx.confighub.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * A new value for one property, waiting to be written by {@link ConfigWriter}.
 *
 * <p>
 * Values are plain text, like everything the parser returns. Checking that a number is a number or inside its range
 * is the editor's job; this class only refuses text that would break the file's syntax.
 */
public final class ConfigEdit {

    private final ConfigProperty property;
    /** One element for a single-value property, any number for a list. */
    private final List<String> values;

    private ConfigEdit(ConfigProperty property, List<String> values) {
        for (String value : values) {
            if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("A config value cannot contain a line break: " + value);
            }
            if (property.isList() && value.trim()
                .equals(">")) {
                throw new IllegalArgumentException("A list entry cannot be '>', which ends the list in the file");
            }
        }
        this.property = property;
        this.values = Collections.unmodifiableList(new ArrayList<>(values));
    }

    /** Sets a single-value property. */
    public static ConfigEdit set(ConfigProperty property, String value) {
        if (property.isList()) {
            throw new IllegalArgumentException(property.getName() + " is a list");
        }
        return new ConfigEdit(property, Collections.singletonList(value));
    }

    /** Replaces all entries of a list property. */
    public static ConfigEdit setList(ConfigProperty property, List<String> values) {
        if (!property.isList()) {
            throw new IllegalArgumentException(property.getName() + " is not a list");
        }
        return new ConfigEdit(property, values);
    }

    /**
     * Sets a property back to the default Forge wrote into its comment.
     *
     * @return the edit, or null if the comment names no default that can be read
     */
    public static ConfigEdit resetToDefault(ConfigProperty property) {
        String defaultValue = property.getDefaultValue();
        if (defaultValue == null) {
            return null;
        }
        if (!property.isList()) {
            return set(property, defaultValue);
        }
        List<String> values = parseDefaultList(defaultValue);
        return values == null ? null : setList(property, values);
    }

    /**
     * Reads Forge's list default text: "" for an empty list, otherwise "[a], [b], [c]".
     *
     * @return the entries, or null if the text is in another format
     */
    static List<String> parseDefaultList(String text) {
        if (text.isEmpty()) {
            return Collections.emptyList();
        }
        if (!text.startsWith("[") || !text.endsWith("]")) {
            return null;
        }
        // shortcut: an entry that itself contains "], [" is split in two; Forge's format cannot tell them apart.
        return Arrays.asList(
            text.substring(1, text.length() - 1)
                .split("], \\[", -1));
    }

    public ConfigProperty getProperty() {
        return property;
    }

    /** The new value of a single-value property. */
    public String getValue() {
        return values.get(0);
    }

    /** The new entries of a list property. */
    public List<String> getValues() {
        return values;
    }
}
