package io.github.ruyxx.confighub.config;

/**
 * Value types of a Forge 1.7.10 config property. In a .cfg file the type is the letter before the colon, e.g. the
 * "B" in {@code B:enabled=true}.
 */
public enum PropertyType {

    BOOLEAN('B'),
    INTEGER('I'),
    DOUBLE('D'),
    STRING('S'),
    COLOR('C'),
    MOD_ID('M');

    private final char id;

    PropertyType(char id) {
        this.id = id;
    }

    public char getId() {
        return id;
    }

    /** Returns the type for a .cfg type letter, or null if Forge does not know the letter. */
    public static PropertyType fromId(char id) {
        for (PropertyType type : values()) {
            if (type.id == id) {
                return type;
            }
        }
        return null;
    }
}
