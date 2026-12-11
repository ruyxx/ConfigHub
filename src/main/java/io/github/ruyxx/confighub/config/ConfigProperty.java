package io.github.ruyxx.confighub.config;

import java.util.Collections;
import java.util.List;

/**
 * One setting from a .cfg file, such as {@code I:maxCount=64}.
 *
 * <p>
 * Values are kept as the exact text from the file: the GUI converts them when it needs a number or a boolean, and
 * the writer can put untouched values back byte for byte.
 */
public final class ConfigProperty {

    private final String name;
    private final PropertyType type;
    /** The value of a single-value property, or null for a list. */
    private final String value;
    /** The values of a list property ({@code S:name < ... >}), or null for a single value. */
    private final List<String> listValues;
    /** The comment lines above the property joined with '\n', or "" if there are none. */
    private final String comment;
    /** The default value Forge wrote into the comment ("[default: ...]"), or null if the comment has none. */
    private final String defaultValue;
    /** Range Forge wrote into the comment ("[range: min ~ max, ...]"), or null if the comment has none. */
    private final Double min;
    private final Double max;
    /** Zero-based line numbers in the file: where the property starts and ends (the same line unless it is a list). */
    private final int startLine;
    private final int endLine;

    public ConfigProperty(String name, PropertyType type, String value, List<String> listValues, String comment,
        String defaultValue, Double min, Double max, int startLine, int endLine) {
        this.name = name;
        this.type = type;
        this.value = value;
        this.listValues = listValues == null ? null : Collections.unmodifiableList(listValues);
        this.comment = comment;
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.startLine = startLine;
        this.endLine = endLine;
    }

    public String getName() {
        return name;
    }

    public PropertyType getType() {
        return type;
    }

    public boolean isList() {
        return listValues != null;
    }

    public String getValue() {
        return value;
    }

    public List<String> getListValues() {
        return listValues;
    }

    public String getComment() {
        return comment;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public Double getMin() {
        return min;
    }

    public Double getMax() {
        return max;
    }

    public int getStartLine() {
        return startLine;
    }

    public int getEndLine() {
        return endLine;
    }
}
